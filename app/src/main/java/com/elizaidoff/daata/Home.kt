package com.elizaidoff.daata

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Everything the screens need, computed once per change. */
class Snapshot(val store: Store) {
    val items = store.items()
    val first = store.firstDay()
    val today = Days.today()
    val from = minOf(first, today) - 14
    val all: Map<Long, DayResult> = Score.compute(items, store.marks, from, today)
    private val weeks = HashMap<Long, WeekResult>()
    fun week(start: Long) = weeks.getOrPut(start) { Score.week(items, all, start) }
    fun day(d: Long) = all[d] ?: DayResult(d, emptyMap(), 0, false)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(s: Snapshot, sel: Long, onSel: (Long) -> Unit, onMark: (Long, String, Int?) -> Unit) {
    val k = Days.kind(sel)
    val day = s.day(sel)
    val ws = Days.weekStart(sel)
    val week = s.week(ws)
    val (avg, prev) = Score.averages(s.all, s.first, sel)
    val sug = if (day.total < Score.DAY_GOAL) Score.suggest(s.items, s.store.marks, s.all, sel) else emptyList()

    LazyColumn(Modifier.fillMaxSize().background(Bg), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Column(
                Modifier.fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Deep, Royal)))
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("דאתה", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    if (s.store.name.isNotBlank()) Text("שלום, ${s.store.name}", color = Color.White.copy(alpha = .85f), fontSize = 14.sp)
                }
                Spacer(Modifier.height(10.dp))
                WeekStrip(s, sel, onSel)
                Spacer(Modifier.height(14.dp))
                // ring in the middle, the week on one side, the 7-day average on the other
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SideStat(Modifier.weight(1f), "השבוע", "${week.total}", "מתוך ${Score.WEEK_GOAL}", Score.weekLevel(week.total))
                    val lv = Score.dayLevel(day.total)
                    Ring(day.total, Score.DAY_GOAL, lv, 150.dp, 13.dp) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${day.total}", color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.Bold)
                            Text(if (day.total >= Score.DAY_GOAL) levelName(lv) else "מתוך ${Score.DAY_GOAL}", color = Color.White.copy(alpha = .85f), fontSize = 13.sp)
                        }
                    }
                    val (ar, arc) = arrow(avg, prev)
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("ממוצע 7 ימים", color = Color.White.copy(alpha = .8f), fontSize = 12.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(fmt(avg), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                            if (ar.isNotEmpty()) Text(" $ar", color = if (arc == Sub) Color.White else arc.copy(alpha = 1f), fontSize = 14.sp)
                        }
                        Text(if (prev != null) "לפני כן ${fmt(prev)}" else "ליום", color = Color.White.copy(alpha = .7f), fontSize = 11.sp)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(Days.label(sel) + when (k) { DayKind.FRIDAY -> " · ערב שבת"; DayKind.SHABBAT -> " · שבת קודש"; else -> "" },
                    color = Color.White.copy(alpha = .85f), fontSize = 13.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            }
        }
        if (sug.isNotEmpty()) item {
            Card(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Flag, null, tint = Royal)
                    Spacer(Modifier.width(8.dp))
                    Title("איך להגיע ל-${Score.DAY_GOAL}")
                    Spacer(Modifier.weight(1f))
                    Small("חסר ${Score.DAY_GOAL - day.total}")
                }
                sug.take(3).forEachIndexed { i, opt ->
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.Top) {
                        Box(Modifier.size(22.dp).clip(CircleShape).background(Sky), contentAlignment = Alignment.Center) {
                            Text("${i + 1}", fontSize = 12.sp, color = Royal, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(opt.joinToString(" · ") { "${it.first} +${it.second}" }, fontSize = 14.sp, color = Ink)
                    }
                }
            }
        }
        val groups = s.items.filter { it.on(k) }.groupBy { it.part }.toSortedMap()
        for ((part, list) in groups) {
            item {
                Text(Defaults.partNames[part], fontSize = 14.sp, color = Sub, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 6.dp))
                Card(Modifier.padding(horizontal = 16.dp), pad = 0.dp) {
                    list.forEachIndexed { i, it ->
                        if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(Line))
                        ItemRow(it, k, s.store.marksOf(sel), day.items[it.id]) { key, lv -> onMark(sel, key, lv) }
                    }
                }
            }
        }
        item {
            Spacer(Modifier.height(10.dp))
            Small("לחיצה על רמה מסמנת, לחיצה נוספת מבטלת. אפשר לבחור כל יום שעבר ולמלא אותו.", modifier = Modifier.padding(horizontal = 20.dp))
        }
    }
}

