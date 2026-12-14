package com.elizaidoff.kal.ui

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import com.elizaidoff.kal.data.Profile
import com.elizaidoff.kal.data.Weight
import com.elizaidoff.kal.logic.Days
import com.elizaidoff.kal.logic.Repo
import com.elizaidoff.kal.sys.Vault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.floor

@Composable
fun ProgressScreen(repo: Repo, nav: Nav) {
    val t = tick()
    var p by remember { mutableStateOf<Profile?>(null) }
    var ws by remember { mutableStateOf<List<Weight>>(emptyList()) }
    var streak by remember { mutableStateOf(0) }
    var weeks by remember { mutableStateOf<List<String>>(emptyList()) }
    var weigh by remember { mutableStateOf(false) }
    LaunchedEffect(t) {
        p = repo.profile(); ws = repo.dao.weights(); streak = repo.streak()
        val today = Days.today()
        val l = mutableListOf<String>()
        val doc = repo.documentedDays()
        for (i in 0 until 4) {
            val w = repo.week(today - 7 * i)
            val n = (w.weekStart..w.weekStart + 6).count { it in doc }
            val used = w.usedByDay.values.sum()
            l += "שבוע מ-" + Days.label(w.weekStart) + ": $n ימים מתועדים · $used נקודות · בנק ${w.bankLeft}"
        }
        weeks = l
    }
    val pr = p ?: return
    val start = pr.startWeightKg
    val cur = ws.lastOrNull()?.kg ?: start
    val lost = start - cur
    LazyColumn(Modifier.fillMaxSize()) {
        item { TopBar("התקדמות", nav) { TextButton(onClick = { nav.go(Scr.Photos) }) { Text("🔒 תמונות") } } }
        item {
            SectionCard {
                Row {
                    Stat("התחלה", fmt1(start)); Stat("עכשיו", fmt1(cur)); Stat(if (lost >= 0) "ירדת" else "עלית", fmt1(kotlin.math.abs(lost))); Stat("יעד", fmt1(pr.goalWeightKg))
                }
                Gap(12)
                WeightChart(ws, start, pr.goalWeightKg, pr.createdDay)
                Gap(8)
                val left = cur - pr.goalWeightKg
                if (left > 0) Sub("בקצב בריא של חצי עד קילו בשבוע: עוד בערך ${ceil(left / 0.9).toInt()}–${ceil(left / 0.5).toInt()} שבועות ליעד.")
                else Text("הגעת ליעד! 🎉 אפשר לעבור בהגדרות למצב שמירה.", color = Teal, fontWeight = FontWeight.Bold)
                Gap(8)
                Button(onClick = { weigh = true }) { Text("הזן משקל") }
            }
        }
        item {
            SectionCard {
                Title("הישגים")
                Gap(4)
                Text("🔥 רצף תיעוד: $streak ימים")
                val steps = floor(maxOf(0.0, lost) / 2).toInt()
                if (steps > 0) Text("🏅 " + (1..steps).joinToString(" · ") { "${it * 2} ק\"ג" })
                else Sub("כל 2 ק\"ג מקבלים כאן אות.")
                if (lost >= start * 0.05) Text("⭐ ירדת 5% ממשקל ההתחלה, שינוי שמשפיע ממש על הבריאות")
            }
        }
        item { SectionCard { Title("השבועות האחרונים"); Gap(4); for (s in weeks) Text("• $s", fontSize = 14.sp) } }
        item {
            SectionCard {
                Title("שקילות")
                for (w in ws.reversed()) RowSB {
                    Text(Days.label(w.day)); Text(fmt1(w.kg) + " ק\"ג" + if (w.photo != null) " 🔒" else "", fontWeight = FontWeight.Bold)
                }
            }
            Gap(24)
        }
    }
    if (weigh) WeighDialog(repo, Days.today()) { weigh = false }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Stat(label: String, v: String) {
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(v, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Sub(label)
    }
}

@Composable
private fun WeightChart(ws: List<Weight>, start: Double, goal: Double, startDay: Long) {
    val pts = (listOf(Weight(minOf(startDay, ws.firstOrNull()?.day ?: startDay), start)) + ws).sortedBy { it.day }
    if (pts.size < 2) { Sub("הגרף יופיע אחרי השקילה הבאה."); return }
    val lineColor = Teal
    val trendColor = Warm
    Canvas(Modifier.fillMaxWidth().height(180.dp)) {
        val minD = pts.first().day.toFloat(); val maxD = maxOf(pts.last().day.toFloat(), minD + 1)
        val minK = minOf(pts.minOf { it.kg }, goal) - 1; val maxK = pts.maxOf { it.kg } + 1
        fun x(d: Long) = size.width - (d - minD) / (maxD - minD) * size.width // RTL: time flows right→left
        fun y(k: Double) = ((maxK - k) / (maxK - minK) * size.height).toFloat()
        drawLine(Color(0x55000000), Offset(0f, y(goal)), Offset(size.width, y(goal)), 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f)))
        for (i in 1 until pts.size) drawLine(lineColor, Offset(x(pts[i - 1].day), y(pts[i - 1].kg)), Offset(x(pts[i].day), y(pts[i].kg)), 5f)
        for (pt in pts) drawCircle(lineColor, 7f, Offset(x(pt.day), y(pt.kg)))
        // trend: moving average of 3
        if (pts.size >= 3) {
            val tr = pts.indices.map { i -> pts.subList(maxOf(0, i - 2), i + 1).let { s -> s.sumOf { it.kg } / s.size } }
            for (i in 1 until pts.size) drawLine(trendColor, Offset(x(pts[i - 1].day), y(tr[i - 1])), Offset(x(pts[i].day), y(tr[i])), 3f)
        }
    }
    Sub("טורקיז: שקילות · כתום: מגמה · מקווקו: יעד")
}

