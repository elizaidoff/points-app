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

    /** Weight that applies on [day]: the last weigh-in on or before it. */
    suspend fun weightOn(p: Profile, day: Long): Double =
        dao.weights().lastOrNull { it.day <= day }?.kg ?: p.startWeightKg

    suspend fun currentWeight(p: Profile): Double = dao.weights().lastOrNull()?.kg ?: p.startWeightKg

    // Color history is kept in the WeekRule table under negative keys (-day), so it is backed up too.
    suspend fun colorOn(p: Profile, day: Long): String =
        dao.weekRules().filter { it.weekStart < 0 && -it.weekStart <= day }.maxByOrNull { -it.weekStart }?.color ?: p.color

    /** Change color from [from] onward (today by default). Past days keep their color. */
    suspend fun setColor(c: String, from: Long = Days.today()) {
        val p = profile()
        if (dao.weekRules().none { it.weekStart < 0 }) dao.saveWeekRule(WeekRule(-minOf(p.createdDay, from - 1), 0, 0, p.color, 0.0))
        dao.saveWeekRule(WeekRule(-from, 0, 0, c, 0.0))
        dao.saveProfile(p.copy(color = c, pendingColor = null))
        recomputeLogs(from)
        changed()
    }

    /** Recalculate stored points of all logs with the current rounding (one-time after an update). */
    suspend fun recomputeAllPoints() {
        for (e in dao.allLogs()) {
            if (e.zero) continue
            val pts = Points.smart(Nutr(e.kcal, e.protein, 0.0, e.sugar, 0.0, e.satFat))
            if (pts != e.points) dao.updateLog(e.copy(points = pts))
        }
        changed()
    }

    /** Re-evaluate ZeroPoint status of logged foods from [from] onward (after a color change). */
    suspend fun recomputeLogs(from: Long) {
        val p = profile()
        val logs = dao.allLogs().filter { it.day >= from && it.foodId != null }
        val colors = HashMap<Long, String>()
        for (e in logs) {
            val f = dao.food(e.foodId!!) ?: continue
            if (f.zero.isBlank() && !e.zero) continue
            val c = colors.getOrPut(e.day) { colorOn(p, e.day) }
            val zero = f.zero.contains(c) && e.choicesLabel.isEmpty()
            val pts = if (zero) 0 else Points.smart(Nutr(e.kcal, e.protein, 0.0, e.sugar, 0.0, e.satFat))
            if (zero != e.zero || pts != e.points) dao.updateLog(e.copy(zero = zero, points = pts))
        }
    }

    /** Rules for [day]: week start, that day's budget (by that day's weight and color), weekly points. */
    suspend fun rule(day: Long): WeekRule {
        var p = profile()
        if (p.pendingWeekStartDay != null) {
            val oldWs = Days.weekStart(day, p.weekStartDay)
            if (dao.weekRule(oldWs) == null || day >= oldWs + 7) {
                p = p.copy(weekStartDay = p.pendingWeekStartDay!!, pendingWeekStartDay = null)
                dao.saveProfile(p)
            }
        }
        val ws = Days.weekStart(day, p.weekStartDay)
        val kg = weightOn(p, day)
        val color = colorOn(p, day)
        val b = Points.budget(p.male, age(p), p.heightCm, kg, color)
        if (dao.weekRule(ws) == null) dao.saveWeekRule(WeekRule(ws, b.daily, b.weekly, color, kg))
        return WeekRule(ws, b.daily, b.weekly, color, kg)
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
        val kg = weightOn(p, d)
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
        val p = profile()
        for (a in dao.activities(d, d + 3650)) {
            val pts = Points.activityPoints(a.type, a.minutes, weightOn(p, a.day))
            if (pts != a.points) { dao.deleteActivity(a); dao.insertActivity(a.copy(points = pts)) }
        }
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
        val used = mutableMapOf<Long, Int>()
        val documented = mutableSetOf<Long>()
        val dailyByDay = mutableMapOf<Long, Int>()
        val activity = mutableMapOf<Long, Int>()
        for (d in ws..ws + 6) {
            val kg = weightOn(p, d)
            dailyByDay[d] = Points.budget(p.male, age(p), p.heightCm, kg, colorOn(p, d)).daily
            val dl = logs.filter { it.day == d }
            val st = days[d]
            used[d] = if (dl.isEmpty() && st?.estimate != null) st.estimatePoints else dl.sumOf { it.points }
            if (dl.isNotEmpty() || st?.closed == true || st?.estimate != null) documented += d
            val a = acts.filter { it.day == d }
            activity[d] = a.sumOf { Points.activityPoints(it.type, it.minutes, kg) } +
                Points.stepPoints(st?.steps ?: 0, a.sumOf { it.stepsCovered }, kg)
        }
        return WeekMath.compute(ws, day, dailyByDay, r.weeklyPoints, used, activity, documented)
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

    /** Foods ranked: most popular for this meal (or overall), then most recently logged, then the rest A-Z. */
    data class Ranked(val popular: List<Food>, val recent: List<Food>, val rest: List<Food>) {
        val all get() = popular + recent + rest
    }

    suspend fun ranked(meal: Int?): Ranked {
        val foods = dao.foods().associateBy { it.id }
        val pop = (if (meal != null) dao.frequentForMeal(meal, 0, 12) else dao.frequent(0, 12))
            .filter { it.cnt >= 2 }.mapNotNull { foods[it.foodId] }
        val seen = pop.map { it.id }.toMutableSet()
        val rec = dao.recentLogs(150).mapNotNull { it.foodId }.distinct()
            .filter { seen.add(it) }.mapNotNull { foods[it] }.take(12)
        rec.forEach { seen.add(it.id) }
        val rest = foods.values.filter { it.id !in seen }.sortedBy { it.name }
        return Ranked(pop, rec, rest)
    }

    suspend fun suggestions(day: Long, meal: Int): List<Food> = ranked(meal).all.take(24)

    /** Forgiving search; your popular, recent and own foods rank above database foods. */
    suspend fun search(q: String, meal: Int?): List<Food> {
        val r = ranked(meal)
        val boost = HashMap<Long, Int>()
        r.popular.forEachIndexed { i, f -> boost[f.id] = 400 - i }
        r.recent.forEachIndexed { i, f -> boost.putIfAbsent(f.id, 250 - i) }
        return r.all.map { f -> f to Search.score(q, f.name) }.filter { it.second > 0 }
            .map { (f, sc) -> f to sc + (boost[f.id] ?: 0) + (if (f.source != "TZ") 150 else 0) }
            .sortedByDescending { it.second }.map { it.first }.take(80)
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
