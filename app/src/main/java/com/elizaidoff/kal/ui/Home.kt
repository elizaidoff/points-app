package com.elizaidoff.kal.ui

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.elizaidoff.kal.data.Activity
import com.elizaidoff.kal.data.DayState
import com.elizaidoff.kal.data.LogEntry
import com.elizaidoff.kal.data.Profile
import com.elizaidoff.kal.data.Weight
import com.elizaidoff.kal.logic.Days
import com.elizaidoff.kal.logic.BlueDot
import com.elizaidoff.kal.logic.Targets
import com.elizaidoff.kal.logic.Water
import com.elizaidoff.kal.logic.Points
import com.elizaidoff.kal.logic.Repo
import com.elizaidoff.kal.logic.WeekCalc
import com.elizaidoff.kal.sys.Images
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val monthNames = listOf("בינו׳", "בפבר׳", "במרץ", "באפר׳", "במאי", "ביוני", "ביולי", "באוג׳", "בספט׳", "באוק׳", "בנוב׳", "בדצמ׳")
fun dateTitle(d: Long): String {
    val dt = Days.date(d)
    val base = "${dt.dayOfMonth} ${monthNames[dt.monthValue - 1]}"
    return when (d - Days.today()) { 0L -> "היום, $base"; -1L -> "אתמול, $base"; 1L -> "מחר, $base"; else -> "יום ${Days.dayName(Days.dow(d))}, $base" }
}


// =============================== MY DAY (WW 2026 look) ===============================
@Composable
fun HomeScreen(repo: Repo, nav: Nav) {
    val t = tick()
    val today = Days.today()
    var profile by remember { mutableStateOf<Profile?>(null) }
    var week by remember { mutableStateOf<WeekCalc?>(null) }
    var streak by remember { mutableIntStateOf(0) }
    LaunchedEffect(t, nav.day) { profile = repo.profile(); week = repo.week(nav.day); streak = repo.streak() }
    val p = profile ?: return
    val w = week ?: return
    val lastAllowed = Days.weekStart(today, p.weekStartDay) + 6

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).verticalScroll(rememberScrollState())) {
        // top bar: profile, title, streak, settings
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clip(CircleShape).clickable { nav.go(Scr.Settings) }) { Avatar(p, 34) }
            Text(dateTitle(nav.day), Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(Color.White).border(1.dp, Line, RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) { Ic(Icons.Outlined.LocalFireDepartment, Teal, 16); HGap(2); Text(streak.toString(), color = Ink, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
            HGap(6)
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(Color.White).border(1.dp, Line, CircleShape).clickable { nav.go(Scr.Settings) },
                contentAlignment = Alignment.Center
            ) { Ic(Icons.Outlined.Settings, Ink, 18) }
        }
        WeekStrip(w, nav.day, today, lastAllowed) { nav.day = it }
        Gap(8)
        Segmented(listOf("אוכל", "משקל", "פעילות"), nav.tab) { nav.tab = it }
        Gap(6)
        when (nav.tab) {
            0 -> FoodTab(repo, nav, w, p, streak)
            1 -> WeightTab(repo, p)
            else -> ActivityTab(repo, nav, w)
        }
        Gap(24)
    }
}

@Composable
fun Segmented(items: List<String>, sel: Int, onSel: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(50)).background(Color(0xFFE5ECFB)).padding(3.dp)
    ) {
        items.forEachIndexed { i, s ->
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (i == sel) Color.White else Color.Transparent)
                    .clickable { onSel(i) }.padding(vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) { Text(s, color = if (i == sel) Ink else Soft, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
        }
    }
}

/** Always visible: the days of the week, the chosen one framed in blue, a blue dot under days in the healthy eating zone. */
@Composable
private fun WeekStrip(w: WeekCalc, sel: Long, today: Long, lastAllowed: Long, onSel: (Long) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(18.dp)).background(Color.White)
            .border(1.dp, Line, RoundedCornerShape(18.dp)).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(26.dp).clickable { onSel(sel - 7) }, contentAlignment = Alignment.Center) { Icon(Icons.Filled.ChevronRight, "שבוע קודם", tint = Soft) }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceEvenly) {
            for (d in w.weekStart..w.weekStart + 6) {
                val enabled = d <= lastAllowed
                val isSel = d == sel
                val dot = d in w.documented && d <= today && BlueDot.inZone(w.usedByDay[d] ?: 0, w.dailyByDay[d] ?: w.daily)
                Column(
                    Modifier.clip(RoundedCornerShape(12.dp)).clickable(enabled = enabled) { onSel(d) }.padding(horizontal = 2.dp, vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        Modifier.size(width = 38.dp, height = 46.dp).clip(RoundedCornerShape(12.dp))
                            .border(if (isSel) 2.dp else 0.dp, if (isSel) Teal else Color.Transparent, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(Days.date(d).dayOfMonth.toString(), fontWeight = FontWeight.ExtraBold, fontSize = 15.sp,
                                color = when { !enabled -> Color(0xFFB7C0D8); isSel || d == today -> Teal; else -> Ink })
                            Text(Days.shortName(d), fontSize = 11.sp, color = if (enabled) Soft else Color(0xFFB7C0D8))
                        }
                    }
                    Box(Modifier.padding(top = 3.dp).size(5.dp).clip(CircleShape).background(if (dot) Teal else Color.Transparent))
                }
            }
        }
        Box(Modifier.size(26.dp).clickable(enabled = sel + 1 <= lastAllowed) { onSel(minOf(lastAllowed, sel + 7)) }, contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.ChevronLeft, "שבוע הבא", tint = Soft)
        }
    }
}