@Composable
fun PhotosScreen(repo: Repo, nav: Nav) {
    val ctx = LocalContext.current
    val act = ctx as FragmentActivity
    val scope = rememberCoroutineScope()
    var ok by remember { mutableStateOf(false) }
    var photos by remember { mutableStateOf<List<Pair<Weight, android.graphics.Bitmap?>>>(emptyList()) }
    var big by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    DisposableEffect(Unit) {
        (ctx as Activity).window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { ctx.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
    LaunchedEffect(Unit) { authenticate(act, "תמונות פרטיות", { ok = true }, { nav.back() }) }
    LaunchedEffect(ok) {
        if (!ok) return@LaunchedEffect
        photos = withContext(Dispatchers.IO) { repo.dao.weights().filter { it.photo != null }.reversed().map { it to Vault.load(ctx, it.photo!!) } }
    }
    Column(Modifier.fillMaxSize()) {
        TopBar("תמונות התקדמות 🔒", nav)
        if (!ok) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("נדרשת טביעת אצבע") }; return@Column }
        val b = big
        if (b != null) {
            Box(Modifier.fillMaxSize().clickable { big = null }) {
                Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            }
            return@Column
        }
        if (photos.isEmpty()) Sub("   אין עדיין תמונות. אפשר לצלם בזמן הזנת משקל.")
        LazyColumn {
            items(photos) { (w, bmp) ->
                SectionCard {
                    RowSB {
                        Text(Days.label(w.day) + " · " + fmt1(w.kg) + " ק\"ג", fontWeight = FontWeight.Bold)
                        TextButton(onClick = {
                            scope.launch {
                                Vault.delete(ctx, w.photo!!); repo.dao.saveWeight(w.copy(photo = null)); repo.changed()
                                photos = photos.filter { it.first.day != w.day }
                            }
                        }) { Text("מחק תמונה") }
                    }
                    if (bmp != null) Image(bmp.asImageBitmap(), null, Modifier.fillMaxWidth().aspectRatio(0.75f).clickable { big = bmp }, contentScale = ContentScale.Crop)
                }
            }
        }
    }
}
