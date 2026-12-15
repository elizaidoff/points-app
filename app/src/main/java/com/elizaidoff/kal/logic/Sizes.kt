package com.elizaidoff.kal.logic

import com.elizaidoff.kal.data.Serving
import kotlin.math.roundToInt

/** Every food has three sizes: small, medium, large – in grams (or ml for drinks). */
object Sizes {
    val LABELS = listOf("מנה קטנה", "מנה בינונית", "מנה גדולה")

    fun isTriple(s: List<Serving>) = s.size == 3 && s.map { it.label }.toSet() == LABELS.toSet()

    /** Round to a friendly number: 5 g steps under 100, 10 g steps above. */
    fun nice(g: Double): Double = when {
        g < 20 -> (g * 2).roundToInt() / 2.0
        g < 100 -> ((g / 5).roundToInt() * 5).toDouble().coerceAtLeast(5.0)
        else -> ((g / 10).roundToInt() * 10).toDouble()
    }

    /** Build small/medium/large from whatever sizes are known. */
    fun derive(known: List<Double>): List<Double> {
        val k = known.filter { it > 0 }.distinct().sorted()
        val t = when {
            k.isEmpty() -> listOf(70.0, 100.0, 150.0)
            k.size == 1 -> listOf(k[0] * 0.7, k[0], k[0] * 1.4)
            k.size == 2 -> listOf(k[0], k[1], k[1] * 1.4)
            else -> listOf(k.first(), k[k.size / 2], k.last())
        }.map { nice(it) }
        // keep them distinct and increasing
        val a = t[0]; val b = maxOf(t[1], a + 1); val c = maxOf(t[2], b + 1)
        return listOf(a, b, c)
    }

    private val drinks = listOf("מיץ", "משקה", "חלב", "שייק", "קפה", "תה", "מים", "סודה", "בירה", "יין", "שוקו", "לימונדה", "קולה", "נקטר", "מרק")
    fun unit(name: String) = if (drinks.any { name.contains(it) }) "מ\"ל" else "גרם"
}