private fun mealIcon(m: Int) = when (m) {
    0 -> Icons.Outlined.FreeBreakfast
    1 -> Icons.Outlined.LunchDining
    2 -> Icons.Outlined.DinnerDining
    else -> Icons.Outlined.Cookie
}

// ---------------- FOOD TAB
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FoodTab(repo: Repo, nav: Nav, w: WeekCalc, p: Profile, streak: Int) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val t = tick()
    val day = nav.day
    var logs by remember { mutableStateOf<List<LogEntry>>(emptyList()) }
    var dstate by remember { mutableStateOf(DayState(0)) }
    var missed by remember { mutableStateOf<Long?>(null) }
    var askMissed by remember { mutableStateOf(true) }
    var yesterdayHas by remember { mutableStateOf(false) }
    var water by remember { mutableIntStateOf(0) }
    var saveMealFor by remember { mutableStateOf<Int?>(null) }
    var sheetMeal by remember { mutableStateOf<Int?>(null) }
    var kg by remember { mutableStateOf(p.startWeightKg) }
    var suggestions by remember { mutableStateOf<List<LogEntry>>(emptyList()) }
    var watchOk by remember { mutableStateOf(true) }
    var weighedToday by remember { mutableStateOf(true) }
    var shabbatEmpty by remember { mutableStateOf(false) }
    var quick by remember { mutableStateOf(false) }
    LaunchedEffect(t, day) {
        logs = repo.dao.logs(day); dstate = repo.day(day); missed = repo.missedDay()
        yesterdayHas = repo.dao.logs(day - 1).isNotEmpty(); water = Water.get(ctx, day)
        kg = repo.weightOn(p, day)
        suggestions = repo.suggest(Repo.mealForNow(), w.todayLeft)
        watchOk = com.elizaidoff.kal.sys.Health.granted(ctx)
        weighedToday = repo.dao.weights().any { it.day == Days.today() }
        shabbatEmpty = Days.dow(Days.today()) == 7 && repo.dao.logs(Days.today() - 1).isEmpty()
    }
    Column(Modifier.fillMaxWidth()) {
        val md = missed
        if (md != null && askMissed && day == Days.today()) SectionCard {
            Text("${Days.label(md)} לא תועד. בערך, ביחס לתקציב:", fontWeight = FontWeight.SemiBold, color = Ink)
            Row {
                Chip("פחות", false) { scope.launch { repo.setEstimate(md, "LESS") } }
                Chip("קרוב", false) { scope.launch { repo.setEstimate(md, "NEAR") } }
                Chip("יותר", false) { scope.launch { repo.setEstimate(md, "MORE") } }
            }
            Row {
                TextButton(onClick = { nav.day = md }) { Text("אתעד בעצמי") }
                TextButton(onClick = { askMissed = false }) { Text("לא עכשיו") }
            }
        }
        // ---- new for you
        val chips = buildList {
            if (shabbatEmpty) add(Triple(Icons.Outlined.Celebration, "לתעד את השבת") { nav.go(Scr.Chat(Days.today() - 1, 2, shabbat = true)) })
            if (!weighedToday && Days.dow(Days.today()) == p.weighDay) add(Triple(Icons.Outlined.MonitorWeight, "שקילה שבועית") { nav.tab = 1 })
            if (!watchOk) add(Triple(Icons.Outlined.Watch, "לחבר את השעון") { nav.tab = 2 })
            add(Triple(Icons.Outlined.PhotoCamera, "לצלם צלחת") { nav.go(Scr.Chat(day, Repo.mealForNow())) })
            add(Triple(Icons.Outlined.Bolt, "הוספה מהירה") { quick = true })
            add(Triple(Icons.Outlined.ChatBubbleOutline, "לשאול את המאמן") { nav.go(Scr.Chat(day, Repo.mealForNow())) })
        }
        Text("חדש בשבילך", Modifier.padding(20.dp, 10.dp, 20.dp, 6.dp), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Soft)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
            for ((ic, label, go) in chips) Column(
                Modifier.padding(horizontal = 4.dp).width(96.dp).clip(RoundedCornerShape(14.dp)).background(Color.White)
                    .border(1.dp, Line, RoundedCornerShape(14.dp)).clickable { go() }.padding(vertical = 10.dp, horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(Modifier.size(30.dp).clip(CircleShape).background(Sky), contentAlignment = Alignment.Center) { Ic(ic, Teal, 17) }
                Gap(4)
                Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Ink, textAlign = TextAlign.Center, lineHeight = 13.sp)
            }
        }
        Gap(10)
        // ---- the royal blue card: weeklies, points left, used, streak, meal circles
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(24.dp))
                .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF1F47F5), HeaderDeep)))
                .padding(16.dp)
        ) {
            Row(Modifier.fillMaxWidth().clickable { nav.root(Scr.Progress) }, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Text(if (p.name.isNotBlank()) "כל הכבוד, ${p.name.split(" ").first()}" else "כל הכבוד", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                Icon(Icons.Filled.ChevronLeft, null, tint = Color.White, modifier = Modifier.size(18.dp))
            }
            Gap(10)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BigStat(w.bankLeft.toString(), "שבועיות", Modifier.weight(1f))
                Ring(w.todayLeft, w.daily, 112.dp, 9.dp, color = Color.White, track = Color(0x38FFFFFF)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(w.todayLeft.toString(), fontSize = 36.sp, fontWeight = FontWeight.Black, color = Color.White)
                        Text("נשארו", color = Color(0xE6FFFFFF), fontSize = 12.sp)
                    }
                }
                BigStat(w.todayUsed.toString(), "נוצלו", Modifier.weight(1f))
            }
            Gap(10)
            Row(
                Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(50)).background(Color(0x29FFFFFF)).padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Ic(Icons.Outlined.LocalFireDepartment, Color.White, 14); HGap(4)
                Text(if (streak > 0) "רצף תיעוד של $streak ימים" else "תעד ארוחה כדי להתחיל רצף", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Gap(12)
            HorizontalDivider(color = Color(0x29FFFFFF))
            Gap(10)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                for (m in 0..3) {
                    val ml = logs.filter { it.meal == m }
                    MealCircle(if (ml.isEmpty()) null else ml.sumOf { it.points }.toString(), Repo.mealName(m)) {
                        if (ml.isEmpty()) nav.go(Scr.Add(day, m)) else sheetMeal = m
                    }
                }
                MealCircle(if (water > 0) water.toString() else null, "מים",
                    onLong = { water = maxOf(0, water - 1); Water.set(ctx, day, water); repo.changed() }) {
                    water += 1; Water.set(ctx, day, water); repo.changed()
                }
            }
        }
        Gap(12)
        // ---- search
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(50)).background(Color.White)
                .border(1.5.dp, Line, RoundedCornerShape(50)).clickable { nav.go(Scr.Add(day, Repo.mealForNow())) }
                .padding(start = 14.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Search, null, tint = Soft); HGap()
            Text("חיפוש ותיעוד מזון", Modifier.weight(1f), color = Soft)
            RoundIcon(Icons.Outlined.QrCodeScanner, "ברקוד") { nav.go(Scr.Add(day, Repo.mealForNow(), "SCAN")) }
            HGap(6)
            RoundIcon(Icons.Outlined.PhotoCamera, "צילום צלחת") { nav.go(Scr.Chat(day, Repo.mealForNow())) }
        }
        if (dstate.estimate != null && logs.isEmpty()) SectionCard {
            Text("נרשם בהערכה: " + when (dstate.estimate) { "LESS" -> "פחות מהתקציב"; "MORE" -> "יותר מהתקציב"; else -> "קרוב לתקציב" } + " · ${dstate.estimatePoints} נק׳")
            TextButton(onClick = { scope.launch { repo.setEstimate(day, null) } }) { Text("בטל הערכה") }
        }
        Gap(6)
        // ---- protein, fiber, water rings
        val protein = logs.sumOf { it.protein }
        val fiber = logs.sumOf { it.fiber ?: 0.0 }
        SectionCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                GoalRing("חלבון", protein, Targets.protein(kg).toDouble(), "ג׳", Color(0xFF7C3AED))
                GoalRing("סיבים", fiber, Targets.fiber(p.male).toDouble(), "ג׳", Ok)
                GoalRing("מים", water.toDouble(), Water.GOAL.toDouble(), "כוסות", Color(0xFF0284C7))
            }
        }
        // ---- daily summary
        Text("סיכום יומי", Modifier.padding(20.dp, 10.dp, 20.dp, 4.dp), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
        val tiles = listOf(
            Triple(Icons.Outlined.LocalFireDepartment, "קלוריות", "${logs.sumOf { it.kcal }.roundToInt()}"),
            Triple(Icons.Outlined.EggAlt, "חלבון", "${protein.roundToInt()} ג׳"),
            Triple(Icons.Outlined.BakeryDining, "פחמימות", "${logs.sumOf { it.carbs ?: 0.0 }.roundToInt()} ג׳"),
            Triple(Icons.Outlined.WaterDrop, "שומן", "${logs.sumOf { it.fat ?: 0.0 }.roundToInt()} ג׳"),
            Triple(Icons.Outlined.Grass, "סיבים", "${fiber.roundToInt()} ג׳"),
            Triple(Icons.Outlined.Cookie, "סוכר", "${logs.sumOf { it.sugar }.roundToInt()} ג׳")
        )
        for (rowT in tiles.chunked(3)) Row(Modifier.padding(horizontal = 12.dp)) { for ((ic, l, v) in rowT) Nutrient(ic, l, v, Modifier.weight(1f)) }
        // ---- what to eat: things you ate before that fit the points left
        if (suggestions.isNotEmpty() && day == Days.today()) SectionCard {
            Title("מתאים ל-${w.todayLeft} הנקודות שנשארו")
            Sub("מתוך מה שכבר אכלת")
            Gap(6)
            for (e in suggestions) Row(
                Modifier.fillMaxWidth().clickable { e.foodId?.let { nav.go(Scr.Log(it, day, Repo.mealForNow())) } }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PtsCircle(e.points, 30); HGap(10)
                Column(Modifier.weight(1f)) { Text(e.name, color = Ink, fontWeight = FontWeight.SemiBold); Sub(e.amountLabel) }
            }
        }
    }
    val sm = sheetMeal
    if (sm != null) ModalBottomSheet(onDismissRequest = { sheetMeal = null }, containerColor = Color.White) {
        val ml = logs.filter { it.meal == sm }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Ic(mealIcon(sm), Ink, 24); HGap(10)
                Text(Repo.mealName(sm), Modifier.weight(1f), fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
                Text("${ml.sumOf { it.points }} נק׳", fontWeight = FontWeight.Bold, color = Soft)
            }
            Gap(8)
            for (e in ml) EntryRow(e, onClick = { sheetMeal = null; e.foodId?.let { nav.go(Scr.Log(it, day, sm, e.id)) } }, onDelete = { scope.launch { repo.deleteLog(e) } })
            Gap(10)
            Button(onClick = { sheetMeal = null; nav.go(Scr.Add(day, sm)) }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(50)) {
                Icon(Icons.Filled.Add, null); HGap(4); Text("הוספה ל" + Repo.mealName(sm), fontWeight = FontWeight.Bold)
            }
            Row {
                if (ml.isEmpty() && yesterdayHas) TextButton(onClick = { scope.launch { repo.copyMeal(day - 1, day, sm) }; sheetMeal = null }) { Text("כמו אתמול") }
                if (ml.size >= 2) TextButton(onClick = { saveMealFor = sm; sheetMeal = null }) { Text("שמור כארוחה") }
            }
        }
    }
    val svm = saveMealFor
    if (svm != null) SaveMealDialog(Repo.mealName(svm), { saveMealFor = null }) { name ->
        scope.launch { repo.saveMealFrom(name, logs.filter { it.meal == svm }, false); toast(ctx, "נשמר") }
        saveMealFor = null
    }
    if (quick) QuickPointsDialog({ quick = false }) { pts, name, m -> scope.launch { repo.quickPoints(day, m, pts, name); toast(ctx, "נוספו $pts נקודות") }; quick = false }
}

