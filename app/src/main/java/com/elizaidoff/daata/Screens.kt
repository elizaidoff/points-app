package com.elizaidoff.daata

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun ScreenTop(t: String) {
    Text(t, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Ink,
        modifier = Modifier.statusBarsPadding().padding(start = 20.dp, top = 14.dp, bottom = 8.dp))
}

/* ---------------- Week ---------------- */

@Composable
fun WeekScreen(s: Snapshot, sel: Long, onSel: (Long) -> Unit) {
    val ws = Days.weekStart(sel)
    val w = s.week(ws)
    val lv = Score.weekLevel(w.total)
    LazyColumn(Modifier.fillMaxSize().background(Bg), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { ScreenTop("השבוע") }
        item {
            Card(Modifier.padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("›", fontSize = 26.sp, color = Royal, modifier = Modifier.clickableSafe { onSel(sel - 7) }.padding(horizontal = 6.dp))
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Small("${Days.short(ws)} – ${Days.short(ws + 6)}")
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text("${w.total}", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Ink)
                            Text(" / ${Score.WEEK_GOAL}", fontSize = 16.sp, color = Sub, modifier = Modifier.padding(bottom = 5.dp))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (lv >= 0) { LevelDot(lv, 10.dp); Spacer(Modifier.width(5.dp)) }
                            Small(if (lv >= 1) levelName(lv) else if (lv == 0) "סגול · עוד ${Score.WEEK_GOAL - w.total} ליעד" else "עוד ${Score.WEEK_GOAL - w.total} ליעד")
                        }
                    }
                    val canNext = ws < Days.weekStart(s.today)
                    Text("‹", fontSize = 26.sp, color = if (canNext) Royal else Line,
                        modifier = Modifier.clickableSafe(canNext) { onSel(minOf(sel + 7, s.today)) }.padding(horizontal = 6.dp))
                }
                Spacer(Modifier.height(12.dp))
                StepBar(w.total, Score.weekLevels.dropLast(1) + 700, 700)
                Spacer(Modifier.height(4.dp))
                Row {
                    Score.weekLevels.dropLast(1).forEachIndexed { i, v ->
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            LevelDot(i, 7.dp); Spacer(Modifier.width(3.dp)); Small("$v", modifier = Modifier)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row {
                    for (d in w.days) {
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Small(Days.letter(d.day))
                            Spacer(Modifier.height(4.dp))
                            Box(Modifier.size(34.dp).clip(CircleShape).background(if (d.any) levelColor(Score.dayLevel(d.total)).copy(alpha = .18f) else Sky),
                                contentAlignment = Alignment.Center) {
                                Text(if (d.day > s.today) "" else "${d.total}", fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                    color = if (d.any) levelColor(Score.dayLevel(d.total)).let { if (Score.dayLevel(d.total) < 0) Sub else it } else Sub)
                            }
                        }
                    }
                }
                val bon = w.bonuses.sumOf { it.bonus }
                if (bon > 0) { Spacer(Modifier.height(10.dp)); Small("כולל בונוסים שבועיים: +$bon", Royal) }
            }
        }
        item { Text("בונוס שבועי לכל פריט", fontSize = 14.sp, color = Sub, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 6.dp)) }
        item {
            Card(Modifier.padding(horizontal = 16.dp), pad = 0.dp) {
                s.items.forEachIndexed { i, it ->
                    val b = w.bonuses.first { x -> x.itemId == it.id }
                    val possible = w.days.count { d -> it.on(Days.kind(d.day)) }
                    if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(Line))
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(icon(it.icon), null, tint = Royal, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(it.name, fontSize = 15.sp, color = Ink, fontWeight = FontWeight.SemiBold)
                            val medTxt = if (it.multi) " · ${b.medium} ברמה בינונית" else ""
                            Small("${b.count}/$possible ימים$medTxt" + (b.next?.let { n -> " · $n" } ?: ""))
                        }
                        if (b.bonus > 0) Text("+${b.bonus}", color = Ok, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        else Text("—", color = Line, fontSize = 16.sp)
                    }
                }
            }
        }
    }
}

/* ---------------- Progress ---------------- */

