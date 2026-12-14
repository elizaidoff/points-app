package com.elizaidoff.kal.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.elizaidoff.kal.data.Activity
import com.elizaidoff.kal.data.DayState
import com.elizaidoff.kal.data.LogEntry
import com.elizaidoff.kal.data.Profile
import com.elizaidoff.kal.data.SavedMeal
import com.elizaidoff.kal.data.Weight
import com.elizaidoff.kal.logic.Days
import com.elizaidoff.kal.logic.Points
import com.elizaidoff.kal.logic.Repo
import com.elizaidoff.kal.logic.WeekCalc
import com.elizaidoff.kal.sys.Images
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(repo: Repo, nav: Nav) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val t = tick()
    var day by remember { mutableLongStateOf(Days.today()) }
    var profile by remember { mutableStateOf<Profile?>(null) }
    var week by remember { mutableStateOf<WeekCalc?>(null) }
    var logs by remember { mutableStateOf<List<LogEntry>>(emptyList()) }
    var dstate by remember { mutableStateOf(DayState(0)) }
    var acts by remember { mutableStateOf<List<Activity>>(emptyList()) }
    var streak by remember { mutableStateOf(0) }
    var missed by remember { mutableStateOf<Long?>(null) }
    var askMissed by remember { mutableStateOf(true) }
    var shabbatMeal by remember { mutableStateOf<SavedMeal?>(null) }
    var weights by remember { mutableStateOf<List<Weight>>(emptyList()) }
    var yesterdayHas by remember { mutableStateOf(false) }

    LaunchedEffect(t, day) {
        profile = repo.profile()
        week = repo.week(day)
        logs = repo.dao.logs(day)
        dstate = repo.day(day)
        acts = repo.dao.activities(day, day)
        streak = repo.streak()
        missed = repo.missedDay()
        shabbatMeal = repo.dao.meals().firstOrNull { it.isShabbat }
        weights = repo.dao.weights()
        yesterdayHas = repo.dao.logs(day - 1).isNotEmpty()
    }
    val p = profile ?: return
    val w = week ?: return
    val today = Days.today()

    var stepsDialog by remember { mutableStateOf(false) }
    var actDialog by remember { mutableStateOf(false) }
    var weighDialog by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var saveMealFor by remember { mutableStateOf<Int?>(null) }

    LazyColumn(Modifier.fillMaxSize()) {
        // ---- header
        item {
            Row(Modifier.fillMaxWidth().padding(16.dp, 12.dp, 8.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(p, 44)
                HGap(10)
                Column(Modifier.weight(1f)) {
                    Text("שלום" + if (p.name.isNotBlank()) ", " + p.name else "", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Sub(if (streak > 0) "🔥 רצף תיעוד: $streak ימים" else "קל. נקודות, לא קלוריות")
                }
                IconButton(onClick = { nav.go(Scr.Progress) }) { Icon(Icons.Filled.ShowChart, "התקדמות") }
                IconButton(onClick = { nav.go(Scr.Settings) }) { Icon(Icons.Filled.Settings, "הגדרות") }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "עוד") }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text("העתק את כל אתמול להיום") }, onClick = {
                            menu = false; scope.launch { repo.copyDay(day - 1, day); toast(ctx, "הועתק") }
                        })
                        DropdownMenuItem(text = { Text(if (dstate.holiday) "בטל סימון חג" else "היום חג") }, onClick = {
                            menu = false; scope.launch { repo.setHoliday(day, !dstate.holiday) }
                        })
                        DropdownMenuItem(text = { Text("המאכלים שלי") }, onClick = { menu = false; nav.go(Scr.Foods) })
                        DropdownMenuItem(text = { Text("ארוחות שמורות") }, onClick = { menu = false; nav.go(Scr.Meals) })
                        if (Days.isShabbat(day) && logs.isNotEmpty()) DropdownMenuItem(text = { Text("שמור את היום כתבנית שבת") }, onClick = {
                            menu = false; scope.launch { repo.saveMealFrom("שבת רגילה", logs, true); toast(ctx, "נשמר כתבנית שבת") }
                        })
                    }
                }
            }
        }
        // ---- day switcher
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { day -= 1 }) { Icon(Icons.Filled.ChevronRight, "יום קודם") }
                Text(Days.label(day) + if (Days.isShabbat(day)) " · שבת" else if (dstate.holiday) " · חג" else "",
                    Modifier.weight(1f), fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                IconButton(onClick = { if (day < today) day += 1 }, enabled = day < today) { Icon(Icons.Filled.ChevronLeft, "יום הבא") }
            }
        }
        // ---- ring + bank + week strip
        item {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ring(w.todayLeft, w.daily, 150.dp, 14.dp) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(w.todayLeft.toString(), fontSize = 44.sp, fontWeight = FontWeight.Black, color = Teal)
                            Sub("נשארו מתוך ${w.daily}")
                        }
                    }
                    HGap(16)
                    Column(Modifier.weight(1f)) {
                        Sub("הבנק השבועי")
                        Text(w.bankLeft.toString(), fontSize = 30.sp, fontWeight = FontWeight.Bold,
                            color = if (w.bankLeft < 0) Warm else MaterialThemeOnSurface())
                        Sub("מתוך ${w.weekly}" + (w.activityByDay[day]?.takeIf { it > 0 }?.let { " · +$it מפעילות היום" } ?: ""))
                        val over = w.todayUsed - w.daily
                        if (over > 0) { Gap(6); Text("$over ירדו מהבנק. הכל מתועד, וזה מה שמחזיק את השבוע.", fontSize = 13.sp, color = Warm) }
                    }
                }
                Gap(12)
                WeekStrip(w, today)
            }
        }
        // ---- missed day
        val md = missed
        if (md != null && askMissed && day == today) item {
            SectionCard {
                Title("${Days.label(md)} לא תועד")
                Sub("בערך, ביחס לתקציב:")
                Row {
                    Chip("פחות", false) { scope.launch { repo.setEstimate(md, "LESS") } }
                    Chip("קרוב", false) { scope.launch { repo.setEstimate(md, "NEAR") } }
                    Chip("יותר", false) { scope.launch { repo.setEstimate(md, "MORE") } }
                }
                Row {
                    TextButton(onClick = { day = md }) { Text("אתעד בעצמי") }
                    TextButton(onClick = { askMissed = false }) { Text("לא עכשיו") }
                }
            }
        }
        // ---- Shabbat card: on Friday plan tomorrow, on Shabbat (Motzash) log today
        val shabbatTarget: Long? = when {
            Days.dow(today) == 5 && day == today -> today + 1
            Days.isShabbat(today) && day == today && logs.isEmpty() && dstate.estimate == null -> today
            else -> null
        }
        if (shabbatTarget != null) item {
            SectionCard {
                Title(if (shabbatTarget == today) "שבוע טוב! לתעד את השבת?" else "להכניס את השבת מראש?")
                Gap(6)
                val sm = shabbatMeal
                Row {
                    if (sm != null) Chip("שבת רגילה (תבנית)", false) {
                        scope.launch { repo.logSavedMeal(sm.id, shabbatTarget, null, true); toast(ctx, "השבת נרשמה") }
                    }
                    Chip("לספר בצ'אט", false) { nav.go(Scr.Chat(shabbatTarget, 2, true)) }
                }
                Row {
                    Chip("בערך: פחות", false) { scope.launch { repo.setEstimate(shabbatTarget, "LESS") } }
                    Chip("קרוב", false) { scope.launch { repo.setEstimate(shabbatTarget, "NEAR") } }
                    Chip("יותר", false) { scope.launch { repo.setEstimate(shabbatTarget, "MORE") } }
                }
                if (sm == null) Sub("אחרי שבת שתיעדת, אפשר לשמור אותה כתבנית מהתפריט (⋮).")
            }
        }
        // ---- weigh-in
        val isWeighDay = Days.dow(today) == p.weighDay && day == today
        val weighedToday = weights.any { it.day == today }
        if (isWeighDay) item {
            SectionCard {
                if (!weighedToday) {
                    RowSB {
                        Column(Modifier.weight(1f)) { Title("יום שקילה ⚖️"); Sub("בבוקר, אחרי השירותים ולפני אוכל") }
                        Button(onClick = { weighDialog = true }) { Text("הזן משקל") }
                    }
                } else WeeklySummary(repo, today)
            }
        }
        // ---- meals
        if (dstate.estimate != null && logs.isEmpty()) item {
            SectionCard {
                Title("נרשם בהערכה: " + when (dstate.estimate) { "LESS" -> "פחות מהתקציב"; "MORE" -> "יותר מהתקציב"; else -> "קרוב לתקציב" })
                Sub("${dstate.estimatePoints} נקודות")
                TextButton(onClick = { scope.launch { repo.setEstimate(day, null) } }) { Text("בטל הערכה") }
            }
        }
        for (m in 0..3) {
            val ml = logs.filter { it.meal == m }
            item {
                SectionCard {
                    RowSB {
                        Column(Modifier.weight(1f)) {
                            Text(Repo.mealName(m), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            if (ml.isNotEmpty()) Sub("${ml.sumOf { it.points }} נקודות")
                        }
                        if (ml.isEmpty() && yesterdayHas) TextButton(onClick = { scope.launch { repo.copyMeal(day - 1, day, m) } }) { Text("כמו אתמול") }
                        if (ml.size >= 2) TextButton(onClick = { saveMealFor = m }) { Text("שמור") }
                        IconButton(onClick = { nav.go(Scr.Add(day, m)) }) {
                            Box(Modifier.size(34.dp).clip(CircleShape).background(Teal), contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Add, "הוסף", tint = Color.White)
                            }
                        }
                    }
                    for (e in ml) EntryRow(e, onClick = { e.foodId?.let { nav.go(Scr.Log(it, day, m)) } }, onDelete = { scope.launch { repo.deleteLog(e) } })
                }
            }
        }
        // ---- activity
        item {
            SectionCard {
                RowSB {
                    Column(Modifier.weight(1f)) {
                        Text("פעילות", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Sub("${dstate.steps} צעדים · +${w.activityByDay[day] ?: 0} נקודות לבנק")
                    }
                    TextButton(onClick = { stepsDialog = true }) { Text("צעדים") }
                    TextButton(onClick = { actDialog = true }) { Text("+ פעילות") }
                }
                for (a in acts) RowSB {
                    Text("${a.label} · ${a.minutes} דק׳", Modifier.weight(1f))
                    Text("+${a.points}", color = Teal, fontWeight = FontWeight.Bold)
                    IconButton(onClick = { scope.launch { repo.deleteActivity(a) } }) { Icon(Icons.Filled.Delete, "מחק", tint = Soft) }
                }
            }
        }
        // ---- close day
        item {
            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                if (dstate.closed) OutlinedButton(onClick = { scope.launch { repo.closeDay(day, false) } }) { Text("✓ היום סגור · לפתוח מחדש") }
                else Button(onClick = { scope.launch { repo.closeDay(day, true); toast(ctx, "יום מתועד. כל הכבוד.") } }) { Text("סגרתי את היום") }
            }
            Gap(24)
        }
    }

    if (stepsDialog) StepsDialog(dstate.steps, { stepsDialog = false }) { s -> scope.launch { repo.setSteps(day, s) }; stepsDialog = false }
    if (actDialog) ActivityDialog({ actDialog = false }) { type, min, label -> scope.launch { repo.addActivity(day, type, min, label) }; actDialog = false }
    if (weighDialog) WeighDialog(repo, today) { weighDialog = false }
    val sm = saveMealFor
    if (sm != null) SaveMealDialog(Repo.mealName(sm), { saveMealFor = null }) { name ->
        scope.launch { repo.saveMealFrom(name, logs.filter { it.meal == sm }, false); toast(ctx, "נשמר") }
        saveMealFor = null
    }
}