@Composable
private fun BigStat(v: String, label: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(v, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
        Text(label, color = Color(0xD9FFFFFF), fontSize = 12.sp)
    }
}

/** A meal in the blue card: the points in a white circle, or + when nothing was logged. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MealCircle(value: String?, label: String, onLong: (() -> Unit)? = null, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(46.dp).clip(CircleShape).background(if (value != null) Color.White else Color(0x2EFFFFFF))
                .border(1.5.dp, if (value != null) Color.White else Color(0x73FFFFFF), CircleShape)
                .combinedClickable(onClick = onClick, onLongClick = onLong),
            contentAlignment = Alignment.Center
        ) {
            if (value != null) Text(value, color = Teal, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            else Icon(Icons.Filled.Add, label, tint = Color.White, modifier = Modifier.size(20.dp))
        }
        Gap(4)
        Text(label, color = Color(0xF2FFFFFF), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun RoundIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, onClick: () -> Unit) {
    Box(Modifier.size(36.dp).clip(CircleShape).background(Sky).clickable { onClick() }, contentAlignment = Alignment.Center) {
        Icon(icon, desc, tint = Teal, modifier = Modifier.size(19.dp))
    }
}

/** Progress ring towards a daily target (protein, fiber, water). */
@Composable
private fun GoalRing(label: String, v: Double, goal: Double, unit: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Ring(v.roundToInt(), goal.roundToInt(), 66.dp, 7.dp, color = color, track = Color(0xFFE2E8F0)) {
            Text(v.roundToInt().toString(), fontWeight = FontWeight.ExtraBold, color = Ink, fontSize = 15.sp)
        }
        Gap(4)
        Text(label, fontWeight = FontWeight.Bold, color = Ink, fontSize = 13.sp)
        Text("יעד ${goal.roundToInt()} $unit", fontSize = 11.sp, color = Soft)
    }
}

