package com.elizaidoff.kal.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import com.elizaidoff.kal.ai.AiSettings
import com.elizaidoff.kal.data.Food
import com.elizaidoff.kal.data.Profile
import com.elizaidoff.kal.data.SavedMeal
import com.elizaidoff.kal.data.Weight
import com.elizaidoff.kal.logic.Days
import com.elizaidoff.kal.logic.Points
import com.elizaidoff.kal.logic.Repo
import com.elizaidoff.kal.sys.Backup
import com.elizaidoff.kal.sys.Images
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

private val colorHelp = mapOf(
    "W" to "WW היום: התוכנית הנוכחית של WW. תקציב לפי חילוף החומרים שלך, 28 שבועיות, ורשימת 0 של 2025 (ירקות, פירות, ביצים, עוף, דגים, בשר רזה, קטניות, תפוחי אדמה, שיבולת שועל ועוד).",
    "G" to "ירוק: הכי הרבה נקודות ביום, ורק פירות וירקות הם 0. מתאים למי שאוהב לספור הכל.",
    "B" to "כחול: אמצע. 0 נקודות גם לביצים, חזה עוף והודו, דגים, קטניות, יוגורט 0% ועוד.",
    "P" to "סגול: הכי מעט נקודות, אבל גם תפוחי אדמה, אורז מלא, שיבולת שועל ודגנים מלאים הם 0.",
    "T" to "תכלת: אין מזונות חינם. התקציב לפי הגוף שלך וקצב הירידה שתבחר."
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileFields(
    name: String, onName: (String) -> Unit,
    male: Boolean, onMale: (Boolean) -> Unit,
    birth: String, onBirth: (String) -> Unit,
    height: String, onHeight: (String) -> Unit,
    goal: String, onGoal: (String) -> Unit,
) {
    OutlinedTextField(name, onName, Modifier.fillMaxWidth(), label = { Text("שם") }, singleLine = true)
    Gap()
    Row { Chip("גבר", male) { onMale(true) }; Chip("אישה", !male) { onMale(false) } }
    Gap()
    Row {
        NumField("שנת לידה", birth, onBirth, Modifier.weight(1f)); HGap()
        NumField("גובה (ס\"מ)", height, onHeight, Modifier.weight(1f)); HGap()
        NumField("משקל יעד", goal, onGoal, Modifier.weight(1f))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayPicker(title: String, sel: Int, onSel: (Int) -> Unit) {
    Sub(title)
    FlowRow { for (d in listOf(7, 1, 2, 3, 4, 5)) Chip(Days.dayName(d), sel == d) { onSel(d) } }
}

@Composable
private fun PhotoPicker(photo: String?, onPhoto: (String) -> Unit) {
    val ctx = LocalContext.current
    var src by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val f = copyToCache(ctx, uri)
            val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(f.absolutePath, o)
            var sample = 1
            while (maxOf(o.outWidth, o.outHeight) / sample > 2000) sample *= 2
            src = android.graphics.BitmapFactory.decodeFile(f.absolutePath, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
        }
    }
    OutlinedButton(onClick = { pick.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
        Text(if (photo != null) "החלפת תמונה" else "תמונת פרופיל")
    }
    val b = src
    if (b != null) CropDialog(b, { src = null }) { out ->
        val name = "me_" + System.currentTimeMillis() + ".jpg"
        Images.file(ctx, name).outputStream().use { out.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }
        src = null
        onPhoto(name)
    }
}

/** Move and zoom the picture inside the circle, then save a square crop. */
@Composable
fun CropDialog(bmp: android.graphics.Bitmap, onDismiss: () -> Unit, onDone: (android.graphics.Bitmap) -> Unit) {
    var scale by remember { mutableStateOf(1f) }
    var off by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var boxPx by remember { mutableStateOf(1f) }
    val img = remember(bmp) { bmp.asImageBitmap() }
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        androidx.compose.material3.Card(shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("הזז והגדל עם שתי אצבעות", fontWeight = FontWeight.Bold)
                Gap()
                androidx.compose.foundation.layout.Box(
                    Modifier.size(280.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                        .background(androidx.compose.ui.graphics.Color.Black)
                        .onSizeChanged { boxPx = it.width.toFloat() }
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(1f, 8f)
                                off += pan
                            }
                        }
                ) {
                    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                        val base = maxOf(size.width / bmp.width, size.height / bmp.height)
                        val k = base * scale
                        val w = bmp.width * k; val h = bmp.height * k
                        val tl = androidx.compose.ui.geometry.Offset(size.width / 2 - w / 2 + off.x, size.height / 2 - h / 2 + off.y)
                        drawImage(img, dstOffset = androidx.compose.ui.unit.IntOffset(tl.x.toInt(), tl.y.toInt()),
                            dstSize = androidx.compose.ui.unit.IntSize(w.toInt(), h.toInt()))
                        // dim outside the circle
                        val path = androidx.compose.ui.graphics.Path().apply {
                            addRect(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height))
                            addOval(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height))
                            fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
                        }
                        drawPath(path, androidx.compose.ui.graphics.Color(0x99000000))
                    }
                }
                Gap()
                Row {
                    TextButton(onClick = onDismiss) { Text("ביטול") }
                    Button(onClick = {
                        val out = 512
                        val r = out / boxPx
                        val base = maxOf(boxPx / bmp.width, boxPx / bmp.height)
                        val k = base * scale
                        val tlx = boxPx / 2 - bmp.width * k / 2 + off.x
                        val tly = boxPx / 2 - bmp.height * k / 2 + off.y
                        val res = android.graphics.Bitmap.createBitmap(out, out, android.graphics.Bitmap.Config.ARGB_8888)
                        val c = android.graphics.Canvas(res)
                        c.drawColor(android.graphics.Color.WHITE)
                        val m = android.graphics.Matrix().apply { postScale(k * r, k * r); postTranslate(tlx * r, tly * r) }
                        c.drawBitmap(bmp, m, android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
                        onDone(res)
                    }) { Text("שמור") }
                }
            }
        }
    }
}