@Composable
private fun MaterialThemeOnSurface() = androidx.compose.material3.MaterialTheme.colorScheme.onSurface

@Composable
fun Avatar(p: Profile, sizeDp: Int) {
    val ctx = LocalContext.current
    val bmp = remember(p.photoFile) { p.photoFile?.let { BitmapFactory.decodeFile(Images.file(ctx, it).absolutePath) } }
    Box(Modifier.size(sizeDp.dp).clip(CircleShape).background(TealLight), contentAlignment = Alignment.Center) {
        if (bmp != null) Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(p.name.take(1).ifBlank { "ק" }, color = Color.White, fontWeight = FontWeight.Bold, fontSize = (sizeDp / 2.2).sp)
    }
}

@Composable
private fun WeekStrip(w: WeekCalc, today: Long) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        for (d in w.weekStart..w.weekStart + 6) {
            val doc = d in w.documented
            val future = d > today
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Sub(Days.shortName(d))
                Box(
                    Modifier.size(26.dp).clip(CircleShape).background(
                        when { future -> Color(0x11000000); doc -> Teal; else -> Color(0x22000000) }
                    ), contentAlignment = Alignment.Center
                ) {
                    if (d == today) Box(Modifier.size(8.dp).clip(CircleShape).background(if (doc) Color.White else Teal))
                }
                val r = w.rolloverByDay[d]
                if (r != null && r > 0) Text("+$r", fontSize = 10.sp, color = Teal) else Text(" ", fontSize = 10.sp)
            }
        }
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
private fun StepsDialog(current: Int, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
    var v by remember { mutableStateOf(if (current > 0) current.toString() else "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("צעדים היום") },
        text = {
            Column {
                Sub("סך הצעדים מהשעון. הליכות שרשמת בנפרד יורדות מהסך, כך שאין כפילות.")
                Gap()
                NumField("צעדים", v, { v = it.filter { c -> c.isDigit() } })
            }
        },
        confirmButton = { TextButton(onClick = { onSave(v.toIntOrNull() ?: 0) }) { Text("שמור") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("ביטול") } }
    )
}

@Composable
private fun ActivityDialog(onDismiss: () -> Unit, onSave: (String, Int, String) -> Unit) {
    var type by remember { mutableStateOf("BRISK") }
    var min by remember { mutableStateOf("60") }
    var label by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("פעילות") },
        text = {
            Column {
                Sub("הליכה רגילה כבר נספרת בצעדים. כדאי לרשום הליכה רק אם הייתה מהירה, או פעילות שאין בה צעדים.")
                Gap()
                Row { for (tp in listOf("WALK", "BRISK")) Chip(Points.activityName(tp), type == tp) { type = tp } }
                Row { for (tp in listOf("LIGHT", "MODERATE", "HARD")) Chip(Points.activityName(tp), type == tp) { type = tp } }
                Gap()
                NumField("דקות", min, { min = it.filter { c -> c.isDigit() } })
                OutlinedTextField(label, { label = it }, label = { Text("שם (לא חובה)") }, singleLine = true)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(type, min.toIntOrNull() ?: 0, label) }) { Text("הוסף") } },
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

@Composable
fun WeighDialog(repo: Repo, day: Long, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var kg by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf<java.io.File?>(null) }
    var pending by remember { mutableStateOf<java.io.File?>(null) }
    val cam = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.TakePicture()) { ok ->
        if (ok) photo = pending
    }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("שקילה") },
        text = {
            Column {
                NumField("משקל בק\"ג", kg, { kg = it })
                Gap()
                OutlinedButton(onClick = { val (f, u) = camFile(ctx); pending = f; cam.launch(u) }) {
                    Text(if (photo != null) "✓ צולמה תמונה פרטית" else "📷 תמונת התקדמות (פרטית, מוצפנת)")
                }
                Sub("התמונה נשמרת מוצפנת בתוך האפליקציה בלבד, ונפתחת רק בטביעת אצבע.")
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val v = num(kg) ?: return@TextButton
                scope.launch {
                    val name = photo?.let { com.elizaidoff.kal.sys.Vault.store(ctx, it) }
                    repo.saveWeight(day, v, name)
                    onDone()
                }
            }) { Text("שמור") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("ביטול") } }
    )
}
