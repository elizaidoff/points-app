package com.elizaidoff.kal.logic

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Nutrients of one logged amount (not per 100 g).
 * carbs are as on an Israeli/European label (without fiber). [macros] = carbs and fat are really known.
 */
data class Nutr(
    val kcal: Double = 0.0, val protein: Double = 0.0, val carbs: Double = 0.0,
    val sugar: Double = 0.0, val fat: Double = 0.0, val satFat: Double = 0.0,
    val fiber: Double = 0.0, val added: Double = sugar, val alcohol: Double = 0.0, val macros: Boolean = true
) {
    operator fun plus(o: Nutr) = Nutr(kcal + o.kcal, protein + o.protein, carbs + o.carbs, sugar + o.sugar, fat + o.fat, satFat + o.satFat,
        fiber + o.fiber, added + o.added, alcohol + o.alcohol, macros && o.macros)
    fun times(k: Double) = Nutr(kcal * k, protein * k, carbs * k, sugar * k, fat * k, satFat * k, fiber * k, added * k, alcohol * k, macros)
}

/** Kinds of activity with the MET for light / medium / hard effort, and steps per minute (for not counting steps twice). */
data class ActType(val code: String, val name: String, val mets: List<Double>, val spm: List<Int> = listOf(0, 0, 0))

object Points {
    /**
     * WW Points (current program), fitted to the official WW values: fat, saturated fat, carbs (US style, with fiber),
     * sugar and added sugar raise, protein a little, fiber (up to 3 g) lowers, alcohol counts.
     * Matches 42 of 45 published WW foods exactly. Exact value, never below 0.
     */
    fun raw(n: Nutr): Double {
        if (!n.macros) return legacy(n)
        val carbsUs = n.carbs + n.fiber
        val v = 0.27 * n.fat + 0.38 * n.satFat + 0.13 * carbsUs + 0.03 * n.sugar + 0.12 * n.added +
            0.04 * n.protein - 0.40 * minOf(n.fiber, 3.0) + 0.25 * n.alcohol
        return max(0.0, v)
    }

    /** For old entries that only kept calories (no carbs / fat): the calorie form of the same formula. */
    fun legacy(n: Nutr): Double =
        max(0.0, 0.03034 * n.kcal + 0.36869 * n.satFat + 0.18540 * n.added - 0.07317 * n.protein - 0.11087 * n.fiber)

    /** WW rounds every item to the nearest whole point (.5 up). */
    fun round(x: Double): Int = max(0, floor(x + 0.5 + 1e-9).toInt())

    fun smart(n: Nutr): Int = round(raw(n))

    fun colorName(c: String) = when (c) { "W" -> "WW היום"; "B" -> "כחול"; "P" -> "סגול"; "T" -> "תכלת"; else -> "ירוק" }
    fun colorFloor(c: String) = when (c) { "W" -> 23; "B" -> 23; "P" -> 16; else -> 30 }
    fun weeklyFor(c: String) = if (c == "W") 28 else 35

    data class Budget(val daily: Int, val weekly: Int)

    /**
     * WW today: daily Points from resting metabolism (Mifflin-St Jeor), fitted to real members' budgets:
     * 0.0386 × BMR − 40.35, at least 23. At goal weight: +6 (maintenance).
     */
    fun wwDaily(male: Boolean, age: Int, heightCm: Double, kg: Double, goalKg: Double): Int {
        val bmr = 10 * kg + 6.25 * heightCm - 5 * age + if (male) 5 else -161
        val d = max(23, floor((bmr * 1.1 - 1150.0) / 28.5 + 0.5).toInt())
        return if (kg <= goalKg) d + 6 else d
    }

    /**
     * The classic WW allowance table (sex, age, first digits of weight in pounds, height),
     * as published for the older plans. Green = the table total (min 30), Blue = 7 less (min 23),
     * Purple = 14 less (min 16). Weekly points: 35 for everyone.
     */
    fun budget(male: Boolean, age: Int, heightCm: Double, weightKg: Double, color: String): Budget {
        val sex = if (male) 8 else 2
        val agePts = when { age <= 26 -> 4; age <= 37 -> 3; age <= 47 -> 2; age <= 58 -> 1; else -> 0 }
        val lbsPts = (weightKg * 2.20462 / 10.0).toInt()
        val heightPts = when { heightCm < 155.0 -> 0; heightCm <= 178.0 -> 1; else -> 2 }
        val table = sex + agePts + lbsPts + heightPts
        val daily = when (color) { "B" -> max(23, table - 7); "P" -> max(16, table - 14); else -> max(30, table) }
        return Budget(daily, 35)
    }