@Composable
private fun Nutrient(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, v: String, modifier: Modifier) {
    Column(
        modifier.padding(4.dp).clip(RoundedCornerShape(16.dp)).background(Color.White).border(1.dp, Line, RoundedCornerShape(16.dp)).padding(12.dp)
    ) {
        Box(Modifier.size(30.dp).clip(CircleShape).background(Sky), contentAlignment = Alignment.Center) { Ic(icon, Teal, 17) }
        Gap(6); Text(label, fontSize = 11.sp, color = Soft); Text(v, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
    }
}

/** WW Quick Add: points without a food. */
@Composable
fun QuickPointsDialog(onDismiss: () -> Unit, onSave: (Int, String, Int) -> Unit) {
    var pts by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var meal by remember { mutableIntStateOf(Repo.mealForNow()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("הוספה מהירה", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column {
                NumField("נקודות", pts, { pts = it.filter { c -> c.isDigit() } }, Modifier.fillMaxWidth())
                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("מה זה (לא חובה)") }, singleLine = true)
                Gap()
                Row { for (m in 0..3) Chip(Repo.mealName(m), meal == m) { meal = m } }
            }
        },
        confirmButton = { TextButton(onClick = { pts.toIntOrNull()?.let { onSave(it, name, meal) } }) { Text("הוסף") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("ביטול") } }
    )
}

