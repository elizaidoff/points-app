package com.elizaidoff.daata

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Royal = Color(0xFF0A2CD8)
val Deep = Color(0xFF021C9E)
val Ink = Color(0xFF0A1538)
val Sub = Color(0xFF5B6B8C)
val Sky = Color(0xFFEEF2FF)
val Bg = Color(0xFFF3F6FF)
val Line = Color(0xFFDCE4F7)
val Ok = Color(0xFF16A34A)
val Flame = Color(0xFFF97316)

/** purple, green, light blue, turquoise, gold, diamond */
val LevelColors = listOf(
    Color(0xFF8B5CF6), Color(0xFF16A34A), Color(0xFF38BDF8),
    Color(0xFF14B8A6), Color(0xFFF59E0B), Color(0xFF7C3AED)
)
val Diamond = Brush.linearGradient(listOf(Color(0xFFA5F3FC), Color(0xFFC4B5FD), Color(0xFFF0ABFC)))
val Below = Color(0xFFB8C4E0)

fun levelColor(lv: Int): Color = if (lv < 0) Below else if (lv == 5) Color(0xFFA78BFA) else LevelColors[lv]
fun levelName(lv: Int): String = if (lv < 0) "בדרך" else Score.levelNames[lv]

fun icon(name: String): ImageVector = when (name) {
    "sun" -> Icons.Outlined.WbSunny
    "pray" -> Icons.Outlined.AutoStories
    "book" -> Icons.Outlined.MenuBook
    "walk" -> Icons.Outlined.DirectionsWalk
    "moon" -> Icons.Outlined.DarkMode
    "heart" -> Icons.Outlined.FavoriteBorder
    "food" -> Icons.Outlined.Restaurant
    "teeth" -> Icons.Outlined.CleanHands
    "study" -> Icons.Outlined.Lightbulb
    "mind" -> Icons.Outlined.SelfImprovement
    else -> Icons.Outlined.CheckCircle
}

@Composable
fun Card(modifier: Modifier = Modifier, pad: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Color.White)
            .border(1.dp, Line, RoundedCornerShape(22.dp))
            .padding(pad),
        content = content
    )
}

@Composable
fun Title(t: String, modifier: Modifier = Modifier) =
    Text(t, modifier = modifier, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)

@Composable
fun Small(t: String, color: Color = Sub, modifier: Modifier = Modifier) =
    Text(t, modifier = modifier, fontSize = 13.sp, color = color)

/** A dot in the level's color (diamond gets a gradient). */
@Composable
fun LevelDot(lv: Int, size: Dp = 10.dp, empty: Boolean = false) {
    val m = Modifier.size(size).clip(CircleShape)
    when {
        empty -> Box(m.border(1.dp, Line, CircleShape))
        lv == 5 -> Box(m.background(Diamond))
        else -> Box(m.background(levelColor(lv)))
    }
}

/** The day ring: fills up to the goal; the color tells the level. */
@Composable
fun Ring(value: Int, goal: Int, lv: Int, size: Dp, stroke: Dp, track: Color = Color.White.copy(alpha = .18f), content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = stroke.toPx()
            val r = Size(this.size.width - s, this.size.height - s)
            val o = Offset(s / 2, s / 2)
            drawArc(track, -90f, 360f, false, o, r, style = Stroke(s))
            val f = (value.toFloat() / goal).coerceIn(0f, 1f)
            if (f > 0f) {
                if (lv == 5) drawArc(Diamond, -90f, 360f * f, false, o, r, style = Stroke(s, cap = StrokeCap.Round))
                else drawArc(if (lv < 0) Color.White else levelColor(lv), -90f, 360f * f, false, o, r, style = Stroke(s, cap = StrokeCap.Round))
            }
        }
        content()
    }
}

/** A thin progress bar with marks at the color steps. */
@Composable
fun StepBar(value: Int, steps: List<Int>, max: Int, modifier: Modifier = Modifier) {
    val lv = steps.indexOfLast { value >= it }
    Canvas(modifier.fillMaxWidth().height(14.dp)) {
        val h = size.height
        val y = h / 2
        drawLine(Line, Offset(0f, y), Offset(size.width, y), strokeWidth = h * .6f, cap = StrokeCap.Round)
        val f = (value.toFloat() / max).coerceIn(0f, 1f)
        // RTL: fill from the right
        if (f > 0f) drawLine(if (lv < 0) Royal else levelColor(lv), Offset(size.width, y), Offset(size.width * (1 - f), y), strokeWidth = h * .6f, cap = StrokeCap.Round)
        steps.dropLast(1).forEachIndexed { i, st ->
            val x = size.width * (1 - st.toFloat() / max)
            drawCircle(levelColor(i), radius = h * .42f, center = Offset(x, y))
            drawCircle(Color.White, radius = h * .2f, center = Offset(x, y))
        }
    }
}

fun arrow(now: Double?, before: Double?): Pair<String, Color> = when {
    now == null || before == null -> "" to Sub
    now > before + 0.5 -> "▲" to Ok
    now < before - 0.5 -> "▼" to Color(0xFFDC2626)
    else -> "▬" to Sub
}

fun fmt(d: Double?) = if (d == null) "—" else if (d >= 100) d.toInt().toString() else String.format("%.0f", d)
