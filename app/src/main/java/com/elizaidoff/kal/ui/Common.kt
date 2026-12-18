package com.elizaidoff.kal.ui

import android.content.Context
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import com.elizaidoff.kal.logic.Bus
import java.io.File

// WW-like palette: royal blue accent, deep navy header
// light, blue-only palette (no grey, no dark navy)
// WW 2026 look: white / ice-blue surfaces, royal blue for the main card and buttons, dark navy points badges
val Teal = Color(0xFF0A2CD8)        // royal blue: buttons, links, selected things
val TealLight = Color(0xFFB7C6FF)
val Navy = Color(0xFF0A2CD8)        // main card / headers: royal blue
val HeaderDeep = Color(0xFF021C9E)  // lower end of the royal gradient
val Ink = Color(0xFF0A1538)         // dark navy text and points badges
val Sky = Color(0xFFEEF2FF)         // tinted cards and icon circles
val Line = Color(0xFFDCE4F7)        // card borders
val Ok = Color(0xFF16A34A)
val Warm = Color(0xFFF59E0B)
val Soft = Color(0xFF5B6785)

private val Light: ColorScheme = lightColorScheme(
    primary = Teal, onPrimary = Color.White, secondary = TealLight, tertiary = Warm,
    background = Color(0xFFF3F6FF), surface = Color.White, surfaceVariant = Sky,
    onBackground = Ink, onSurface = Ink
)
private val Dark: ColorScheme = darkColorScheme(
    primary = TealLight, onPrimary = Color.Black, secondary = Teal, tertiary = Warm
)

@Composable
fun KalTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
}

/** Re-read data whenever anything changes. */
@Composable
fun tick(): Int { val t by Bus.tick.collectAsState(); return t }

fun toast(ctx: Context, s: String) = Toast.makeText(ctx, s, Toast.LENGTH_LONG).show()

fun camFile(ctx: Context): Pair<File, Uri> {
    val dir = File(ctx.cacheDir, "cam").apply { mkdirs() }
    val f = File(dir, "c_" + System.currentTimeMillis() + ".jpg")
    return f to FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
}

fun copyToCache(ctx: Context, uri: Uri): File {
    val dir = File(ctx.cacheDir, "cam").apply { mkdirs() }
    val f = File(dir, "g_" + System.currentTimeMillis() + ".jpg")
    ctx.contentResolver.openInputStream(uri)?.use { i -> f.outputStream().use { i.copyTo(it) } }
    return f
}

fun authenticate(act: FragmentActivity, title: String, onOk: () -> Unit, onFail: () -> Unit = {}) {
    val prompt = BiometricPrompt(act, act.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onOk()
        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = onFail()
    })
    val b = BiometricPrompt.PromptInfo.Builder().setTitle(title)
    if (Build.VERSION.SDK_INT >= 30) {
        b.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
    } else {
        b.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK).setNegativeButtonText("ביטול")
    }
    prompt.authenticate(b.build())
}

@Composable
fun Ring(left: Int, total: Int, size: Dp, stroke: Dp, color: Color = Teal, track: Color = Color(0x22000000), content: @Composable () -> Unit) {
    val frac = if (total <= 0) 0f else (left.toFloat() / total).coerceIn(0f, 1f)
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val s = stroke.toPx()
            val d = this.size.minDimension - s
            val tl = Offset(s / 2, s / 2)
            drawArc(track, 0f, 360f, false, tl, Size(d, d), style = Stroke(s))
            drawArc(color, -90f, 360f * frac, false, tl, Size(d, d), style = Stroke(s, cap = StrokeCap.Round))
        }
        content()
    }
}

@Composable
fun SectionCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, Line),
        elevation = CardDefaults.cardElevation(0.dp)
    ) { Column(Modifier.padding(16.dp)) { content() } }
}

@Composable
fun Title(t: String) = Text(t, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Ink)

@Composable
fun Sub(t: String) = Text(t, fontSize = 13.sp, color = Soft)

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.padding(3.dp).clip(RoundedCornerShape(50)).background(if (selected) Sky else Color.White)
            .border(1.5.dp, if (selected) Teal else Line, RoundedCornerShape(50)).clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) { Text(text, color = if (selected) Teal else Ink, fontSize = 14.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold) }
}

@Composable
fun NumField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, isError: Boolean = false) {
    OutlinedTextField(
        value = value, onValueChange = { v -> onChange(v.filter { it.isDigit() || it == '.' }) },
        label = { Text(label) }, singleLine = true, isError = isError,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = modifier
    )
}

@Composable
fun PointsBadge(p: Int, zero: Boolean = false) {
    PtsCircle(if (zero) 0 else p, 32)
}

/** WW points badge: dark navy circle with the number (green for ZeroPoint). */
@Composable
fun PtsCircle(p: Int, sizeDp: Int = 32) {
    Box(
        Modifier.size(sizeDp.dp).clip(androidx.compose.foundation.shape.CircleShape).background(if (p == 0) Color(0xFFDCFCE7) else Ink),
        contentAlignment = Alignment.Center
    ) { Text(p.toString(), fontWeight = FontWeight.ExtraBold, fontSize = (sizeDp * 0.42).sp, color = if (p == 0) Color(0xFF15803D) else Color.White) }
}

@Composable
fun Gap(h: Int = 8) = Spacer(Modifier.height(h.dp))

@Composable
fun HGap(w: Int = 8) = Spacer(Modifier.width(w.dp))

@Composable
fun RowSB(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, content = content)

fun num(s: String): Double? = s.trim().replace(',', '.').toDoubleOrNull()
fun fmt1(d: Double): String = if (d == d.toLong().toDouble()) d.toLong().toString() else "%.1f".format(d)

@Suppress("unused")
private val keepBorder = BorderStroke(1.dp, Color.Transparent)


/** Thin outlined icon in one colour. */
@Composable
fun Ic(v: androidx.compose.ui.graphics.vector.ImageVector, tint: Color = Teal, size: Int = 22) =
    androidx.compose.material3.Icon(v, null, tint = tint, modifier = Modifier.size(size.dp))
