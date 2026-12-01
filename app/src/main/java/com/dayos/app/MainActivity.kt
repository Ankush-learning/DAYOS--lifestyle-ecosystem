package com.dayos.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.dayos.app.data.local.ThemeMode
import com.dayos.app.ui.DayosViewModel
import com.dayos.app.ui.alarm.AlarmScreen
import com.dayos.app.ui.dashboard.DashboardScreen
import com.dayos.app.ui.finance.FinanceScreen
import com.dayos.app.ui.fitness.FitnessScreen
import com.dayos.app.ui.goals.GoalsScreen
import com.dayos.app.ui.insights.InsightsScreen
import com.dayos.app.ui.knowledge.KnowledgeScreen
import com.dayos.app.ui.organizer.FileOrganizerScreen
import com.dayos.app.ui.schedule.ScheduleScreen
import com.dayos.app.ui.stats.ProgressDashboardScreen
import com.dayos.app.ui.system.SystemScreen
import com.dayos.app.ui.tasks.TasksScreen
import com.dayos.app.ui.theme.DayosHairline
import com.dayos.app.ui.theme.DayosTheme
import kotlinx.coroutines.launch

private enum class DayosTab(val label: String, val icon: ImageVector) {
    TODAY("Today", Icons.Outlined.Today),
    SCHEDULE("Schedule", Icons.Outlined.Schedule),
    TASKS("Tasks", Icons.Outlined.CheckCircle),
    STATS("Stats", Icons.Outlined.BarChart),
    SYSTEM("System", Icons.Outlined.Tune)
}

private enum class SystemModuleRoute {
    HUB, INSIGHTS, ORGANIZER, KNOWLEDGE, FINANCE, FITNESS, ALARMS
}

class MainActivity : ComponentActivity() {

    private val viewModel: DayosViewModel by viewModels()

