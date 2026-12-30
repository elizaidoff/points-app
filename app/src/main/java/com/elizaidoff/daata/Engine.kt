package com.elizaidoff.daata

import java.time.DayOfWeek
import java.time.LocalDate

/** Kind of day: the prayers (and kollel) change on Friday and Shabbat. */
enum class DayKind { WEEKDAY, FRIDAY, SHABBAT }

/** One level of an item. rank = how high it is, compared across days (Shabbat has no "tefillin only"). */
data class Level(val name: String, val pts: Int, val rank: Int)

/** Mindfulness and learning with my wife: their own steps instead of the streak bonus. */
data class Ladder(val base: Int, val streak: Int, val afterGap: Int)

/** A part of a one-level item that was split (e.g. learning: chumash 5 + halacha 5). */
data class Part(val name: String, val pts: Int)

data class Item(
    val id: String,
    val name: String,
    /** 0 morning, 1 midday, 2 evening, 3 all day */
    val part: Int,
    val levels: Map<DayKind, List<Level>>,
    val dayNames: Map<DayKind, String> = emptyMap(),
    val ladder: Ladder? = null,
    val icon: String = "",
    val parts: List<Part> = emptyList()
) {
    fun on(k: DayKind) = levels.containsKey(k)
    fun levelsOn(k: DayKind): List<Level> = levels[k].orEmpty()
    fun nameOn(k: DayKind) = dayNames[k] ?: name
    val multi: Boolean get() = (levels[DayKind.WEEKDAY] ?: levels.values.first()).size > 1
    val splittable: Boolean get() = !multi && ladder == null
    val total: Int get() = (levels[DayKind.WEEKDAY] ?: levels.values.first()).maxOf { it.pts }

    /** "medium level and up" for the weekly bonus: middle of 3, top two of 4, top of 2 */
    fun isMediumUp(k: DayKind, idx: Int): Boolean {
        val n = levelsOn(k).size
        return when (n) { 4 -> idx >= 2; 3 -> idx >= 1; 2 -> idx >= 1; else -> true }
    }
}

object Days {
    fun today(): Long = LocalDate.now().toEpochDay()
    fun date(d: Long): LocalDate = LocalDate.ofEpochDay(d)
    fun kind(d: Long): DayKind = when (date(d).dayOfWeek) {
        DayOfWeek.FRIDAY -> DayKind.FRIDAY
        DayOfWeek.SATURDAY -> DayKind.SHABBAT
        else -> DayKind.WEEKDAY
    }
    /** the week runs Sunday to Shabbat */
    fun weekStart(d: Long): Long = d - (date(d).dayOfWeek.value % 7)
    val letters = listOf("א", "ב", "ג", "ד", "ה", "ו", "ש")
    fun letter(d: Long) = letters[date(d).dayOfWeek.value % 7]
    private val months = listOf("בינו׳", "בפבר׳", "במרץ", "באפר׳", "במאי", "ביוני", "ביולי", "באוג׳", "בספט׳", "באוק׳", "בנוב׳", "בדצמ׳")
    fun label(d: Long): String {
        val t = today()
        val dt = date(d)
        val base = "${dt.dayOfMonth} ${months[dt.monthValue - 1]}"
        return when (d) { t -> "היום, $base"; t - 1 -> "אתמול, $base"; else -> "יום ${letter(d)}׳, $base" }
    }
    fun short(d: Long) = date(d).let { "${it.dayOfMonth}/${it.monthValue}" }
}

object Defaults {
    private fun lv(vararg p: Pair<String, Int>) = p.mapIndexed { i, (n, v) -> Level(n, v, i) }
    private fun all(l: List<Level>) = mapOf(DayKind.WEEKDAY to l, DayKind.FRIDAY to l, DayKind.SHABBAT to l)