// ============================ ONBOARDING ============================
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Onboarding(repo: Repo) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val ai = remember { AiSettings(ctx) }
    var step by remember { mutableIntStateOf(0) }
    var name by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf<String?>(null) }
    var male by remember { mutableStateOf(true) }
    var birth by remember { mutableStateOf("2003") }
    var height by remember { mutableStateOf("175") }
    var weight by remember { mutableStateOf("") }
    var goal by remember { mutableStateOf("80") }
    var color by remember { mutableStateOf("W") }
    var weighDay by remember { mutableIntStateOf(4) }
    var weekStart by remember { mutableIntStateOf(7) }
    var key by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
        Text("קל", fontSize = 56.sp, fontWeight = FontWeight.Black, color = Teal)
        Gap(20)
        when (step) {
            0 -> {
                Title("מי אתה?")
                Gap()
                ProfileFields(name, { name = it }, male, { male = it }, birth, { birth = it }, height, { height = it }, goal, { goal = it })
                NumField("משקל היום (ק\"ג)", weight, { weight = it }, Modifier.fillMaxWidth())
                Gap()
                PhotoPicker(photo) { photo = it }
            }
            1 -> {
                Title("איזה צבע?")
                Sub("הצבע קובע את האיזון בין כמות הנקודות לבין מה שחופשי (0). אפשר להחליף בכל יום בהגדרות.")
                Gap()
                val kg = num(weight) ?: 90.0
                for (c in listOf("W", "G", "B", "P", "T")) {
                    val age = LocalDate.now().year - (birth.toIntOrNull() ?: 2003)
                    val b = if (c == "W") Points.Budget(Points.wwDaily(male, age, num(height) ?: 175.0, kg, 0.0), 28) else if (c == "T") Points.Budget(com.elizaidoff.kal.logic.Plan.tcheletDaily(male, LocalDate.now().year - (birth.toIntOrNull() ?: 2003), num(height) ?: 175.0, kg, kg * 0.0075), 35) else Points.budget(male, LocalDate.now().year - (birth.toIntOrNull() ?: 2003), num(height) ?: 175.0, kg, c)
                    SectionCardSelectable(color == c, { color = c }) {
                        Text(Points.colorName(c) + " · ${b.daily} ביום + ${b.weekly} לשבוע", fontWeight = FontWeight.Bold)
                        Sub(colorHelp[c]!!)
                    }
                }
            }
            2 -> {
                Title("ימים")
                Gap()
                DayPicker("יום שקילה", weighDay) { weighDay = it }
                Gap()
                DayPicker("יום תחילת השבוע (הבנק מתאפס)", weekStart) { weekStart = it }
                Gap()
            }
            3 -> {
                Title("מפתח Gemini")
                Sub("בשביל צילום תווית, זיהוי אריזה והצ'אט. נשמר רק בטלפון. אפשר גם לדלג ולהוסיף אחר כך בהגדרות.")
                Gap()
                OutlinedTextField(key, { key = it.trim() }, Modifier.fillMaxWidth(), label = { Text("API key") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation())
                TextButton(onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey"))) }) { Text("איפה משיגים מפתח?") }
            }
        }
        Gap(24)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (step > 0) TextButton(onClick = { step = if (step == 2) 0 else step - 1 }) { Text("חזרה") }
            HGap()
            val ok0 = num(weight) != null && num(height) != null && birth.toIntOrNull() != null && num(goal) != null
            Button(enabled = step != 0 || ok0, onClick = {
                if (step < 3) { step = if (step == 0) 2 else step + 1; return@Button }
                scope.launch {
                    if (key.isNotBlank()) ai.geminiKey = key
                    val today = Days.today()
                    val kg = num(weight)!!
                    repo.dao.saveProfile(
                        Profile(
                            name = name.trim(), photoFile = photo, male = male, birthYear = birth.toInt(), heightCm = num(height)!!,
                            startWeightKg = kg, goalWeightKg = num(goal)!!, color = color, weighDay = weighDay, weekStartDay = weekStart,
                            onboarded = true, createdDay = today
                        )
                    )
                    repo.dao.saveWeight(Weight(today, kg))
                    repo.changed()
                }
            }) { Text(if (step < 3) "המשך" else "מתחילים") }
        }
    }
}

