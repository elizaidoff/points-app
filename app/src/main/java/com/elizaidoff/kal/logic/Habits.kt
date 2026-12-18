package com.elizaidoff.kal.logic

import android.content.Context
import kotlin.math.roundToInt

/** Sleep per night (minutes), kept on the phone. The night belongs to the day you woke up. */
object Sleep {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("sleep", Context.MODE_PRIVATE)
    fun get(ctx: Context, d: Long): Int? = sp(ctx).getInt("d$d", -1).takeIf { it >= 0 }
    fun manual(ctx: Context, d: Long) = sp(ctx).getBoolean("m$d", false)
    fun set(ctx: Context, d: Long, min: Int) = sp(ctx).edit().putInt("d$d", min).putBoolean("m$d", true).apply()
    fun clear(ctx: Context, d: Long) = sp(ctx).edit().remove("d$d").remove("m$d").apply()
    /** from the watch; never over a number typed by hand */
    fun sync(ctx: Context, d: Long, min: Int) { if (!manual(ctx, d)) sp(ctx).edit().putInt("d$d", min).apply() }
    fun fmt(min: Int) = "${min / 60}:" + "%02d".format(min % 60)
}

/** Glasses of water per day (kept on the phone only). */
object Water {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("water", Context.MODE_PRIVATE)
    fun get(ctx: Context, d: Long) = sp(ctx).getInt("d$d", 0)
    fun set(ctx: Context, d: Long, v: Int) = sp(ctx).edit().putInt("d$d", maxOf(0, v)).apply()
    const val GOAL = 8
}

/** Daily targets shown in the rings (WW: protein, fiber, water). */
object Targets {
    /** about 1 g of protein per kg of body weight */
    fun protein(kg: Double) = (kg * 1.0).roundToInt().coerceIn(50, 140)
    fun fiber(male: Boolean) = if (male) 30 else 25
}

/**
 * Weight Health Score as WW describe it: 0–100 for the last 7 days, from nutrition (tracking, water, protein, fiber),
 * movement (150 minutes a week), sleep (7 hours or more a night) and a weekly weigh-in. Not the weight itself.
 * WW did not publish the exact weights of each part; these are ours.
 */
data class Whs(val score: Int?, val nutrition: Int, val movement: Int, val sleep: Int?, val weighIn: Int) {
    val label: String get() = when (score) {
        null -> "חסרים נתונים"
        in 80..100 -> "שולט בהרגלים"
        in 50..79 -> "בתנופה"
        in 25..49 -> "בונה יסודות"
        else -> "צריך תשומת לב"
    }
}

object WhsCalc {
    suspend fun compute(ctx: Context, repo: Repo, end: Long): Whs {
        val p = repo.profile()
        val days = (end - 6)..end
        val logs = repo.dao.logsRange(end - 6, end).groupBy { it.day }
        val doc = repo.documentedDays()
        val kg = repo.weightOn(p, end)
        var track = 0; var water = 0; var prot = 0; var fib = 0
        for (d in days) {
            val l = logs[d].orEmpty()
            if (d in doc) track++
            if (Water.get(ctx, d) >= Water.GOAL) water++
            if (l.sumOf { it.protein } >= Targets.protein(kg)) prot++
            if (l.sumOf { it.fiber ?: 0.0 } >= Targets.fiber(p.male)) fib++
        }
        val nutrition = ((track * 0.5 + water * 0.2 + prot * 0.15 + fib * 0.15) / 7.0 * 100).roundToInt()
        // movement: workouts plus walking beyond everyday steps (about 100 steps a minute above 3,000 a day)
        val acts = repo.dao.activities(end - 6, end)
        var minutes = acts.sumOf { it.minutes }
        for (d in days) minutes += maxOf(0, repo.stepsFor(d) - acts.filter { it.day == d }.sumOf { it.stepsCovered } - 3000) / 100
        val movement = (minOf(1.0, minutes / 150.0) * 100).roundToInt()
        val nights = days.mapNotNull { Sleep.get(ctx, it) }
        val sleep = if (nights.isEmpty()) null else (nights.count { it >= 7 * 60 } * 100.0 / nights.size).roundToInt()
        val weighIn = if (repo.dao.weights().any { it.day in days }) 100 else 0
        val parts = listOfNotNull(nutrition to 0.4, movement to 0.25, sleep?.let { it to 0.2 }, weighIn to 0.15)
        val score = (parts.sumOf { it.first * it.second } / parts.sumOf { it.second }).roundToInt()
        return Whs(score, nutrition, movement, sleep, weighIn)
    }
}
