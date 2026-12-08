package com.mycalllog.app.ui

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.mycalllog.app.Prefs
import com.mycalllog.app.R
import com.mycalllog.app.archive.Archive
import com.mycalllog.app.archive.Health
import com.mycalllog.app.archive.HealthState
import com.mycalllog.app.ui.calls.CallsScreen
import com.mycalllog.app.ui.calls.CallsViewModel
import com.mycalllog.app.ui.dashboard.DashboardScreen
import com.mycalllog.app.ui.settings.*
import com.mycalllog.app.ui.stats.StatsScreen
import com.mycalllog.app.ui.theme.LocalMyLog
import com.mycalllog.app.ui.theme.Motion
import com.mycalllog.app.ui.theme.MyLogTheme
import com.mycalllog.app.ui.theme.TypeScale
import com.mycalllog.app.ui.theme.dur
import com.mycalllog.app.ui.timesheet.TimeSheetScreen
import com.mycalllog.app.ui.report.ReportScreen
import com.mycalllog.app.ui.importer.ImportScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

class MainActivity : FragmentActivity() {

    private val locked = MutableStateFlow(false)
    private var stoppedAt = 0L
    private val deepLink = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefs = Prefs.get(this)
        locked.value = prefs.appLock.value
        handle(intent)
        setContent {
            val theme by prefs.theme.collectAsState()
            val fs by prefs.fontScale.collectAsState()
            val rm by prefs.reduceMotion.collectAsState()
            val secure by prefs.secureScreen.collectAsState()
            LaunchedEffect(secure) {
                if (secure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MyLogTheme(theme, fs.factor, rm) {
                    val isLocked by locked.collectAsState()
                    var onboarded by remember { mutableStateOf(prefs.onboarded) }
                    Box(Modifier.fillMaxSize().background(LocalMyLog.current.background)) {
                        when {
                            isLocked -> LockScreen { authenticate() }
                            !onboarded -> OnboardingScreen { prefs.onboarded = true; onboarded = true; Archive.now(this@MainActivity, full = true, delaySec = 0) }
                            else -> AppRoot(deepLink)
                        }
                    }
                }
            }
        }
        if (locked.value) authenticate()
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handle(intent) }

    private fun handle(i: Intent?) {
        val d = i?.data ?: return
        if (d.scheme == "mylog") deepLink.value = d.host
        else if (d.scheme == "content" || d.scheme == "file") { AppState.pendingImport.value = d; deepLink.value = "restore" }
    }

    override fun onStart() {
        super.onStart()
        val p = Prefs.get(this)
        if (p.appLock.value && stoppedAt > 0 && System.currentTimeMillis() - stoppedAt > 30_000) { locked.value = true; authenticate() }
        Archive.observe(this)
        Archive.now(this, delaySec = 1)
    }

    override fun onStop() { super.onStop(); stoppedAt = System.currentTimeMillis() }

    fun authenticate() {
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { locked.value = false }
        })
        runCatching {
            prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("فتح MyLog")
                .setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL).build())
        }.onFailure { locked.value = false } // no lock configured on the device
    }
}

@Composable
fun LockScreen(onUnlock: () -> Unit) {
    val c = LocalMyLog.current
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
        Box(Modifier.clip(RoundedCornerShape(16.dp)).background(Color.White).padding(12.dp)) {
            Image(painterResource(R.drawable.logo_full), "MyLog", Modifier.size(96.dp, 107.dp))
        }
        Spacer(Modifier.height(32.dp))
        LIcon(R.drawable.ic_lock, c.secondary, 32.dp)
        Spacer(Modifier.height(12.dp))
        Text("التطبيق مقفل", style = TypeScale.name, color = c.text)
        Spacer(Modifier.height(24.dp))
        MyLogButton("فتح", icon = R.drawable.ic_fingerprint, onClick = onUnlock)
    }
}

data class Tab(val route: String, val label: String, val icon: Int)