@Composable
private fun SectionCardSelectable(sel: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    androidx.compose.material3.Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = if (sel) TealLight.copy(alpha = 0.25f) else androidx.compose.material3.MaterialTheme.colorScheme.surface),
        border = if (sel) androidx.compose.foundation.BorderStroke(2.dp, Teal) else null
    ) { Column(Modifier.padding(14.dp)) { content() } }
}

// ============================ SETTINGS ============================
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(repo: Repo, nav: Nav) {
    val ctx = LocalContext.current
    val act = ctx as FragmentActivity
    val scope = rememberCoroutineScope()
    val ai = remember { AiSettings(ctx) }
    val t = tick()
    var p by remember { mutableStateOf<Profile?>(null) }
    var daily by remember { mutableStateOf("") }
    LaunchedEffect(t) { p = repo.profile(); val r = repo.rule(Days.today()); daily = "${r.dailyPoints} ביום + ${r.weeklyPoints} לשבוע (${Points.colorName(r.color)})" }
    val pr = p ?: return

    var name by remember(pr.name) { mutableStateOf(pr.name) }
    var male by remember(pr.male) { mutableStateOf(pr.male) }
    var birth by remember(pr.birthYear) { mutableStateOf(pr.birthYear.toString()) }
    var height by remember(pr.heightCm) { mutableStateOf(fmt1(pr.heightCm)) }
    var goal by remember(pr.goalWeightKg) { mutableStateOf(fmt1(pr.goalWeightKg)) }
    var gk by remember { mutableStateOf(ai.geminiKey) }
    var gm by remember { mutableStateOf(ai.geminiModel) }
    var ok by remember { mutableStateOf(ai.openaiKey) }
    var ob by remember { mutableStateOf(ai.openaiBase) }
    var om by remember { mutableStateOf(ai.openaiModel) }
    var paceMode by remember { mutableStateOf(com.elizaidoff.kal.logic.Plan.mode(ctx)) }
    var wwMode by remember { mutableStateOf(com.elizaidoff.kal.logic.Plan.wwMode(ctx)) }
    var fixedKg by remember { mutableStateOf(com.elizaidoff.kal.logic.Plan.fixedKg(ctx)) }
    var pounds by remember { mutableStateOf(com.elizaidoff.kal.logic.Plan.pounds(ctx)) }
    var quickOn by remember { mutableStateOf(com.elizaidoff.kal.logic.Plan.quickOn(ctx)) }
    fun bumpPlan() { repo.changed() }
    var lu by remember { mutableStateOf(Auth.user(ctx)) }
    var lp by remember { mutableStateOf("") }
    var lastBackup by remember { mutableStateOf(Backup.prefs(ctx).getLong("last", 0)) }

    fun save(f: (Profile) -> Profile) = scope.launch { repo.dao.saveProfile(f(repo.profile())); repo.changed() }

    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            Backup.prefs(ctx).edit().putString("folder", uri.toString()).apply()
            scope.launch { val r = withContext(Dispatchers.IO) { Backup.auto(ctx) }; lastBackup = Backup.prefs(ctx).getLong("last", 0); toast(ctx, if (r) "גיבוי נשמר בתיקייה" else "הגיבוי נכשל") }
        }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            withContext(Dispatchers.IO) { val j = Backup.toJson(ctx); ctx.contentResolver.openOutputStream(uri)?.use { it.write(j.toByteArray()) } }
            toast(ctx, "יוצא")
        }
    }
    var importUri by remember { mutableStateOf<Uri?>(null) }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> importUri = uri }

    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar("הגדרות", nav)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            SectionCard {
                Title("פרופיל")
                Gap()
                ProfileFields(name, { name = it }, male, { male = it }, birth, { birth = it }, height, { height = it }, goal, { goal = it })
                Gap()
                Row {
                    PhotoPicker(pr.photoFile) { f -> save { it.copy(photoFile = f) } }
                    HGap()
                    Button(onClick = {
                        save { it.copy(name = name.trim(), male = male, birthYear = birth.toIntOrNull() ?: it.birthYear,
                            heightCm = num(height) ?: it.heightCm, goalWeightKg = num(goal) ?: it.goalWeightKg) }
                        toast(ctx, "נשמר")
                    }) { Text("שמור") }
                }
            }
            SectionCard {
                Title("התוכנית")
                Sub("עכשיו: $daily")
                Gap()
                Sub("כמו WW היום: התקציב לפי חילוף החומרים שלך ומתעדכן לבד עם כל שקילה, ורשימת 0 של 2025.")
                Gap(8)
                Text("מצב", fontWeight = FontWeight.ExtraBold, color = Ink)
                for ((m, desc) in listOf(
                    "LOSE" to "ירידה במשקל בקצב יציב, עם 28 נקודות שבועיות",
                    "MAINTAIN" to "שמירה על המשקל: 6 נקודות נוספות ביום",
                    "ALLIN" to "ממוקד ומואץ: בלי נקודות שבועיות"
                )) {
                    val on = wwMode == m
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(16.dp)).background(if (on) Sky else Color.White)
                            .border(1.5.dp, if (on) Teal else Line, RoundedCornerShape(16.dp))
                            .clickable { com.elizaidoff.kal.logic.Plan.setWwMode(ctx, m); wwMode = m; repo.changed() }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(com.elizaidoff.kal.logic.Plan.modeName(m), fontWeight = FontWeight.ExtraBold, color = Ink)
                            Text(desc, fontSize = 12.sp, color = Soft)
                        }
                        Box(Modifier.size(20.dp).clip(CircleShape).border(2.dp, Teal, CircleShape), contentAlignment = Alignment.Center) {
                            if (on) Box(Modifier.size(10.dp).clip(CircleShape).background(Teal))
                        }
                    }
                }
                Gap()
                DayPicker("יום שקילה", pr.weighDay) { d -> save { it.copy(weighDay = d) } }
                Gap()
                DayPicker("תחילת שבוע" + (pr.pendingWeekStartDay?.let { " · ישתנה ל" + Days.dayName(it) + " מהשבוע הבא" } ?: ""), pr.pendingWeekStartDay ?: pr.weekStartDay) { d ->
                    save { it.copy(pendingWeekStartDay = if (d == it.weekStartDay) null else d) }
                }
            }
            SectionCard {
                Title("תצוגה")
                RowSB { Text("משקל בפאונד", Modifier.weight(1f)); Switch(pounds, { v -> com.elizaidoff.kal.logic.Plan.setPounds(ctx, v); pounds = v; repo.changed() }) }
                RowSB { Text("מסך פעולות מהירות בכניסה", Modifier.weight(1f)); Switch(quickOn, { v -> com.elizaidoff.kal.logic.Plan.setQuick(ctx, v); quickOn = v }) }
            }
            SectionCard {
                Title("תזכורת")
                RowSB { Text("תזכורת ערב אחת (לא בשבת וחג)"); Switch(pr.remindersOn, { v -> save { it.copy(remindersOn = v) } }) }
                if (pr.remindersOn) Row(verticalAlignment = Alignment.CenterVertically) {
                    Sub("שעה:"); for (h in listOf(19, 20, 21, 22)) Chip("$h:00", pr.reminderHour == h) { save { it.copy(reminderHour = h) } }
                }
            }
            SectionCard {
                Title("כניסה לאפליקציה")
                Sub(if (Auth.hasPassword(ctx)) "שם משתמש: " + Auth.user(ctx) else "עדיין לא הוגדרו שם משתמש וסיסמה")
                OutlinedTextField(lu, { lu = it }, Modifier.fillMaxWidth(), label = { Text("שם משתמש") }, singleLine = true)
                OutlinedTextField(lp, { lp = it }, Modifier.fillMaxWidth(), label = { Text("סיסמה חדשה") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                Row {
                    Button(onClick = {
                        if (lu.isBlank() || lp.length < 4) toast(ctx, "שם משתמש וסיסמה של 4 תווים לפחות")
                        else { Auth.set(ctx, lu, lp); lp = ""; toast(ctx, "נשמר") }
                    }) { Text("שמור") }
                }
                Gap()
                RowSB {
                    Text("לבקש כניסה בפתיחה", Modifier.weight(1f))
                    Switch(pr.appLock, { v -> authenticate(act, if (v) "הפעלת כניסה" else "ביטול כניסה", { save { it.copy(appLock = v) } }) })
                }
            }
            SectionCard {
                Title("בינה מלאכותית")
                OutlinedTextField(gk, { gk = it.trim() }, Modifier.fillMaxWidth(), label = { Text("מפתח Gemini") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                OutlinedTextField(gm, { gm = it }, Modifier.fillMaxWidth(), label = { Text("מודל Gemini") }, singleLine = true)
                OutlinedTextField(ok, { ok = it.trim() }, Modifier.fillMaxWidth(), label = { Text("מפתח גיבוי (לא חובה)") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                OutlinedTextField(ob, { ob = it }, Modifier.fillMaxWidth(), label = { Text("כתובת שרת גיבוי") }, singleLine = true)
                OutlinedTextField(om, { om = it }, Modifier.fillMaxWidth(), label = { Text("מודל גיבוי") }, singleLine = true)
                Gap()
                Button(onClick = { ai.geminiKey = gk; ai.geminiModel = gm; ai.openaiKey = ok; ai.openaiBase = ob; ai.openaiModel = om; toast(ctx, "נשמר") }) { Text("שמור") }
            }
            SectionCard {
                Title("גיבוי")
                Sub(if (lastBackup > 0) "גיבוי אחרון: " + java.text.SimpleDateFormat("dd/MM HH:mm").format(java.util.Date(lastBackup)) else "עדיין לא נשמר גיבוי לתיקייה")
                FlowRow {
                    Chip("בחר תיקייה", false) { folder.launch(null) }
                    Chip("גבה עכשיו", false) { scope.launch { val r = withContext(Dispatchers.IO) { Backup.auto(ctx) }; lastBackup = Backup.prefs(ctx).getLong("last", 0); toast(ctx, if (r) "נשמר" else "קודם בחר תיקייה") } }
                    Chip("ייצוא לקובץ", false) { export.launch("kal-backup-" + LocalDate.now() + ".json") }
                    Chip("שחזור מקובץ", false) { import.launch(arrayOf("application/json", "*/*")) }
                }
            }
            SectionCard {
                Title("עוד")
                FlowRow {
                    Chip("המאכלים שלי", false) { nav.go(Scr.Foods) }
                    Chip("ארוחות שמורות", false) { nav.go(Scr.Meals) }
                }
            }
            Gap(24)
        }
    }
    val iu = importUri
    if (iu != null) androidx.compose.material3.AlertDialog(
        onDismissRequest = { importUri = null },
        title = { Text("שחזור") },
        text = { Text("השחזור מחליף את כל הנתונים הנוכחיים בנתונים מהקובץ. להמשיך?") },
        confirmButton = {
            TextButton(onClick = {
                importUri = null
                scope.launch {
                    try {
                        val txt = withContext(Dispatchers.IO) { ctx.contentResolver.openInputStream(iu)!!.bufferedReader().readText() }
                        Backup.fromJson(ctx, txt); repo.changed(); toast(ctx, "שוחזר")
                    } catch (e: Exception) { toast(ctx, "הקובץ לא תקין") }
                }
            }) { Text("שחזר") }
        },
        dismissButton = { TextButton(onClick = { importUri = null }) { Text("ביטול") } }
    )
}

// ============================ FOODS ============================
@Composable
fun FoodsScreen(repo: Repo, nav: Nav) {
    val t = tick()
    var q by remember { mutableStateOf("") }
    var foods by remember { mutableStateOf<List<Food>>(emptyList()) }
    LaunchedEffect(t, q) { foods = if (q.isBlank()) repo.ranked(null).all else repo.search(q, null) }
    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar("המאכלים שלי", nav) {
            TextButton(onClick = { nav.go(Scr.Meals) }) { Text("ארוחות") }
            TextButton(onClick = { nav.go(Scr.Edit(null, null, null)) }) { Text("+ חדש") }
        }
        OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), placeholder = { Text("חיפוש") }, singleLine = true)
        LazyColumn(Modifier.weight(1f)) {
            items(foods, key = { it.id }) { f ->
                FoodRow(f, null, { nav.go(Scr.Edit(f.id, null, null)) }, { nav.go(Scr.Log(f.id, Days.today(), Repo.mealForNow())) })
            }
        }
    }
}

