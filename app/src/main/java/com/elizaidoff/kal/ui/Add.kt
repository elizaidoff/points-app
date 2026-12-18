package com.elizaidoff.kal.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.unit.sp
import com.elizaidoff.kal.ai.Ai
import com.elizaidoff.kal.ai.AiException
import com.elizaidoff.kal.ai.AiSettings
import com.elizaidoff.kal.ai.EstimateResult
import com.elizaidoff.kal.ai.OpenFoodFacts
import com.elizaidoff.kal.data.Food
import com.elizaidoff.kal.data.OptionChoice
import com.elizaidoff.kal.data.OptionGroup
import com.elizaidoff.kal.data.PendingPhoto
import com.elizaidoff.kal.data.SavedMeal
import com.elizaidoff.kal.data.Serving
import com.elizaidoff.kal.logic.Days
import com.elizaidoff.kal.logic.Nutr
import com.elizaidoff.kal.logic.Points
import com.elizaidoff.kal.logic.Repo
import com.elizaidoff.kal.sys.Images
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

@Composable
fun TopBar(title: String, nav: Nav, action: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowForward, "חזרה") }
        Text(title, Modifier.weight(1f), fontSize = 19.sp, fontWeight = FontWeight.Bold)
        action()
    }
}

@Composable
fun FoodIcon(f: Food, sizeDp: Int = 40) {
    val ctx = LocalContext.current
    val bmp = remember(f.packagePhoto) { f.packagePhoto?.let { BitmapFactory.decodeFile(Images.file(ctx, it).absolutePath) } }
    Box(
        Modifier.size(sizeDp.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(f.icon.ifBlank { "🍽️" }, fontSize = (sizeDp / 2).sp)
    }
}

// ============================ ADD ============================
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddScreen(repo: Repo, nav: Nav, day: Long, meal: Int, action: String? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val ai = remember { AiSettings(ctx) }
    val t = tick()
    var q by remember { mutableStateOf("") }
    var ranked by remember { mutableStateOf<Repo.Ranked?>(null) }
    var meals by remember { mutableStateOf<List<SavedMeal>>(emptyList()) }
    var busy by remember { mutableStateOf<String?>(null) }
    var matches by remember { mutableStateOf<List<Food>?>(null) }
    val pending by repo.dao.pendingFlow().collectAsStateCompat()

    var found by remember { mutableStateOf<List<Food>>(emptyList()) }
    LaunchedEffect(q, t) { found = if (q.isBlank()) emptyList() else repo.search(q, meal) }
    LaunchedEffect(t) {
        ranked = repo.ranked(meal)
        meals = repo.dao.meals().filter { !it.isShabbat }
    }

    fun quickLog(f: Food) = scope.launch {
        val last = repo.lastUse(f.id)
        if (last != null) repo.relog(last, day, meal) else {
            val s = repo.sizes(f).getOrNull(1)
            if (repo.dao.groups(f.id).isNotEmpty()) { nav.go(Scr.Log(f.id, day, meal)); return@launch }
            repo.logFood(day, meal, f, s, 1.0, s?.grams ?: 100.0, emptyList())
        }
        toast(ctx, "נרשם: " + f.name)
        nav.back()
    }

    // ---- label photo -> AI -> editor
    var labelBarcode by remember { mutableStateOf<String?>(null) }
    var camTarget by remember { mutableStateOf<File?>(null) }
    var camKind by remember { mutableStateOf("LABEL") }
    suspend fun analyzeLabel(f: File, barcode: String?) {
        busy = "קורא את התווית…"
        try {
            val r = Ai.readLabel(ai, f, null)
            val p = r.per100
            nav.go(Scr.Edit(null, day, meal, Prefill(
                name = p.name, barcode = barcode, kcal = p.kcal, protein = p.protein, carbs = p.carbs, sugar = p.sugar,
                fat = p.fat, satFat = p.satFat, fiber = p.fiber, addedSugar = p.addedSugar, sizes = r.sizes, source = "LABEL", icon = r.icon,
                note = "נקרא מהתווית. בדוק ואשר."
            )))
        } catch (e: AiException) {
            if (e.quota || e.message?.contains("חיבור") == true) {
                repo.dao.insertPending(PendingPhoto(file = f.absolutePath, kind = "LABEL", barcode = barcode))
                toast(ctx, (e.message ?: "") + ". שמרתי את הצילום, ננסה שוב אחר כך.")
            } else toast(ctx, e.message ?: "שגיאה")
        } finally { busy = null }
    }
    suspend fun analyzePackage(f: File) {
        busy = "מזהה את המוצר…"
        try {
            val foods = repo.dao.foods().filter { it.source != "BASE" || it.packagePhoto != null }
            val list = (if (foods.size < 5) repo.dao.foods() else foods).map { it.id to it.name }
            val ids = Ai.matchPackage(ai, f, list.take(400))
            matches = ids.mapNotNull { repo.dao.food(it) }
            if (matches!!.isEmpty()) toast(ctx, "לא זיהיתי. אפשר לצלם את התווית ולהוסיף מוצר חדש.")
        } catch (e: AiException) { toast(ctx, e.message ?: "שגיאה") } finally { busy = null }
    }
    val cam = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = camTarget
        if (ok && f != null) scope.launch { if (camKind == "LABEL") analyzeLabel(f, labelBarcode) else analyzePackage(f) }
    }
    fun shoot(kind: String, barcode: String? = null) {
        if (!ai.any) { toast(ctx, "צריך מפתח AI בהגדרות"); return }
        camKind = kind; labelBarcode = barcode
        val (f, u) = camFile(ctx); camTarget = f; cam.launch(u)
    }

    fun scan() {
        GmsBarcodeScanning.getClient(ctx).startScan()
            .addOnSuccessListener { b ->
                val code = b.rawValue ?: return@addOnSuccessListener
                scope.launch {
                    val f = repo.dao.foodByBarcode(code)
                    if (f != null) { nav.go(Scr.Log(f.id, day, meal)); return@launch }
                    busy = "מחפש את המוצר…"
                    val off = OpenFoodFacts.lookup(code)
                    busy = null
                    if (off != null) {
                        val n = off.second
                        nav.go(Scr.Edit(null, day, meal, Prefill(
                            name = off.first, barcode = code, kcal = n.kcal, protein = n.protein, carbs = n.carbs, sugar = n.sugar,
                            fat = n.fat, satFat = n.satFat, fiber = n.fiber, addedSugar = n.addedSugar, source = "OFF", note = "נמצא במאגר החופשי. כדאי לבדוק מול התווית."
                        )))
                    } else {
                        toast(ctx, "מוצר חדש. צלם את הסימון התזונתי.")
                        if (ai.any) shoot("LABEL", code) else nav.go(Scr.Edit(null, day, meal, Prefill(barcode = code)))
                    }
                }
            }
            .addOnFailureListener { toast(ctx, "הסריקה לא הצליחה") }
    }

    LaunchedEffect(action) {
        if (action == "SCAN") { nav.stack[nav.stack.size - 1] = Scr.Add(day, meal); scan() }
    }
    var tab by remember { mutableStateOf(0) }
    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar(Repo.mealName(meal) + if (day != Days.today()) " · " + Days.label(day) else "", nav)
        // search bar with barcode and camera, like WW
        OutlinedTextField(
            q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            placeholder = { Text("חיפוש") }, singleLine = true, shape = RoundedCornerShape(28.dp),
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = {
                Row {
                    IconButton(onClick = { scan() }) { Icon(Icons.Filled.QrCodeScanner, "ברקוד", tint = Teal) }
                    IconButton(onClick = { shoot("LABEL") }) { Icon(Icons.Filled.CameraAlt, "צילום תווית", tint = Teal) }
                }
            }
        )
        busy?.let {
            Row(Modifier.padding(16.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp); HGap(); Text(it)
            }
        }
        val tabs = listOf("נפוצים", "אחרונים", "ארוחות", "שלי", "הכל")
        if (q.isBlank()) androidx.compose.material3.ScrollableTabRow(
            selectedTabIndex = tab, edgePadding = 12.dp, containerColor = MaterialTheme.colorScheme.background,
            contentColor = Teal, divider = {}
        ) {
            tabs.forEachIndexed { i, tt -> androidx.compose.material3.Tab(selected = tab == i, onClick = { tab = i }, text = { Text(tt) }) }
        }
        val r = ranked
        LazyColumn(Modifier.weight(1f)) {
            matches?.let { ms ->
                if (ms.isNotEmpty()) {
                    item { Sub("   זה אחד מאלה?") }
                    items(ms, key = { "m" + it.id }) { f -> FoodRowAuto(repo, f, day, { nav.go(Scr.Log(f.id, day, meal)) }, { quickLog(f) }) }
                }
            }
            if (pending.isNotEmpty() && q.isBlank()) {
                item { SectionCard {
                    Title("ממתינים לניתוח (${pending.size})")
                    for (pp in pending) RowSB {
                        Text(if (pp.kind == "LABEL") "תווית" else "אריזה", Modifier.weight(1f))
                        TextButton(onClick = { scope.launch { repo.dao.deletePending(pp); analyzeLabel(File(pp.file), pp.barcode) } }) { Text("נסה שוב") }
                        IconButton(onClick = { scope.launch { repo.dao.deletePending(pp) } }) { Icon(Icons.Filled.Delete, "מחק") }
                    }
                } }
            }
            if (r != null) {
                if (q.isNotBlank()) {
                    items(found, key = { "s" + it.id }) { f -> FoodRowAuto(repo, f, day, { nav.go(Scr.Log(f.id, day, meal)) }, { quickLog(f) }) }
                    item {
                        Row(Modifier.padding(12.dp)) {
                            TextButton(onClick = { nav.go(Scr.Chat(day, meal, text = q)) }) { Text("לחשב בצ'אט") }
                            TextButton(onClick = { nav.go(Scr.Edit(null, day, meal, Prefill(name = q))) }) { Text("הוספה ידנית") }
                        }
                    }
                } else when (tab) {
                    2 -> {
                        items(meals, key = { "ml" + it.id }) { m ->
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    scope.launch { repo.logSavedMeal(m.id, day, meal, false); toast(ctx, "נרשם: " + m.name); nav.back() }
                                }.padding(horizontal = 16.dp, vertical = 14.dp)
                            ) { Text(m.name, fontSize = 16.sp) }
                        }
                    }
                    else -> {
                        val list = when (tab) {
                            0 -> r.popular.ifEmpty { r.recent }
                            1 -> r.recent
                            3 -> r.all.filter { it.source != "TZ" && it.source != "BASE" }
                            else -> r.all
                        }
                        items(list, key = { "t$tab-" + it.id }) { f -> FoodRowAuto(repo, f, day, { nav.go(Scr.Log(f.id, day, meal)) }, { quickLog(f) }) }
                        if (tab == 3) item {
                            Row(Modifier.padding(12.dp)) {
                                TextButton(onClick = { shoot("PACKAGE") }) { Text("זיהוי אריזה") }
                                TextButton(onClick = { nav.go(Scr.Chat(day, meal)) }) { Text("צ'אט") }
                                TextButton(onClick = { nav.go(Scr.Edit(null, day, meal, Prefill())) }) { Text("הוספה ידנית") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> kotlinx.coroutines.flow.Flow<List<T>>.collectAsStateCompat() =
    androidx.compose.runtime.produceState(initialValue = emptyList<T>(), this) { collect { value = it } }

/** Food row that works out its own points (last way it was logged, or its first size). */
@Composable
fun FoodRowAuto(repo: Repo, f: Food, day: Long, onOpen: () -> Unit, onQuick: () -> Unit) {
    val t = tick()
    val pts by androidx.compose.runtime.produceState<Pair<Int, String>?>(null, f.id, t) {
        val last = repo.lastUse(f.id)
        value = if (last != null) last.points to last.amountLabel else {
            val mid = com.elizaidoff.kal.logic.Sizes.derive(repo.dao.servings(f.id).map { it.grams })[1]
            repo.pointsFor(f, mid, emptyList(), day).second to ("מנה בינונית · " + mid.roundToInt() + " " + com.elizaidoff.kal.logic.Sizes.unit(f.name))
        }
    }
    FoodRow(f, pts, onOpen, onQuick)
}

@Composable
fun FoodRow(f: Food, pts: Pair<Int, String>?, onOpen: () -> Unit, onQuick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onOpen() }.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(f.name, fontSize = 16.sp)
            pts?.let { Sub(it.second) }
        }
        pts?.let { PointsBadge(it.first) }
        IconButton(onClick = onQuick) {
            Box(Modifier.size(30.dp).clip(RoundedCornerShape(10.dp)).background(Teal), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Add, "רישום מהיר", tint = Color.White)
            }
        }
    }
}

// ============================ LOG (amount, size, options) ============================
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LogScreen(repo: Repo, nav: Nav, foodId: Long, day: Long, meal: Int, entryId: Long? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var food by remember { mutableStateOf<Food?>(null) }
    var sizes by remember { mutableStateOf<List<Serving>>(emptyList()) }
    var groups by remember { mutableStateOf<List<Pair<OptionGroup, List<OptionChoice>>>>(emptyList()) }
    var serving by remember { mutableStateOf<Serving?>(null) }
    var grams by remember { mutableStateOf("") }
    var qty by remember { mutableStateOf(1.0) }
    val chosen = remember { mutableStateListOf<Long>() }
    var color by remember { mutableStateOf("G") }
    var mealSel by remember { mutableStateOf(meal) }
    var editing by remember { mutableStateOf<com.elizaidoff.kal.data.LogEntry?>(null) }

    LaunchedEffect(foodId, entryId) {
        val f = repo.dao.food(foodId) ?: return@LaunchedEffect
        food = f
        val sz = repo.sizes(f)
        sizes = sz
        groups = repo.groupsWithChoices(f.id)
        color = repo.rule(day).color
        val src = entryId?.let { id -> repo.dao.logs(day).firstOrNull { it.id == id } } ?: repo.lastUse(f.id)
        if (entryId != null) editing = src
        if (src != null) {
            qty = src.qty
            serving = sz.firstOrNull { it.id == src.servingId }
            if (serving == null) {
                // amount by grams, or an old size that no longer exists: show it as grams
                grams = (src.grams / maxOf(src.qty, 0.0001)).roundToInt().toString()
                if (src.servingId != -1L) qty = 1.0.also { grams = src.grams.roundToInt().toString() }
            }
            chosen.clear(); chosen.addAll(src.choiceIds.split(",").mapNotNull { it.toLongOrNull() })
            if (entryId != null) mealSel = src.meal
        } else serving = sz.getOrNull(1)
        for ((_, cs) in groups) if (cs.none { it.id in chosen } && cs.isNotEmpty()) chosen.add(cs.first().id)
    }
    val f = food ?: return
    val unit = com.elizaidoff.kal.logic.Sizes.unit(f.name)
    val g = (serving?.grams ?: (num(grams) ?: 0.0)) * qty
    val choices = groups.flatMap { it.second }.filter { it.id in chosen }
    val n = repo.nutrients(f, g, choices)
    val zero = repo.isZero(f, color) && choices.all { it.kcal <= 0.0 }
    val p = if (zero) 0 else Points.smart(n)

    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar(if (editing != null) "עריכה" else f.name, nav) { TextButton(onClick = { nav.go(Scr.Edit(f.id, null, null)) }) { Text("פרטי מאכל") } }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                    Text(f.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(if (zero) "0" else p.toString(), fontSize = 48.sp, fontWeight = FontWeight.Black, color = Teal)
                    Sub(if (zero) "ZeroPoint" else "נקודות · ${n.kcal.roundToInt()} קלוריות · ${n.protein.roundToInt()} ג' חלבון · ${fmt1(n.fiber)} ג' סיבים")
                    
                }
            }
            Gap(16)
            Title("גודל")
            FlowRow {
                for (s in sizes) Chip(s.label + " · " + s.grams.roundToInt() + " " + unit, serving?.id == s.id) { serving = s; grams = "" }
            }
            Gap(6)
            NumField("או כמות אחרת ($unit)", grams, { grams = it; if (it.isNotBlank()) serving = null }, Modifier.fillMaxWidth())
            Gap(10)
            Sub("כמה")
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { qty = maxOf(0.5, qty - 0.5) }) { Text("−") }
                Text("× " + Repo.fmtQty(qty), Modifier.width(80.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                OutlinedButton(onClick = { qty += 0.5 }) { Text("+") }
            }
            for ((grp, cs) in groups) {
                Gap(10); Title(grp.name)
                FlowRow {
                    for (c in cs) Chip(c.label, c.id in chosen) {
                        cs.forEach { chosen.remove(it.id) }; chosen.add(c.id)
                    }
                }
            }
            Gap(10)
            Sub("ארוחה")
            Row { for (m in 0..3) Chip(Repo.mealName(m), mealSel == m) { mealSel = m } }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            val ed = editing
            if (ed != null) {
                OutlinedButton(onClick = { scope.launch { repo.deleteLog(ed); toast(ctx, "נמחק"); nav.back() } }) { Text("מחק") }
                HGap()
            }
            Button(
                enabled = g > 0,
                onClick = {
                    scope.launch {
                        if (ed != null) {
                            repo.updateEntry(ed, f, serving, qty, g, choices, mealSel)
                            toast(ctx, "עודכן")
                            nav.back()
                        } else {
                            repo.logFood(day, mealSel, f, serving, qty, g, choices)
                            toast(ctx, "נרשם: ${f.name}")
                            nav.home()
                        }
                    }
                },
                modifier = Modifier.weight(1f)
            ) { Text((if (ed != null) "שמור שינויים · " else "תעד · ") + "$p נקודות", fontSize = 17.sp) }
        }
    }
}