@Composable
fun ProgressScreen(s: Snapshot) {
    val t = s.today
    LazyColumn(Modifier.fillMaxSize().background(Bg), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { ScreenTop("התקדמות") }
        item {
            Card(Modifier.padding(horizontal = 16.dp)) {
                Title("ימים · 28 אחרונים")
                Small("קו מלא = יעד ${Score.DAY_GOAL} · קו מקווקו = נקודת ההתחלה (~33)")
                Spacer(Modifier.height(10.dp))
                val ds = (t - 27..t).toList()
                Bars(ds.map { d -> if (d < s.first) null else s.day(d).total }, ds.map { d -> Score.dayLevel(s.day(d).total) }, Score.DAY_GOAL, 33, 110)
                Row { Small(Days.short(t - 27)); Spacer(Modifier.weight(1f)); Small("היום") }
            }
        }
        item {
            Spacer(Modifier.height(12.dp))
            Card(Modifier.padding(horizontal = 16.dp)) {
                Title("שבועות · 12 אחרונים")
                Small("קו מלא = יעד ${Score.WEEK_GOAL}")
                Spacer(Modifier.height(10.dp))
                val cur = Days.weekStart(t)
                val wk = (11 downTo 0).map { cur - 7L * it }
                val firstW = Days.weekStart(s.first)
                Bars(wk.map { w -> if (w < firstW) null else s.week(w).total }, wk.map { w -> Score.weekLevel(s.week(w).total) }, Score.WEEK_GOAL, 33 * 7, 700)
                Row { Small(Days.short(wk.first())); Spacer(Modifier.weight(1f)); Small("השבוע") }
            }
        }
        item { Text("לפי פריט", fontSize = 14.sp, color = Sub, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 6.dp)) }
        item {
            Card(Modifier.padding(horizontal = 16.dp), pad = 0.dp) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Small("פריט", modifier = Modifier.weight(1f)); Small("החודש", modifier = Modifier.width(52.dp)); Small("קודם", modifier = Modifier.width(48.dp)); Small("רצף", modifier = Modifier.width(56.dp))
                }
                s.items.forEach { it ->
                    val st = itemStats(s, it)
                    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(Line))
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(it.name, fontSize = 14.sp, color = Ink, modifier = Modifier.weight(1f))
                        val (ar, arc) = arrow(st.month, st.lastMonth)
                        Row(Modifier.width(52.dp)) {
                            Text(fmt1(st.month), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Ink)
                            if (ar.isNotEmpty()) Text(" $ar", fontSize = 10.sp, color = arc)
                        }
                        Text(fmt1(st.lastMonth), fontSize = 14.sp, color = Sub, modifier = Modifier.width(48.dp))
                        Text("${st.cur} / ${st.best}", fontSize = 13.sp, color = if (st.cur > 0) Flame else Sub, modifier = Modifier.width(56.dp))
                    }
                }
                Small("ממוצע נקודות ליום (כולל בונוס רצף) · רצף נוכחי / הכי ארוך", modifier = Modifier.padding(14.dp))
            }
        }
        item { Text("סיכומי שבוע", fontSize = 14.sp, color = Sub, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 6.dp)) }
        val cur = Days.weekStart(t)
        val firstW = Days.weekStart(s.first)
        val weeks = generateSequence(cur) { it - 7 }.takeWhile { it >= firstW }.take(52).toList()
        for (w in weeks) item { WeekSummary(s, w); Spacer(Modifier.height(10.dp)) }
    }
}

private fun fmt1(d: Double?) = if (d == null) "—" else String.format("%.1f", d)

class ItemStats(val month: Double?, val lastMonth: Double?, val cur: Int, val best: Int)

fun itemStats(s: Snapshot, it: Item): ItemStats {
    val t = s.today
    fun avg(a: Long, b: Long): Double? {
        val ds = (maxOf(a, s.first)..b).filter { d -> it.on(Days.kind(d)) }
        if (ds.isEmpty()) return null
        return ds.sumOf { d -> s.day(d).items[it.id]?.let { x -> x.pts + x.bonus } ?: 0 }.toDouble() / ds.size
    }
    var cur = 0; var best = 0; var run = 0
    for (d in s.first..t) {
        if (!it.on(Days.kind(d))) continue
        if (s.day(d).items.containsKey(it.id)) { run++; best = maxOf(best, run) } else if (d != t) run = 0
    }
    cur = run
    return ItemStats(avg(t - 29, t), avg(t - 59, t - 30), cur, best)
}