    // ---- activity (WW today, as members decoded it): 1 point per 70 active calories, rounded down
    const val KCAL_PER_POINT = 70.0
    fun fromKcal(kcal: Double): Int = max(0, floor(kcal / KCAL_PER_POINT + 1e-9).toInt())

    /** Active calories of a step ≈ 0.00024 × body weight (≈ 1 point per 3,000 steps at 96 kg). */
    fun stepPoints(steps: Int, coveredByActivities: Int, kg: Double): Int =
        fromKcal(max(0, steps - coveredByActivities) * 0.00024 * kg)

    val TYPES = listOf(
        ActType("WALK", "הליכה", listOf(2.8, 3.5, 4.3), listOf(90, 105, 120)),
        ActType("TREAD", "הליכון", listOf(3.0, 4.3, 6.0), listOf(95, 115, 125)),
        ActType("HIKE", "טיול רגלי", listOf(4.5, 6.0, 7.5), listOf(90, 100, 110)),
        ActType("RUN", "ריצה", listOf(7.0, 9.0, 11.0), listOf(150, 160, 170)),
        ActType("BIKE", "אופניים", listOf(4.0, 6.8, 10.0)),
        ActType("SPIN", "אופני כושר", listOf(3.5, 6.8, 8.8)),
        ActType("ELLIP", "אליפטיקל", listOf(4.6, 5.0, 7.0)),
        ActType("SWIM", "שחייה", listOf(5.0, 7.0, 9.8)),
        ActType("GYM", "חדר כושר / משקולות", listOf(3.5, 5.0, 6.0)),
        ActType("STAIRS", "מדרגות", listOf(4.0, 6.0, 8.8)),
        ActType("SOCCER", "כדורגל", listOf(5.0, 7.0, 10.0)),
        ActType("BASKET", "כדורסל", listOf(4.5, 6.5, 8.0)),
        ActType("TENNIS", "טניס / פאדל", listOf(5.0, 7.0, 8.0)),
        ActType("DANCE", "ריקוד", listOf(3.0, 5.0, 7.8)),
        ActType("YOGA", "יוגה / פילאטיס", listOf(2.5, 3.0, 4.0)),
        ActType("ROPE", "קפיצה בחבל", listOf(8.8, 11.0, 12.3)),
        ActType("HOUSE", "עבודות בית / גינה", listOf(2.5, 3.5, 4.5)),
        ActType("OTHER", "פעילות אחרת", listOf(3.0, 5.0, 8.0))
    )
    val INTENSITY = listOf("קלה", "בינונית", "גבוהה")

    /** Older entries used these codes. */
    private fun legacyType(type: String): Pair<String, Int>? = when (type) {
        "BRISK" -> "WALK" to 2; "LIGHT" -> "OTHER" to 0; "MODERATE" -> "OTHER" to 1; "HARD" -> "OTHER" to 2; else -> null
    }
    fun type(code: String): ActType = TYPES.firstOrNull { it.code == code } ?: TYPES.last()

    fun met(type: String, intensity: Int = 1): Double {
        legacyType(type)?.let { (c, i) -> return type(c).mets[i] }
        return type(type).mets[intensity.coerceIn(0, 2)]
    }

    fun stepsPerMinute(type: String, intensity: Int = 1): Int {
        legacyType(type)?.let { (c, i) -> return type(c).spm[i] }
        return type(type).spm[intensity.coerceIn(0, 2)]
    }

    /** Calories of an activity (MET × weight × hours), the way WW members' reports fit best. */
    fun activityKcal(type: String, intensity: Int, minutes: Int, kg: Double): Double =
        max(0.0, met(type, intensity)) * kg * minutes / 60.0

    fun activityPoints(type: String, intensity: Int, minutes: Int, kg: Double, kcal: Double? = null): Int =
        fromKcal(kcal ?: activityKcal(type, intensity, minutes, kg))

    fun activityName(type: String) = when (type) {
        "BRISK" -> "הליכה מהירה"; "LIGHT" -> "פעילות קלה"; "MODERATE" -> "פעילות בינונית"; "HARD" -> "פעילות מאומצת"
        else -> type(type).name
    }