    private val requestNotificationPerm = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* handled gracefully */ }

    private val openOrganizerSignal = mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestNotificationPermissionIfNeeded()
        handleIncomingIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsState()
            val darkTheme = when (settings.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            DayosTheme(darkTheme = darkTheme) {
                DayosRootShell(
                    vm = viewModel,
                    openOrganizerTrigger = openOrganizerSignal.value
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        if (viewModel.oauthManager.isSignedIn()) {
            viewModel.syncCalendarNow()
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return

        // 1. OAuth redirect
        val data = intent.data
        if (data != null && data.scheme == "com.dayos.app" && data.host == "oauth2redirect") {
            lifecycleScope.launch {
                val result = viewModel.oauthManager.handleAuthRedirect(data)
                if (result.isSuccess) {
                    viewModel.syncCalendarNow()
                }
            }
            return
        }

        // 2. Shared files from WhatsApp / Chrome / Files app
        when (intent.action) {
            Intent.ACTION_SEND -> {
                @Suppress("DEPRECATION")
                val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (uri != null) {
                    viewModel.enqueueIncomingFileUris(listOf(uri), confirmedSourceLabel = "Shared via Android")
                    openOrganizerSignal.value++
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                @Suppress("DEPRECATION")
                val uris = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
                if (!uris.isNullOrEmpty()) {
                    viewModel.enqueueIncomingFileUris(uris, confirmedSourceLabel = "Shared via Android")
                    openOrganizerSignal.value++
                }
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                requestNotificationPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

@Composable
private fun DayosRootShell(
    vm: DayosViewModel,
    openOrganizerTrigger: Int = 0
) {
    val c = DayosTheme.colors
    var currentTab by remember { mutableStateOf(DayosTab.TODAY) }
    var openStatsOnGoals by remember { mutableStateOf(false) }
    var systemRoute by remember { mutableStateOf(SystemModuleRoute.HUB) }
    val banner by vm.statusBanner.collectAsState()
    val snackbarEvent by vm.snackbarEvent.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(openOrganizerTrigger) {
        if (openOrganizerTrigger > 0) {
            currentTab = DayosTab.SYSTEM
            systemRoute = SystemModuleRoute.ORGANIZER
        }
    }

    LaunchedEffect(banner) {
        banner?.let { msg ->
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
            vm.clearBanner()
        }
    }

    LaunchedEffect(snackbarEvent) {
        snackbarEvent?.let { ev ->
            val result = snackbarHostState.showSnackbar(
                message = ev.message,
                actionLabel = ev.actionLabel,
                duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) {
                ev.onAction?.invoke()
            }
            vm.clearSnackbarEvent()
        }
    }

    Scaffold(
        containerColor = c.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            androidx.compose.foundation.layout.Column(
                modifier = Modifier.background(c.surface)
            ) {
                DayosHairline()
                NavigationBar(
                    containerColor = c.surface,
                    tonalElevation = 0.dp
                ) {
                    DayosTab.entries.forEach { tab ->
                        val selected = currentTab == tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                currentTab = tab
                                if (tab == DayosTab.STATS) openStatsOnGoals = false
                                if (tab == DayosTab.SYSTEM) systemRoute = SystemModuleRoute.HUB
                            },
                            icon = {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.label
                                )
                            },
                            label = {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.5.sp),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = c.accent,
                                selectedTextColor = c.accent,
                                unselectedIconColor = c.textTertiary,
                                unselectedTextColor = c.textTertiary,
                                indicatorColor = c.accentMuted
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Crossfade(
                targetState = currentTab to systemRoute,
                animationSpec = tween(durationMillis = 180),
                label = "dayos_screen_transition"
            ) { (tab, route) ->
                when (tab) {
                    DayosTab.TODAY -> DashboardScreen(
                        vm = vm,
                        onOpenSchedule = { currentTab = DayosTab.SCHEDULE },
                        onOpenTasks = { currentTab = DayosTab.TASKS },
                        onOpenGoals = {
                            openStatsOnGoals = true
                            currentTab = DayosTab.STATS
                        }
                    )
                    DayosTab.SCHEDULE -> ScheduleScreen(vm = vm)
                    DayosTab.TASKS -> TasksScreen(vm = vm)
                    DayosTab.STATS -> ProgressDashboardScreen(vm = vm, initialShowGoals = openStatsOnGoals)
                    DayosTab.SYSTEM -> when (route) {
                        SystemModuleRoute.HUB -> SystemScreen(
                            vm = vm,
                            onOpenInsights = { systemRoute = SystemModuleRoute.INSIGHTS },
                            onOpenOrganizer = { systemRoute = SystemModuleRoute.ORGANIZER },
                            onOpenKnowledge = { systemRoute = SystemModuleRoute.KNOWLEDGE },
                            onOpenFinance = { systemRoute = SystemModuleRoute.FINANCE },
                            onOpenFitness = { systemRoute = SystemModuleRoute.FITNESS },
                            onOpenAlarms = { systemRoute = SystemModuleRoute.ALARMS }
                        )
                        SystemModuleRoute.INSIGHTS -> InsightsScreen(vm = vm, onBack = { systemRoute = SystemModuleRoute.HUB })
                        SystemModuleRoute.ORGANIZER -> FileOrganizerScreen(vm = vm, onBack = { systemRoute = SystemModuleRoute.HUB })
                        SystemModuleRoute.KNOWLEDGE -> KnowledgeScreen(vm = vm, onBack = { systemRoute = SystemModuleRoute.HUB })
                        SystemModuleRoute.FINANCE -> FinanceScreen(vm = vm, onBack = { systemRoute = SystemModuleRoute.HUB })
                        SystemModuleRoute.FITNESS -> FitnessScreen(vm = vm, onBack = { systemRoute = SystemModuleRoute.HUB })
                        SystemModuleRoute.ALARMS -> AlarmScreen(vm = vm, onBack = { systemRoute = SystemModuleRoute.HUB })
                    }
                }
            }
        }
    }
}
