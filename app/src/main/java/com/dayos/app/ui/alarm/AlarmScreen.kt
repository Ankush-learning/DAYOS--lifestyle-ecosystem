package com.dayos.app.ui.alarm

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dayos.app.alarm.PuzzleAlarmActivity
import com.dayos.app.alarm.PuzzleAlarmReceiver
import com.dayos.app.ui.DayosViewModel
import com.dayos.app.ui.theme.*

@Composable
fun AlarmScreen(
    vm: DayosViewModel,
    onBack: () -> Unit
) {
    val c = DayosTheme.colors
    val context = LocalContext.current
    val alarms by vm.alarms.collectAsState()
    val habits by vm.activeHabits.collectAsState()
    val settings by vm.settings.collectAsState()

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            vm.setCustomAlarmMedia(uri)
        }
    }

    var showCreate by remember { mutableStateOf(false) }

    // Check Android 14/15 sleep-mode alarm permissions
    val alarmMgr = remember { context.getSystemService(Context.ALARM_SERVICE) as AlarmManager }
    val notifMgr = remember { context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager }
    val powerMgr = remember { context.getSystemService(Context.POWER_SERVICE) as PowerManager }

    val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) alarmMgr.canScheduleExactAlarms() else true
    val canFullScreen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) notifMgr.canUseFullScreenIntent() else true
    val batteryUnrestricted = powerMgr.isIgnoringBatteryOptimizations(context.packageName)
    val allPermissionsReady = canExact && canFullScreen && batteryUnrestricted

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = c.textPrimary)
                    }
                    Text("Puzzle Alarm", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
                }
            }

            // Sleep-Mode & Closed-App Reliability Permissions (Android 14/15)
            if (!allPermissionsReady) {
                item {
                    DayosSectionHeader(title = "Required for Sleep-Mode Alarms")
                    DayosSurfaceContainer(elevated = true) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Android 15 blocks closed-app / lock-screen alarms until these permissions are granted:",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.warning
                            )
                            if (!canExact) {
                                OutlinedButton(
                                    onClick = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                            context.startActivity(
                                                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                                    data = Uri.parse("package:${context.packageName}")
                                                }
                                            )
                                        }
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("1. Allow Exact Alarms", color = c.textPrimary)
                                }
                            }
                            if (!canFullScreen) {
                                OutlinedButton(
                                    onClick = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                            context.startActivity(
                                                Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                                                    data = Uri.parse("package:${context.packageName}")
                                                }
                                            )
                                        }
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("2. Allow Lock-Screen Full-Screen Alarm", color = c.textPrimary)
                                }
                            }
                            if (!batteryUnrestricted) {
                                OutlinedButton(
                                    onClick = {
                                        context.startActivity(
                                            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                                data = Uri.parse("package:${context.packageName}")
                                            }
                                        )
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("3. Allow Unrestricted Battery (Doze)", color = c.textPrimary)
                                }
                            }
                        }
                    }
                }
            }

            item {
                DayosSectionHeader(title = "Alarm Media (High-Volume Continuous Loop)")
                DayosSurfaceContainer(elevated = true) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.MusicNote, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = settings.alarmMediaLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = c.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "Plays continuously on STREAM_ALARM at high volume until all puzzles are solved. Volume-down & back are locked.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary
                        )
                        DayosScrollableChipRow {
                            Button(
                                onClick = { mediaPicker.launch(arrayOf("video/*", "audio/*")) },
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("Pick Sound / Video", maxLines = 1, softWrap = false)
                            }
                            if (settings.alarmMediaUri != null) {
                                OutlinedButton(
                                    onClick = { vm.setCustomAlarmMedia(null) },
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("Default Video", color = c.textPrimary, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                val testIntent = Intent(context, PuzzleAlarmActivity::class.java).apply {
                                    putExtra(PuzzleAlarmReceiver.EXTRA_ALARM_ID, "test_now")
                                    putExtra(PuzzleAlarmReceiver.EXTRA_ALARM_LABEL, "Morning Wake Up")
                                    putExtra(PuzzleAlarmReceiver.EXTRA_PUZZLE_TYPE, "ARITHMETIC")
                                    putExtra(PuzzleAlarmReceiver.EXTRA_DIFFICULTY, "MEDIUM")
                                    putExtra(PuzzleAlarmReceiver.EXTRA_PUZZLE_COUNT, 2)
                                }
                                context.startActivity(testIntent)
                            },
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp), tint = c.accent)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Test Alarm Video & Sound Now", color = c.textPrimary)
                        }
                    }
                }
            }

            if (alarms.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("No alarms configured. Tap + to create a puzzle alarm.", style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                    }
                }
            } else {
                items(alarms, key = { it.id }) { alarm ->
                    DayosSurfaceContainer(elevated = alarm.isEnabled) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "%02d:%02d".format(alarm.hour, alarm.minute),
                                    style = MaterialTheme.typography.displaySmall,
                                    color = if (alarm.isEnabled) c.textPrimary else c.textTertiary
                                )
                                Text(
                                    text = "${alarm.label}  ·  ${alarm.puzzleCount}× ${alarm.puzzleType} (${alarm.difficulty})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textSecondary
                                )
                            }
                            IconButton(
                                onClick = {
                                    val testIntent = Intent(context, PuzzleAlarmActivity::class.java).apply {
                                        putExtra(PuzzleAlarmReceiver.EXTRA_ALARM_ID, alarm.id)
                                        putExtra(PuzzleAlarmReceiver.EXTRA_ALARM_LABEL, alarm.label)
                                        putExtra(PuzzleAlarmReceiver.EXTRA_PUZZLE_TYPE, alarm.puzzleType)
                                        putExtra(PuzzleAlarmReceiver.EXTRA_DIFFICULTY, alarm.difficulty)
                                        putExtra(PuzzleAlarmReceiver.EXTRA_PUZZLE_COUNT, alarm.puzzleCount)
                                        putExtra(PuzzleAlarmReceiver.EXTRA_SNOOZE_MINUTES, alarm.snoozeMinutes)
                                        putExtra(PuzzleAlarmReceiver.EXTRA_LINKED_HABIT_ID, alarm.linkedWakeHabitId)
                                    }
                                    context.startActivity(testIntent)
                                }
                            ) {
                                Icon(Icons.Outlined.PlayArrow, contentDescription = "Test puzzle", tint = c.accent)
                            }
                            Switch(checked = alarm.isEnabled, onCheckedChange = { vm.toggleAlarm(alarm) })
                            IconButton(onClick = { vm.deleteAlarm(alarm) }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete", tint = c.textTertiary, modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(84.dp)) }
        }

        FloatingActionButton(
            onClick = { showCreate = true },
            containerColor = c.accent,
            contentColor = c.background,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
        ) {
            Icon(Icons.Outlined.Add, contentDescription = "Add alarm")
        }
    }

    if (showCreate) {
        CreateAlarmDialog(
            wakeHabitId = habits.firstOrNull { it.name.contains("wake", true) }?.id,
            onDismiss = { showCreate = false },
            onSave = { label, h, m, type, diff, count, snooze, habitId ->
                vm.saveAlarm(label, h, m, type, diff, count, snooze, habitId)
                showCreate = false
            }
        )
    }
}