// ============================ EDIT FOOD ============================
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditFoodScreen(repo: Repo, nav: Nav, s: Scr.Edit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val ai = remember { AiSettings(ctx) }
    var orig by remember { mutableStateOf<Food?>(null) }
    var name by remember { mutableStateOf(s.prefill?.name ?: "") }
    var barcode by remember { mutableStateOf(s.prefill?.barcode ?: "") }
    var icon by remember { mutableStateOf(s.prefill?.icon ?: "") }
    var kcal by remember { mutableStateOf(s.prefill?.kcal?.let { fmt1(it) } ?: "") }
    var prot by remember { mutableStateOf(s.prefill?.protein?.let { fmt1(it) } ?: "") }
    var carb by remember { mutableStateOf(s.prefill?.carbs?.let { fmt1(it) } ?: "") }
    var sugar by remember { mutableStateOf(s.prefill?.sugar?.let { fmt1(it) } ?: "") }
    var fat by remember { mutableStateOf(s.prefill?.fat?.let { fmt1(it) } ?: "") }
    var sat by remember { mutableStateOf(s.prefill?.satFat?.let { fmt1(it) } ?: "") }
    var fib by remember { mutableStateOf(s.prefill?.fiber?.let { fmt1(it) } ?: "") }
    var added by remember { mutableStateOf(s.prefill?.addedSugar?.let { fmt1(it) } ?: "") }
    var zero by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf<String?>(null) }
    val sizes = remember { mutableStateListOf<Pair<String, String>>().also { l -> s.prefill?.sizes?.forEach { l.add(it.first to fmt1(it.second)) } } }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf(s.prefill?.note) }
    val source = s.prefill?.source ?: "MANUAL"

    LaunchedEffect(s.foodId) {
        val id = s.foodId ?: return@LaunchedEffect
        val f = repo.dao.food(id) ?: return@LaunchedEffect
        orig = f
        name = f.name; barcode = f.barcode ?: ""; icon = f.icon
        kcal = fmt1(f.kcal); prot = fmt1(f.protein); carb = fmt1(f.carbs); fat = fmt1(f.fat)
        sugar = f.sugar?.let { fmt1(it) } ?: ""; sat = f.satFat?.let { fmt1(it) } ?: ""
        fib = f.fiber?.let { fmt1(it) } ?: ""; added = f.addedSugar?.let { fmt1(it) } ?: ""
        zero = f.zero; photo = f.packagePhoto
        sizes.clear(); repo.dao.servings(id).forEach { sizes.add(it.label to fmt1(it.grams)) }
    }

    var camFileState by remember { mutableStateOf<File?>(null) }
    var camKind by remember { mutableStateOf("LABEL") }
    val cam = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = camFileState ?: return@rememberLauncherForActivityResult
        if (!ok) return@rememberLauncherForActivityResult
        if (camKind == "PACKAGE") { photo = Images.keep(ctx, f, "pkg_"); return@rememberLauncherForActivityResult }
        scope.launch {
            busy = true
            try {
                val r = Ai.readLabel(ai, f, name.ifBlank { null })
                val p = r.per100
                if (name.isBlank()) name = p.name
                if (icon.isBlank()) icon = r.icon
                kcal = fmt1(p.kcal); prot = fmt1(p.protein); carb = fmt1(p.carbs); fat = fmt1(p.fat)
                sugar = p.sugar?.let { fmt1(it) } ?: ""; sat = p.satFat?.let { fmt1(it) } ?: ""
                fib = p.fiber?.let { fmt1(it) } ?: ""; added = p.addedSugar?.let { fmt1(it) } ?: ""
                if (sizes.isEmpty()) r.sizes.forEach { sizes.add(it.first to fmt1(it.second)) }
                note = "נקרא מהתווית. בדוק ואשר."
            } catch (e: AiException) { toast(ctx, e.message ?: "שגיאה") } finally { busy = false }
        }
    }
    fun shoot(kind: String) { camKind = kind; val (f, u) = camFile(ctx); camFileState = f; cam.launch(u) }

    val missingSat = sat.isBlank(); val missingSugar = sugar.isBlank()
    val valid = name.isNotBlank() && num(kcal) != null && num(prot) != null && num(carb) != null && num(fat) != null

    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar(if (orig == null) "מאכל חדש" else "עריכת מאכל", nav) {
            if (orig != null) TextButton(onClick = {
                scope.launch { repo.dao.updateFood(orig!!.copy(hidden = true)); repo.changed(); nav.back() }
            }) { Text("מחק") }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            note?.let { Text(it, color = Teal, fontSize = 14.sp); Gap() }
            if (s.prefill?.autoLabel == true || (orig == null && kcal.isBlank())) {
                OutlinedButton(onClick = { if (ai.any) shoot("LABEL") else toast(ctx, "צריך מפתח AI בהגדרות") }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.CameraAlt, null); HGap(); Text("צלם סימון תזונתי והמילוי יהיה אוטומטי")
                }
                Gap()
            }
            if (busy) Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp); HGap(); Text("קורא את התווית…") }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(icon, { icon = it.take(2) }, Modifier.width(72.dp), label = { Text("סמל") }, singleLine = true)
                HGap()
                OutlinedTextField(name, { name = it }, Modifier.weight(1f), label = { Text("שם") }, singleLine = true)
            }
            Gap(10)
            Sub("ערכים ל-100 גרם")
            Row { NumField("קלוריות", kcal, { kcal = it }, Modifier.weight(1f)); HGap(); NumField("חלבון", prot, { prot = it }, Modifier.weight(1f)) }
            Row { NumField("פחמימות", carb, { carb = it }, Modifier.weight(1f)); HGap(); NumField("סוכרים", sugar, { sugar = it }, Modifier.weight(1f), isError = missingSugar) }
            Row { NumField("שומן", fat, { fat = it }, Modifier.weight(1f)); HGap(); NumField("שומן רווי", sat, { sat = it }, Modifier.weight(1f), isError = missingSat) }
            Row { NumField("סיבים", fib, { fib = it }, Modifier.weight(1f)); HGap(); NumField("סוכר מוסף", added, { added = it }, Modifier.weight(1f)) }
            if (missingSat || missingSugar) Text("שדה ריק לא נחשב כאפס. עד שתמלא, האפליקציה מעריכה אותו בזהירות.", fontSize = 12.sp, color = Warm)
            Gap(12)
            Title("גדלים")
            for (i in sizes.indices) {
                val (l, gr) = sizes[i]
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(l, { sizes[i] = it to gr }, Modifier.weight(1f), label = { Text("שם הגודל") }, singleLine = true)
                    HGap(6)
                    NumField("גרם", gr, { v -> sizes[i] = l to v }, Modifier.width(96.dp))
                    IconButton(onClick = { sizes.removeAt(i) }) { Icon(Icons.Filled.Delete, "מחק") }
                }
            }
            TextButton(onClick = { sizes.add("" to "") }) { Text("+ גודל") }
            Gap(8)
            Title("ZeroPoint בתוכנית")
            androidx.compose.foundation.layout.FlowRow(verticalArrangement = Arrangement.Center) {
                for (c in listOf("W", "G", "B", "P")) {
                    Checkbox(zero.contains(c), { on -> zero = if (on) zero + c else zero.replace(c, "") })
                    Text(Points.colorName(c)); HGap(10)
                }
            }
            Gap(8)
            OutlinedTextField(barcode, { barcode = it.filter { c -> c.isDigit() } }, Modifier.fillMaxWidth(), label = { Text("ברקוד") }, singleLine = true)
            Gap(8)
            OutlinedButton(onClick = { shoot("PACKAGE") }) { Text(if (photo != null) "צילום אריזה מחדש" else "צילום אריזה") }
        }
        Button(
            enabled = valid,
            onClick = {
                scope.launch {
                    val base = orig ?: Food(name = "", kcal = 0.0, protein = 0.0, carbs = 0.0, sugar = null, fat = 0.0, satFat = null, source = source)
                    val food = base.copy(
                        name = name.trim(), barcode = barcode.ifBlank { null }, icon = icon,
                        kcal = num(kcal) ?: 0.0, protein = num(prot) ?: 0.0, carbs = num(carb) ?: 0.0,
                        sugar = num(sugar), fat = num(fat) ?: 0.0, satFat = num(sat), zero = zero, packagePhoto = photo,
                        fiber = num(fib), addedSugar = num(added),
                        approx = base.approx && orig != null && source == "BASE"
                    )
                    val id = repo.saveFood(food, sizes.mapNotNull { (l, gr) -> num(gr)?.let { l to it } })
                    if (s.day != null && s.meal != null) nav.replace(Scr.Log(id, s.day, s.meal)) else nav.back()
                }
            },
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        ) { Text(if (s.day != null) "שמור והמשך לתיעוד" else "שמור") }
    }
}