    val items: List<Item> = listOf(
        Item("wake", "קימה", 0, all(lv("לפני 9" to 5, "לפני 8" to 10, "לפני 7" to 15, "לפני 6" to 20)), icon = "sun"),
        Item("shach", "שחרית", 0, mapOf(
            DayKind.WEEKDAY to lv("רק תפילין" to 5, "בלי מניין" to 10, "במניין" to 15),
            DayKind.FRIDAY to lv("רק תפילין" to 5, "בלי מניין" to 10, "במניין" to 15),
            DayKind.SHABBAT to listOf(Level("בלי מניין", 20, 1), Level("במניין", 25, 2))
        ), icon = "pray"),
        Item("kollel", "כולל", 0, mapOf(DayKind.WEEKDAY to lv("הגעה" to 5, "לפני 11" to 10, "לפני 10:30" to 15)), icon = "book"),
        Item("mincha", "מנחה", 1, mapOf(
            DayKind.WEEKDAY to lv("בלי מניין" to 5, "במניין" to 12),
            DayKind.FRIDAY to lv("בלי מניין" to 15, "במניין" to 25),
            DayKind.SHABBAT to lv("בלי מניין" to 10, "במניין" to 20)
        ), icon = "pray"),
        Item("walk", "הליכה", 1, all(lv("חצי שעה" to 5, "שעה" to 10, "יותר משעה" to 15)), icon = "walk"),
        Item("maariv", "ערבית", 2, mapOf(
            DayKind.WEEKDAY to lv("בלי מניין" to 5, "במניין" to 18),
            DayKind.FRIDAY to lv("בלי מניין" to 10, "במניין" to 25),
            DayKind.SHABBAT to lv("בלי מניין" to 10, "במניין" to 25)
        ), dayNames = mapOf(DayKind.FRIDAY to "ערבית ליל שבת", DayKind.SHABBAT to "ערבית מוצאי שבת"), icon = "moon"),
        Item("wife", "לימוד עם אשתי", 2, all(lv("למדנו" to 15)), ladder = Ladder(15, 20, 16), icon = "heart"),
        Item("eat", "אכילה", 3, all(lv("רישום מלא" to 5, "בשבועיות" to 10, "בתוך היומיות" to 15)), icon = "food"),
        Item("teeth", "צחצוח שיניים", 3, all(lv("צחצחתי" to 10)), icon = "teeth"),
        Item("study", "לימוד יומי", 3, all(lv("למדתי" to 10)), icon = "study"),
        Item("mind", "מיינדפולנס", 3, all(lv("תרגלתי" to 10)), ladder = Ladder(10, 15, 11), icon = "mind")
    )
    val partNames = listOf("בוקר", "צהריים", "ערב", "כל היום")
}

/** What was marked on one day: item id -> level index (split items: "id#k" -> 0 for each part done). */
typealias DayMarks = Map<String, Int>

data class ItemDay(val pts: Int, val bonus: Int, val level: Int?, val done: Boolean)
data class DayResult(val day: Long, val items: Map<String, ItemDay>, val total: Int, val any: Boolean)
data class WeekBonus(val itemId: String, val bonus: Int, val count: Int, val medium: Int, val next: String?)
data class WeekResult(val start: Long, val days: List<DayResult>, val bonuses: List<WeekBonus>, val total: Int)

object Score {
    const val DAY_GOAL = 70
    const val WEEK_GOAL = 450
    val dayLevels = listOf(60, 70, 80, 90, 100, 101)
    val weekLevels = listOf(385, 450, 515, 580, 640, 641)
    val levelNames = listOf("סגול", "ירוק", "תכלת", "טורקיז", "זהב", "יהלום")

    /** -1 = below the first color */
    fun dayLevel(total: Int) = dayLevels.indexOfLast { total >= it }
    fun weekLevel(total: Int) = weekLevels.indexOfLast { total >= it }

    /** level index and points of an item on a day, or null if not marked */
    fun marked(item: Item, k: DayKind, m: DayMarks): Pair<Int, Int>? {
        if (!item.on(k)) return null
        if (item.parts.isNotEmpty()) {
            val pts = item.parts.withIndex().filter { m.containsKey(item.id + "#" + it.index) }.sumOf { it.value.pts }
            return if (pts > 0) 0 to pts else null
        }
        val idx = m[item.id] ?: return null
        val l = item.levelsOn(k).getOrNull(idx) ?: return null
        return idx to l.pts
    }

    /** All days from [from] to [to], with streak bonuses and ladders worked out in order. */
    fun compute(items: List<Item>, marks: Map<Long, DayMarks>, from: Long, to: Long): Map<Long, DayResult> {
        val per = HashMap<Long, HashMap<String, ItemDay>>()
        for (it in items) {
            var prevSeq = -100; var prevRank = 0; var startRank = 0; var count = 0
            var seq = 0
            for (d in from..to) {
                val k = Days.kind(d)
                if (!it.on(k)) continue
                val m = marks[d].orEmpty()
                val mk = marked(it, k, m)
                if (mk != null) {
                    val (idx, basePts) = mk
                    val rank = if (it.parts.isNotEmpty()) 0 else it.levelsOn(k)[idx].rank
                    val gap = seq - prevSeq - 1
                    var pts = basePts
                    var bonus = 0
                    val lad = it.ladder
                    if (lad != null) {
                        pts = when { gap == 0 -> lad.streak; gap == 1 -> lad.afterGap; else -> lad.base }
                    } else if (gap >= 2) {
                        startRank = rank; count = 1
                    } else if (gap == 1) {
                        bonus = 1; count += 1
                    } else {
                        count += 1
                        bonus = when {
                            rank > prevRank -> 2
                            rank < startRank -> { startRank = rank; 1 }
                            count == 2 -> 1
                            else -> 2
                        }
                    }
                    if (lad != null && gap >= 2) { startRank = rank; count = 1 } else if (lad != null) count += 1
                    per.getOrPut(d) { HashMap() }[it.id] = ItemDay(pts, bonus, idx, true)
                    prevSeq = seq; prevRank = rank
                }
                seq++
            }
        }
        val out = HashMap<Long, DayResult>()
        for (d in from..to) {
            val m = per[d].orEmpty()
            out[d] = DayResult(d, m, m.values.sumOf { it.pts + it.bonus }, m.isNotEmpty())
        }
        return out
    }

