package com.elizaidoff.kal.logic

import android.content.Context
import com.elizaidoff.kal.data.Activity
import com.elizaidoff.kal.data.DayState
import com.elizaidoff.kal.data.Food
import com.elizaidoff.kal.data.KalDao
import com.elizaidoff.kal.data.KalDb
import com.elizaidoff.kal.data.LogEntry
import com.elizaidoff.kal.data.OptionChoice
import com.elizaidoff.kal.data.OptionGroup
import com.elizaidoff.kal.data.Profile
import com.elizaidoff.kal.data.SavedMeal
import com.elizaidoff.kal.data.SavedMealItem
import com.elizaidoff.kal.data.Serving
import com.elizaidoff.kal.data.WeekRule
import com.elizaidoff.kal.data.Weight
import com.elizaidoff.kal.sys.KalWidget
import java.time.LocalDate
import kotlin.math.roundToInt

/** Global change signal: screens reload when it ticks. */
object Bus {
    val tick = kotlinx.coroutines.flow.MutableStateFlow(0)
    fun bump() { tick.value = tick.value + 1 }
}

class Repo(private val ctx: Context) {
    val dao: KalDao = KalDb.get(ctx).dao()

    suspend fun profile(): Profile = dao.profile() ?: Profile().also { dao.saveProfile(it) }

    fun age(p: Profile): Int = LocalDate.now().year - p.birthYear

    /** Weight used for budgets: average of the last three weigh-ins (trend, not a single reading). */
    suspend fun trendWeight(p: Profile): Double {
        val w = dao.weights()
        if (w.isEmpty()) return p.startWeightKg
        val last = w.takeLast(3)
        return last.sumOf { it.kg } / last.size
    }

    suspend fun currentWeight(p: Profile): Double = dao.weights().lastOrNull()?.kg ?: p.startWeightKg

    /** Rules for the week containing [day]; frozen when first needed. Pending changes apply here. */
    suspend fun rule(day: Long): WeekRule {
        var p = profile()
        if (p.pendingWeekStartDay != null) {
            // the week-start change applies once the current week (by the old start day) is over
            val oldWs = Days.weekStart(day, p.weekStartDay)
            if (dao.weekRule(oldWs) == null || day >= oldWs + 7) {
                p = p.copy(weekStartDay = p.pendingWeekStartDay!!, pendingWeekStartDay = null)
                dao.saveProfile(p)
            }
        }
        val ws = Days.weekStart(day, p.weekStartDay)
        dao.weekRule(ws)?.let { return it }
        if (p.pendingColor != null) {
            p = p.copy(color = p.pendingColor!!, pendingColor = null)
            dao.saveProfile(p)
        }
        val kg = trendWeight(p)
        val b = Points.budget(p.male, age(p), p.heightCm, kg, p.color)
        val r = WeekRule(ws, b.daily, b.weekly, p.color, kg)
        dao.saveWeekRule(r)
        return r
    }

    fun isZero(food: Food?, color: String) = food != null && food.zero.contains(color)

    fun nutrients(food: Food, grams: Double, choices: List<OptionChoice>): Nutr {
        val k = grams / 100.0
        val missingSat = food.satFat == null
        val missingSugar = food.sugar == null
        // missing fields are estimated conservatively (never as zero)
        val sat = food.satFat ?: (food.fat * 0.4)
        val sug = food.sugar ?: (food.carbs * 0.3)
        var n = Nutr(food.kcal * k, food.protein * k, food.carbs * k, sug * k, food.fat * k, sat * k)
        for (c in choices) n += Nutr(c.kcal, c.protein, c.carbs, c.sugar, c.fat, c.satFat)
        if (missingSat || missingSugar) { /* flagged via approx on the entry */ }
        return n
    }

    suspend fun pointsFor(food: Food, grams: Double, choices: List<OptionChoice>, day: Long): Pair<Nutr, Int> {
        val r = rule(day)
        val n = nutrients(food, grams, choices)
        val zero = isZero(food, r.color) && choices.all { it.kcal <= 0.0 }
        return n to if (zero) 0 else Points.smart(n)
    }

    suspend fun logFood(
        day: Long, meal: Int, food: Food, serving: Serving?, qty: Double, grams: Double,
        choices: List<OptionChoice>, approxSize: String? = null
    ) {
        val r = rule(day)
        val n = nutrients(food, grams, choices)
        val zero = isZero(food, r.color) && choices.all { it.kcal <= 0.0 }
        val label = buildString {
            if (approxSize != null) append(approxSize).append(" · ")
            if (serving != null) {
                append(fmtQty(qty)).append(" ").append(serving.label)
            } else append(grams.roundToInt()).append(" גרם")
        }
        dao.insertLog(
            LogEntry(
                day = day, meal = meal, foodId = food.id, name = food.name, amountLabel = label, grams = grams,
                servingId = serving?.id ?: -1, qty = qty,
                choiceIds = choices.joinToString(",") { it.id.toString() },
                choicesLabel = choices.filter { it.kcal > 0 || it.label.startsWith("חלב ש") }.joinToString(", ") { it.label },
                kcal = n.kcal, protein = n.protein, sugar = n.sugar, satFat = n.satFat,
                points = if (zero) 0 else Points.smart(n), zero = zero,
                approx = food.approx || approxSize != null || food.satFat == null || food.sugar == null
            )
        )
        changed()
    }