// ============================ CHAT ============================
private data class Msg(val fromUser: Boolean, val text: String, val result: EstimateResult? = null)

@Composable
fun ChatScreen(repo: Repo, nav: Nav, day: Long, meal: Int, shabbat: Boolean, initial: String = "") {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val ai = remember { AiSettings(ctx) }
    val msgs = remember { mutableStateListOf<Msg>() }
    var input by remember { mutableStateOf(if (shabbat) "שלוש סעודות שבת רגילות וכמה חטיפים" else "") }
    var busy by remember { mutableStateOf(false) }
    var image by remember { mutableStateOf<File?>(null) }
    var pendingCam by remember { mutableStateOf<File?>(null) }
    val listState = rememberLazyListState()
    val cam = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) image = pendingCam }

    LaunchedEffect(Unit) {
        if (msgs.isEmpty()) msgs.add(Msg(false,
            if (shabbat) "ספר לי מה היה בשבת, בערך. למשל: \"ליל שבת חלה, דגים, עוף ותפוחי אדמה. בבוקר צ'ולנט וקוגל. סעודה שלישית חלה וסלטים, וכמה חטיפים\"."
            else "מה אכלת, מה עשית, או במה אפשר לעזור? אפשר לכתוב ארוחה (\"חצי ליטר צ'ולנט וחצי חלה\"), פעילות (\"הלכתי 40 דקות מהר\"), להדביק מתכון או קישור למתכון, לצלם צלחת או מתכון, או סתם לשאול."))
    }
    LaunchedEffect(msgs.size) { if (msgs.isNotEmpty()) listState.animateScrollToItem(msgs.size - 1) }
    var sentInitial by remember { mutableStateOf(false) }

    fun send() {
        val text = input.trim()
        if (text.isBlank() && image == null) return
        if (!ai.any) { toast(ctx, "צריך מפתח AI בהגדרות"); return }
        val img = image
        msgs.add(Msg(true, text.ifBlank { "תמונה" }))
        input = ""; image = null
        val history = msgs.dropLast(1).filter { it.result == null }.takeLast(6).map { (if (it.fromUser) "משתמש" else "עוזר") to it.text }
        scope.launch {
            busy = true
            try {
                // a link: read the page (recipe sites) and send its text
                val url = Regex("https?://\\S+").find(text)?.value
                val page = url?.let { com.elizaidoff.kal.ai.WebText.fetch(it) }
                if (url != null && page == null) msgs.add(Msg(false, "לא הצלחתי לפתוח את הקישור. אפשר להדביק את המתכון עצמו."))
                val body = if (page != null) text.replace(url!!, "").trim() + "\nתוכן דף המתכון מהקישור:\n" + page else text
                val r = Ai.estimate(ai, (if (shabbat) "זו שבת שלמה (כל הסעודות יחד). " else "") + body, img, history, coachContext(repo, day))
                if (r.question != null) msgs.add(Msg(false, r.question))
                else {
                    r.reply?.let { msgs.add(Msg(false, it)) }
                    if (r.items.isNotEmpty() || r.activities.isNotEmpty()) msgs.add(Msg(false, if (r.isRecipe) "חישבתי את המתכון:" else r.note, r))
                    else if (r.reply == null) msgs.add(Msg(false, r.note.ifBlank { "לא הבנתי. אפשר לנסח אחרת?" }))
                }
            } catch (e: AiException) {
                msgs.add(Msg(false, e.message ?: "שגיאה"))
            } finally { busy = false }
        }
    }

    // came from a search with no result: send what was typed right away
    LaunchedEffect(initial) { if (initial.isNotBlank() && !sentInitial) { sentInitial = true; input = initial; send() } }

    Column(Modifier.fillMaxSize().imePadding().background(MaterialTheme.colorScheme.background)) {
        // WW-style coach chat header
        Row(Modifier.fillMaxWidth().background(Navy).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowForward, "חזרה", tint = Color.White) }
            Box(Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                Ic(Icons.Filled.SupportAgent, Teal, 24)
            }
            HGap(10)
            Column(Modifier.weight(1f)) {
                Text("המאמן התזונתי", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text("● זמין · " + Repo.mealName(meal) + " · " + Days.label(day), color = Color(0xFF9BE7A5), fontSize = 12.sp)
            }
        }
        LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp), state = listState) {
            item { Gap(8) }
            items(msgs) { m ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = if (m.fromUser) Arrangement.Start else Arrangement.End, verticalAlignment = Alignment.Bottom) {
                    if (!m.fromUser) Box(Modifier.size(28.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Sky), contentAlignment = Alignment.Center) { Ic(Icons.Filled.SupportAgent, Teal, 16) }
                    if (!m.fromUser) HGap(6)
                    Column(
                        Modifier.widthIn(max = 300.dp)
                            .then(if (m.fromUser && m.text != "תמונה") Modifier.pointerInput(m) {
                                detectTapGestures(onLongPress = { if (!busy) { input = m.text; send() } })
                            } else Modifier)
                            .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = if (m.fromUser) 4.dp else 18.dp, bottomEnd = if (m.fromUser) 18.dp else 4.dp))
                            .background(if (m.fromUser) Teal else Color.White)
                            .padding(12.dp)
                    ) {
                        Text(m.text, color = if (m.fromUser) Color.White else Color(0xFF1F2937), fontSize = 15.sp)
                        m.result?.let { r -> EstimateCard(repo, nav, r, day, meal, shabbat) }
                    }
                }
            }
            if (busy) item { Row(Modifier.padding(8.dp)) { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); HGap(); Sub("מקליד…") } }
        }
        if (image != null) Sub("   תמונה מצורפת")
        Row(Modifier.fillMaxWidth().background(Color.White).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { val (f, u) = camFile(ctx); pendingCam = f; cam.launch(u) }) {
                Icon(Icons.Filled.CameraAlt, "תמונה", tint = if (image != null) Teal else Soft)
            }
            OutlinedTextField(input, { input = it }, Modifier.weight(1f), placeholder = { Text("כתוב הודעה…") }, maxLines = 4, shape = RoundedCornerShape(24.dp))
            HGap(4)
            Box(Modifier.size(44.dp).clip(androidx.compose.foundation.shape.CircleShape).background(if (busy) Soft else Teal).clickable(enabled = !busy) { send() }, contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Filled.Send, "שלח", tint = Color.White)
            }
        }
    }
}