@Composable
private fun CreateAlarmDialog(
    wakeHabitId: String?,
    onDismiss: () -> Unit,
    onSave: (String, Int, Int, String, String, Int, Int, String?) -> Unit
) {
    var label by remember { mutableStateOf("Morning Wake Up") }
    var hour by remember { mutableStateOf("06") }
    var minute by remember { mutableStateOf("30") }
    var puzzleType by remember { mutableStateOf("ARITHMETIC") }
    var difficulty by remember { mutableStateOf("MEDIUM") }
    var count by remember { mutableStateOf(2) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Puzzle Alarm") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Label") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = hour,
                        onValueChange = { hour = it.filter(Char::isDigit).take(2) },
                        label = { Text("Hour (0-23)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minute,
                        onValueChange = { minute = it.filter(Char::isDigit).take(2) },
                        label = { Text("Min (0-59)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text("Puzzle Type", style = MaterialTheme.typography.labelMedium)
                DayosScrollableChipRow {
                    listOf("ARITHMETIC", "PATTERN", "MEMORY").forEach { t ->
                        FilterChip(
                            selected = puzzleType == t,
                            onClick = { puzzleType = t },
                            label = { Text(t.lowercase().replaceFirstChar { it.uppercase() }, maxLines = 1, softWrap = false) }
                        )
                    }
                }
                Text("Difficulty", style = MaterialTheme.typography.labelMedium)
                DayosScrollableChipRow {
                    listOf("EASY", "MEDIUM", "HARD").forEach { d ->
                        FilterChip(
                            selected = difficulty == d,
                            onClick = { difficulty = d },
                            label = { Text(d.lowercase().replaceFirstChar { it.uppercase() }, maxLines = 1, softWrap = false) }
                        )
                    }
                }
                Text("Puzzle Count", style = MaterialTheme.typography.labelMedium)
                DayosScrollableChipRow {
                    listOf(1, 2, 3).forEach { n ->
                        FilterChip(
                            selected = count == n,
                            onClick = { count = n },
                            label = { Text("$n puzzle${if (n > 1) "s" else ""}", maxLines = 1, softWrap = false) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    label,
                    hour.toIntOrNull() ?: 6,
                    minute.toIntOrNull() ?: 30,
                    puzzleType,
                    difficulty,
                    count,
                    5,
                    wakeHabitId
                )
            }) { Text("Save Alarm") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