// ---------------- WEIGHT TAB
@Composable
private fun WeightTab(repo: Repo, p: Profile) {
    val t = tick()
    var ws by remember { mutableStateOf<List<Weight>>(emptyList()) }
    var dlg by remember { mutableStateOf(false) }
    var editDay by remember { mutableStateOf(Days.today()) }
    LaunchedEffect(t) { ws = repo.dao.weights() }
    val cur = ws.lastOrNull()?.kg ?: p.startWeightKg
    Column(Modifier.fillMaxWidth()) {
        Column {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Sub("משקל נוכחי"); Text(com.elizaidoff.kal.logic.Plan.show(LocalContext.current, cur), fontSize = 34.sp, fontWeight = FontWeight.Black, color = Navy)
                        val lost = p.startWeightKg - cur
                        Sub((if (lost >= 0) "ירדת " else "עלית ") + com.elizaidoff.kal.logic.Plan.show(LocalContext.current, kotlin.math.abs(lost)) + " · יעד " + com.elizaidoff.kal.logic.Plan.show(LocalContext.current, p.goalWeightKg))
                    }
                    Button(onClick = { editDay = Days.today(); dlg = true }, shape = RoundedCornerShape(50)) { Text("הזן משקל") }
                }
                Gap(12)
                WeightChart(ws, p)
            }
        }
        Column {
            SectionCard {
                Title("שקילות")
                for (x in ws.reversed()) Row(Modifier.fillMaxWidth().clickable { editDay = x.day; dlg = true }.padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(dateTitle(x.day)); Text(com.elizaidoff.kal.logic.Plan.show(LocalContext.current, x.kg), fontWeight = FontWeight.Bold)
                }
            }
            Gap(20)
        }
    }
    if (dlg) WeighDialog(repo, editDay) { dlg = false }
}

// ---------------- ACTIVITY TAB
@Composable
private fun ActivityTab(repo: Repo, nav: Nav, w: WeekCalc) {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val t = tick()
    val day = nav.day
    var dstate by remember { mutableStateOf(DayState(0)) }
    var acts by remember { mutableStateOf<List<Activity>>(emptyList()) }
    var kg by remember { mutableStateOf(90.0) }
    var steps by remember { mutableStateOf(0) }
    var weekSteps by remember { mutableStateOf<Map<Long, Int>>(emptyMap()) }
    var stepsDialog by remember { mutableStateOf(false) }
    var actDialog by remember { mutableStateOf(false) }
    var showSteps by remember { mutableStateOf(false) }
    var syncing by remember { mutableStateOf(false) }
    var sleepDialog by remember { mutableStateOf(false) }
    var hcOk by remember { mutableStateOf(false) }
    LaunchedEffect(t, day) {
        dstate = repo.day(day); acts = repo.dao.activities(day, day); kg = repo.weightOn(repo.profile(), day)
        steps = repo.stepsFor(day)
        weekSteps = (w.weekStart..w.weekStart + 6).associateWith { repo.stepsFor(it) }
        hcOk = com.elizaidoff.kal.sys.Health.granted(ctx)
    }
    fun doSync() {
        syncing = true
        scope.launch {
            val msg = try { com.elizaidoff.kal.sys.Health.sync(ctx, 7) } catch (e: Exception) { "הסנכרון נכשל" }
            syncing = false; toast(ctx, msg)
        }
    }
    val perm = androidx.activity.compose.rememberLauncherForActivityResult(com.elizaidoff.kal.sys.Health.contract()) { got ->
        if (got.containsAll(com.elizaidoff.kal.sys.Health.PERMISSIONS)) { hcOk = true; doSync() } else toast(ctx, "בלי אישור אין סנכרון")
    }
    val covered = acts.sumOf { it.stepsCovered }
    val stepPts = Points.stepPoints(steps, covered, kg)
    val minutes = acts.sumOf { it.minutes }
    val dow = Days.dow(day)
    val stepsNote = when {
        dstate.stepsManual == true -> "הוזן ידנית"
        dow == 6 -> "חציון ראשון–חמישי"
        dow == 5 && steps > dstate.steps -> "חציון ראשון–חמישי (ביום עצמו ${dstate.steps})"
        else -> "${maxOf(0, steps - covered)} מחוץ לאימונים"
    }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 12.dp)) {
            StatTile("+${w.activityByDay[day] ?: 0}", "נקודות פעילות", Modifier.weight(1f))
            StatTile(if (steps >= 1000) fmt1((steps / 100) / 10.0) + "K" else steps.toString(), "צעדים", Modifier.weight(1f))
            StatTile(minutes.toString(), "דקות פעילות", Modifier.weight(1f))
        }
        SectionCard {
            Row {
                Button(onClick = { actDialog = true }, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f)) { Text("+ פעילות") }
                HGap()
                OutlinedButton(
                    onClick = {
                        if (!com.elizaidoff.kal.sys.Health.available(ctx)) toast(ctx, "צריך את Health Connect (מובנה באנדרואיד 14 ומעלה)")
                        else if (hcOk) doSync() else perm.launch(com.elizaidoff.kal.sys.Health.PERMISSIONS)
                    },
                    enabled = !syncing, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f)
                ) { Text(if (syncing) "מסנכרן…" else if (hcOk) "סנכרן שעון" else "חבר שעון") }
            }
        }
        SectionCard {
            Title("מקורות")
            Row(Modifier.fillMaxWidth().clickable { stepsDialog = true }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("צעדים · $steps"); Sub(stepsNote) }
                PlusBadge(stepPts)
            }
            for (a in acts) Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(a.label)
                    Sub("${a.minutes} דקות" + (a.kcal?.let { " · ${it.roundToInt()} קלוריות פעילות" } ?: ""))
                }
                IconButton(onClick = { scope.launch { repo.deleteActivity(a) } }) { Icon(Icons.Filled.Delete, "מחק", tint = Soft) }
                PlusBadge(repo.actPoints(a, kg))
            }
        }
        // sleep (from the watch, or typed in)
        val sleepMin = com.elizaidoff.kal.logic.Sleep.get(ctx, day)
        SectionCard(Modifier.clickable { sleepDialog = true }) {
            RowSB {
                Row(verticalAlignment = Alignment.CenterVertically) { Ic(Icons.Outlined.Bedtime, Teal, 20); HGap(8); Title("שינה") }
                Text(sleepMin?.let { com.elizaidoff.kal.logic.Sleep.fmt(it) + " שעות" } ?: "+ הוספה", color = Teal, fontWeight = FontWeight.ExtraBold)
            }
            Sub(if (sleepMin == null) "מהשעון, או להקליד בלחיצה" else if (sleepMin >= 420) "7 שעות ומעלה · נספר לציון" else "פחות מ-7 שעות")
        }
        SectionCard {
            RowSB {
                Title("פעילות השבוע")
                Row { Chip("נקודות", !showSteps) { showSteps = false }; Chip("צעדים", showSteps) { showSteps = true } }
            }
            Gap(8)
            val vals = (w.weekStart..w.weekStart + 6).map { d -> if (showSteps) (weekSteps[d] ?: 0) else (w.activityByDay[d] ?: 0) }
            val mx = maxOf(1, vals.maxOrNull() ?: 1)
            Row(Modifier.fillMaxWidth().height(110.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
                (w.weekStart..w.weekStart + 6).forEachIndexed { i, d ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (vals[i] > 0) (if (showSteps) fmt1(vals[i] / 1000.0) + "K" else vals[i].toString()) else "", fontSize = 10.sp, color = Soft)
                        Box(Modifier.width(18.dp).height((80.0 * vals[i] / mx).dp.coerceAtLeast(2.dp)).clip(RoundedCornerShape(6.dp)).background(if (d == day) Navy else TealLight))
                        Text(Days.shortName(d), fontSize = 12.sp)
                    }
                }
            }
        }
        Gap(20)
    }
    if (stepsDialog) StepsDialog(steps, { stepsDialog = false }, dstate.stepsManual == true) { s -> scope.launch { repo.setSteps(day, s) }; stepsDialog = false }
    if (sleepDialog) SleepDialog(com.elizaidoff.kal.logic.Sleep.get(ctx, day), { sleepDialog = false }) { m ->
        if (m == null) com.elizaidoff.kal.logic.Sleep.clear(ctx, day) else com.elizaidoff.kal.logic.Sleep.set(ctx, day, m)
        sleepDialog = false; repo.changed()
    }
    if (actDialog) ActivityDialog(kg, { actDialog = false }) { type, intensity, min -> scope.launch { repo.addActivity(day, type, min, "", intensity) }; actDialog = false }
}