@Composable
private fun EstimateCard(repo: Repo, nav: Nav, r: EstimateResult, day: Long, meal: Int, shabbat: Boolean) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var color by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(day) { color = repo.rule(day).color }
    // grams per component, editable before logging
    val gramsEdit = remember(r) { mutableStateListOf(*r.items.map { (if (it.grams > 0) it.grams else 100.0).roundToInt().toString() }.toTypedArray()) }
    val c = color ?: return
    if (r.isRecipe && r.items.isNotEmpty()) { RecipeCard(repo, nav, r, day, meal, c); return }
    fun baseG(i: com.elizaidoff.kal.ai.AiItem) = if (i.grams > 0) i.grams else 100.0
    /** nutrients of the AI portion */
    fun nutrOf(i: com.elizaidoff.kal.ai.AiItem) = Nutr(
        i.nutr.kcal, i.nutr.protein, i.nutr.carbs, i.nutr.sugar ?: (i.nutr.carbs * 0.3), i.nutr.fat, i.nutr.satFat ?: (i.nutr.fat * 0.4),
        i.nutr.fiber ?: 0.0, i.nutr.addedSugar ?: (i.nutr.sugar ?: (i.nutr.carbs * 0.3)), i.nutr.alcohol ?: 0.0
    )
    val rows = r.items.mapIndexed { idx, i ->
        val g = num(gramsEdit.getOrNull(idx) ?: "") ?: baseG(i)
        val n = nutrOf(i).times(g / baseG(i))
        val z = i.zeroColors.contains(c)
        Triple(i, z, if (z) 0 else Points.smart(n))
    }
    val total = rows.sumOf { it.third }
    var done by remember { mutableStateOf(false) }
    Gap(8)
    if (r.activities.isNotEmpty()) ActivityCard(repo, r.activities, day)
    if (rows.isEmpty()) return
    Column(Modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(12.dp)) {
        Text(r.name, fontWeight = FontWeight.Bold)
        rows.forEachIndexed { idx, (i, z, p) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(i.name, fontSize = 14.sp); Sub(i.amount + if (z) " · ZeroPoint" else "") }
                OutlinedTextField(
                    gramsEdit[idx], { v -> gramsEdit[idx] = v.filter { ch -> ch.isDigit() || ch == '.' } },
                    Modifier.width(84.dp), singleLine = true, textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp),
                    suffix = { Text(if (com.elizaidoff.kal.logic.Sizes.unit(i.name) == "גרם") "ג׳" else "מ״ל", fontSize = 11.sp) },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal)
                )
                HGap(6)
                PointsBadge(p, z)
            }
        }
        Text("$total נקודות", fontSize = 26.sp, fontWeight = FontWeight.Black, color = Teal)
        Sub("ביטחון " + r.confidence)
        if (!done && rows.isNotEmpty()) Row {
            Button(onClick = {
                scope.launch {
                    val all = repo.dao.foods()
                    rows.forEachIndexed { idx, (i, _, _) ->
                        val g0 = baseG(i)
                        val g = num(gramsEdit[idx]) ?: g0
                        val k = 100.0 / g0
                        val n = nutrOf(i)
                        val existing = all.firstOrNull { it.name == i.name }
                        val f = existing ?: repo.dao.food(repo.saveFood(
                            Food(name = i.name, kcal = n.kcal * k, protein = n.protein * k, carbs = n.carbs * k, sugar = n.sugar * k,
                                fat = n.fat * k, satFat = n.satFat * k, zero = i.zeroColors, source = "AI", approx = true, icon = i.icon,
                                fiber = n.fiber * k, addedSugar = n.added * k, alcohol = n.alcohol * k),
                            listOf(i.amount.ifBlank { "מנה" } to g0)
                        ))!!
                        repo.logFood(day, meal, f, null, 1.0, g, emptyList())
                    }
                    if (rows.size >= 2 && !shabbat && repo.dao.meals().none { it.name == r.name }) {
                        val logs = repo.dao.logs(day).sortedByDescending { it.createdAt }.take(rows.size)
                        repo.saveMealFrom(r.name, logs, false)
                    }
                    done = true
                    toast(ctx, "נרשם ונשמר")
                    nav.home()
                }
            }) { Text("תעד") }
            HGap()
            if (rows.size == 1) OutlinedButton(onClick = {
                val (i, _, _) = rows[0]
                val g = baseG(i); val n = nutrOf(i); val k = 100.0 / g
                nav.go(Scr.Edit(null, day, meal, Prefill(
                    name = i.name, kcal = n.kcal * k, protein = n.protein * k, carbs = n.carbs * k, sugar = n.sugar * k,
                    fat = n.fat * k, satFat = n.satFat * k, fiber = n.fiber * k, addedSugar = n.added * k,
                    sizes = listOf(i.amount.ifBlank { "מנה" } to g), source = "AI", icon = i.icon,
                    note = "הערכה של ה-AI. אפשר לתקן לפני שמירה."
                )))
            }) { Text("תקן") }
        }
    }
}