@Composable
fun AppRoot(deepLink: MutableStateFlow<String?>) {
    val c = LocalMyLog.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val nav = rememberNavController()
    val callsVm: CallsViewModel = viewModel()
    val sel by callsVm.selection.collectAsState()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    var health by remember { mutableStateOf(HealthState.OK) }
    LaunchedEffect(Unit) {
        while (true) { health = withContext(Dispatchers.IO) { Health.quick(ctx) }; delay(30_000) }
    }
    val link by deepLink.collectAsState()
    LaunchedEffect(link) {
        when (link) {
            null -> {}
            "search", "missed", "calls" -> { AppState.callsAction.value = link; nav.goRoot(Routes.CALLS) }
            "stats" -> nav.goRoot(Routes.STATS)
            "dashboard" -> nav.goRoot(Routes.DASH)
            "backup", "restore" -> nav.navigate(Routes.BACKUP)
            "health" -> nav.navigate(Routes.HEALTH)
        }
        deepLink.value = null
    }
    val tabs = listOf(
        Tab(Routes.CALLS, "الرئيسية", R.drawable.ic_phone),
        Tab(Routes.STATS, "الإحصائيات", R.drawable.ic_chart_stats), Tab(Routes.SETTINGS, "الإعدادات", R.drawable.ic_settings),
    )
    val showBar = route in Routes.ROOTS && !(route == Routes.CALLS && sel.active)

    // Back: close selection/search first, then return to the log from other roots, then exit.
    BackHandler(enabled = route == Routes.CALLS && (sel.active || callsVm.query.value.isNotEmpty() || callsVm.focused.value != null)) {
        when {
            sel.active -> callsVm.clearSelection()
            callsVm.query.value.isNotEmpty() -> callsVm.query.value = ""
            else -> callsVm.focused.value = null
        }
    }
    BackHandler(enabled = route in listOf(Routes.DASH, Routes.STATS, Routes.SETTINGS)) { nav.goRoot(Routes.CALLS) }

    val selecting by AppState.selecting.collectAsState()
    val isHome = route == Routes.CALLS
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
      Box(Modifier.weight(1f)) {
        Box(Modifier.fillMaxSize().imePadding()) {
            NavHost(nav, startDestination = Routes.CALLS,
                enterTransition = { fadeIn(tween(Motion.NAV)) }, exitTransition = { fadeOut(tween(Motion.NAV)) }) {
                composable(Routes.CALLS) {
                  androidx.compose.runtime.CompositionLocalProvider(
                    LocalMyLog provides (if (c.isDark) c else com.mycalllog.app.ui.theme.HomeDesignColors)) {
                    CallsScreen(callsVm, health, onHealth = { nav.navigate(Routes.HEALTH) },
                        onTimeSheet = { nav.navigate(Routes.timesheet(it)) }, onReport = { nav.navigate(Routes.REPORT) },
                        onSettingsDensity = { nav.navigate(Routes.APPEARANCE) }, onImport = { nav.navigate(Routes.IMPORT) })
                  }
                }
                composable(Routes.DASH) { DashboardScreen(health, nav) }
                composable(Routes.STATS) { StatsScreen(nav, callsVm) }
                composable(Routes.SETTINGS) { SettingsScreen(nav, health) }
                composable(Routes.TIMESHEET, arguments = listOf(navArgument("norm") { type = NavType.StringType },
                    navArgument("draft") { type = NavType.LongType; defaultValue = 0L })) { e ->
                    TimeSheetScreen(e.arguments?.getString("norm") ?: "", e.arguments?.getLong("draft") ?: 0L) { nav.popBackStack() }
                }
                composable(Routes.REPORT) { ReportScreen { nav.popBackStack() } }
                composable(Routes.IMPORT) { ImportScreen(onBack = { nav.popBackStack() }, onHistory = { nav.navigate(Routes.IMPORT_HISTORY) }) }
                composable(Routes.IMPORT_HISTORY) { ImportHistoryScreen { nav.popBackStack() } }
                composable(Routes.BACKUP) { BackupScreen { nav.popBackStack() } }
                composable(Routes.HEALTH) { HealthScreen { nav.popBackStack() } }
                composable(Routes.TAGS) { TagsScreen { nav.popBackStack() } }
                composable(Routes.FILTERS) { SavedFiltersScreen(onBack = { nav.popBackStack() }, onApply = { f -> AppState.filterForCalls.value = f; nav.goRoot(Routes.CALLS) }) }
                composable(Routes.APPEARANCE) { AppearanceScreen { nav.popBackStack() } }
                composable(Routes.ACTIONS) { ActionsSettingsScreen { nav.popBackStack() } }
                composable(Routes.DASH_CFG) { DashboardConfigScreen { nav.popBackStack() } }
                composable(Routes.SECURITY) { SecurityScreen { nav.popBackStack() } }
                composable(Routes.WIDGETS) { WidgetsScreen { nav.popBackStack() } }
                composable(Routes.ABOUT) { AboutScreen { nav.popBackStack() } }
                composable(Routes.DRAFTS) { DraftsScreen(onBack = { nav.popBackStack() }, onOpen = { n, id -> nav.navigate(Routes.timesheet(n, id)) }) }
                composable(Routes.PREFS_LANG) { LanguageScreen { nav.popBackStack() } }
            }
        }
        AnimatedVisibility(showBar && isHome && !selecting, Modifier.align(Alignment.BottomCenter), enter = slideInVertically(tween(dur(Motion.NAV))) { it }, exit = slideOutVertically(tween(dur(Motion.NAV))) { it }) {
            androidx.compose.runtime.CompositionLocalProvider(
                LocalMyLog provides (if (c.isDark) c else com.mycalllog.app.ui.theme.HomeDesignColors)) {
                com.mycalllog.app.ui.home.FloatingTabBar(
                    tabs.map { Triple(it.label, it.icon, route == it.route) },
                    onClick = { i -> val t = tabs[i]; if (route == t.route) AppState.scrollTop.value = t.route else nav.goRoot(t.route) })
            }
        }
      }
        AnimatedVisibility(showBar && !isHome, enter = slideInVertically(tween(dur(Motion.NAV))) { it }, exit = slideOutVertically(tween(dur(Motion.NAV))) { it }) {
            NavigationBar(containerColor = c.background, tonalElevation = 0.dp) {
                tabs.forEach { t ->
                    val selected = route == t.route
                    NavigationBarItem(selected = selected, onClick = {
                        if (selected) AppState.scrollTop.value = t.route else nav.goRoot(t.route)
                    }, icon = { LIcon(t.icon, if (selected) c.gold else c.secondary, 24.dp) },
                        label = { Text(t.label, style = TypeScale.nav, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = c.gold.copy(alpha = 0.12f), selectedTextColor = c.gold, unselectedTextColor = c.secondary))
                }
            }
        }
        if (!showBar) Spacer(Modifier.navigationBarsPadding())
    }
}

fun NavHostController.goRoot(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
