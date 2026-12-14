package com.elizaidoff.kal.logic

import com.elizaidoff.kal.data.Food

/**
 * Forgiving Hebrew search: "סופגניות" finds "סופגניה", "עגבניה" finds "עגבניות",
 * final letters, niqqud, geresh and punctuation are ignored, one typo is tolerated in longer words.
 */
object Search {
    private val finals = mapOf('ך' to 'כ', 'ם' to 'מ', 'ן' to 'נ', 'ף' to 'פ', 'ץ' to 'צ')

    fun norm(s: String): String {
        val sb = StringBuilder()
        for (ch in s.lowercase()) {
            when {
                ch in '֑'..'ׇ' -> {}               // niqqud / cantillation
                ch == '\'' || ch == '"' || ch == '׳' || ch == '״' || ch == '`' -> {}
                ch.isLetterOrDigit() || ch == '%' -> sb.append(finals[ch] ?: ch)
                else -> sb.append(' ')
            }
        }
        return sb.toString().trim().replace(Regex("\\s+"), " ")
    }

    /** Light Hebrew stemming: plural and feminine endings. */
    fun stem(w: String): String {
        var t = w
        if (t.length > 4 && t.endsWith("יות")) t = t.dropLast(2)       // סופגניות -> סופגני
        else if (t.length > 3 && (t.endsWith("ות") || t.endsWith("ימ"))) t = t.dropLast(2)
        else if (t.length > 3 && t.endsWith("ה")) t = t.dropLast(1)
        else if (t.length > 4 && t.endsWith("ית")) t = t.dropLast(1)
        return t
    }

    private fun tokens(s: String) = norm(s).split(' ').filter { it.isNotBlank() }

    private fun close(a: String, b: String): Boolean {
        if (a.length < 4 || b.length < 4) return false
        if (kotlin.math.abs(a.length - b.length) > 1) return false
        // edit distance <= 1
        var i = 0; var j = 0; var edits = 0
        while (i < a.length && j < b.length) {
            if (a[i] == b[j]) { i++; j++; continue }
            edits++
            if (edits > 1) return false
            when {
                a.length > b.length -> i++
                a.length < b.length -> j++
                else -> { i++; j++ }
            }
        }
        return edits + (a.length - i) + (b.length - j) <= 1
    }

    /** 0 = no match; higher is better. */
    fun score(query: String, name: String): Int {
        val q = norm(query); if (q.isEmpty()) return 0
        val n = norm(name)
        if (n == q) return 1000
        if (n.startsWith(q)) return 800 - n.length
        val qt = tokens(query).map { stem(it) }
        val nt = tokens(name)
        val ns = nt.map { stem(it) }
        var total = 0
        for ((qi, w) in qt.withIndex()) {
            var best = 0
            for ((k, s) in ns.withIndex()) {
                val sc = when {
                    s == w -> 100
                    s.startsWith(w) -> 80
                    nt[k].startsWith(w) -> 75
                    w.length >= 3 && s.contains(w) -> 40
                    close(s, w) -> 30
                    else -> 0
                }
                val pos = if (k == 0 && qi == 0) 50 else if (k == qi) 10 else 0
                if (sc > 0) best = maxOf(best, sc + pos)
            }
            if (best == 0) return 0
            total += best
        }
        // shorter, simpler names first ("מלפפון" before "סלט ... מלפפון כבוש ...")
        return total + 200 - minOf(200, n.length * 2)
    }

    fun filter(query: String, foods: List<Food>): List<Food> =
        foods.map { it to score(query, it.name) }.filter { it.second > 0 }
            .sortedByDescending { it.second }.map { it.first }
}

/** Words that mean a food is processed, so it can never be a ZeroPoint food. */
object ZeroGuard {
    private val words = listOf(
        "מיץ", "קטשופ", "רוטב", "ממרח", "רסק", "סירופ", "ריבה", "משקה", "נקטר", "תרכיז", "סחוט", "שייק",
        "מיובש", "יבש", "צימוק", "מטוגן", "בשמן", "טחינה", "מיונז", "ממותק", "סוכר", "דבש", "סחוג", "חומוס ממרח",
        "צ'יפס", "פירה", "קומפוט", "לפתן", "שניצל", "בציפוי", "גלידה", "סורבה", "ארטיק", "חטיף"
    )
    fun allowed(name: String) = words.none { name.contains(it) }
}
