package com.elizaidoff.kal.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.SwipeLeft
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DirectionsWalk
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.elizaidoff.kal.data.Food
import com.elizaidoff.kal.data.Profile
import com.elizaidoff.kal.data.SavedMeal
import com.elizaidoff.kal.logic.Days
import com.elizaidoff.kal.logic.Repo
import com.elizaidoff.kal.logic.WeekCalc
import kotlinx.coroutines.launch
import java.time.LocalTime
import kotlin.math.abs

/**
 * Opening screen with actions that fit the time of day. Swipe it away in any direction
 * to reach the main screen.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickSheet(repo: Repo, nav: Nav, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val t = tick()
    val today = Days.today()
    val meal = Repo.mealForNow()
    val hour = LocalTime.now().hour
    var p by remember { mutableStateOf<Profile?>(null) }
    var w by remember { mutableStateOf<WeekCalc?>(null) }
    var foods by remember { mutableStateOf<List<Food>>(emptyList()) }
    var meals by remember { mutableStateOf<List<SavedMeal>>(emptyList()) }
    var steps by remember { mutableStateOf(0) }
    var weighed by remember { mutableStateOf(true) }
    var missed by remember { mutableStateOf<Long?>(null) }
    var stepsDialog by remember { mutableStateOf(false) }
    var weighDialog by remember { mutableStateOf(false) }
    LaunchedEffect(t) {
        p = repo.profile(); w = repo.week(today)
        foods = repo.ranked(meal).all.take(6)
        meals = repo.dao.meals().filter { !it.isShabbat }.take(3)
        steps = repo.day(today).steps
        weighed = repo.dao.weights().any { it.day == today }
        missed = repo.missedDay()
    }
    val pr = p ?: return
    val wk = w ?: return

    val dx = remember { Animatable(0f) }
    val dy = remember { Animatable(0f) }
    val limit = with(LocalDensity.current) { 110.dp.toPx() }
    fun leave(go: Scr? = null) { onDismiss(); go?.let { nav.go(it) } }

    Box(
        Modifier.fillMaxSize()
            .graphicsLayer {
                translationX = dx.value; translationY = dy.value
                alpha = 1f - (maxOf(abs(dx.value), abs(dy.value)) / (limit * 3)).coerceIn(0f, 0.7f)
            }
            .background(MaterialTheme.colorScheme.background)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = {
                        scope.launch {
                            if (abs(dx.value) > limit || abs(dy.value) > limit) onDismiss()
                            else { launch { dx.animateTo(0f) }; dy.animateTo(0f) }
                        }
                    },
                    onDrag = { change, d: Offset ->
                        change.consume()
                        scope.launch { dx.snapTo(dx.value + d.x); dy.snapTo(dy.value + d.y) }
                    }
                )
            }
    ) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
            val hello = when (hour) { in 4..11 -> "בוקר טוב"; in 12..16 -> "צהריים טובים"; in 17..21 -> "ערב טוב"; else -> "לילה טוב" }
            Text(hello + if (pr.name.isNotBlank()) ", " + pr.name else "", fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(wk.todayLeft.toString(), fontSize = 56.sp, fontWeight = FontWeight.Black, color = Teal)
                HGap(); Sub("נקודות נשארו היום · בבנק ${wk.bankLeft}")
            }
            Gap(12)

            // time-dependent prompts first
            val m = missed
            if (m != null) Big("${Days.label(m)} לא תועד") { leave() }
            if (Days.dow(today) == pr.weighDay && !weighed && hour < 13) Big("יום שקילה") { weighDialog = true }
            if (hour >= 18 && steps == 0) Big("צעדים של היום") { stepsDialog = true }

            Title("מה אכלת ל" + Repo.mealName(meal) + "?")
            FlowRow {
                for (f in foods) Chip(f.name, false) {
                    scope.launch {
                        val last = repo.lastUse(f.id)
                        if (last != null) repo.relog(last, today, meal) else {
                            val s = repo.sizes(f).getOrNull(1)
                            repo.logFood(today, meal, f, s, 1.0, s?.grams ?: 100.0, emptyList())
                        }
                        toast(ctx, "נרשם: " + f.name)
                    }
                }
                for (sm in meals) Chip(sm.name, false) {
                    scope.launch { repo.logSavedMeal(sm.id, today, meal, false); toast(ctx, "נרשם: " + sm.name) }
                }
            }
            Gap(12)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Tile(Icons.Filled.Add, "הוספה", Modifier.weight(1f)) { leave(Scr.Add(today, meal)) }
                Tile(Icons.Outlined.ChatBubbleOutline, "צ'אט", Modifier.weight(1f)) { leave(Scr.Chat(today, meal)) }
                Tile(Icons.Outlined.DirectionsWalk, "צעדים", Modifier.weight(1f)) { stepsDialog = true }
            }
            Gap(24)
            Box(Modifier.fillMaxWidth().clickable { onDismiss() }, contentAlignment = Alignment.Center) {
                Ic(Icons.Filled.SwipeLeft, Soft, 22)
            }
        }
    }
    if (stepsDialog) StepsDialog(steps, { stepsDialog = false }) { s -> scope.launch { repo.setSteps(today, s) }; stepsDialog = false }
    if (weighDialog) WeighDialog(repo, today) { weighDialog = false }
}

@Composable
private fun Big(text: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(16.dp))
            .background(TealLight.copy(alpha = 0.25f)).clickable { onClick() }.padding(16.dp)
    ) { Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun Tile(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(Teal).clickable { onClick() }.padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Ic(icon, Color.White, 26)
        Text(label, color = Color.White, fontWeight = FontWeight.Bold)
    }
}

@Suppress("unused") private val keepSize = Modifier.size(1.dp)