    /** Re-log an existing entry (yesterday / saved meal) into another day/meal, keeping its snapshot. */
    suspend fun relog(e: LogEntry, day: Long, meal: Int) {
        val r = rule(day)
        val food = e.foodId?.let { dao.food(it) }
        val zero = if (food != null) isZero(food, r.color) && e.choicesLabel.isEmpty() else e.zero
        dao.insertLog(e.copy(id = 0, day = day, meal = meal, zero = zero, points = if (zero) 0 else Points.smart(Nutr(e.kcal, e.protein, 0.0, e.sugar, 0.0, e.satFat)), createdAt = System.currentTimeMillis()))
        changed()
    }

    suspend fun logSavedItem(i: SavedMealItem, day: Long, meal: Int) {
        relog(
            LogEntry(
                day = day, meal = meal, foodId = i.foodId, name = i.name, amountLabel = i.amountLabel, grams = i.grams,
                servingId = i.servingId, qty = i.qty, choiceIds = i.choiceIds, choicesLabel = i.choicesLabel,
                kcal = i.kcal, protein = i.protein, sugar = i.sugar, satFat = i.satFat, points = 0, zero = i.zero, approx = i.approx
            ), day, meal
        )
    }

    suspend fun logSavedMeal(mealId: Long, day: Long, meal: Int?, keepSlots: Boolean) {
        for (i in dao.mealItems(mealId)) logSavedItem(i, day, if (keepSlots || meal == null) i.meal else meal)
    }

    suspend fun saveMealFrom(name: String, entries: List<LogEntry>, shabbat: Boolean): Long {
        if (shabbat) dao.meals().filter { it.isShabbat }.forEach { dao.deleteMealItems(it.id); dao.deleteMeal(it.id) }
        val id = dao.insertMeal(SavedMeal(name = name, isShabbat = shabbat))
        for (e in entries) dao.insertMealItem(
            SavedMealItem(
                mealId = id, foodId = e.foodId, name = e.name, amountLabel = e.amountLabel, grams = e.grams,
                servingId = e.servingId, qty = e.qty, choiceIds = e.choiceIds, choicesLabel = e.choicesLabel,
                kcal = e.kcal, protein = e.protein, sugar = e.sugar, satFat = e.satFat, zero = e.zero, approx = e.approx, meal = e.meal
            )
        )
        return id
    }

    /** Log free nutrients (AI estimate / quick add). */
    suspend fun logRaw(day: Long, meal: Int, name: String, amount: String, n: Nutr, approx: Boolean, foodId: Long? = null) {
        dao.insertLog(
            LogEntry(
                day = day, meal = meal, foodId = foodId, name = name, amountLabel = amount, grams = 0.0,
                kcal = n.kcal, protein = n.protein, sugar = n.sugar, satFat = n.satFat,
                points = Points.smart(n), zero = false, approx = approx
            )
        )
        changed()
    }

    suspend fun deleteLog(e: LogEntry) { dao.deleteLog(e); changed() }

    suspend fun copyDay(from: Long, to: Long) {
        for (e in dao.logs(from)) relog(e, to, e.meal)
    }

    suspend fun copyMeal(from: Long, to: Long, meal: Int) {
        for (e in dao.logsMeal(from, meal)) relog(e, to, meal)
    }

    suspend fun day(d: Long): DayState = dao.dayState(d) ?: DayState(d)

    suspend fun closeDay(d: Long, closed: Boolean = true) { dao.saveDay(day(d).copy(closed = closed)); changed() }

    suspend fun setHoliday(d: Long, on: Boolean) { dao.saveDay(day(d).copy(holiday = on)); changed() }

    /** LESS = 80 %, NEAR = 100 %, MORE = 130 % of the daily budget. */
    suspend fun setEstimate(d: Long, kind: String?) {
        val r = rule(d)
        val pts = when (kind) { "LESS" -> (r.dailyPoints * 0.8).roundToInt(); "NEAR" -> r.dailyPoints; "MORE" -> (r.dailyPoints * 1.3).roundToInt(); else -> 0 }
        dao.saveDay(day(d).copy(estimate = kind, estimatePoints = pts, closed = kind != null || day(d).closed))
        changed()
    }

    suspend fun setSteps(d: Long, steps: Int) { dao.saveDay(day(d).copy(steps = steps)); changed() }

    suspend fun addActivity(d: Long, type: String, minutes: Int, label: String) {
        val p = profile()
        val kg = currentWeight(p)
        dao.insertActivity(
            Activity(
                day = d, type = type, minutes = minutes, label = label.ifBlank { Points.activityName(type) },
                points = Points.activityPoints(type, minutes, kg), stepsCovered = Points.stepsPerMinute(type) * minutes
            )
        )
        changed()
    }

