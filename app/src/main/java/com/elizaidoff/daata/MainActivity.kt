package com.elizaidoff.daata

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

class MainActivity : FragmentActivity() {
    private var unlocked = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = Store.get(this)
        unlocked.value = !store.lock
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(colorScheme = lightColorScheme(primary = Royal, background = Bg, surface = Color.White)) {
                    if (unlocked.value) App(store) else Locked { askFinger() }
                }
            }
        }
        if (!unlocked.value) askFinger()
    }

    private fun askFinger() {
        val auth = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        if (BiometricManager.from(this).canAuthenticate(auth) != BiometricManager.BIOMETRIC_SUCCESS) { unlocked.value = true; return }
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { unlocked.value = true }
        })
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder().setTitle("דאתה").setSubtitle("פתיחה בטביעת אצבע").setAllowedAuthenticators(auth).build()
        )
    }
}

@Composable
fun Locked(onTry: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Bg), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(Icons.Outlined.Fingerprint, null, tint = Royal, modifier = Modifier.size(64.dp))
        Spacer(Modifier.height(12.dp))
        Text("דאתה נעולה", fontSize = 20.sp, color = Ink)
        Spacer(Modifier.height(12.dp))
        Button(onTry, colors = ButtonDefaults.buttonColors(containerColor = Royal)) { Text("פתח") }
    }
}

private data class Tab(val name: String, val icon: ImageVector)

@Composable
fun App(store: Store) {
    var ver by remember { mutableIntStateOf(0) }
    val snap = remember(ver) { Snapshot(store) }
    var tab by remember { mutableIntStateOf(0) }
    var sel by remember { mutableLongStateOf(Days.today()) }
    val pick: (Long) -> Unit = { d -> sel = d.coerceAtMost(Days.today()) }
    val tabs = listOf(Tab("היום", Icons.Outlined.Today), Tab("שבוע", Icons.Outlined.DateRange), Tab("התקדמות", Icons.Outlined.Insights), Tab("הגדרות", Icons.Outlined.Settings))
    Scaffold(
        containerColor = Bg,
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                tabs.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = tab == i, onClick = { tab = i },
                        icon = { Icon(t.icon, null) }, label = { Text(t.name) },
                        colors = NavigationBarItemDefaults.colors(selectedIconColor = Royal, selectedTextColor = Royal, indicatorColor = Sky)
                    )
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad)) {
            when (tab) {
                0 -> HomeScreen(snap, sel, pick) { d, key, lv -> store.set(d, key, lv); ver++ }
                1 -> WeekScreen(snap, sel, pick)
                2 -> ProgressScreen(snap)
                else -> SettingsScreen(snap) { ver++ }
            }
        }
    }
}
