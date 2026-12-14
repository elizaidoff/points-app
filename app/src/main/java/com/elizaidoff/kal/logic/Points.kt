package com.elizaidoff.kal.logic

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

/** Nutrients of one logged amount (not per 100 g). */
data class Nutr(
    val kcal: Double = 0.0, val protein: Double = 0.0, val carbs: Double = 0.0,
    val sugar: Double = 0.0, val fat: Double = 0.0, val satFat: Double = 0.0
) {
    operator fun plus(o: Nutr) = Nutr(kcal + o.kcal, protein + o.protein, carbs + o.carbs, sugar + o.sugar, fat + o.fat, satFat + o.satFat)
    fun times(k: Double) = Nutr(kcal * k, protein * k, carbs * k, sugar * k, fat * k, satFat * k)
}

object Points {
    /** SmartPoints, rounded half up, never below 0. */
    fun smart(n: Nutr): Int {
        val raw = 0.0305 * n.kcal + 0.275 * n.satFat + 0.12 * n.sugar - 0.098 * n.protein
        return max(0, raw.roundToInt())
    }

    fun colorName(c: String) = when (c) { "B" -> "כחול"; "P" -> "סגול"; else -> "ירוק" }
    fun colorFloor(c: String) = when (c) { "B" -> 23; "P" -> 16; else -> 30 }

    /** kcal the ZeroPoint foods of each color are expected to add per day. */
    private fun zeroAllowance(c: String) = when (c) { "B" -> 400.0; "P" -> 650.0; else -> 150.0 }

    data class Budget(val daily: Int, val weekly: Int, val targetKcal: Int)

    /**
     * Daily target from Mifflin-St Jeor, light activity factor (walking is counted separately
     * as activity points), fixed deficit, calorie floor; then converted to points.
     */
    fun budget(male: Boolean, age: Int, heightCm: Double, weightKg: Double, color: String): Budget {
        val bmr = 10 * weightKg + 6.25 * heightCm - 5 * age + if (male) 5 else -161
        val tdee = bmr * 1.2
        val floorKcal = if (male) 1500.0 else 1200.0
        val target = max(tdee - 750.0, floorKcal)
        val daily = max(colorFloor(color), ((target - zeroAllowance(color)) / 33.0).roundToInt())
        val weekly = (daily * 0.7).roundToInt()
        return Budget(daily, weekly, target.roundToInt())
    }

    // ---- activity (conservative)
    /** net kcal per step ≈ 0.00036 × body weight, i.e. ~0.035 at 96 kg */
    fun stepPoints(steps: Int, coveredByActivities: Int, kg: Double): Int {
        val extra = max(0, steps - coveredByActivities - 3000)
        return floor(extra * 0.00036 * kg / 33.0).toInt()
    }

    fun met(type: String) = when (type) {
        "WALK" -> 3.0; "BRISK" -> 3.8; "LIGHT" -> 2.5; "MODERATE" -> 4.0; "HARD" -> 6.0; else -> 3.0
    }

    fun stepsPerMinute(type: String) = when (type) { "WALK" -> 100; "BRISK" -> 115; else -> 0 }

    fun activityPoints(type: String, minutes: Int, kg: Double): Int =
        floor((met(type) - 1.0) * kg * minutes / 60.0 / 33.0).toInt()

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
        weekStart: Long, today: Long, daily: Int, weekly: Int,
        used: Map<Long, Int>, activity: Map<Long, Int>, documented: Set<Long>
    ): WeekCalc {
        val lastDay = weekStart + 6
        val roll = mutableMapOf<Long, Int>()
        var bank = weekly
        var d = weekStart
        while (d <= minOf(today, lastDay)) {
            val u = used[d] ?: 0
            bank += activity[d] ?: 0
            if (u > daily) bank -= (u - daily)
            // unused points roll into the bank only for finished, documented days (not the last day)
            if (d < today && d != lastDay && d in documented && u < daily) {
                val r = minOf(4, daily - u)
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