@Composable
private fun StatTile(v: String, label: String, modifier: Modifier) {
    Column(
        modifier.padding(4.dp).clip(RoundedCornerShape(16.dp)).background(Color.White).border(1.dp, Line, RoundedCornerShape(16.dp)).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(v, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = Teal)
        Text(label, fontSize = 11.sp, color = Soft)
    }
}

@Composable
private fun BigDark(v: String, label: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(v, fontSize = 30.sp, fontWeight = FontWeight.Black, color = Navy); Sub(label)
    }
}

@Composable
private fun PlusBadge(p: Int) {
    Box(Modifier.size(40.dp).clip(CircleShape).border(1.5.dp, Navy, CircleShape), contentAlignment = Alignment.Center) {
        Text("+$p", color = Navy, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

/** Weight chart: start weight plus the official weigh-in day of each week. */
@Composable
fun WeightChart(all: List<Weight>, p: Profile) {
    val pts = (listOf(Weight(p.createdDay, p.startWeightKg)) + all.filter { Days.dow(it.day) == p.weighDay && it.day > p.createdDay })
        .sortedBy { it.day }
    if (pts.size < 2) return
    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(170.dp)) {
        val minD = pts.first().day.toFloat(); val maxD = maxOf(pts.last().day.toFloat(), minD + 1)
        val minK = minOf(pts.minOf { it.kg }, p.goalWeightKg) - 1; val maxK = pts.maxOf { it.kg } + 1
        fun x(d: Long) = size.width - (d - minD) / (maxD - minD) * size.width
        fun y(k: Double) = ((maxK - k) / (maxK - minK) * size.height).toFloat()
        drawLine(Color(0x44000000), androidx.compose.ui.geometry.Offset(0f, y(p.goalWeightKg)), androidx.compose.ui.geometry.Offset(size.width, y(p.goalWeightKg)), 2f,
            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(12f, 10f)))
        for (i in 1 until pts.size) drawLine(Teal, androidx.compose.ui.geometry.Offset(x(pts[i - 1].day), y(pts[i - 1].kg)), androidx.compose.ui.geometry.Offset(x(pts[i].day), y(pts[i].kg)), 5f)
        for (q in pts) drawCircle(Navy, 7f, androidx.compose.ui.geometry.Offset(x(q.day), y(q.kg)))
    }
    
}

// =============================== BOTTOM BAR ===============================
@Composable
fun BottomBar(nav: Nav) {
    Surface(shadowElevation = 12.dp, color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)) {
        Row(Modifier.fillMaxWidth().navigationBarsPadding().height(68.dp), verticalAlignment = Alignment.CenterVertically) {
            BarItem(Icons.Filled.CalendarToday, "היום", nav.top is Scr.Home, Modifier.weight(1f)) { nav.root(Scr.Home) }
            BarItem(Icons.Filled.ShowChart, "התקדמות", nav.top is Scr.Progress, Modifier.weight(1f)) { nav.root(Scr.Progress) }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(56.dp).shadow(6.dp, CircleShape).clip(CircleShape)
                        .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Teal, HeaderDeep)))
                        .clickable { nav.go(Scr.Add(nav.day, Repo.mealForNow())) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Add, "תיעוד", tint = Color.White, modifier = Modifier.size(30.dp))
                }
            }
            BarItem(Icons.Filled.ChatBubbleOutline, "צ'אט", false, Modifier.weight(1f)) { nav.go(Scr.Chat(nav.day, Repo.mealForNow())) }
            BarItem(Icons.Filled.MenuBook, "המאכלים שלי", false, Modifier.weight(1f)) { nav.go(Scr.Foods) }
        }
    }
}

