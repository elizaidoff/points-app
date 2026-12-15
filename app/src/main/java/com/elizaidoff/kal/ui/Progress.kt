package com.elizaidoff.kal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.elizaidoff.kal.data.Profile
import com.elizaidoff.kal.data.Weight
import com.elizaidoff.kal.logic.Days
import com.elizaidoff.kal.logic.Repo
import com.elizaidoff.kal.logic.WeekCalc
import kotlin.math.ceil
import kotlin.math.floor

@Composable
fun ProgressScreen(repo: Repo, nav: Nav) {
    val ctxp = androidx.compose.ui.platform.LocalContext.current
    val t = tick()
    var p by remember { mutableStateOf<Profile?>(null) }
    var ws by remember { mutableStateOf<List<Weight>>(emptyList()) }
    var streak by remember { mutableIntStateOf(0) }
    var w by remember { mutableStateOf<WeekCalc?>(null) }
    var steps by remember { mutableIntStateOf(0) }
    var past by remember { mutableStateOf<List<WeekCalc>>(emptyList()) }
    var weigh by remember { mutableStateOf(false) }
    val today = Days.today()
    LaunchedEffect(t) {
        p = repo.profile(); ws = repo.dao.weights(); streak = repo.streak()
        val cur = repo.week(today); w = cur
        steps = repo.dao.dayStates(cur.weekStart, cur.weekStart + 6).sumOf { it.steps }
        past = (1..4).map { repo.week(cur.weekStart - 7 * it) }
    }
    val pr = p ?: return
    val wk = w ?: return
    val cur = ws.lastOrNull()?.kg ?: pr.startWeightKg
    val lost = pr.startWeightKg - cur
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().background(Navy).padding(16.dp)) {
            Text("ההתקדמות שלי", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                SectionCard {
                    Title("השבוע")
                    Sub(Days.date(wk.weekStart).let { "${it.dayOfMonth}/${it.monthValue}" } + " – " + Days.date(wk.weekStart + 6).let { "${it.dayOfMonth}/${it.monthValue}" })
                    Gap(10)
                    val weighed = ws.any { it.day in wk.weekStart..wk.weekStart + 6 }
                    Row {
                        WeekTile(Icons.Outlined.Restaurant, "תיעוד אוכל", "${wk.documented.size}/7 ימים", Modifier.weight(1f))
                        WeekTile(Icons.Outlined.MonitorWeight, "שקילה שבועית", if (weighed) "1/1" else "0/1", Modifier.weight(1f))
                        WeekTile(Icons.Outlined.DirectionsWalk, "צעדים", if (steps >= 1000) fmt1(steps / 1000.0) + "K" else "$steps", Modifier.weight(1f))
                    }
                }
            }
            item {
                SectionCard {
                    Title("ימים בתוך התקציב")
                    Gap(10)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        for (d in wk.weekStart..wk.weekStart + 6) {
                            val doc = d in wk.documented && d <= today
                            val used = wk.usedByDay[d] ?: 0
                            val inBudget = doc && used <= wk.daily
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Sub(Days.shortName(d))
                                Box(
                                    Modifier.size(32.dp).clip(CircleShape)
                                        .background(if (inBudget) Teal else Color.Transparent)
                                        .border(1.5.dp, if (doc) Teal else Color(0x33000000), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) { if (doc) Text("✓", color = if (inBudget) Color.White else Teal, fontWeight = FontWeight.Bold) }
                            }
                        }
                    }
                    Gap(8)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Dot(true, true); Sub(" בתקציב   "); Dot(true, false); Sub(" מחוץ לתקציב   "); Dot(false, false); Sub(" לא תועד")
                    }
                }
            }
            item {
                SectionCard {
                    RowSB {
                        Title("מגמת משקל")
                        TextButton(onClick = { weigh = true }) { Text("הזן משקל") }
                    }
                    Row {
                        val ctxu = androidx.compose.ui.platform.LocalContext.current
                        fun u(kg: Double) = fmt1(if (com.elizaidoff.kal.logic.Plan.pounds(ctxu)) kg * com.elizaidoff.kal.logic.Plan.LB else kg)
                        Stat("התחלה", u(pr.startWeightKg), Modifier.weight(1f)); Stat("עכשיו", u(cur), Modifier.weight(1f))
                        Stat(if (lost >= 0) "ירדת" else "עלית", u(kotlin.math.abs(lost)), Modifier.weight(1f)); Stat("יעד", u(pr.goalWeightKg), Modifier.weight(1f))
                    }
                    Gap(10)
                    WeightChart(ws, pr)
                    val left = cur - pr.goalWeightKg
                    Gap(6)
                    if (left > 0) Sub("עוד בערך ${ceil(left / 0.9).toInt()}–${ceil(left / 0.5).toInt()} שבועות ליעד.")
                    else Text("הגעת ליעד", color = Teal, fontWeight = FontWeight.Bold)
                }
            }
            item {
                SectionCard {
                    Title("הישגים")
                    Gap(4)
                    Text("רצף תיעוד: $streak ימים")
                    val n = floor(maxOf(0.0, lost) / 2).toInt()
                    if (n > 0) Text("אבני דרך: " + (1..n).joinToString(" · ") { com.elizaidoff.kal.logic.Plan.show(ctxp, it * 2.0) })
                    if (lost >= pr.startWeightKg * 0.05) Text("ירדת 5% ממשקל ההתחלה")
                }
            }
            item {
                SectionCard {
                    Title("שבועות קודמים")
                    for (x in past) RowSB {
                        Text(Days.date(x.weekStart).let { "${it.dayOfMonth}/${it.monthValue}" })
                        Sub("${x.documented.size}/7 מתועדים · ${x.usedByDay.values.sum()} נק׳")
                    }
                }
                Gap(20)
            }
        }
    }
    if (weigh) WeighDialog(repo, today) { weigh = false }
}

@Composable
private fun WeekTile(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, v: String, modifier: Modifier) {
    Column(modifier.padding(4.dp).clip(RoundedCornerShape(16.dp)).background(Sky).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Ic(icon, Teal, 22); Text(v, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Navy); Text(label, fontSize = 11.sp, color = Soft)
    }
}

@Composable
private fun Dot(doc: Boolean, inBudget: Boolean) {
    Box(Modifier.size(12.dp).clip(CircleShape).background(if (inBudget) Teal else Color.Transparent).border(1.dp, if (doc) Teal else Color(0x33000000), CircleShape))
}

@Composable
private fun Stat(label: String, v: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) { Text(v, fontSize = 20.sp, fontWeight = FontWeight.Bold); Sub(label) }
}