/** Activities the user described in the chat: shown with their points, added with one tap. */
@Composable
private fun ActivityCard(repo: Repo, acts: List<com.elizaidoff.kal.ai.AiActivity>, day: Long) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var kg by remember { mutableStateOf(0.0) }
    LaunchedEffect(day) { kg = repo.weightOn(repo.profile(), day) }
    var done by remember(acts) { mutableStateOf(false) }
    Gap(8)
    Column(Modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(12.dp)) {
        Text("פעילות", fontWeight = FontWeight.Bold)
        for (a in acts) {
            val pts = Points.activityPoints(a.type, a.intensity, a.minutes, kg)
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(a.label.ifBlank { Points.activityName(a.type) }, fontSize = 14.sp)
                    Sub("${a.minutes} דק׳ · עצימות " + Points.INTENSITY[a.intensity])
                }
                Text("+$pts", fontWeight = FontWeight.Black, color = Teal)
            }
        }
        if (!done) Button(onClick = {
            scope.launch {
                for (a in acts) repo.addActivity(day, a.type, a.minutes, a.label, a.intensity, "CHAT")
                done = true
                toast(ctx, "הפעילות נוספה")
            }
        }, shape = RoundedCornerShape(50)) { Text("הוסף פעילות") }
        else Sub("נוסף ✓")
    }
}


