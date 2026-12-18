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

/** Glasses of water per day (kept on the phone only). */
object Water {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("water", Context.MODE_PRIVATE)
    fun get(ctx: Context, d: Long) = sp(ctx).getInt("d$d", 0)
    fun set(ctx: Context, d: Long, v: Int) = sp(ctx).edit().putInt("d$d", maxOf(0, v)).apply()
}

// =============================== MY DAY ===============================
@Composable
fun HomeScreen(repo: Repo, nav: Nav) {
    val t = tick()
    val today = Days.today()
    var profile by remember { mutableStateOf<Profile?>(null) }
    var week by remember { mutableStateOf<WeekCalc?>(null) }
    var streak by remember { mutableIntStateOf(0) }
    var showWeek by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    var headerPx by remember { mutableIntStateOf(1) }
    LaunchedEffect(t, nav.day) { profile = repo.profile(); week = repo.week(nav.day); streak = repo.streak() }
    val p = profile ?: return
    val w = week ?: return
    val lastAllowed = Days.weekStart(today, p.weekStartDay) + 6

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
            // ---------- compact navy header (scrolls away with the content)
            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
                    .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Navy, HeaderDeep)))
                    .padding(bottom = 16.dp)
                    .onSizeChanged { headerPx = it.height }
            ) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.clip(CircleShape).clickable { nav.go(Scr.Settings) }) { Avatar(p, 34) }
                    Row(
                        Modifier.weight(1f).clickable { showWeek = !showWeek }.padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(dateTitle(nav.day), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Icon(if (showWeek) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, "בחירת יום", tint = Color.White)
                    }
                    Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) { Ic(Icons.Outlined.LocalFireDepartment, Color.White, 18); Text(streak.toString(), color = Color.White, fontSize = 15.sp) }
                }
                if (showWeek) WeekStrip(w, nav.day, today, lastAllowed) { nav.day = it; showWeek = false }
                Gap(4)
                Segmented(listOf("אוכל", "משקל", "פעילות"), nav.tab) { nav.tab = it }
                if (nav.tab == 0) {
                    Gap(10)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                        BigStat(w.bankLeft.toString(), "שבועיים", Modifier.weight(1f))
                        Ring(w.todayLeft, w.daily, 116.dp, 9.dp, color = Color.White, track = Color(0x33FFFFFF)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(w.todayLeft.toString(), fontSize = 40.sp, fontWeight = FontWeight.Black, color = Color.White)
                                Text("נשארו", color = Color.White, fontSize = 12.sp)
                            }
                        }
                        BigStat(w.todayUsed.toString(), "נוצלו", Modifier.weight(1f))
                    }
                    Gap(8)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Ic(Icons.Outlined.LocalFireDepartment, Color.White, 16); HGap(4)
                        Text(if (streak > 0) "רצף של $streak ימים" else "תעד ארוחה כדי להתחיל רצף", color = Color(0xE6FFFFFF), fontSize = 13.sp)
                    }
                }
            }
            when (nav.tab) {
                0 -> FoodTab(repo, nav, w)
                1 -> WeightTab(repo, p)
                else -> ActivityTab(repo, nav, w)
            }
        }
        // thin bar that stays on top once the header has scrolled away
        if (nav.tab == 0 && scroll.value > headerPx - 40) {
            Row(
                Modifier.fillMaxWidth().background(HeaderDeep).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(dateTitle(nav.day), color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("נשארו ${w.todayLeft} · שבועיים ${w.bankLeft}", color = Color.White)
            }
        }
    }
}

@Composable
private fun BigStat(v: String, label: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(v, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Color(0xCCFFFFFF), fontSize = 13.sp)
    }
}

@Composable
fun Segmented(items: List<String>, sel: Int, onSel: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 40.dp).clip(RoundedCornerShape(50)).background(Color(0x33FFFFFF)).padding(3.dp)
    ) {
        items.forEachIndexed { i, s ->
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (i == sel) Color.White else Color.Transparent)
                    .clickable { onSel(i) }.padding(vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) { Text(s, color = if (i == sel) Navy else Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp) }
        }
    }
}

