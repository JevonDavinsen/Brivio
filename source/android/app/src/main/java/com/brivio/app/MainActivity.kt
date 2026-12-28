package com.brivio.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.material3.Icon
import androidx.compose.ui.unit.dp
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.brivio.app.ui.analysis.AnalysisScreen
import com.brivio.app.ui.checklist.ChecklistScreen
import com.brivio.app.ui.edit.EditActivityScreen
import com.brivio.app.ui.history.HistoryScreen
import com.brivio.app.ui.home.HomeScreen
import com.brivio.app.ui.items.ItemsScreen
import com.brivio.app.ui.onboarding.Consent
import com.brivio.app.ui.onboarding.OnboardingScreen
import com.brivio.app.reminder.ReviewReminder
import com.brivio.app.ui.theme.BrivioTheme
import com.brivio.app.ui.usage.UsageScreen

class MainActivity : ComponentActivity() {
    /** Sesi yang diminta dibuka dari notifikasi pengingat review. */
    private var reviewRequest by mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) readReviewRequest(intent)
        val consented = brivioApp.prefs.contains(Consent.KEY_CONSENT_AT)
        setContent {
            BrivioTheme {
                BrivioNav(
                    startOnboarding = !consented,
                    reviewRequest = reviewRequest,
                    onReviewOpened = { reviewRequest = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readReviewRequest(intent)
    }

    private fun readReviewRequest(intent: Intent?) {
        val id = intent?.getLongExtra(ReviewReminder.EXTRA_SESSION_ID, -1L) ?: -1L
        if (id > 0) reviewRequest = id
    }
}

private object Routes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val ITEMS = "items"
    const val HISTORY = "history"
    const val ANALYSIS = "analysis"
    const val CHECKLIST = "checklist/{sessionId}"
    const val USAGE = "usage/{sessionId}"
    const val EDIT = "edit/{activityId}"
    fun checklist(id: Long) = "checklist/$id"
    fun usage(id: Long) = "usage/$id"
    fun edit(id: Long?) = "edit/${id ?: -1}"
}

@Composable
private fun BrivioNav(startOnboarding: Boolean, reviewRequest: Long?, onReviewOpened: () -> Unit) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route

    // Notifikasi pengingat diketuk: buka layar review (setelah persetujuan awal selesai).
    LaunchedEffect(reviewRequest, route) {
        val id = reviewRequest ?: return@LaunchedEffect
        if (route == null || route == Routes.ONBOARDING) return@LaunchedEffect
        if (route != Routes.USAGE || backStack?.arguments?.getLong("sessionId") != id) {
            nav.navigate(Routes.usage(id)) { launchSingleTop = true }
        }
        onReviewOpened()
    }
    val tabs = listOf(
        Triple(Routes.HOME, "Beranda", Icons.Default.Home),
        Triple(Routes.ITEMS, "Barang", Icons.AutoMirrored.Filled.List),
        Triple(Routes.HISTORY, "Riwayat", Icons.Default.DateRange),
        Triple(Routes.ANALYSIS, "Analisis", BarChartIcon),
    )
    val showBottomBar = tabs.any { it.first == route }

    fun switchTab(target: String) {
        nav.navigate(target) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        // Inset status bar diurus Scaffold tiap layar; di sini cukup ruang untuk bottom bar.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                // Gaya tab bar iOS: latar polos, tanpa "pil" indikator, ikon aktif berwarna aksen.
                androidx.compose.foundation.layout.Column {
                androidx.compose.material3.HorizontalDivider(color = androidx.compose.material3.MaterialTheme.colorScheme.outlineVariant)
                NavigationBar(
                    containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 0.dp,
                ) {
                    tabs.forEach { (target, label, icon) ->
                        NavigationBarItem(
                            selected = route == target,
                            onClick = { switchTab(target) },
                            icon = { Icon(icon, contentDescription = null) },
                            label = { Text(label, style = androidx.compose.material3.MaterialTheme.typography.labelSmall) },
                            colors = androidx.compose.material3.NavigationBarItemDefaults.colors(
                                selectedIconColor = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                                selectedTextColor = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                                indicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                                unselectedIconColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }
                }
            }
        },
    ) { padding ->
        // Navigasi hanya dijalankan dari layar yang sedang aktif (RESUMED), supaya ketukan
        // cepat saat animasi pindah layar tidak memicu navigasi dobel / layar kosong.
        fun NavBackStackEntry.go(route: String) {
            if (lifecycle.currentState == Lifecycle.State.RESUMED) nav.navigate(route)
        }
        fun NavBackStackEntry.back() {
            if (lifecycle.currentState == Lifecycle.State.RESUMED && nav.previousBackStackEntry != null) nav.popBackStack()
        }

        NavHost(navController = nav, startDestination = if (startOnboarding) Routes.ONBOARDING else Routes.HOME) {
            composable(Routes.ONBOARDING) {
                OnboardingScreen(onDone = {
                    nav.navigate(Routes.HOME) { popUpTo(Routes.ONBOARDING) { inclusive = true } }
                })
            }
            composable(Routes.HOME) { entry ->
                HomeScreen(
                    contentPadding = padding,
                    onOpenChecklist = { entry.go(Routes.checklist(it)) },
                    onEditActivity = { entry.go(Routes.edit(it)) },
                    onConfirmUsage = { entry.go(Routes.usage(it)) },
                )
            }
            composable(Routes.ITEMS) {
                ItemsScreen(contentPadding = padding)
            }
            composable(Routes.ANALYSIS) {
                AnalysisScreen(contentPadding = padding)
            }
            composable(Routes.HISTORY) { entry ->
                HistoryScreen(
                    contentPadding = padding,
                    onOpenSession = { entry.go(Routes.checklist(it)) },
                    onConfirmUsage = { entry.go(Routes.usage(it)) },
                )
            }
            composable(Routes.CHECKLIST, arguments = listOf(navArgument("sessionId") { type = NavType.LongType })) { entry ->
                ChecklistScreen(sessionId = entry.arguments!!.getLong("sessionId"), onBack = { entry.back() })
            }
            composable(Routes.USAGE, arguments = listOf(navArgument("sessionId") { type = NavType.LongType })) { entry ->
                UsageScreen(sessionId = entry.arguments!!.getLong("sessionId"), onBack = { entry.back() })
            }
            composable(Routes.EDIT, arguments = listOf(navArgument("activityId") { type = NavType.LongType })) { entry ->
                val id = entry.arguments!!.getLong("activityId").takeIf { it > 0 }
                EditActivityScreen(activityId = id, onBack = { entry.back() })
            }
        }
    }
}

/** Ikon grafik batang (ikon bawaan material-icons-core tidak punya). */
private val BarChartIcon = materialIcon(name = "Brivio.BarChart") {
    materialPath {
        moveTo(5f, 9.2f); horizontalLineTo(8f); verticalLineTo(19f); horizontalLineTo(5f); close()
        moveTo(10.6f, 5f); horizontalLineTo(13.4f); verticalLineTo(19f); horizontalLineTo(10.6f); close()
        moveTo(16.2f, 13f); horizontalLineTo(19f); verticalLineTo(19f); horizontalLineTo(16.2f); close()
    }
}
