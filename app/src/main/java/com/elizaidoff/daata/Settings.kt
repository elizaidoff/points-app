package com.elizaidoff.daata

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

@Composable
fun SettingsScreen(s: Snapshot, onChange: () -> Unit) {
    val ctx = LocalContext.current
    val store = s.store
    var name by remember { mutableStateOf(store.name) }
    var editing by remember { mutableStateOf<Item?>(null) }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching {
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(store.toJson().toString(1).toByteArray()) }
            toast(ctx, "הגיבוי נשמר")
        }.onFailure { toast(ctx, "שמירה נכשלה") }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val txt = runCatching { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()
            if (txt != null && store.restore(txt)) { name = store.name; onChange(); toast(ctx, "השחזור הצליח") } else toast(ctx, "זה לא קובץ גיבוי של דאתה")
        }
    }

    LazyColumn(Modifier.fillMaxSize().background(Bg), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { ScreenTop("הגדרות") }
        item {
            Card(Modifier.padding(horizontal = 16.dp)) {
                Title("שם")
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(name, { name = it; store.name = it.trim(); store.save(); onChange() },
                    singleLine = true, modifier = Modifier.fillMaxWidth(), placeholder = { Text("איך לקרוא לך") })
            }
        }
        item { Text("פריטים", fontSize = 14.sp, color = Sub, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 2.dp)) }
        item { Small("אפשר לשנות שם, להחליף פריט בפריט אחר עם אותן רמות, ולפצל פריט של רמה אחת לחלקים. סך הנקודות לא משתנה.", modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp)) }
        item {
            Card(Modifier.padding(horizontal = 16.dp), pad = 0.dp) {
                s.items.forEachIndexed { i, it ->
                    if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(Line))
                    Row(Modifier.fillMaxWidth().clickable { editing = it }.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(icon(it.icon), null, tint = Royal, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(it.name, fontSize = 15.sp, color = Ink)
                            val d = when {
                                it.parts.isNotEmpty() -> it.parts.joinToString(" + ") { p -> "${p.name} ${p.pts}" }
                                it.multi -> it.levelsOn(DayKind.WEEKDAY).ifEmpty { it.levels.values.first() }.joinToString(" · ") { l -> "${l.name} ${l.pts}" }
                                else -> "${it.total} נקודות" + if (it.ladder != null) " · סולם" else ""
                            }
                            Small(d)
                        }
                        Icon(Icons.Outlined.Edit, null, tint = Sub, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        item {
            Spacer(Modifier.height(14.dp))
            Card(Modifier.padding(horizontal = 16.dp)) {
                Title("נעילה")
                Spacer(Modifier.height(4.dp))
                var lock by remember { mutableStateOf(store.lock) }
                val can = BiometricManager.from(ctx).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("טביעת אצבע בפתיחה", fontSize = 15.sp, color = Ink)
                        Small(if (can) "האפליקציה תבקש אצבע (או קוד הטלפון) בכל פתיחה" else "בטלפון לא מוגדרת טביעת אצבע או נעילת מסך")
                    }
                    Switch(lock, { v -> lock = v; store.lock = v; store.save() }, enabled = can || lock,
                        colors = SwitchDefaults.colors(checkedTrackColor = Royal))
                }
            }
        }
        item {
            Spacer(Modifier.height(14.dp))
            Card(Modifier.padding(horizontal = 16.dp)) {
                Title("גיבוי ושחזור")
                Small("הנתונים נשמרים רק בטלפון. כדאי לשמור גיבוי מדי פעם (למשל לדרייב).")
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button({ save.launch("daata-${LocalDate.now()}.json") }, colors = ButtonDefaults.buttonColors(containerColor = Royal)) {
                        Icon(Icons.Outlined.Upload, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("שמור גיבוי")
                    }
                    OutlinedButton({ open.launch(arrayOf("application/json", "text/plain", "*/*")) }) {
                        Icon(Icons.Outlined.Download, null, modifier = Modifier.size(18.dp), tint = Royal); Spacer(Modifier.width(6.dp)); Text("שחזר", color = Royal)
                    }
                }
            }
        }
        item {
            Spacer(Modifier.height(14.dp))
            Small("דאתה · יעד יומי ${Score.DAY_GOAL} · יעד שבועי ${Score.WEEK_GOAL} · השבוע מתחיל ביום ראשון", modifier = Modifier.padding(horizontal = 20.dp))
        }
    }

    editing?.let { e ->
        EditItemDialog(e, store.custom[e.id], onDismiss = { editing = null }) { c ->
            store.setCustom(e.id, c); editing = null; onChange()
        }
    }
}