@Composable
private fun BarItem(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, sel: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clickable { onClick() }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.clip(RoundedCornerShape(50)).background(if (sel) Sky else Color.Transparent).padding(horizontal = 16.dp, vertical = 3.dp)) {
            Icon(icon, label, tint = if (sel) Teal else Soft)
        }
        Text(label, fontSize = 11.sp, color = if (sel) Teal else Soft, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
fun Avatar(p: Profile, sizeDp: Int) {
    val ctx = LocalContext.current
    val bmp = remember(p.photoFile) { p.photoFile?.let { BitmapFactory.decodeFile(Images.file(ctx, it).absolutePath) } }
    Box(Modifier.size(sizeDp.dp).clip(CircleShape).background(TealLight), contentAlignment = Alignment.Center) {
        if (bmp != null) Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(p.name.take(1).ifBlank { "ק" }, color = Color.White, fontWeight = FontWeight.Bold, fontSize = (sizeDp / 2.2).sp)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EntryRow(e: LogEntry, onClick: () -> Unit, onDelete: () -> Unit) {
    var ask by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = { ask = true }).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PtsCircle(if (e.zero) 0 else e.points, 32)
        HGap(10)
        Column(Modifier.weight(1f)) {
            Text(e.name + if (e.approx) " ·~" else "", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            Sub(e.amountLabel + if (e.choicesLabel.isNotBlank() && e.choicesLabel != "QUICK") " · " + e.choicesLabel else "")
        }
    }
    if (ask) AlertDialog(
        onDismissRequest = { ask = false },
        title = { Text(e.name) },
        text = { Text("למחוק את הפריט?") },
        confirmButton = { TextButton(onClick = { ask = false; onDelete() }) { Text("מחק") } },
        dismissButton = { TextButton(onClick = { ask = false }) { Text("ביטול") } }
    )
}

@Composable
fun SleepDialog(cur: Int?, onDismiss: () -> Unit, onSave: (Int?) -> Unit) {
    var h by remember { mutableStateOf(cur?.let { (it / 60).toString() } ?: "") }
    var m by remember { mutableStateOf(cur?.let { (it % 60).toString() } ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("כמה ישנת?", fontWeight = FontWeight.ExtraBold) },
        text = {
            Row {
                NumField("שעות", h, { h = it.filter { c -> c.isDigit() } }, Modifier.weight(1f)); HGap()
                NumField("דקות", m, { m = it.filter { c -> c.isDigit() } }, Modifier.weight(1f))
            }
        },
        confirmButton = { TextButton(onClick = { onSave((h.toIntOrNull() ?: 0) * 60 + (m.toIntOrNull() ?: 0)) }) { Text("שמור") } },
        dismissButton = { Row { if (cur != null) TextButton(onClick = { onSave(null) }) { Text("מחק") }; TextButton(onClick = onDismiss) { Text("ביטול") } } }
    )
}

@Composable
fun StepsDialog(current: Int, onDismiss: () -> Unit, manual: Boolean = false, onSave: (Int) -> Unit) {
    var v by remember { mutableStateOf(if (current > 0) current.toString() else "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("צעדים") },
        text = {
            Column {
                NumField("צעדים", v, { v = it.filter { c -> c.isDigit() } })
                Sub("מספר שתקליד כאן גובר על השעון ועל החציון של שבת.")
            }
        },
        confirmButton = { TextButton(onClick = { onSave(v.toIntOrNull() ?: 0) }) { Text("שמור") } },
        dismissButton = {
            Row {
                if (manual) TextButton(onClick = { onSave(-1) }) { Text("חזרה לאוטומטי") }
                TextButton(onClick = onDismiss) { Text("ביטול") }
            }
        }
    )
}

/** WW "Track activity" sheet: kind, intensity, duration, the points, one big button. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ActivityDialog(kg: Double, onDismiss: () -> Unit, onSave: (String, Int, Int) -> Unit) {
    var type by remember { mutableStateOf("WALK") }
    var intensity by remember { mutableStateOf(1) }
    var min by remember { mutableStateOf("30") }
    val pts = Points.activityPoints(type, intensity, min.toIntOrNull() ?: 0, kg)
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color.White) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 24.dp)) {
            Text("תיעוד פעילות", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
            Gap(12)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(Points.type(type).name, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Teal)
                    Sub("עצימות " + Points.INTENSITY[intensity])
                }
                Box(Modifier.size(40.dp).clip(CircleShape).border(2.dp, Ink, CircleShape), contentAlignment = Alignment.Center) {
                    Text(pts.toString(), fontWeight = FontWeight.ExtraBold, color = Ink)
                }
            }
            Gap(10)
            androidx.compose.foundation.layout.FlowRow {
                for (tp in Points.TYPES) Chip(tp.name, type == tp.code) { type = tp.code }
            }
            Gap(8)
            Row {
                Points.INTENSITY.forEachIndexed { i, n ->
                    Box(
                        Modifier.weight(1f).padding(3.dp).clip(RoundedCornerShape(12.dp)).background(if (intensity == i) Sky else Color.White)
                            .border(1.5.dp, if (intensity == i) Teal else Line, RoundedCornerShape(12.dp)).clickable { intensity = i }.padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) { Text(n, fontWeight = FontWeight.Bold, color = if (intensity == i) Teal else Ink) }
                }
            }
            Gap(8)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).border(1.dp, Line, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("משך", Modifier.weight(1f), fontWeight = FontWeight.Bold, color = Ink)
                OutlinedTextField(min, { min = it.filter { c -> c.isDigit() } }, Modifier.width(110.dp), singleLine = true,
                    suffix = { Text("דקות", fontSize = 12.sp) },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
            }
            Gap(18)
            Button(
                onClick = { onSave(type, intensity, min.toIntOrNull() ?: 0) }, Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(50), contentPadding = PaddingValues(vertical = 14.dp)
            ) { Text("תעד פעילות", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp) }
        }
    }
}

@Composable
fun SaveMealDialog(def: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(def + " רגיל") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("שמירת ארוחה") },
        text = { OutlinedTextField(name, { name = it }, label = { Text("שם") }, singleLine = true) },
        confirmButton = { TextButton(onClick = { onSave(name) }) { Text("שמור") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("ביטול") } }
    )
}

@Composable
fun WeeklySummary(repo: Repo, today: Long) {
    var text by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(today) {
        val ws = repo.dao.weights()
        val cur = ws.lastOrNull()
        val prev = ws.dropLast(1).lastOrNull { it.day <= today - 5 }
        val from = today - 6
        val logs = repo.dao.logsRange(from, today)
        val doc = repo.documentedDays().count { it in from..today }
        val days = logs.map { it.day }.distinct().size.coerceAtLeast(1)
        val prot = logs.sumOf { it.protein } / days
        val zeroCount = logs.count { it.zero }
        val l = mutableListOf<String>()
        if (cur != null && prev != null) {
            val diff = cur.kg - prev.kg
            l += if (diff <= 0) "ירדת ${fmt1(-diff)} ק\"ג מהשקילה הקודמת" else "עלית ${fmt1(diff)} ק\"ג. זה קורה, המגמה היא מה שקובע."
        }
        l += "$doc מתוך 7 ימים מתועדים"
        l += "חלבון בממוצע: ${prot.toInt()} גרם ליום"
        l += "פריטים של 0 נקודות השבוע: $zeroCount"
        text = l
    }
    Title("סיכום השבוע")
    Gap(4)
    for (s in text) Text("• $s", fontSize = 14.sp)
}

/** Weigh-in for any day (today or earlier). The budget follows from that day on. */
@Composable
fun WeighDialog(repo: Repo, day: Long, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    var d by remember { mutableStateOf(day) }
    var kg by remember { mutableStateOf("") }
    var existing by remember { mutableStateOf<Weight?>(null) }
    LaunchedEffect(d) {
        existing = repo.dao.weights().firstOrNull { it.day == d }
        kg = existing?.let { fmt1(if (com.elizaidoff.kal.logic.Plan.pounds(ctx)) it.kg * com.elizaidoff.kal.logic.Plan.LB else it.kg) } ?: ""
    }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("שקילה") },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { d -= 1 }) { Icon(Icons.Filled.ChevronRight, "יום קודם") }
                    Text(Days.label(d), Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
                    IconButton(onClick = { if (d < Days.today()) d += 1 }, enabled = d < Days.today()) { Icon(Icons.Filled.ChevronLeft, "יום הבא") }
                }
                NumField("משקל (ק\"ג או פאונד)", kg, { kg = it })
                Sub("התקציב מתעדכן מהיום הזה והלאה.")
            }
        },
        confirmButton = {
            TextButton(onClick = {
                scope.launch {
                    val last = repo.dao.weights().lastOrNull { it.day <= d }?.kg ?: repo.profile().startWeightKg
                    val v = com.elizaidoff.kal.logic.Plan.parse(kg, last) ?: return@launch
                    repo.saveWeight(d, v, null); onDone()
                }
            }) { Text("שמור") }
        },
        dismissButton = {
            Row {
                existing?.let { w -> TextButton(onClick = { scope.launch { repo.deleteWeight(w); onDone() } }) { Text("מחק") } }
                TextButton(onClick = onDone) { Text("ביטול") }
            }
        }
    )
}