@Composable
fun Bars(vals: List<Int?>, lvs: List<Int>, goal: Int, base: Int, max: Int) {
    val top = maxOf(max, (vals.filterNotNull().maxOrNull() ?: 0) + 10)
    Canvas(Modifier.fillMaxWidth().height(150.dp)) {
        val n = vals.size
        val slot = size.width / n
        val bw = slot * .62f
        fun y(v: Int) = size.height * (1 - v.toFloat() / top)
        vals.forEachIndexed { i, v ->
            // RTL: oldest on the right
            val x = size.width - (i + 1) * slot + (slot - bw) / 2
            if (v == null) return@forEachIndexed
            val h = size.height - y(v)
            val c = if (lvs[i] < 0) Color(0xFFB8C4E0) else levelColor(lvs[i])
            drawRoundRect(c, Offset(x, y(v)), Size(bw, maxOf(h, 2f)), androidx.compose.ui.geometry.CornerRadius(bw / 3))
        }
        drawLine(Ink.copy(alpha = .55f), Offset(0f, y(goal)), Offset(size.width, y(goal)), strokeWidth = 2.5f)
        drawLine(Sub.copy(alpha = .6f), Offset(0f, y(base)), Offset(size.width, y(base)), strokeWidth = 2f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
    }
}

@Composable
fun WeekSummary(s: Snapshot, ws: Long) {
    val w = s.week(ws)
    val prev = s.week(ws - 7)
    val lv = Score.weekLevel(w.total)
    val daysIn = w.days.filter { it.day <= s.today && it.day >= s.first }
    val avg = if (daysIn.isEmpty()) null else daysIn.sumOf { it.total }.toDouble() / daysIn.size
    val pDays = prev.days.filter { it.day >= s.first }
    val pAvg = if (pDays.isEmpty()) null else pDays.sumOf { it.total }.toDouble() / pDays.size
    fun pts(r: WeekResult, id: String) = r.days.sumOf { d -> d.items[id]?.let { x -> x.pts + x.bonus } ?: 0 } + (r.bonuses.firstOrNull { it.itemId == id }?.bonus ?: 0)
    val strongest = s.items.maxByOrNull { pts(w, it.id) }?.takeIf { pts(w, it.id) > 0 }
    val improved = if (pDays.isEmpty()) null else s.items.maxByOrNull { pts(w, it.id) - pts(prev, it.id) }?.takeIf { pts(w, it.id) - pts(prev, it.id) > 0 }
    val perColor = IntArray(6)
    w.days.forEach { d -> val l = Score.dayLevel(d.total); if (d.any && l >= 0) perColor[l]++ }
    val bonus = w.bonuses.filter { it.bonus > 0 }

    Card(Modifier.padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Title("${Days.short(ws)} – ${Days.short(ws + 6)}" + if (ws == Days.weekStart(s.today)) " · השבוע" else "")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (lv >= 0) { LevelDot(lv, 9.dp); Spacer(Modifier.width(4.dp)) }
                    Small(if (lv >= 0) levelName(lv) else "מתחת ל-${Score.weekLevels[0]}")
                }
            }
            Text("${w.total}", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text(" /${Score.WEEK_GOAL}", fontSize = 13.sp, color = Sub)
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            for (i in 5 downTo 0) if (perColor[i] > 0) {
                LevelDot(i, 9.dp); Spacer(Modifier.width(3.dp)); Small("${perColor[i]}  ", Ink)
            }
            Spacer(Modifier.weight(1f))
            val (ar, arc) = arrow(avg, pAvg)
            Small("ממוצע יומי ${fmt(avg)}", Ink); if (ar.isNotEmpty()) Small(" $ar", arc)
        }
        if (bonus.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Small("בונוסים: " + bonus.joinToString(" · ") { b -> (s.items.first { it.id == b.itemId }.name) + " +" + b.bonus }, Royal)
        }
        if (strongest != null || improved != null) {
            Spacer(Modifier.height(6.dp))
            Row {
                if (strongest != null) Small("💪 הכי חזק: ${strongest.name}", Ink, Modifier.weight(1f))
                if (improved != null) Small("📈 השתפר: ${improved.name}", Ink, Modifier.weight(1f))
            }
        }
    }
}

/** clickable that compiles the same everywhere */
fun Modifier.clickableSafe(enabled: Boolean = true, onClick: () -> Unit): Modifier =
    this.clip(RoundedCornerShape(8.dp)).clickable(enabled = enabled, onClick = onClick)