// ============================ MEALS ============================
@Composable
fun MealsScreen(repo: Repo, nav: Nav) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val t = tick()
    var meals by remember { mutableStateOf<List<Pair<SavedMeal, String>>>(emptyList()) }
    LaunchedEffect(t) {
        meals = repo.dao.meals().map { m -> m to repo.dao.mealItems(m.id).joinToString(", ") { it.name } }
    }
    Column(Modifier.fillMaxSize()) {
        TopBar("ארוחות שמורות", nav)
        LazyColumn {
            items(meals, key = { it.first.id }) { (m, items) ->
                SectionCard {
                    RowSB {
                        Column(Modifier.weight(1f)) {
                            Text(m.name, fontWeight = FontWeight.Bold)
                            Sub(items)
                        }
                        TextButton(onClick = {
                            scope.launch { repo.logSavedMeal(m.id, Days.today(), if (m.isShabbat) null else Repo.mealForNow(), m.isShabbat); toast(ctx, "נרשם להיום"); nav.home() }
                        }) { Text("תעד היום") }
                        IconButton(onClick = { scope.launch { repo.dao.deleteMealItems(m.id); repo.dao.deleteMeal(m.id); repo.changed() } }) { Icon(Icons.Filled.Delete, "מחק") }
                    }
                }
            }
        }
    }
}
