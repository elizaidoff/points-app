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

    /** Daily points for a day: WW today by metabolism, the old WW table for green/blue/purple, body + pace for תכלת. */
    fun dailyFor(p: Profile, day: Long, kg: Double, color: String): Int = when (color) {
        "W" -> Points.wwDaily(p.male, age(p), p.heightCm, kg, p.goalWeightKg) +
            if (Plan.wwMode(ctx) == "MAINTAIN" && kg > p.goalWeightKg) 6 else 0
        "T" -> Plan.tcheletDaily(p.male, age(p), p.heightCm, kg, Plan.paceKg(ctx, day, kg, p.goalWeightKg))
        else -> Points.budget(p.male, age(p), p.heightCm, kg, color).daily
    }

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

    /** One-time: every day from the start on the "WW today" plan; week rules are rebuilt. */
    suspend fun switchAllToWw() {
        val p = profile()
        dao.clearRules()
        dao.saveProfile(p.copy(color = "W", pendingColor = null))
        dao.saveWeekRule(WeekRule(-minOf(p.createdDay, Days.today()), 0, 0, "W", 0.0))
    }

    /** Nutrients stored on an entry (snapshot). */
    fun nutrOf(e: LogEntry) = Nutr(e.kcal, e.protein, e.carbs ?: 0.0, e.sugar, e.fat ?: 0.0, e.satFat, e.fiber ?: 0.0, e.addedSugar ?: e.sugar,
        e.alcohol ?: 0.0, macros = e.carbs != null && e.fat != null)

    /** Each entry rounded on its own to the nearest point, like WW; the day is the plain sum. */
    suspend fun normalize(day: Long, meal: Int, foodId: Long?) {
        for (e in dao.logs(day).filter { it.meal == meal }) {
            val want = if (e.zero) 0 else Points.round(e.raw ?: Points.raw(nutrOf(e)))
            if (e.points != want) dao.updateLog(e.copy(points = want))
        }
    }

    /** Fill in fiber / added sugar for the user's own foods with the AI. Returns true if something changed. */
    suspend fun enrichFoods(): Boolean {
        val ai = com.elizaidoff.kal.ai.AiSettings(ctx)
        if (!ai.any) return false
        val todo = dao.allFoods().filter { it.source != "TZ" && (it.fiber == null || it.addedSugar == null) }
        if (todo.isEmpty()) return false
        var any = false
        for (chunk in todo.chunked(40)) {
            val res = com.elizaidoff.kal.ai.Ai.enrich(ai, chunk)
            for (f in chunk) {
                val (fb, ad) = res[f.id] ?: continue
                dao.updateFood(f.copy(fiber = f.fiber ?: fb, addedSugar = f.addedSugar ?: minOf(ad, f.sugar ?: ad)))
                any = true
            }
        }
        return any
    }

    /** Re-evaluate every log from its food (new formula, colors, rounding). */
    suspend fun recomputeAll(from: Long = 0) {
        val p = profile()
        val colors = HashMap<Long, String>()
        val touched = mutableSetOf<Pair<Long, Int>>()
        for (e in dao.allLogs().filter { it.day >= from }) {
            val f = e.foodId?.let { dao.food(it) }
            val c = colors.getOrPut(e.day) { colorOn(p, e.day) }
            val upd = if (f != null && e.grams > 0) {
                val ids = e.choiceIds.split(",").mapNotNull { it.toLongOrNull() }
                val choices = if (ids.isEmpty()) emptyList() else groupsWithChoices(f.id).flatMap { it.second }.filter { it.id in ids }
                val n = nutrients(f, e.grams, choices)
                val zero = f.zero.contains(c) && choices.all { it.kcal <= 0.0 }
                e.copy(kcal = n.kcal, protein = n.protein, sugar = n.sugar, satFat = n.satFat, fiber = n.fiber, addedSugar = n.added,
                    carbs = n.carbs, fat = n.fat, alcohol = n.alcohol, zero = zero, raw = if (zero) 0.0 else Points.raw(n))
            } else if (e.choicesLabel == "QUICK") e
            else e.copy(raw = if (e.zero) 0.0 else Points.raw(nutrOf(e)))
            if (upd != e) dao.updateLog(upd)
            touched += e.day to e.meal
        }
        for ((d, m) in touched) normalize(d, m, null)
        changed()
    }

    @Deprecated("use recomputeAll") suspend fun recomputeAllPoints() = recomputeAll()

    /** After a color change. */
    suspend fun recomputeLogs(from: Long) = recomputeAll(from)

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
        val daily = dailyFor(p, day, kg, color)
        val wc = colorOn(p, ws)
        val weekly = if (wc == "W" && Plan.wwMode(ctx) == "ALLIN") 0 else Points.weeklyFor(wc)
        if (dao.weekRule(ws) == null) dao.saveWeekRule(WeekRule(ws, daily, weekly, color, kg))
        return WeekRule(ws, daily, weekly, color, kg)
    }

    fun isZero(food: Food?, color: String) = food != null && food.zero.contains(color)

    fun nutrients(food: Food, grams: Double, choices: List<OptionChoice>): Nutr {
        val k = grams / 100.0
        // missing fields are estimated, never taken as zero
        val sat = food.satFat ?: (food.fat * 0.4)
        val sug = food.sugar ?: (food.carbs * 0.3)
        val added = food.addedSugar ?: sug
        val fiber = food.fiber ?: 0.0
        var n = Nutr(food.kcal * k, food.protein * k, food.carbs * k, sug * k, food.fat * k, sat * k, fiber * k, added * k, (food.alcohol ?: 0.0) * k)
        for (c in choices) {
            val sweet = listOf("סוכר", "סילאן", "דבש", "סירופ", "ממתיק").any { c.label.contains(it) } && !c.label.contains("בלי")
            n += Nutr(c.kcal, c.protein, c.carbs, c.sugar, c.fat, c.satFat, 0.0, if (sweet) c.sugar else 0.0)
        }
        return n
    }

    suspend fun pointsFor(food: Food, grams: Double, choices: List<OptionChoice>, day: Long): Pair<Nutr, Int> {
        val r = rule(day)
        val n = nutrients(food, grams, choices)
        val zero = isZero(food, r.color) && choices.all { it.kcal <= 0.0 }
        return n to if (zero) 0 else Points.smart(n)
    }

    private fun amountLabel(food: Food, serving: Serving?, qty: Double, grams: Double) = buildString {
        if (serving != null) {
            if (qty != 1.0) append(fmtQty(qty)).append(" × ")
            append(serving.label).append(" (").append((serving.grams).roundToInt()).append(" ").append(Sizes.unit(food.name)).append(")")
        } else append(grams.roundToInt()).append(" ").append(Sizes.unit(food.name))
    }

    private fun entryFor(day: Long, meal: Int, food: Food, serving: Serving?, qty: Double, grams: Double, choices: List<OptionChoice>, color: String): LogEntry {
        val n = nutrients(food, grams, choices)
        val zero = isZero(food, color) && choices.all { it.kcal <= 0.0 }
        val raw = if (zero) 0.0 else Points.raw(n)
        return LogEntry(
            day = day, meal = meal, foodId = food.id, name = food.name, amountLabel = amountLabel(food, serving, qty, grams), grams = grams,
            servingId = serving?.id ?: -1, qty = qty,
            choiceIds = choices.joinToString(",") { it.id.toString() },
            choicesLabel = choices.filter { it.kcal > 0 || it.label.startsWith("חלב ש") }.joinToString(", ") { it.label },
            kcal = n.kcal, protein = n.protein, sugar = n.sugar, satFat = n.satFat, fiber = n.fiber, addedSugar = n.added, raw = raw,
            carbs = n.carbs, fat = n.fat, alcohol = n.alcohol,
            points = Points.round(raw), zero = zero,
            approx = food.approx || food.satFat == null || food.sugar == null || food.fiber == null || food.addedSugar == null
        )
    }

    suspend fun logFood(
        day: Long, meal: Int, food: Food, serving: Serving?, qty: Double, grams: Double,
        choices: List<OptionChoice>, @Suppress("UNUSED_PARAMETER") approxSize: String? = null
    ) {
        dao.insertLog(entryFor(day, meal, food, serving, qty, grams, choices, rule(day).color))
        if (serving == null) learnSize(food, grams / maxOf(qty, 0.0001))
        normalize(day, meal, food.id)
        changed()
    }

    /** Edit an existing entry in place (amount, size, options, meal). */
    suspend fun updateEntry(old: LogEntry, food: Food, serving: Serving?, qty: Double, grams: Double, choices: List<OptionChoice>, meal: Int) {
        val e = entryFor(old.day, meal, food, serving, qty, grams, choices, rule(old.day).color)
        dao.updateLog(e.copy(id = old.id, createdAt = old.createdAt))
        if (serving == null) learnSize(food, grams / maxOf(qty, 0.0001))
        normalize(old.day, old.meal, food.id)
        if (meal != old.meal) normalize(old.day, meal, food.id)
        changed()
    }

    /** Small / medium / large for a food (created from its known sizes the first time). */
    suspend fun sizes(food: Food): List<Serving> {
        val cur = dao.servings(food.id)
        if (Sizes.isTriple(cur)) return cur.sortedBy { it.grams }
        val t = Sizes.derive(cur.map { it.grams })
        dao.deleteServings(food.id)
        t.forEachIndexed { i, g -> dao.insertServings(listOf(Serving(foodId = food.id, label = Sizes.LABELS[i], grams = g, sort = i))) }
        return dao.servings(food.id).sortedBy { it.grams }
    }

    /** A hand-typed amount replaces the closest of the three sizes next time. */
    private suspend fun learnSize(food: Food, grams: Double) {
        if (grams <= 0) return
        val cur = sizes(food)
        val closest = cur.minByOrNull { kotlin.math.abs(it.grams - grams) } ?: return
        if (kotlin.math.abs(closest.grams - grams) < 0.5) return
        val vals = cur.map { if (it.id == closest.id) grams else it.grams }.sorted()
        cur.sortedBy { it.sort }.forEachIndexed { i, s -> dao.updateServing(s.copy(grams = Sizes.nice(vals[i]), label = Sizes.LABELS[i], sort = i)) }
    }

    /** Re-log an existing entry (yesterday / saved meal) into another day/meal, keeping its snapshot. */
    suspend fun relog(e: LogEntry, day: Long, meal: Int) {
        if (e.choicesLabel == "QUICK") {
            dao.insertLog(e.copy(id = 0, day = day, meal = meal, createdAt = System.currentTimeMillis())); changed(); return
        }
        val r = rule(day)
        val food = e.foodId?.let { dao.food(it) }
        var src = e
        if (food != null && e.grams > 0) {
            val ids = e.choiceIds.split(",").mapNotNull { it.toLongOrNull() }
            val choices = if (ids.isEmpty()) emptyList() else groupsWithChoices(food.id).flatMap { it.second }.filter { it.id in ids }
            val n = nutrients(food, e.grams, choices)
            src = e.copy(kcal = n.kcal, protein = n.protein, sugar = n.sugar, satFat = n.satFat, fiber = n.fiber, addedSugar = n.added,
                carbs = n.carbs, fat = n.fat, alcohol = n.alcohol)
        }
        val zero = if (food != null) isZero(food, r.color) && e.choicesLabel.isEmpty() else e.zero
        val raw = if (zero) 0.0 else Points.raw(nutrOf(src))
        dao.insertLog(src.copy(id = 0, day = day, meal = meal, zero = zero, raw = raw, points = Points.round(raw), createdAt = System.currentTimeMillis()))
        normalize(day, meal, e.foodId)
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
                kcal = n.kcal, protein = n.protein, sugar = n.sugar, satFat = n.satFat, fiber = n.fiber, addedSugar = n.added,
                carbs = if (n.macros) n.carbs else null, fat = if (n.macros) n.fat else null, alcohol = n.alcohol,
                raw = Points.raw(n), points = Points.smart(n), zero = false, approx = approx
            )
        )
        changed()
    }

    /** WW Quick Add: a number of points without a food. */
    suspend fun quickPoints(day: Long, meal: Int, pts: Int, name: String) {
        dao.insertLog(
            LogEntry(
                day = day, meal = meal, foodId = null, name = name.ifBlank { "הוספה מהירה" }, amountLabel = "הוספה מהירה", grams = 0.0,
                choicesLabel = "QUICK", kcal = 0.0, protein = 0.0, sugar = 0.0, satFat = 0.0, points = pts, zero = pts == 0, approx = false,
                raw = pts.toDouble()
            )
        )
        changed()
    }

    /** Foods already eaten before whose usual amount fits the points left, most eaten (for this meal) first. */
    suspend fun suggest(meal: Int, left: Int): List<LogEntry> {
        if (left <= 0) return emptyList()
        val recent = dao.recentLogs(400).filter { it.foodId != null && it.choicesLabel != "QUICK" }
        val byFood = recent.groupBy { it.foodId!! }
        return byFood.values.map { es -> es.first() to (es.size + 2 * es.count { it.meal == meal }) }
            .filter { (e, _) -> e.points in 1..left }
            .sortedByDescending { it.second }.map { it.first }.take(6)
    }

    suspend fun deleteLog(e: LogEntry) { dao.deleteLog(e); normalize(e.day, e.meal, e.foodId); changed() }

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

    /** Steps typed by hand ([steps] < 0 = back to the watch / automatic value). */
    suspend fun setSteps(d: Long, steps: Int) {
        dao.saveDay(if (steps < 0) day(d).copy(stepsManual = false) else day(d).copy(steps = steps, stepsManual = true)); changed()
    }

    /** Steps from the watch (never overwrites steps typed by hand). */
    suspend fun syncSteps(d: Long, steps: Int) {
        val st = day(d)
        if (st.stepsManual == true || st.steps == steps) return
        dao.saveDay(st.copy(steps = steps))
    }

    /**
     * Steps that count for [d]. No watch from shortly before Shabbat until Motzei Shabbat:
     * Shabbat gets the median of Sunday–Thursday; Friday the median, or what was walked if that is more.
     */
    suspend fun stepsFor(d: Long): Int {
        val st = day(d)
        if (st.stepsManual == true) return st.steps
        val dow = Days.dow(d)   // 5 = Friday, 6 = Shabbat
        if (dow != 5 && dow != 6) return st.steps
        val sun = d - (if (dow == 5) 5 else 6)
        val med = Points.median(dao.dayStates(sun, sun + 4).map { it.steps })
        return if (dow == 6) med else maxOf(st.steps, med)
    }

    fun actPoints(a: Activity, kg: Double) = Points.activityPoints(a.type, a.intensity ?: 1, a.minutes, kg, a.kcal)

    suspend fun addActivity(d: Long, type: String, minutes: Int, label: String, intensity: Int = 1, source: String = "MANUAL", kcal: Double? = null) {
        val p = profile()
        val kg = weightOn(p, d)
        dao.insertActivity(
            Activity(
                day = d, type = type, minutes = minutes, label = label.ifBlank { Points.activityName(type) + " · " + Points.INTENSITY[intensity.coerceIn(0, 2)] },
                points = Points.activityPoints(type, intensity, minutes, kg, kcal), stepsCovered = Points.stepsPerMinute(type, intensity) * minutes,
                intensity = intensity, kcal = kcal, source = source
            )
        )
        changed()
    }

    /** A workout from the watch (Health Connect); replaces the same workout if it was already synced. */
    suspend fun syncWorkout(d: Long, extId: String, type: String, minutes: Int, kcal: Double?, steps: Int, label: String) {
        val p = profile()
        val kg = weightOn(p, d)
        val old = dao.allActivities().firstOrNull { it.extId == extId }
        val a = Activity(
            id = old?.id ?: 0, day = d, type = type, minutes = minutes, label = label,
            points = Points.activityPoints(type, 1, minutes, kg, kcal), stepsCovered = steps, intensity = 1, kcal = kcal,
            source = "GARMIN", extId = extId
        )
        if (old == null) dao.insertActivity(a) else if (old != a) dao.updateActivity(a)
    }

    suspend fun deleteActivity(a: Activity) { dao.deleteActivity(a); changed() }

    suspend fun saveWeight(d: Long, kg: Double, photo: String?) {
        val old = dao.weights().firstOrNull { it.day == d }
        dao.saveWeight(Weight(d, kg, photo ?: old?.photo))
        val p = profile()
        for (a in dao.activities(d, d + 3650)) {
            val pts = actPoints(a, weightOn(p, a.day))
            if (pts != a.points) dao.updateActivity(a.copy(points = pts))
        }
        changed()
    }

    suspend fun deleteWeight(w: Weight) {
        dao.deleteWeight(w)
        val p = profile()
        for (a in dao.activities(w.day, w.day + 3650)) {
            val pts = actPoints(a, weightOn(p, a.day))
            if (pts != a.points) dao.updateActivity(a.copy(points = pts))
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
            dailyByDay[d] = dailyFor(p, d, kg, colorOn(p, d))
            val dl = logs.filter { it.day == d }
            val st = days[d]
            used[d] = if (dl.isEmpty() && st?.estimate != null) st.estimatePoints else dl.sumOf { it.points }
            if (dl.isNotEmpty() || st?.closed == true || st?.estimate != null) documented += d
            val a = acts.filter { it.day == d }
            activity[d] = a.sumOf { actPoints(it, kg) } + Points.stepPoints(stepsFor(d), a.sumOf { it.stepsCovered }, kg)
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
