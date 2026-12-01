package com.dayos.app.ui.system

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dayos.app.data.local.ThemeMode
import com.dayos.app.ui.DayosViewModel
import com.dayos.app.ui.theme.*
import kotlinx.coroutines.delay

@Composable
fun SystemScreen(
    vm: DayosViewModel,
    onOpenInsights: () -> Unit,
    onOpenOrganizer: () -> Unit,
    onOpenKnowledge: () -> Unit,
    onOpenFinance: () -> Unit,
    onOpenFitness: () -> Unit,
    onOpenAlarms: () -> Unit
) {
    val c = DayosTheme.colors
    val context = LocalContext.current
    val settings by vm.settings.collectAsState()
    val habits by vm.activeHabits.collectAsState()
    val habitLogs by vm.todayHabitLogs.collectAsState()
    val syncState by vm.syncState.collectAsState()
    val isSyncing by vm.isSyncing.collectAsState()

    val completedHabits = habitLogs.filter { it.completed }.map { it.habitId }.toSet()

    var showAddHabit by remember { mutableStateOf(false) }
    var showOAuthClientDialog by remember { mutableStateOf(false) }

    // Live Pomodoro Focus Timer state
    var timerRunning by remember { mutableStateOf(false) }
    var totalSeconds by remember { mutableStateOf(25 * 60) }
    var remainingSeconds by remember { mutableStateOf(25 * 60) }

    LaunchedEffect(timerRunning) {
        while (timerRunning && remainingSeconds > 0) {
            delay(1000L)
            remainingSeconds--
            if (remainingSeconds == 0) {
                timerRunning = false
                vm.recordFocusSession("Focus Session", totalSeconds / 60, totalSeconds / 60, null, null)
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "System",
                style = MaterialTheme.typography.displaySmall,
                color = c.textPrimary
            )
        }

        // Connected Life Modules Hub
        item {
            DayosSectionHeader(title = "Modules")
            DayosSurfaceContainer {
                Column {
                    ModuleNavRow("Intelligence & Insights", "Workload balance · Habit heatmaps · Export", Icons.Outlined.Insights, onOpenInsights)
                    DayosHairline()
                    ModuleNavRow("File Organizer & Obsidian", "SAF vault · Copy-only · Smart rules", Icons.Outlined.FolderOpen, onOpenOrganizer)
                    DayosHairline()
                    ModuleNavRow("Knowledge Vault", "Markdown notes · [[Backlinks]] · Daily note", Icons.Outlined.Description, onOpenKnowledge)
                    DayosHairline()
                    ModuleNavRow("Finance Tracker", "Local income, expenses & budgets", Icons.Outlined.AccountBalanceWallet, onOpenFinance)
                    DayosHairline()
                    ModuleNavRow("Fitness Log", "Workouts, sets, PRs & habit sync", Icons.Outlined.FitnessCenter, onOpenFitness)
                    DayosHairline()
                    ModuleNavRow("Puzzle Alarm", "Arithmetic, pattern & memory dismissal", Icons.Outlined.Alarm, onOpenAlarms)
                }
            }
        }

        // Focus Timer Section
        item {
            DayosSectionHeader(title = "Focus Timer")
            DayosSurfaceContainer(elevated = true) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val mins = remainingSeconds / 60
                    val secs = remainingSeconds % 60
                    val progress = if (totalSeconds > 0) (1f - remainingSeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f) else 0f
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "%02d:%02d".format(mins, secs),
                            style = MaterialTheme.typography.displayMedium,
                            color = if (timerRunning) c.accent else c.textPrimary,
                            maxLines = 1,
                            softWrap = false
                        )
                        DayosStatusChip(
                            label = if (timerRunning) "Focusing" else "Ready",
                            color = if (timerRunning) c.accent else c.textSecondary,
                            backgroundColor = if (timerRunning) c.accentMuted else c.surfaceSubtle
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)),
                        color = c.accent,
                        trackColor = c.surfaceSubtle
                    )
                    DayosScrollableChipRow {
                        listOf(25, 50, 90).forEach { m ->
                            FilterChip(
                                selected = totalSeconds == m * 60,
                                onClick = {
                                    timerRunning = false
                                    totalSeconds = m * 60
                                    remainingSeconds = m * 60
                                },
                                label = { Text("${m}m", maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { timerRunning = !timerRunning },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (timerRunning) "Pause" else "Start", maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = {
                                timerRunning = false
                                remainingSeconds = totalSeconds
                            },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Reset", color = c.textPrimary, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        // Habits Section
        item {
            DayosSectionHeader(
                title = "Daily Habits",
                trailing = {
                    Text(
                        text = "+ Add",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.accent,
                        modifier = Modifier.clickable { showAddHabit = true }
                    )
                }
            )
            if (habits.isEmpty()) {
                Text(
                    text = "No habits yet. Habits require explicit completion and sync with your scheduler.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary
                )
            }
        }

        items(habits, key = { it.id }) { habit ->
            val done = habit.id in completedHabits
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.surface)
                    .border(0.75.dp, c.border, RoundedCornerShape(8.dp))
                    .clickable { vm.toggleHabitToday(habit, done) }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, if (done) c.success else c.textTertiary, CircleShape)
                        .background(if (done) c.successMuted else c.background),
                    contentAlignment = Alignment.Center
                ) {
                    if (done) Icon(Icons.Outlined.Check, contentDescription = null, tint = c.success, modifier = Modifier.size(13.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(habit.name, style = MaterialTheme.typography.bodyMedium, color = c.textPrimary)
                    Text(
                        "${habit.frequencyPerWeek}x / week  ·  ${habit.estimatedMinutes}m",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textTertiary
                    )
                }
            }
        }

        // Google Calendar Integration
        item {
            DayosSectionHeader(title = "Google Calendar Two-Way Sync")
            DayosSurfaceContainer {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (vm.oauthManager.isSignedIn()) "Connected" else "Not connected",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (vm.oauthManager.isSignedIn()) c.success else c.textPrimary
                            )
                            Text(
                                text = syncState?.lastError ?: "Only DAYOS-managed blocks are modified. External events stay protected.",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (syncState?.lastError != null) c.danger else c.textSecondary
                            )
                        }
                    }

                    DayosScrollableChipRow {
                        if (vm.oauthManager.isSignedIn()) {
                            Button(
                                onClick = { vm.syncCalendarNow() },
                                enabled = !isSyncing,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(if (isSyncing) "Syncing..." else "Sync Now", maxLines = 1, softWrap = false)
                            }
                            OutlinedButton(
                                onClick = { vm.oauthManager.signOut() },
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("Disconnect", color = c.danger, maxLines = 1, softWrap = false)
                            }
                        } else {
                            Button(
                                onClick = {
                                    if (vm.oauthManager.isConfigured()) {
                                        launchOAuth(context, vm)
                                    } else {
                                        showOAuthClientDialog = true
                                    }
                                },
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("Connect Calendar", maxLines = 1, softWrap = false)
                            }
                            OutlinedButton(
                                onClick = { showOAuthClientDialog = true },
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("Client ID", color = c.textPrimary, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }

        // Appearance Theme
        item {
            DayosSectionHeader(title = "Appearance")
            DayosScrollableChipRow {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.themeMode == mode,
                        onClick = { vm.setThemeMode(mode) },
                        label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }, maxLines = 1, softWrap = false) }
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }

    if (showAddHabit) {
        AddHabitDialog(
            onDismiss = { showAddHabit = false },
            onAdd = { name, freq, mins ->
                vm.addHabit(name, "Personal", freq, mins, null)
                showAddHabit = false
            }
        )
    }

    if (showOAuthClientDialog) {
        OAuthClientIdDialog(
            currentId = vm.oauthManager.clientId,
            onDismiss = { showOAuthClientDialog = false },
            onSave = { id ->
                vm.saveGoogleClientId(id)
                showOAuthClientDialog = false
            }
        )
    }
}

private fun launchOAuth(context: Context, vm: DayosViewModel) {
    runCatching {
        context.startActivity(vm.oauthManager.buildAuthIntent())
    }
}

@Composable
private fun ModuleNavRow(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    val c = DayosTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = c.accent, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.textTertiary)
        }
        Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = c.textTertiary, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun AddHabitDialog(
    onDismiss: () -> Unit,
    onAdd: (String, Int, Int) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var freq by remember { mutableStateOf(5) }
    var mins by remember { mutableStateOf(30) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Habit") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Habit name (e.g. Exercise, Read)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Frequency per week", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(3, 5, 7).forEach { f ->
                        FilterChip(selected = freq == f, onClick = { freq = f }, label = { Text("${f}d") })
                    }
                }
                Text("Session length", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(15, 30, 45, 60).forEach { m ->
                        FilterChip(selected = mins == m, onClick = { mins = m }, label = { Text("${m}m") })
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { if (name.isNotBlank()) onAdd(name, freq, mins) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun OAuthClientIdDialog(
    currentId: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var clientId by remember { mutableStateOf(currentId) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Google OAuth Client ID") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "DAYOS never hardcodes OAuth secrets. Enter your Android OAuth 2.0 Client ID from Google Cloud Console (redirect URI: com.dayos.app://oauth2redirect).",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = clientId,
                    onValueChange = { clientId = it },
                    label = { Text("Client ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(clientId) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