    /** Weekly bonus of an item (Sunday–Shabbat), with what is still missing for the next step. */
    fun weekBonus(item: Item, week: List<DayResult>): WeekBonus {
        var c = 0; var med = 0
        for (r in week) {
            val x = r.items[item.id] ?: continue
            c++
            if (item.multi) { if (item.isMediumUp(Days.kind(r.day), x.level ?: 0)) med++ } else med++
        }
        val possible = week.count { item.on(Days.kind(it.day)) }
        val full = possible
        if (!item.multi) {
            val six = minOf(6, full - 1)
            val b = when { c >= full -> 15; c >= six -> 10; c >= 4 -> 4; else -> 0 }
            val next = when {
                c < 4 -> "עוד ${4 - c} ל-+4"
                c < six -> "עוד ${six - c} ל-+10"
                c < full -> "עוד ${full - c} ל-+15"
                else -> null
            }
            return WeekBonus(item.id, b, c, med, next)
        }
        val b = when { c >= full && med >= 4 -> 15; c >= 4 && med >= 3 -> 10; c >= 4 -> 4; else -> 0 }
        val next = when {
            c < 4 -> "עוד ${4 - c} ל-+4"
            med < 3 -> "עוד ${3 - med} ברמה בינונית ל-+10"
            c < full -> "עוד ${full - c} ימים ל-+15"
            med < 4 -> "עוד ${4 - med} ברמה בינונית ל-+15"
            else -> null
        }
        return WeekBonus(item.id, b, c, med, next)
    }

    fun week(items: List<Item>, all: Map<Long, DayResult>, start: Long): WeekResult {
        val days = (start..start + 6).map { all[it] ?: DayResult(it, emptyMap(), 0, false) }
        val bonuses = items.map { weekBonus(it, days) }
        return WeekResult(start, days, bonuses, days.sumOf { it.total } + bonuses.sumOf { it.bonus })
    }

    /** average of the 7 days before [d] (not counting d), and of the 7 before those */
    fun averages(all: Map<Long, DayResult>, first: Long, d: Long): Pair<Double?, Double?> {
        fun avg(a: Long, b: Long): Double? {
            val ds = (maxOf(a, first)..b).filter { it >= first }
            if (ds.isEmpty() || b < first) return null
            return ds.sumOf { all[it]?.total ?: 0 }.toDouble() / ds.size
        }
        return avg(d - 7, d - 1) to avg(d - 14, d - 8)
    }

    /**
     * Ways to reach the daily goal from what is not marked yet today (or can still go up a level):
     * first with what I usually do, then with the fewest actions.
     */
    fun suggest(items: List<Item>, marks: Map<Long, DayMarks>, all: Map<Long, DayResult>, d: Long): List<List<Pair<String, Int>>> {
        val have = all[d]?.total ?: 0
        val need = DAY_GOAL - have
        if (need <= 0) return emptyList()
        val k = Days.kind(d)
        data class C(val label: String, val gain: Int, val habit: Int)
        val cands = ArrayList<C>()
        for (it in items) {
            if (!it.on(k)) continue
            val ls = it.levelsOn(k)
            val curIdx = all[d]?.items?.get(it.id)?.level
            val curPts = all[d]?.items?.get(it.id)?.let { x -> x.pts + x.bonus } ?: 0
            // the level I usually mark in the last 4 weeks
            val hist = (d - 28 until d).mapNotNull { x -> all[x]?.items?.get(it.id)?.level }
            val usual = hist.groupingBy { x -> x }.eachCount().maxByOrNull { e -> e.value }?.key
            val yesterday = all[d - 1]?.items?.containsKey(it.id) == true
            val target = when {
                curIdx == null -> (usual ?: 0).coerceAtMost(ls.size - 1)
                curIdx < ls.size - 1 -> curIdx + 1
                else -> continue
            }
            if (it.parts.isNotEmpty() && curIdx != null) continue
            var gain = ls[target].pts + if (it.ladder != null) 0 else if (yesterday) 2 else 0
            it.ladder?.let { l -> gain = if (yesterday) l.streak else l.base }
            gain -= curPts
            if (gain <= 0) continue
            val label = it.nameOn(k) + if (ls.size > 1) " " + ls[target].name else ""
            cands += C(label, gain, hist.size)
        }
        fun pick(order: List<C>): List<Pair<String, Int>> {
            var left = need
            val out = ArrayList<Pair<String, Int>>()
            for (c in order) { if (left <= 0) break; out += c.label to c.gain; left -= c.gain }
            return if (left <= 0) out else emptyList()
        }
        val a = pick(cands.sortedWith(compareByDescending<C> { it.habit }.thenByDescending { it.gain }))
        val b = pick(cands.sortedByDescending { it.gain })
        return listOf(a, b).filter { it.isNotEmpty() }.distinct()
    }
}