@Composable
private fun SideStat(modifier: Modifier, label: String, value: String, sub: String, lv: Int) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = Color.White.copy(alpha = .8f), fontSize = 12.sp)
        Text(value, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (lv >= 0) { LevelDot(lv, 8.dp); Spacer(Modifier.width(4.dp)) }
            Text(sub, color = Color.White.copy(alpha = .7f), fontSize = 11.sp)
        }
    }
}

@Composable
fun WeekStrip(s: Snapshot, sel: Long, onSel: (Long) -> Unit) {
    val ws = Days.weekStart(sel)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("›", color = Color.White, fontSize = 28.sp,
            modifier = Modifier.clickable { onSel(sel - 7) }.padding(horizontal = 4.dp))
        Row(Modifier.weight(1f)) {
            for (d in ws..ws + 6) {
                val future = d > s.today
                val r = s.day(d)
                val isSel = d == sel
                Column(
                    Modifier.weight(1f).padding(horizontal = 2.dp).clip(RoundedCornerShape(14.dp))
                        .background(if (isSel) Color.White else Color.Transparent)
                        .clickable(enabled = !future) { onSel(d) }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val c = if (isSel) Ink else Color.White.copy(alpha = if (future) .4f else .9f)
                    Text(Days.letter(d), color = c, fontSize = 12.sp)
                    Text("${Days.date(d).dayOfMonth}", color = c, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(3.dp))
                    if (r.any) LevelDot(Score.dayLevel(r.total), 7.dp) else Spacer(Modifier.height(7.dp))
                }
            }
        }
        val canNext = Days.weekStart(sel) < Days.weekStart(s.today)
        Text("‹", color = Color.White.copy(alpha = if (canNext) 1f else .3f), fontSize = 28.sp,
            modifier = Modifier.clickable(enabled = canNext) { onSel(minOf(sel + 7, s.today)) }.padding(horizontal = 4.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ItemRow(it: Item, k: DayKind, marks: DayMarks, r: ItemDay?, onSet: (String, Int?) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(if (r != null) Royal else Sky), contentAlignment = Alignment.Center) {
                Icon(icon(it.icon), null, tint = if (r != null) Color.White else Royal, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(it.nameOn(k), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                if (it.ladder != null) Small("סולם: ${it.ladder.base} · ברצף ${it.ladder.streak} · אחרי הפסקה ${it.ladder.afterGap}", modifier = Modifier)
            }
            if (r != null) {
                if (r.bonus > 0) {
                    Icon(Icons.Outlined.LocalFireDepartment, null, tint = Flame, modifier = Modifier.size(16.dp))
                    Text("+${r.bonus}", color = Flame, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                }
                Text("${r.pts}", color = Royal, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            } else {
                Text("${it.levelsOn(k).maxOf { l -> l.pts }}", color = Sub.copy(alpha = .6f), fontSize = 14.sp)
            }
        }
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (it.parts.isNotEmpty()) {
                it.parts.forEachIndexed { i, p ->
                    val key = it.id + "#" + i
                    val on = marks.containsKey(key)
                    LevelChip("${p.name} · ${p.pts}", on) { onSet(key, if (on) null else 0) }
                }
            } else {
                val cur = marks[it.id]
                it.levelsOn(k).forEachIndexed { i, l ->
                    val on = cur == i
                    LevelChip(if (it.levelsOn(k).size == 1) "${l.name} · ${l.pts}" else "${l.name} · ${l.pts}", on) { onSet(it.id, if (on) null else i) }
                }
            }
        }
    }
}

@Composable
fun LevelChip(t: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50))
            .background(if (on) Royal else Color.White)
            .border(1.dp, if (on) Royal else Line, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(t, color = if (on) Color.White else Ink, fontSize = 13.sp)
    }
}
