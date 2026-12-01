package com.dayos.app.ui.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.dayos.app.data.local.entity.ScheduleBlockEntity
import com.dayos.app.domain.B1TimetableProvider
import com.dayos.app.ui.DayosViewModel
import com.dayos.app.ui.theme.*
import com.dayos.scheduling.model.BlockStatus
import com.dayos.scheduling.model.ItemKind
import com.dayos.scheduling.model.SchedulingMode
import java.time.DayOfWeek
import java.time.LocalDate

@Composable
fun ScheduleScreen(vm: DayosViewModel) {
    val c = DayosTheme.colors
    val selectedDate by vm.selectedScheduleDate.collectAsState()
    val blocks by vm.selectedDateBlocks.collectAsState()
    val settings by vm.settings.collectAsState()
    val proposal by vm.pendingProposal.collectAsState()
    val changeLogs by vm.scheduleChangeLogs.collectAsState()

    val weekDays = remember {
        val monday = LocalDate.now().with(DayOfWeek.MONDAY)
        (0L..6L).map { monday.plusDays(it) }
    }
    val devProfile = remember(selectedDate) { B1TimetableProvider.getPersonalDevProfile(selectedDate.dayOfWeek) }
    val timetableExpired = remember(selectedDate) { B1TimetableProvider.isExpired(selectedDate) }

    var showUnexpectedDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background)
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Schedule",
                style = MaterialTheme.typography.displaySmall,
                color = c.textPrimary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (changeLogs.isNotEmpty()) {
                    IconButton(onClick = { vm.undoLastScheduleChange() }) {
                        Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = "Undo", tint = c.textSecondary)
                    }
                }
                IconButton(onClick = { showUnexpectedDialog = true }) {
                    Icon(Icons.Outlined.EventBusy, contentDescription = "Add unexpected event", tint = c.warning)
                }
                FilledTonalButton(
                    onClick = { vm.generateOrOptimizeToday(forceApply = settings.schedulingMode == SchedulingMode.MANUAL) },
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Replan", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Mon-Sun Weekly Day Strip (Confirmed B1 Timetable Week)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            weekDays.forEach { d ->
                val isSelected = d == selectedDate
                val isToday = d == LocalDate.now()
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) c.accentMuted else c.surface)
                        .border(
                            width = if (isSelected) 1.dp else 0.75.dp,
                            color = if (isSelected) c.accent else c.border,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable { vm.selectScheduleDate(d) }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = d.dayOfWeek.name.take(3),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSelected) c.accent else c.textTertiary
                    )
                    Text(
                        text = d.dayOfMonth.toString(),
                        style = TabularTimeStyle,
                        color = if (isSelected || isToday) c.textPrimary else c.textSecondary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Day's Preferred Personal Development Window & B1 Timetable Status
        DayosSurfaceContainer {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                val windowText = devProfile.preferredWindow?.let {
                    "${formatMinuteOfDay(it.startMinute)}–${formatMinuteOfDay(it.endMinute)}"
                } ?: "Flexible"
                Text(
                    text = if (timetableExpired) {
                        "B1 Timetable expired on 29 Dec 2026 — update timetable for new semester."
                    } else {
                        "Dev window: $windowText  ·  ${devProfile.focusThemes.joinToString(", ")}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (timetableExpired) c.warning else c.textSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Scheduling Mode Selector (Automatic / Assisted / Manual)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SchedulingMode.entries.forEach { mode ->
                val selected = settings.schedulingMode == mode
                FilterChip(
                    selected = selected,
                    onClick = { vm.setSchedulingMode(mode) },
                    label = {
                        Text(
                            text = mode.name.lowercase().replaceFirstChar { it.uppercase() },
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                )
            }
        }

        // Assisted Proposal Banner
        if (proposal != null) {
            Spacer(modifier = Modifier.height(10.dp))
            DayosSurfaceContainer(elevated = true) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Proposed Replan (${proposal!!.changes.size} updates)",
                        style = MaterialTheme.typography.titleSmall,
                        color = c.accent
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    proposal!!.changes.take(4).forEach { ch ->
                        val windowDesc = ch.newWindow?.let {
                            "${formatMinuteOfDay(it.startMinute)}–${formatMinuteOfDay(it.endMinute)}"
                        } ?: "Unscheduled"
                        Text(
                            text = "${ch.title} -> $windowDesc (${ch.reason})",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { vm.approveProposal() }, shape = RoundedCornerShape(8.dp)) {
                            Text("Approve Changes")
                        }
                        TextButton(onClick = { vm.dismissProposal() }) {
                            Text("Discard", color = c.textSecondary)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (blocks.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "No timeline generated yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = c.textPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Tap Replan to schedule your tasks, habits, and goal sessions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(blocks, key = { it.id }) { block ->
                    TimelineBlockRow(
                        block = block,
                        onComplete = { vm.completeBlock(block.id) },
                        onToggleLock = { vm.toggleBlockLock(block.id) },
                        onSkip = { vm.skipBlock(block.id) }
                    )
                }
            }
        }
    }

    if (showUnexpectedDialog) {
        UnexpectedCommitmentDialog(
            onDismiss = { showUnexpectedDialog = false },
            onAdd = { title, startMin, endMin ->
                vm.addUnexpectedCommitment(title, startMin, endMin)
                showUnexpectedDialog = false
            }
        )
    }
}

@Composable
private fun TimelineBlockRow(
    block: ScheduleBlockEntity,
    onComplete: () -> Unit,
    onToggleLock: () -> Unit,
    onSkip: () -> Unit
) {
    val c = DayosTheme.colors
    val isFixed = block.kind == ItemKind.FIXED_COMMITMENT.name
    val isCompleted = block.status == BlockStatus.COMPLETED.name
    val isSkipped = block.status == BlockStatus.SKIPPED.name

    val barColor = when {
        isCompleted -> c.success
        isSkipped -> c.textTertiary
        isFixed -> c.fixedEvent
        block.kind == ItemKind.DEADLINE_DRIVEN.name -> c.warning
        else -> c.accent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(c.surface)
            .border(0.75.dp, c.border, RoundedCornerShape(10.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Time Column
        Column(modifier = Modifier.width(56.dp)) {
            Text(
                text = formatMinuteOfDay(block.startMinute),
                style = TabularTimeStyle,
                color = c.textPrimary
            )
            Text(
                text = formatMinuteOfDay(block.endMinute),
                style = TabularTimeStyle,
                color = c.textTertiary
            )
        }

        // Accent Vertical Bar
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(38.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(barColor)
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = block.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (isCompleted || isSkipped) c.textTertiary else c.textPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            val tag = if (isFixed) "Fixed" else if (block.isLocked) "Locked" else block.category
            Text(
                text = "$tag  ·  ${formatDurationShort(block.endMinute - block.startMinute)}",
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary
            )
        }

        if (!isCompleted && !isSkipped) {
            IconButton(onClick = onToggleLock, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = if (block.isLocked) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                    contentDescription = "Lock block",
                    tint = if (block.isLocked) c.warning else c.textTertiary,
                    modifier = Modifier.size(17.dp)
                )
            }
            IconButton(onClick = onComplete, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = "Complete",
                    tint = c.success,
                    modifier = Modifier.size(18.dp)
                )
            }
        } else {
            Text(
                text = if (isCompleted) "Done" else "Skipped",
                style = MaterialTheme.typography.labelMedium,
                color = if (isCompleted) c.success else c.textTertiary
            )
        }
    }
}

@Composable
private fun UnexpectedCommitmentDialog(
    onDismiss: () -> Unit,
    onAdd: (String, Int, Int) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var startHour by remember { mutableStateOf("10") }
    var startMin by remember { mutableStateOf("00") }
    var endHour by remember { mutableStateOf("11") }
    var endMin by remember { mutableStateOf("30") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Unexpected Commitment") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "DAYOS will protect this commitment and dynamically reschedule affected tasks.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Event name (e.g. College Class)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startHour,
                        onValueChange = { startHour = it.filter(Char::isDigit).take(2) },
                        label = { Text("Start Hr") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = startMin,
                        onValueChange = { startMin = it.filter(Char::isDigit).take(2) },
                        label = { Text("Min") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = endHour,
                        onValueChange = { endHour = it.filter(Char::isDigit).take(2) },
                        label = { Text("End Hr") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = endMin,
                        onValueChange = { endMin = it.filter(Char::isDigit).take(2) },
                        label = { Text("Min") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val s = (startHour.toIntOrNull() ?: 10).coerceIn(0, 23) * 60 +
                        (startMin.toIntOrNull() ?: 0).coerceIn(0, 59)
                    val e = (endHour.toIntOrNull() ?: 11).coerceIn(0, 23) * 60 +
                        (endMin.toIntOrNull() ?: 30).coerceIn(0, 59)
                    if (title.isNotBlank() && e > s) onAdd(title, s, e)
                }
            ) {
                Text("Add & Replan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
