package com.elizaidoff.kal.ui

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.elizaidoff.kal.data.Profile
import com.elizaidoff.kal.logic.Days
import com.elizaidoff.kal.logic.Repo
import kotlinx.coroutines.launch

sealed class Scr {
    data object Home : Scr()
    data class Add(val day: Long, val meal: Int, val action: String? = null) : Scr()
    data class Log(val foodId: Long, val day: Long, val meal: Int, val entryId: Long? = null) : Scr()
    data class Edit(val foodId: Long?, val day: Long?, val meal: Int?, val prefill: Prefill? = null) : Scr()
    data class Chat(val day: Long, val meal: Int, val shabbat: Boolean = false, val text: String = "", val replaceId: Long = 0) : Scr()
    data object Progress : Scr()
    data object Foods : Scr()
    data object Meals : Scr()
    data object Settings : Scr()
}

/** Values that pre-fill the food editor (from AI label reading / Open Food Facts / barcode). */
data class Prefill(
    val name: String = "", val barcode: String? = null,
    val kcal: Double? = null, val protein: Double? = null, val carbs: Double? = null,
    val sugar: Double? = null, val fat: Double? = null, val satFat: Double? = null,
    val fiber: Double? = null, val addedSugar: Double? = null,
    val sizes: List<Pair<String, Double>> = emptyList(), val source: String = "MANUAL",
    val note: String? = null, val autoLabel: Boolean = false, val icon: String = ""
)

class Nav {
    val stack = mutableStateListOf<Scr>(Scr.Home)
    val top get() = stack.last()
    /** Day shown on "היום" – kept here so it survives going to another screen and back. */
    var day by mutableStateOf(Days.today())
    /** 0 = אוכל, 1 = משקל, 2 = פעילות */
    var tab by mutableStateOf(0)
    /** Switch the bottom-bar root (Home / Progress). */
    fun root(s: Scr) { stack.clear(); stack.add(s) }
    fun go(s: Scr) { stack.add(s) }
    fun back() { if (stack.size > 1) stack.removeAt(stack.size - 1) }
    fun home() { while (stack.size > 1) stack.removeAt(stack.size - 1) }
    fun replace(s: Scr) { back(); go(s) }
}

class MainActivity : FragmentActivity() {
    private var unlocked by mutableStateOf(false)
    private var lockOn by mutableStateOf(false)
    private var quick by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val startMeal = intent.getIntExtra("add_meal", -1)
        setContent {
            val dark = isSystemInDarkTheme()
            KalTheme(dark) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        Root(startMeal)
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        stoppedAt = System.currentTimeMillis()
        com.elizaidoff.kal.logic.Plan.setLastClose(this)
    }

    private var stoppedAt = 0L

    override fun onStart() {
        super.onStart()
        // back after a real break (not just a camera or file picker): show the quick screen again
        val away = System.currentTimeMillis() - com.elizaidoff.kal.logic.Plan.lastClose(this)
        // quick screen only after a real break (3 hours), and only if it is on
        if (com.elizaidoff.kal.logic.Plan.quickOn(this) && away > 3 * 3600_000L) quick = true
        if (stoppedAt > 0 && System.currentTimeMillis() - stoppedAt > 60_000 && lockOn) unlocked = false
        // watch data: steps and workouts from Health Connect, quietly, at most every 10 minutes
        val ctx = applicationContext
        if (System.currentTimeMillis() - com.elizaidoff.kal.sys.Health.lastSync(ctx) > 10 * 60_000L)
            com.elizaidoff.kal.sys.appScope.launch { try { com.elizaidoff.kal.sys.Health.sync(ctx, 7) } catch (_: Exception) {} }
    }

    @Composable
    private fun Root(startMeal: Int) {
        val repo = remember { Repo(applicationContext) }
        var profile by remember { mutableStateOf<Profile?>(null) }
        val t = tick()
        LaunchedEffect(t) { profile = repo.profile(); lockOn = profile?.appLock == true }
        val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
        LaunchedEffect(Unit) {
            if (Build.VERSION.SDK_INT >= 33) notif.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val p = profile ?: return
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            if (!p.onboarded) {
                Onboarding(repo)
                return@Column
            }
            if (p.appLock && !unlocked) {
                LockScreen { unlocked = true }
                return@Column
            }
            val nav = remember { Nav().also { if (startMeal >= 0) { it.go(Scr.Add(Days.today(), startMeal)); quick = false } } }
            if (quick && nav.stack.size == 1) {
                QuickSheet(repo, nav) { quick = false }
                return@Column
            }
            BackHandler(nav.stack.size > 1) { nav.back() }
            val showBar = nav.top is Scr.Home || nav.top is Scr.Progress
            Column(Modifier.weight(1f)) { when (val s = nav.top) {
                is Scr.Home -> HomeScreen(repo, nav)
                is Scr.Add -> AddScreen(repo, nav, s.day, s.meal, s.action)
                is Scr.Log -> LogScreen(repo, nav, s.foodId, s.day, s.meal, s.entryId)
                is Scr.Edit -> EditFoodScreen(repo, nav, s)
                is Scr.Chat -> ChatScreen(repo, nav, s.day, s.meal, s.shabbat, s.text, s.replaceId)
                is Scr.Progress -> ProgressScreen(repo, nav)
                is Scr.Foods -> FoodsScreen(repo, nav)
                is Scr.Meals -> MealsScreen(repo, nav)
                is Scr.Settings -> SettingsScreen(repo, nav)
            } }
            if (showBar) BottomBar(nav)
        }
    }

    @Composable
    private fun LockScreen(onOk: () -> Unit) {
        val ctx = this@MainActivity
        val hasPw = Auth.hasPassword(ctx)
        var user by remember { mutableStateOf(Auth.user(ctx)) }
        var pw by remember { mutableStateOf("") }
        var err by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { authenticate(this@MainActivity, "כניסה לקל", onOk) }
        Column(
            Modifier.fillMaxSize().background(Navy).padding(32.dp),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("קל", fontSize = 64.sp, fontWeight = FontWeight.Black, color = Color.White)
            Gap(24)
            if (hasPw) {
                val tf = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = Color.White,
                    unfocusedBorderColor = Color(0x88FFFFFF), focusedLabelColor = Color.White, unfocusedLabelColor = Color(0xCCFFFFFF), cursorColor = Color.White
                )
                OutlinedTextField(user, { user = it; err = false }, Modifier.fillMaxWidth(), label = { Text("שם משתמש") }, singleLine = true, colors = tf)
                Gap()
                OutlinedTextField(pw, { pw = it; err = false }, Modifier.fillMaxWidth(), label = { Text("סיסמה") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), colors = tf)
                if (err) Text("שם משתמש או סיסמה שגויים", color = Color(0xFFFFB4AB))
                Gap(12)
                Button(onClick = { if (Auth.check(ctx, user, pw)) onOk() else err = true }, Modifier.fillMaxWidth(),
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Navy)) { Text("כניסה") }
                Gap()
            }
            TextButton(onClick = { authenticate(this@MainActivity, "כניסה לקל", onOk) }) { Text("כניסה בטביעת אצבע", color = Color.White, fontSize = 16.sp) }
        }
    }

    fun launch(block: suspend () -> Unit) { lifecycleScope.launch { block() } }
}