@Composable
private fun WeekStrip(w: WeekCalc, sel: Long, today: Long, lastAllowed: Long, onSel: (Long) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onSel(sel - 7) }, Modifier.size(32.dp)) { Icon(Icons.Filled.ChevronRight, "שבוע קודם", tint = Color(0xAAFFFFFF)) }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceEvenly) {
            for (d in w.weekStart..w.weekStart + 6) {
                val enabled = d <= lastAllowed
                val isSel = d == sel
                Column(
                    Modifier.clip(RoundedCornerShape(12.dp)).clickable(enabled = enabled) { onSel(d) }.padding(horizontal = 2.dp, vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(Days.shortName(d), color = Color(if (enabled) 0xCCFFFFFFL else 0x55FFFFFFL), fontSize = 12.sp)
                    Box(
                        Modifier.size(34.dp).clip(CircleShape)
                            .background(if (isSel) Color.White else Color.Transparent)
                            .border(if (d == today && !isSel) 1.5.dp else 0.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(Days.date(d).dayOfMonth.toString(), color = if (isSel) Navy else Color(if (enabled) 0xFFFFFFFFL else 0x55FFFFFFL), fontWeight = FontWeight.Bold)
                    }
                    Box(Modifier.padding(top = 3.dp).size(5.dp).clip(CircleShape).background(if (d in w.documented) Color.White else Color.Transparent))
                }
            }
        }
        IconButton(onClick = { onSel(minOf(lastAllowed, sel + 7)) }, Modifier.size(32.dp), enabled = sel + 1 <= lastAllowed) {
            Icon(Icons.Filled.ChevronLeft, "שבוע הבא", tint = Color(0xAAFFFFFF))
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
@Composable
private fun FoodTab(repo: Repo, nav: Nav, w: WeekCalc) {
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
    var openMeals by remember(day) { mutableStateOf(setOf<Int>()) }
    LaunchedEffect(t, day) {
        logs = repo.dao.logs(day); dstate = repo.day(day); missed = repo.missedDay()
        yesterdayHas = repo.dao.logs(day - 1).isNotEmpty(); water = Water.get(ctx, day)
    }
    Column(Modifier.fillMaxWidth()) {
        Column {
            // search bar like WW: tap to search, barcode, photo
            Row(
                Modifier.fillMaxWidth().padding(16.dp, 14.dp, 16.dp, 6.dp).clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surface).border(1.dp, Color(0x22000000), RoundedCornerShape(50))
                    .clickable { nav.go(Scr.Add(day, Repo.mealForNow())) }.padding(horizontal = 14.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Search, null, tint = Soft); HGap()
                Text("חיפוש ותיעוד מזון", Modifier.weight(1f), color = Soft)
                IconButton(onClick = { nav.go(Scr.Add(day, Repo.mealForNow(), "SCAN")) }) { Icon(Icons.Filled.QrCodeScanner, "ברקוד", tint = Navy) }
                IconButton(onClick = { nav.go(Scr.Chat(day, Repo.mealForNow())) }) { Icon(Icons.Filled.PhotoCamera, "צילום צלחת", tint = Navy) }
            }
        }
        val md = missed
        if (md != null && askMissed && day == Days.today()) Column {
            SectionCard {
                Text("${Days.label(md)} לא תועד. בערך, ביחס לתקציב:", fontWeight = FontWeight.SemiBold)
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
        }
        if (dstate.estimate != null && logs.isEmpty()) Column {
            SectionCard {
                Text("נרשם בהערכה: " + when (dstate.estimate) { "LESS" -> "פחות מהתקציב"; "MORE" -> "יותר מהתקציב"; else -> "קרוב לתקציב" } + " · ${dstate.estimatePoints} נק׳")
                TextButton(onClick = { scope.launch { repo.setEstimate(day, null) } }) { Text("בטל הערכה") }
            }
        }
        // meals like WW: one row each (icon, name, points, +); tap the row to open or close its items
        for (m in 0..3) {
            val ml = logs.filter { it.meal == m }
            val open = m in openMeals
            Card(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp), shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth().clickable { openMeals = if (open) openMeals - m else openMeals + m }
                        .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Ic(mealIcon(m), Navy, 24); HGap(12)
                    Text(Repo.mealName(m), Modifier.weight(1f), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text("${ml.sumOf { it.points }} נק׳", fontWeight = FontWeight.Bold, color = Soft)
                    HGap(6)
                    Box(
                        Modifier.size(34.dp).clip(CircleShape).background(Sky).clickable { nav.go(Scr.Add(day, m)) },
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Filled.Add, "הוסף ל" + Repo.mealName(m), tint = Teal) }
                }
                if (open) {
                    HorizontalDivider(color = Color(0x14000000))
                    for (e in ml) Box(Modifier.padding(horizontal = 16.dp)) {
                        EntryRow(e, onClick = { e.foodId?.let { nav.go(Scr.Log(it, day, m, e.id)) } }, onDelete = { scope.launch { repo.deleteLog(e) } })
                    }
                    if (ml.isEmpty() && !yesterdayHas) Text("עוד לא תועד", Modifier.padding(16.dp, 10.dp), fontSize = 13.sp, color = Soft)
                    if ((ml.isEmpty() && yesterdayHas) || ml.size >= 2) Row(Modifier.padding(horizontal = 8.dp)) {
                        if (ml.isEmpty() && yesterdayHas) TextButton(onClick = { scope.launch { repo.copyMeal(day - 1, day, m) } }) { Text("כמו אתמול", color = Soft) }
                        if (ml.size >= 2) TextButton(onClick = { saveMealFor = m }) { Text("שמור כארוחה", color = Soft) }
                    }
                }
            }
        }
        Gap(4)
        Column {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ic(Icons.Outlined.WaterDrop, Teal, 26); HGap(10)
                    Column(Modifier.weight(1f)) { Text("מים", fontWeight = FontWeight.Bold, fontSize = 17.sp); Sub("$water כוסות") }
                    OutlinedIconButton(onClick = { water = maxOf(0, water - 1); Water.set(ctx, day, water) }) { Icon(Icons.Filled.Remove, "פחות") }
                    HGap()
                    OutlinedIconButton(onClick = { water += 1; Water.set(ctx, day, water) }) { Icon(Icons.Filled.Add, "עוד") }
                }
            }
        }
        Column {
            Text("ערכים תזונתיים היום", Modifier.padding(20.dp, 10.dp, 20.dp, 4.dp), fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Row(Modifier.padding(horizontal = 12.dp)) {
                Nutrient(Icons.Outlined.EggAlt, "חלבון", "${logs.sumOf { it.protein }.toInt()} ג׳", Modifier.weight(1f))
                Nutrient(Icons.Outlined.LocalFireDepartment, "קלוריות", "${logs.sumOf { it.kcal }.toInt()}", Modifier.weight(1f))
            }
            Row(Modifier.padding(horizontal = 12.dp)) {
                Nutrient(Icons.Outlined.Cookie, "סוכר", "${logs.sumOf { it.sugar }.toInt()} ג׳", Modifier.weight(1f))
                Nutrient(Icons.Outlined.OilBarrel, "שומן רווי", "${logs.sumOf { it.satFat }.toInt()} ג׳", Modifier.weight(1f))
            }
            Gap(20)
        }
    }
    val sm = saveMealFor
    if (sm != null) SaveMealDialog(Repo.mealName(sm), { saveMealFor = null }) { name ->
        scope.launch { repo.saveMealFrom(name, logs.filter { it.meal == sm }, false); toast(ctx, "נשמר") }
        saveMealFor = null
    }
}