private fun toast(ctx: Context, t: String) = Toast.makeText(ctx, t, Toast.LENGTH_SHORT).show()

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditItemDialog(cur: Item, old: Custom?, onDismiss: () -> Unit, onSave: (Custom?) -> Unit) {
    val base = Defaults.items.first { it.id == cur.id }
    val baseLevels = base.levels[DayKind.WEEKDAY] ?: base.levels.values.first()
    var name by remember { mutableStateOf(cur.name) }
    val levelNames = remember { mutableStateListOf<String>().apply { addAll((cur.levels[DayKind.WEEKDAY] ?: cur.levels.values.first()).map { it.name }) } }
    val parts = remember { mutableStateListOf<Part>().apply { addAll(cur.parts) } }
    val total = base.total
    val sum = parts.sumOf { it.pts }
    val partsOk = parts.isEmpty() || (parts.size >= 2 && sum == total && parts.all { it.name.isNotBlank() })

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("עריכת פריט") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(name, { name = it }, label = { Text("שם") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (base.multi) {
                    Spacer(Modifier.height(10.dp))
                    Small("שמות הרמות (הנקודות נשארות):")
                    baseLevels.forEachIndexed { i, l ->
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(levelNames[i], { levelNames[i] = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                            trailingIcon = { Text("${l.pts}", color = Royal, fontWeight = FontWeight.Bold) })
                    }
                    if (base.levels.size > 1 && base.levels.values.any { it.size != baseLevels.size }) {
                        Spacer(Modifier.height(4.dp)); Small("בשבת/ערב שבת השמות לפי אותו סדר; הנקודות של השבת לא משתנות.")
                    }
                }
                if (base.splittable) {
                    Spacer(Modifier.height(12.dp))
                    Text("פיצול לחלקים", fontWeight = FontWeight.Bold, color = Ink)
                    Small("כל חלק 5, 10 או 15. יחד בדיוק $total. בונוס הרצף נשאר על הפריט כולו.")
                    parts.forEachIndexed { i, p ->
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(p.name, { parts[i] = p.copy(name = it) }, singleLine = true, modifier = Modifier.weight(1f), placeholder = { Text("חלק ${i + 1}") })
                            Spacer(Modifier.width(6.dp))
                            for (v in listOf(5, 10, 15)) if (v < total) {
                                LevelChip("$v", p.pts == v) { parts[i] = p.copy(pts = v) }
                                Spacer(Modifier.width(3.dp))
                            }
                            Icon(Icons.Outlined.Close, "הסר", tint = Sub, modifier = Modifier.size(20.dp).clickable { parts.removeAt(i) })
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (sum < total) TextButton({ parts.add(Part("", minOf(5, total - sum).coerceAtLeast(5))) }) { Text("+ הוסף חלק", color = Royal) }
                        if (parts.isNotEmpty()) TextButton({ parts.clear() }) { Text("חבר בחזרה", color = Royal) }
                        Spacer(Modifier.weight(1f))
                        if (parts.isNotEmpty()) Small("$sum / $total", if (sum == total) Ok else Color(0xFFDC2626))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = partsOk && name.isNotBlank(), onClick = {
                val n = name.trim().takeIf { it != base.name }
                val ln = if (base.multi && levelNames.withIndex().any { (i, v) -> v.trim() != baseLevels[i].name }) levelNames.map { it.trim() } else emptyList()
                val ps = parts.map { it.copy(name = it.name.trim()) }
                onSave(if (n == null && ln.isEmpty() && ps.isEmpty()) null else Custom(n, ln, ps))
            }) { Text("שמור", color = Royal) }
        },
        dismissButton = {
            Row {
                if (old != null) TextButton({ onSave(null) }) { Text("החזר למקור", color = Sub) }
                TextButton(onDismiss) { Text("ביטול", color = Sub) }
            }
        },
        containerColor = Color.White
    )
}