    suspend fun deleteActivity(a: Activity) { dao.deleteActivity(a); changed() }

    suspend fun saveWeight(d: Long, kg: Double, photo: String?) {
        val old = dao.weights().firstOrNull { it.day == d }
        dao.saveWeight(Weight(d, kg, photo ?: old?.photo))
        changed()
    }

    /** Full calc for the week containing [day]. */
    suspend fun week(day: Long): WeekCalc {
        val r = rule(day)
        val ws = r.weekStart
        val logs = dao.logsRange(ws, ws + 6)
        val days = dao.dayStates(ws, ws + 6).associateBy { it.day }
        val acts = dao.activities(ws, ws + 6)
        val p = profile()
        val kg = currentWeight(p)
        val used = mutableMapOf<Long, Int>()
        val documented = mutableSetOf<Long>()
        for (d in ws..ws + 6) {
            val dl = logs.filter { it.day == d }
            val st = days[d]
            used[d] = if (dl.isEmpty() && st?.estimate != null) st.estimatePoints else dl.sumOf { it.points }
            if (dl.isNotEmpty() || st?.closed == true || st?.estimate != null) documented += d
        }
        val activity = mutableMapOf<Long, Int>()
        for (d in ws..ws + 6) {
            val a = acts.filter { it.day == d }
            val covered = a.sumOf { it.stepsCovered }
            activity[d] = a.sumOf { it.points } + Points.stepPoints(days[d]?.steps ?: 0, covered, kg)
        }
        return WeekMath.compute(ws, day, r.dailyPoints, r.weeklyPoints, used, activity, documented)
    }

    suspend fun documentedDays(): Set<Long> {
        val logs = dao.allLogs().map { it.day }.toSet()
        val st = dao.allDays().filter { it.closed || it.estimate != null }.map { it.day }
        return logs + st
    }

    suspend fun streak(): Int {
        val p = profile()
        val rest = dao.allDays().filter { it.holiday }.map { it.day }.toSet()
        return Streak.compute(Days.today(), documentedDays(), rest, p.createdDay)
    }

    /** Most recent undocumented weekday (not Shabbat/holiday), within the last 3 days, before today. */
    suspend fun missedDay(): Long? {
        val p = profile()
        val t = Days.today()
        val doc = documentedDays()
        for (d in (t - 1) downTo maxOf(t - 3, p.createdDay)) {
            val st = dao.dayState(d)
            if (Days.isShabbat(d) || st?.holiday == true) continue
            if (d !in doc) return d
        }
        return null
    }

    suspend fun saveFood(food: Food, servings: List<Pair<String, Double>>): Long {
        val id = if (food.id == 0L) dao.insertFood(food) else { dao.updateFood(food); food.id }
        dao.deleteServings(id)
        servings.filter { it.first.isNotBlank() && it.second > 0 }.forEachIndexed { i, (l, g) ->
            dao.insertServing(Serving(foodId = id, label = l, grams = g, sort = i))
        }
        changed()
        return id
    }

    suspend fun groupsWithChoices(foodId: Long): List<Pair<OptionGroup, List<OptionChoice>>> =
        dao.groups(foodId).map { it to dao.choices(it.id) }

    /** Suggestions for a meal: same meal yesterday first, then frequent for this meal, then recent. */
    suspend fun suggestions(day: Long, meal: Int): List<Food> {
        val out = LinkedHashMap<Long, Food>()
        for (e in dao.logsMeal(day - 1, meal)) e.foodId?.let { id -> dao.food(id)?.let { out[id] = it } }
        for (u in dao.frequentForMeal(meal, day - 60, 12)) dao.food(u.foodId)?.let { out[it.id] = it }
        for (e in dao.recentLogs(30)) e.foodId?.let { id -> if (!out.containsKey(id)) dao.food(id)?.let { out[id] = it } }
        if (out.size < 8) for (f in dao.foods()) { if (out.size >= 24) break; out.putIfAbsent(f.id, f) }
        return out.values.filter { !it.hidden }.take(24)
    }

    /** Last way this food was logged (serving, qty, choices) – used as default. */
    suspend fun lastUse(foodId: Long): LogEntry? = dao.lastLogOf(foodId)

    fun changed() { Bus.bump(); KalWidget.requestUpdate(ctx) }

    companion object {
        fun fmtQty(q: Double): String = if (q == q.toLong().toDouble()) q.toLong().toString() else "%.1f".format(q)
        fun mealName(m: Int) = when (m) { 0 -> "בוקר"; 1 -> "צהריים"; 2 -> "ערב"; else -> "נשנושים" }
        fun mealForNow(): Int {
            val h = java.time.LocalTime.now().hour
            return when { h in 4..10 -> 0; h in 11..15 -> 1; h in 16..22 -> 2; else -> 3 }
        }
    }
}