/** What the coach knows about today: points left, weeklies, what was eaten, weight. */
private suspend fun coachContext(repo: Repo, day: Long): String {
    val p = repo.profile()
    val w = repo.week(day)
    val logs = repo.dao.logs(day)
    val kg = repo.weightOn(p, day)
    val first = repo.dao.weights().firstOrNull()?.kg ?: p.startWeightKg
    val ws = repo.dao.weights().takeLast(4).joinToString(", ") { Days.label(it.day) + " " + fmt1(it.kg) }
    return buildString {
        append("יום: ").append(Days.label(day)).append(". תקציב יומי ").append(w.daily).append(", נוצלו ").append(w.todayUsed)
        append(", נשארו היום ").append(w.todayLeft).append(", שבועיות שנשארו ").append(w.bankLeft).append(".\n")
        append("פעילות היום: +").append(w.activityByDay[day] ?: 0).append(" נקודות.\n")
        if (logs.isNotEmpty()) append("אכל היום: ").append(logs.joinToString("; ") { Repo.mealName(it.meal) + ": " + it.name + " (" + it.points + ")" }).append(".\n")
        append("משקל ").append(fmt1(kg)).append(" ק\"ג, התחלה ").append(fmt1(first)).append(", יעד ").append(fmt1(p.goalWeightKg)).append(".")
        if (ws.isNotBlank()) append(" שקילות אחרונות: ").append(ws).append(".")
    }
}