@Composable
private fun Nutrient(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, v: String, modifier: Modifier) {
    Card(modifier.padding(4.dp), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(14.dp)) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(Sky), contentAlignment = Alignment.Center) { Ic(icon, Teal, 20) }
            Gap(6); Text(label, fontSize = 12.sp, color = Soft); Text(v, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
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
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BigDark("+${w.activityByDay[day] ?: 0}", "נקודות", Modifier.weight(1f))
                BigDark(minutes.toString(), "דקות", Modifier.weight(1f))
                BigDark(if (steps >= 1000) fmt1(steps / 1000.0) + "K" else steps.toString(), "צעדים", Modifier.weight(1f))
            }
            Gap(10)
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
    if (actDialog) ActivityDialog({ actDialog = false }) { type, intensity, min -> scope.launch { repo.addActivity(day, type, min, "", intensity) }; actDialog = false }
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
        Column(Modifier.weight(1f)) {
            Text(e.name + if (e.approx) " ·~" else "", fontSize = 15.sp)
            Sub(e.amountLabel + if (e.choicesLabel.isNotBlank()) " · " + e.choicesLabel else "")
        }
        PointsBadge(e.points, e.zero)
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

/** Pick an activity, how hard, and how long. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ActivityDialog(onDismiss: () -> Unit, onSave: (String, Int, Int) -> Unit) {
    var type by remember { mutableStateOf("WALK") }
    var intensity by remember { mutableStateOf(1) }
    var min by remember { mutableStateOf("30") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("הוספת פעילות") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                androidx.compose.foundation.layout.FlowRow {
                    for (tp in Points.TYPES) Chip(tp.name, type == tp.code) { type = tp.code }
                }
                Gap()
                Sub("עצימות")
                Row { Points.INTENSITY.forEachIndexed { i, n -> Chip(n, intensity == i) { intensity = i } } }
                Gap()
                NumField("דקות", min, { min = it.filter { c -> c.isDigit() } })
            }
        },
        confirmButton = { TextButton(onClick = { onSave(type, intensity, min.toIntOrNull() ?: 0) }) { Text("הוסף") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("ביטול") } }
    )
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
