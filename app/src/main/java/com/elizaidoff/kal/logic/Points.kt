package com.elizaidoff.kal.logic

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

/** Nutrients of one logged amount (not per 100 g). */
data class Nutr(
    val kcal: Double = 0.0, val protein: Double = 0.0, val carbs: Double = 0.0,
    val sugar: Double = 0.0, val fat: Double = 0.0, val satFat: Double = 0.0,
    val fiber: Double = 0.0, val added: Double = sugar
) {
    operator fun plus(o: Nutr) = Nutr(kcal + o.kcal, protein + o.protein, carbs + o.carbs, sugar + o.sugar, fat + o.fat, satFat + o.satFat, fiber + o.fiber, added + o.added)
    fun times(k: Double) = Nutr(kcal * k, protein * k, carbs * k, sugar * k, fat * k, satFat * k, fiber * k, added * k)
}

object Points {
    /**
     * Current WW Points formula as reverse-engineered by the community (calories, saturated fat,
     * added sugar raise; protein and fiber lower). Exact value, never below 0.
     */
    fun raw(n: Nutr): Double =
        max(0.0, 0.03034 * n.kcal + 0.36869 * n.satFat + 0.18540 * n.added - 0.07317 * n.protein - 0.11087 * n.fiber)

    /** Round to nearest, but the line is at .75: 2.74 -> 2, 2.75 -> 3. */
    fun round75(x: Double): Int = max(0, floor(x + 0.25 + 1e-9).toInt())

    fun smart(n: Nutr): Int = round75(raw(n))

    fun colorName(c: String) = when (c) { "B" -> "כחול"; "P" -> "סגול"; "T" -> "תכלת"; else -> "ירוק" }
    fun colorFloor(c: String) = when (c) { "B" -> 23; "P" -> 16; else -> 30 }

    data class Budget(val daily: Int, val weekly: Int)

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

    // ---- activity: conservative but not extreme — 90% of the estimated net calories (1h brisk walk ≈ 8 at 96 kg), rounded up
    private const val ACTIVITY_SHARE = 0.9
    /** net kcal per step ≈ 0.00036 × body weight, i.e. ~0.035 at 96 kg */
    fun stepPoints(steps: Int, coveredByActivities: Int, kg: Double): Int {
        val extra = max(0, steps - coveredByActivities)
        return ceil(extra * 0.00036 * kg / 33.0 * ACTIVITY_SHARE - 1e-9).toInt()
    }

    fun met(type: String) = when (type) {
        "WALK" -> 3.0; "BRISK" -> 3.8; "LIGHT" -> 2.5; "MODERATE" -> 4.0; "HARD" -> 6.0; else -> 3.0
    }

    fun stepsPerMinute(type: String) = when (type) { "WALK" -> 100; "BRISK" -> 115; else -> 0 }

    fun activityPoints(type: String, minutes: Int, kg: Double): Int =
        ceil((met(type) - 1.0) * kg * minutes / 60.0 / 33.0 * ACTIVITY_SHARE - 1e-9).toInt().coerceAtLeast(0)

    fun activityName(type: String) = when (type) {
        "WALK" -> "הליכה"; "BRISK" -> "הליכה מהירה"; "LIGHT" -> "פעילות קלה"; "MODERATE" -> "פעילות בינונית"; "HARD" -> "פעילות מאומצת"; else -> type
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
            weekStart, daily, weekly, used, activity, roll, bank, tu, max(0, daily - tu), documented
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
