package com.dayos.app.ui.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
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
import java.time.format.DateTimeFormatter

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
    val dateHeaderFmt = remember { DateTimeFormatter.ofPattern("EEE, d MMM") }

    var showAddBlockDialog by remember { mutableStateOf(false) }
    var editingBlock by remember { mutableStateOf<ScheduleBlockEntity?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            // Clean single-line Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = selectedDate.format(dateHeaderFmt),
                        style = MaterialTheme.typography.labelMedium,
                        color = c.textTertiary
                    )
                    Text(
                        text = "Schedule",
                        style = MaterialTheme.typography.headlineMedium,
                        color = c.textPrimary
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (changeLogs.isNotEmpty()) {
                        IconButton(onClick = { vm.undoLastScheduleChange() }) {
                            Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = "Undo", tint = c.textSecondary)
                        }
                    }
                    IconButton(onClick = { vm.carryOverUnfinishedFromPreviousDay(selectedDate) }) {
                        Icon(
                            Icons.Outlined.MoveUp,
                            contentDescription = "Carry over unfinished from previous day",
                            tint = c.textSecondary
                        )
                    }
                    IconButton(
                        onClick = { vm.generateOrOptimizeToday(forceApply = settings.schedulingMode == SchedulingMode.MANUAL) }
                    ) {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = "Replan", tint = c.accent)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Minimal Mon–Sun Strip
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
                            .background(if (isSelected) c.accentMuted else c.background)
                            .clickable { vm.selectScheduleDate(d) }
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = d.dayOfWeek.name.take(3),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isSelected) c.accent else c.textTertiary,
                            maxLines = 1,
                            softWrap = false
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = d.dayOfMonth.toString(),
                            style = TabularTimeStyle,
                            color = when {
                                isSelected -> c.accent
                                isToday -> c.textPrimary
                                else -> c.textSecondary
                            },
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Subtle single-line context strip (no boxed clutter)
            val windowText = devProfile.preferredWindow?.let {
                "${formatMinuteOfDay(it.startMinute)}–${formatMinuteOfDay(it.endMinute)}"
            } ?: "Flexible"
            Text(
                text = if (timetableExpired) {
                    "B1 timetable expired after 29 Dec 2026"
                } else {
                    "Dev window $windowText · ${devProfile.focusThemes.joinToString(" · ")}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (timetableExpired) c.warning else c.textTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // Assisted Proposal Banner (only shown when changes await approval)
            if (proposal != null) {
                Spacer(modifier = Modifier.height(10.dp))
                DayosSurfaceContainer(elevated = true) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Proposed Replan (${proposal!!.changes.size} changes)",
                            style = MaterialTheme.typography.titleSmall,
                            color = c.accent
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        proposal!!.changes.take(3).forEach { ch ->
                            val w = ch.newWindow?.let { "${formatMinuteOfDay(it.startMinute)}–${formatMinuteOfDay(it.endMinute)}" } ?: "Deferred"
                            Text("${ch.title} → $w", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { vm.approveProposal() }, shape = RoundedCornerShape(8.dp)) {
                                Text("Apply")
                            }
                            TextButton(onClick = { vm.dismissProposal() }) {
                                Text("Dismiss", color = c.textSecondary)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            DayosHairline()

            // Clean, breathable Apple Calendar / Things 3 Timeline
            if (blocks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No blocks on this day. Tap + to add or tap the carry-over icon to pull unfinished blocks.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textSecondary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 88.dp)
                ) {
                    items(blocks, key = { it.id }) { block ->
                        CleanTimelineRow(
                            block = block,
                            onTap = { editingBlock = block },
                            onQuickComplete = { vm.completeBlock(block.id) }
                        )
                        DayosHairline()
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showAddBlockDialog = true },
            containerColor = c.accent,
            contentColor = c.background,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
        ) {
            Icon(Icons.Outlined.Add, contentDescription = "Add schedule block")
        }
    }

    if (showAddBlockDialog) {
        AddScheduleBlockDialog(
            date = selectedDate,
            onDismiss = { showAddBlockDialog = false },
            onAdd = { title, startMin, endMin, category, isFixed ->
                vm.addCustomScheduleBlock(selectedDate, title, startMin, endMin, category, isFixed)
                showAddBlockDialog = false
            }
        )
    }

    editingBlock?.let { blk ->
        EditScheduleBlockDialog(
            block = blk,
            weekDays = weekDays,
            onDismiss = { editingBlock = null },
            onSave = { title, newDate, startMin, endMin, category ->
                vm.updateScheduleBlock(blk, title, newDate, startMin, endMin, category)
                editingBlock = null
            },
            onToggleLock = {
                vm.toggleBlockLock(blk.id)
                editingBlock = null
            },
            onComplete = {
                if (blk.status == BlockStatus.COMPLETED.name || blk.status == BlockStatus.SKIPPED.name) {
                    vm.revertBlock(blk.id)
                } else {
                    vm.completeBlock(blk.id)
                }
                editingBlock = null
            },
            onSkip = {
                vm.skipBlock(blk.id)
                editingBlock = null
            },
            onDelete = {
                vm.deleteScheduleBlock(blk)
                editingBlock = null
            }
        )
    }
}

@Composable
private fun CleanTimelineRow(
    block: ScheduleBlockEntity,
    onTap: () -> Unit,
    onQuickComplete: () -> Unit
) {
    val c = DayosTheme.colors
    val isFixed = block.kind == ItemKind.FIXED_COMMITMENT.name
    val isCompleted = block.status == BlockStatus.COMPLETED.name
    val isSkipped = block.status == BlockStatus.SKIPPED.name

    val barColor = when {
        isCompleted -> c.success
        isSkipped -> c.textTertiary
        isFixed && block.category in setOf("Commute", "Break") -> c.border
        isFixed -> c.fixedEvent
        block.kind == ItemKind.DEADLINE_DRIVEN.name -> c.warning
        else -> c.accent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onTap)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.width(52.dp)) {
            Text(
                text = formatMinuteOfDay(block.startMinute),
                style = TabularTimeStyle,
                color = if (isCompleted || isSkipped) c.textTertiary else c.textPrimary
            )
            Text(
                text = formatMinuteOfDay(block.endMinute),
                style = TabularTimeStyle,
                color = c.textTertiary
            )
        }

        Box(
            modifier = Modifier
                .width(3.dp)
                .height(34.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(barColor)
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = block.title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (isCompleted || isSkipped) c.textTertiary else c.textPrimary,
                textDecoration = if (isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${block.category}  ·  ${formatDurationShort(block.endMinute - block.startMinute)}",
                style = MaterialTheme.typography.bodySmall,
                color = c.textTertiary
            )
        }

        if (isFixed) {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = "Protected",
                tint = c.textTertiary,
                modifier = Modifier.size(15.dp)
            )
        } else if (!isCompleted && !isSkipped) {
            IconButton(onClick = onQuickComplete, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircleOutline,
                    contentDescription = "Complete",
                    tint = c.textTertiary,
                    modifier = Modifier.size(19.dp)
                )
            }
        } else if (isCompleted) {
            Icon(
                imageVector = Icons.Outlined.CheckCircle,
                contentDescription = "Done",
                tint = c.success,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun AddScheduleBlockDialog(
    date: LocalDate,
    onDismiss: () -> Unit,
    onAdd: (String, Int, Int, String, Boolean) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var titleError by remember { mutableStateOf(false) }
    var category by remember { mutableStateOf("Study") }
    var startHour by remember { mutableStateOf("18") }
    var startMin by remember { mutableStateOf("00") }
    var endHour by remember { mutableStateOf("19") }
    var endMin by remember { mutableStateOf("00") }
    var isFixed by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to ${date.dayOfMonth} ${date.month.name.take(3)}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; if (it.isNotBlank()) titleError = false },
                    label = { Text("Block title") },
                    isError = titleError,
                    supportingText = if (titleError) ({ Text("Enter a title") }) else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Category (DSA, Career, Creative...)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Start Time", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startHour,
                        onValueChange = { startHour = it.filter(Char::isDigit).take(2) },
                        label = { Text("Hour (0-23)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = startMin,
                        onValueChange = { startMin = it.filter(Char::isDigit).take(2) },
                        label = { Text("Min (0-59)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text("End Time", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = endHour,
                        onValueChange = { endHour = it.filter(Char::isDigit).take(2) },
                        label = { Text("Hour (0-23)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = endMin,
                        onValueChange = { endMin = it.filter(Char::isDigit).take(2) },
                        label = { Text("Min (0-59)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Fixed event (replans conflicts)", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = isFixed, onCheckedChange = { isFixed = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isBlank()) {
                        titleError = true
                    } else {
                        val s = (startHour.toIntOrNull() ?: 18).coerceIn(0, 23) * 60 + (startMin.toIntOrNull() ?: 0).coerceIn(0, 59)
                        val e = (endHour.toIntOrNull() ?: 19).coerceIn(0, 23) * 60 + (endMin.toIntOrNull() ?: 0).coerceIn(0, 59)
                        if (e > s) onAdd(title, s, e, category, isFixed)
                    }
                }
            ) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun EditScheduleBlockDialog(
    block: ScheduleBlockEntity,
    weekDays: List<LocalDate>,
    onDismiss: () -> Unit,
    onSave: (String, LocalDate, Int, Int, String) -> Unit,
    onToggleLock: () -> Unit,
    onComplete: () -> Unit,
    onSkip: () -> Unit,
    onDelete: () -> Unit
) {
    val isProtectedCollege = block.kind == ItemKind.FIXED_COMMITMENT.name &&
        block.category in setOf("College", "College Lab", "Commute", "Break")

    var title by remember { mutableStateOf(block.title) }
    var category by remember { mutableStateOf(block.category) }
    var chosenDate by remember { mutableStateOf(runCatching { LocalDate.parse(block.dateIso) }.getOrDefault(LocalDate.now())) }
    var startHour by remember { mutableStateOf("%02d".format(block.startMinute / 60)) }
    var startMin by remember { mutableStateOf("%02d".format(block.startMinute % 60)) }
    var endHour by remember { mutableStateOf("%02d".format(block.endMinute / 60)) }
    var endMin by remember { mutableStateOf("%02d".format(block.endMinute % 60)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isProtectedCollege) "Protected B1 College Block" else "Edit Schedule Block") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isProtectedCollege) {
                    Text(
                        text = "${block.title} (${formatMinuteOfDay(block.startMinute)}–${formatMinuteOfDay(block.endMinute)}) is part of your confirmed KLE Tech B1 timetable and stays fixed.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text("Category") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Move to day", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        weekDays.forEach { d ->
                            FilterChip(
                                selected = d == chosenDate,
                                onClick = { chosenDate = d },
                                label = { Text("${d.dayOfWeek.name.take(3)} ${d.dayOfMonth}", maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                    Text("Start Time", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = startHour,
                            onValueChange = { startHour = it.filter(Char::isDigit).take(2) },
                            label = { Text("Hour (0-23)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = startMin,
                            onValueChange = { startMin = it.filter(Char::isDigit).take(2) },
                            label = { Text("Min (0-59)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text("End Time", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = endHour,
                            onValueChange = { endHour = it.filter(Char::isDigit).take(2) },
                            label = { Text("Hour (0-23)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = endMin,
                            onValueChange = { endMin = it.filter(Char::isDigit).take(2) },
                            label = { Text("Min (0-59)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val isDoneOrSkipped = block.status == BlockStatus.COMPLETED.name || block.status == BlockStatus.SKIPPED.name
                        AssistChip(
                            onClick = onComplete,
                            label = { Text(if (isDoneOrSkipped) "Revert" else "Complete", maxLines = 1, softWrap = false) }
                        )
                        AssistChip(onClick = onToggleLock, label = { Text(if (block.isLocked) "Unlock" else "Lock", maxLines = 1, softWrap = false) })
                        if (!isDoneOrSkipped) {
                            AssistChip(onClick = onSkip, label = { Text("Skip", maxLines = 1, softWrap = false) })
                        }
                        AssistChip(onClick = onDelete, label = { Text("Delete", color = DayosTheme.colors.danger, maxLines = 1, softWrap = false) })
                    }
                }
            }
        },
        confirmButton = {
            if (isProtectedCollege) {
                Button(onClick = onDismiss) { Text("OK") }
            } else {
                Button(
                    onClick = {
                        val s = (startHour.toIntOrNull() ?: 18).coerceIn(0, 23) * 60 + (startMin.toIntOrNull() ?: 0).coerceIn(0, 59)
                        val e = (endHour.toIntOrNull() ?: 19).coerceIn(0, 23) * 60 + (endMin.toIntOrNull() ?: 0).coerceIn(0, 59)
                        if (title.isNotBlank() && e > s) onSave(title, chosenDate, s, e, category)
                    }
                ) { Text("Save") }
            }
        },
        dismissButton = {
            if (!isProtectedCollege) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}