/**
 * A whole recipe, counted like the WW recipe builder: all ingredients together (ZeroPoint ones stay 0),
 * divided into servings, rounded once per serving. Saved as a food so it can be picked again.
 */
@Composable
private fun RecipeCard(repo: Repo, nav: Nav, r: EstimateResult, day: Long, meal: Int, color: String) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var servings by remember(r) { mutableStateOf((r.servings ?: 4).toString()) }
    var name by remember(r) { mutableStateOf(r.name) }
    var done by remember(r) { mutableStateOf(false) }
    fun nutr(i: com.elizaidoff.kal.ai.AiItem) = Nutr(
        i.nutr.kcal, i.nutr.protein, i.nutr.carbs, i.nutr.sugar ?: (i.nutr.carbs * 0.3), i.nutr.fat, i.nutr.satFat ?: (i.nutr.fat * 0.4),
        i.nutr.fiber ?: 0.0, i.nutr.addedSugar ?: (i.nutr.sugar ?: (i.nutr.carbs * 0.3)), i.nutr.alcohol ?: 0.0
    )
    val counted = r.items.filter { !it.zeroColors.contains(color) }
    val total = counted.fold(Nutr()) { a, i -> a + nutr(i) }
    val grams = r.items.sumOf { if (it.grams > 0) it.grams else 0.0 }.let { if (it > 0) it else 100.0 }
    val n = (servings.toIntOrNull() ?: 0).coerceAtLeast(1)
    val perServing = Points.round(Points.raw(total.times(1.0 / n)))
    Gap(8)
    Column(Modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(12.dp)) {
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("שם המתכון") }, singleLine = true)
        Gap(6)
        for (i in r.items) Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
            Text(i.name, Modifier.weight(1f), fontSize = 14.sp)
            Sub(i.amount + if (i.zeroColors.contains(color)) " · 0" else "")
        }
        Gap(6)
        Row(verticalAlignment = Alignment.CenterVertically) {
            NumField("מנות", servings, { servings = it.filter { ch -> ch.isDigit() } }, Modifier.width(110.dp))
            HGap(12)
            Column {
                Text("$perServing נקודות למנה", fontSize = 22.sp, fontWeight = FontWeight.Black, color = Teal)
                Sub("כל המתכון: ${Points.round(Points.raw(total))} נק׳ · ${(total.kcal / n).roundToInt()} קלוריות למנה")
            }
        }
        if (!done) Row {
            Button(onClick = {
                scope.launch {
                    val k = 100.0 / grams
                    val serving = grams / n
                    val id = repo.saveFood(
                        Food(name = name.trim().ifBlank { r.name }, kcal = total.kcal * k, protein = total.protein * k, carbs = total.carbs * k,
                            sugar = total.sugar * k, fat = total.fat * k, satFat = total.satFat * k, fiber = total.fiber * k,
                            addedSugar = total.added * k, alcohol = total.alcohol * k, source = "RECIPE", approx = true, icon = r.icon),
                        listOf("מנה" to serving)
                    )
                    val f = repo.dao.food(id)!!
                    repo.logFood(day, meal, f, repo.dao.servings(id).firstOrNull(), 1.0, serving, emptyList())
                    done = true
                    toast(ctx, "המתכון נשמר ומנה אחת נרשמה")
                }
            }, shape = RoundedCornerShape(50)) { Text("שמור ותעד מנה") }
            HGap()
            TextButton(onClick = {
                scope.launch {
                    val k = 100.0 / grams
                    repo.saveFood(
                        Food(name = name.trim().ifBlank { r.name }, kcal = total.kcal * k, protein = total.protein * k, carbs = total.carbs * k,
                            sugar = total.sugar * k, fat = total.fat * k, satFat = total.satFat * k, fiber = total.fiber * k,
                            addedSugar = total.added * k, alcohol = total.alcohol * k, source = "RECIPE", approx = true, icon = r.icon),
                        listOf("מנה" to grams / n)
                    )
                    done = true
                    toast(ctx, "המתכון נשמר במאכלים שלי")
                }
            }) { Text("רק לשמור") }
        } else Sub("נשמר ✓ · אפשר למצוא אותו בחיפוש")
    }
}
