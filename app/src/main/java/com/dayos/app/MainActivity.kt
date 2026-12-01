package com.dayos.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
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
import androidx.compose.ui.unit.dp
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
import com.dayos.app.ui.system.SystemScreen
import com.dayos.app.ui.tasks.TasksScreen
import com.dayos.app.ui.theme.DayosHairline
import com.dayos.app.ui.theme.DayosTheme
import kotlinx.coroutines.launch

private enum class DayosTab(val label: String, val icon: ImageVector) {
    TODAY("Today", Icons.Outlined.Today),
    SCHEDULE("Schedule", Icons.Outlined.Schedule),
    TASKS("Tasks", Icons.Outlined.CheckCircle),
    GOALS("Goals", Icons.Outlined.Flag),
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestNotificationPermissionIfNeeded()
        handleOAuthIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsState()
            val darkTheme = when (settings.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            DayosTheme(darkTheme = darkTheme) {
                DayosRootShell(vm = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleOAuthIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        if (viewModel.oauthManager.isSignedIn()) {
            viewModel.syncCalendarNow()
        }
    }

    private fun handleOAuthIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "com.dayos.app" && data.host == "oauth2redirect") {
            lifecycleScope.launch {
                val result = viewModel.oauthManager.handleAuthRedirect(data)
                if (result.isSuccess) {
                    viewModel.syncCalendarNow()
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
private fun DayosRootShell(vm: DayosViewModel) {
    val c = DayosTheme.colors
    var currentTab by remember { mutableStateOf(DayosTab.TODAY) }
    var systemRoute by remember { mutableStateOf(SystemModuleRoute.HUB) }
    val banner by vm.statusBanner.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(banner) {
        banner?.let { msg ->
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
            vm.clearBanner()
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
                                    style = MaterialTheme.typography.labelMedium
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
            when (currentTab) {
                DayosTab.TODAY -> DashboardScreen(
                    vm = vm,
                    onOpenSchedule = { currentTab = DayosTab.SCHEDULE },
                    onOpenTasks = { currentTab = DayosTab.TASKS },
                    onOpenGoals = { currentTab = DayosTab.GOALS }
                )
                DayosTab.SCHEDULE -> ScheduleScreen(vm = vm)
                DayosTab.TASKS -> TasksScreen(vm = vm)
                DayosTab.GOALS -> GoalsScreen(vm = vm)
                DayosTab.SYSTEM -> when (systemRoute) {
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
