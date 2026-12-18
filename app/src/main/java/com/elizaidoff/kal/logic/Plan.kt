package com.elizaidoff.kal.logic

import android.content.Context
import kotlin.math.roundToInt

/** Settings for the "תכלת" plan, units and the quick screen (kept on the phone). */
object Plan {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("plan", Context.MODE_PRIVATE)

    /** FIXED, SMART, STAGED, MAINTAIN */
    fun mode(ctx: Context) = sp(ctx).getString("mode", "SMART") ?: "SMART"
    fun fixedKg(ctx: Context) = sp(ctx).getFloat("fixedKg", 0.5f).toDouble()
    fun stagedStart(ctx: Context) = sp(ctx).getLong("stagedStart", -1L)
    fun set(ctx: Context, mode: String, fixedKg: Double? = null) {
        val e = sp(ctx).edit().putString("mode", mode)
        if (fixedKg != null) e.putFloat("fixedKg", fixedKg.toFloat())
        if (mode == "STAGED" && stagedStart(ctx) < 0) e.putLong("stagedStart", Days.today())
        if (mode != "STAGED") e.remove("stagedStart")
        e.apply()
    }

    /** WW modes: LOSE (Points), MAINTAIN (+6 a day), ALLIN (focused: no weeklies). */
    fun wwMode(ctx: Context) = sp(ctx).getString("wwMode", "LOSE") ?: "LOSE"
    fun setWwMode(ctx: Context, m: String) = sp(ctx).edit().putString("wwMode", m).apply()
    fun modeName(m: String) = when (m) { "MAINTAIN" -> "שמירה"; "ALLIN" -> "All-In"; else -> "ירידה" }

    fun pounds(ctx: Context) = sp(ctx).getBoolean("pounds", false)
    fun setPounds(ctx: Context, v: Boolean) = sp(ctx).edit().putBoolean("pounds", v).apply()

    fun quickOn(ctx: Context) = sp(ctx).getBoolean("quick", true)
    fun setQuick(ctx: Context, v: Boolean) = sp(ctx).edit().putBoolean("quick", v).apply()
    fun lastClose(ctx: Context) = sp(ctx).getLong("lastClose", 0L)
    fun setLastClose(ctx: Context) = sp(ctx).edit().putLong("lastClose", System.currentTimeMillis()).apply()

    /** kg per week for the chosen mode on [day] at weight [kg]; 0 = maintenance. */
    fun paceKg(ctx: Context, day: Long, kg: Double, goal: Double): Double {
        val left = kg - goal
        if (left <= 0.0) return 0.0
        return when (mode(ctx)) {
            "MAINTAIN" -> 0.0
            "FIXED" -> fixedKg(ctx)
            "STAGED" -> {
                val weeks = ((day - stagedStart(ctx).let { if (it < 0) day else it }) / 7).toInt()
                when {
                    left <= 2.5 -> 0.35
                    left <= 5.0 -> 0.5
                    weeks < 2 -> 0.5
                    weeks < 4 -> 0.6
                    else -> 0.75
                }
            }
            else -> kg * 0.0075     // SMART: 0.75% of body weight per week
        }
    }

    /** Daily points for the תכלת plan: body needs (Mifflin-St Jeor x1.2) minus the weekly pace, in WW points. */
    fun tcheletDaily(male: Boolean, age: Int, heightCm: Double, kg: Double, paceKg: Double): Int {
        val bmr = 10 * kg + 6.25 * heightCm - 5 * age + if (male) 5 else -161
        val kcal = bmr * 1.2 - paceKg * 7700.0 / 7.0
        val weekPts = kcal * 7 * 0.03034 - 35
        return maxOf(10, (weekPts / 7).roundToInt())
    }

    // ---- weight units
    const val LB = 2.20462
    fun show(ctx: Context, kg: Double): String =
        if (pounds(ctx)) "%.1f".format(kg * LB) + " פאונד" else "%.1f".format(kg) + " ק\"ג"
    fun unitName(ctx: Context) = if (pounds(ctx)) "פאונד" else "ק\"ג"
    fun fromDisplay(ctx: Context, v: Double) = if (pounds(ctx)) v / LB else v

    /** Typed weight: 2 digits before the point = kg, 3 = pounds; when unclear, the one closest to [last]. */
    fun parse(text: String, last: Double?): Double? {
        val v = text.replace(",", ".").trim().toDoubleOrNull() ?: return null
        if (v <= 0) return null
        val intDigits = v.toLong().toString().length
        if (intDigits <= 2) return v
        val asKg = v; val asLb = v / LB
        if (last != null) return if (kotlin.math.abs(asKg - last) <= kotlin.math.abs(asLb - last)) asKg else asLb
        return if (v >= 140) asLb else asKg
    }
}