    /** Shabbat / Friday steps: median of Sunday–Thursday that have steps. */
    fun median(xs: List<Int>): Int {
        val v = xs.filter { it > 0 }.sorted()
        if (v.isEmpty()) return 0
        return if (v.size % 2 == 1) v[v.size / 2] else (v[v.size / 2 - 1] + v[v.size / 2]) / 2
    }
}

/** Day and week arithmetic. The day turns at 04:00. */
object Days {
    fun today(): Long = LocalDateTime.now().minusHours(4).toLocalDate().toEpochDay()
    fun date(d: Long): LocalDate = LocalDate.ofEpochDay(d)
    fun dow(d: Long): Int = date(d).dayOfWeek.value
    fun isShabbat(d: Long) = date(d).dayOfWeek == DayOfWeek.SATURDAY
    fun weekStart(d: Long, startDow: Int): Long = d - ((dow(d) - startDow + 7) % 7)

    private val names = mapOf(1 to "שני", 2 to "שלישי", 3 to "רביעי", 4 to "חמישי", 5 to "שישי", 6 to "שבת", 7 to "ראשון")
    fun dayName(dow: Int) = names[dow] ?: ""
    fun shortName(d: Long) = when (dow(d)) { 7 -> "א"; 1 -> "ב"; 2 -> "ג"; 3 -> "ד"; 4 -> "ה"; 5 -> "ו"; else -> "ש" }
    fun label(d: Long): String {
        val t = today()
        return when (d) {
            t -> "היום"
            t - 1 -> "אתמול"
            else -> "יום " + dayName(dow(d)) + " " + date(d).dayOfMonth + "/" + date(d).monthValue
        }
    }
}

/** Everything the home screen needs about one week, computed from raw records. */
data class WeekCalc(
    val weekStart: Long,
    val daily: Int,
    val weekly: Int,
    val usedByDay: Map<Long, Int>,
    val activityByDay: Map<Long, Int>,
    val dailyByDay: Map<Long, Int>,
    val rolloverByDay: Map<Long, Int>,
    val bankLeft: Int,
    val todayUsed: Int,
    val todayLeft: Int,
    val documented: Set<Long>
)

object WeekMath {
    /**
     * @param used points used per day (logs, or the estimate for days logged as an estimate)
     * @param activity activity points per day
     */
    fun compute(
        weekStart: Long, today: Long, dailyByDay: Map<Long, Int>, weekly: Int,
        used: Map<Long, Int>, activity: Map<Long, Int>, documented: Set<Long>
    ): WeekCalc {
        val daily = dailyByDay[today] ?: 0
        val lastDay = weekStart + 6
        val roll = mutableMapOf<Long, Int>()
        var bank = weekly
        var d = weekStart
        while (d <= minOf(today, lastDay)) {
            val u = used[d] ?: 0
            val dd = dailyByDay[d] ?: daily
            bank += activity[d] ?: 0
            if (u > dd) bank -= (u - dd)
            // unused points roll into the bank only for finished, documented days (not the last day)
            if (d < today && d != lastDay && d in documented && u < dd) {
                val r = minOf(4, dd - u)
                roll[d] = r
                bank += r
            }
            d++
        }
        val tu = used[today] ?: 0
        return WeekCalc(
            weekStart, daily, weekly, used, activity, dailyByDay, roll, bank, tu, max(0, daily - tu), documented
        )
    }
}

object Streak {
    /**
     * Consecutive documented days ending today/yesterday. Shabbat and holidays neither count nor break.
     * One missing weekday freezes the streak; two in a row end it.
     */
    fun compute(today: Long, documented: Set<Long>, restDays: Set<Long>, firstDay: Long): Int {
        var d = if (today in documented) today else today - 1
        var count = 0
        var misses = 0
        while (d >= firstDay) {
            when {
                d in restDays || Days.isShabbat(d) -> {}
                d in documented -> { count++; misses = 0 }
                else -> { misses++; if (misses >= 2) break }
            }
            d--
        }
        return count
    }
}


/** WW Healthy Eating Zone ("blue dot"): a documented day from 8 under to 10 over the daily budget. */
object BlueDot {
    fun inZone(used: Int, daily: Int) = used >= daily - 8 && used <= daily + 10
}
