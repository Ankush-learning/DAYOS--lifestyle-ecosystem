package com.dayos.app.ui.dashboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dayos.app.data.local.entity.ScheduleBlockEntity
import com.dayos.app.data.local.entity.TaskEntity
import com.dayos.app.ui.DayosViewModel
import com.dayos.app.ui.theme.*
import com.dayos.scheduling.model.BlockStatus
import com.dayos.scheduling.model.PriorityLevel
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
fun DashboardScreen(
    vm: DayosViewModel,
    onOpenSchedule: () -> Unit,
    onOpenTasks: () -> Unit,
    onOpenGoals: () -> Unit
) {
    val c = DayosTheme.colors
    val blocks by vm.todayBlocks.collectAsState()
    val tasks by vm.activeTasks.collectAsState()
    val goals by vm.activeGoals.collectAsState()
    val habits by vm.activeHabits.collectAsState()
    val habitLogs by vm.todayHabitLogs.collectAsState()
    val focusMinutes by vm.dailyFocusMinutes.collectAsState()
    val syncState by vm.syncState.collectAsState()
    val isSyncing by vm.isSyncing.collectAsState()
    val proposal by vm.pendingProposal.collectAsState()
    val freeRecs by vm.freeTimeRecommendations.collectAsState()

    val now = LocalTime.now()
    val nowMinute = now.hour * 60 + now.minute
    val todayLabel = remember {
        LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMM"))
    }

    val currentBlock = blocks.firstOrNull {
        it.status != BlockStatus.COMPLETED.name &&
            it.status != BlockStatus.SKIPPED.name &&
            nowMinute in it.startMinute until it.endMinute
    }
    val nextBlock = blocks.firstOrNull {
        it.status == BlockStatus.PLANNED.name && it.startMinute >= nowMinute && it.id != currentBlock?.id
    }
    val completedBlocksCount = blocks.count { it.status == BlockStatus.COMPLETED.name }
    val completedHabitsSet = habitLogs.filter { it.completed }.map { it.habitId }.toSet()

    val priorityTasks = remember(tasks) {
        tasks.sortedWith(
            compareByDescending<TaskEntity> {
                runCatching { PriorityLevel.valueOf(it.priority).weight }.getOrDefault(1.0)
            }.thenBy { it.dueDateIso ?: "9999-99-99" }
        ).take(4)
    }

    var showFreeTimeDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header: Personalized Greeting + Date + Sync Pill
        item {
            val greeting = when (now.hour) {
                in 5..11 -> "Good morning, Ankush"
                in 12..16 -> "Good afternoon, Ankush"
                else -> "Good evening, Ankush"
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = todayLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = c.textTertiary,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = greeting,
                        style = MaterialTheme.typography.headlineMedium,
                        color = c.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                DayosStatusChip(
                    label = when {
                        isSyncing -> "Syncing"
                        syncState?.lastError != null -> "Sync error"
                        vm.oauthManager.isSignedIn() -> "Synced"
                        else -> "Local"
                    },
                    color = when {
                        syncState?.lastError != null -> c.danger
                        vm.oauthManager.isSignedIn() -> c.success
                        else -> c.textSecondary
                    },
                    backgroundColor = when {
                        syncState?.lastError != null -> c.dangerMuted
                        vm.oauthManager.isSignedIn() -> c.successMuted
                        else -> c.surfaceSubtle
                    },
                    icon = Icons.Outlined.Sync,
                    onClick = { vm.syncCalendarNow() }
                )
            }
        }

        // Pending Assisted-Mode Schedule Proposal Banner
        if (proposal != null) {
            item {
                DayosSurfaceContainer(elevated = true) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = c.accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Schedule adaptation ready (${proposal!!.changes.size} changes)",
                                style = MaterialTheme.typography.titleSmall,
                                color = c.textPrimary
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        proposal!!.changes.take(3).forEach { ch ->
                            Text(
                                text = "${ch.title}: ${ch.reason}",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { vm.approveProposal() },
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text("Apply", style = MaterialTheme.typography.labelLarge)
                            }
                            TextButton(onClick = { vm.dismissProposal() }) {
                                Text("Dismiss", color = c.textSecondary)
                            }
                        }
                    }
                }
            }
        }

        // Q1: WHAT AM I SUPPOSED TO DO NOW?
        item {
            DayosSectionHeader(
                title = "Now",
                trailing = {
                    Text(
                        text = formatMinuteOfDay(nowMinute),
                        style = TabularTimeStyle,
                        color = c.textTertiary
                    )
                }
            )
            NowFocusSurface(
                currentBlock = currentBlock,
                onComplete = { currentBlock?.let { vm.completeBlock(it.id) } },
                onGenerateSchedule = { vm.generateOrOptimizeToday(forceApply = false) },
                onCheckFreeTime = { showFreeTimeDialog = true }
            )
        }

        // Q2: WHAT IS COMING NEXT?
        if (nextBlock != null) {
            item {
                DayosSectionHeader(
                    title = "Up Next",
                    trailing = {
                        Text(
                            text = "Timeline",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.accent,
                            modifier = Modifier.clickable(onClick = onOpenSchedule)
                        )
                    }
                )
                DayosSurfaceContainer {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenSchedule)
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = nextBlock.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = c.textPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${formatMinuteOfDay(nextBlock.startMinute)} – ${formatMinuteOfDay(nextBlock.endMinute)}  ·  ${nextBlock.category}",
                                style = TabularTimeStyle,
                                color = c.textSecondary
                            )
                        }
                        Text(
                            text = formatDurationShort(nextBlock.endMinute - nextBlock.startMinute),
                            style = TabularTimeStyle,
                            color = c.textTertiary
                        )
                    }
                }
            }
        }

        // Free-time recommendations (if evaluated or after early completion)
        if (freeRecs.isNotEmpty()) {
            item {
                DayosSectionHeader(title = "Recommended For Free Time")
                DayosSurfaceContainer {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        freeRecs.take(3).forEach { rec ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = rec.item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = c.textPrimary
                                    )
                                    Text(
                                        text = rec.rationale,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.textSecondary
                                    )
                                }
                                Text(
                                    text = formatDurationShort(rec.suggestedWindow.durationMinutes),
                                    style = TabularTimeStyle,
                                    color = c.accent
                                )
                            }
                        }
                    }
                }
            }
        }

        // Q3: Compact inline execution summary (no cluttered grid box)
        item {
            Text(
                text = "$completedBlocksCount/${blocks.size} blocks  ·  ${completedHabitsSet.size}/${habits.size} habits  ·  ${formatDurationShort(focusMinutes)} focus  ·  ${goals.size} goals",
                style = TabularTimeStyle,
                color = c.textTertiary,
                modifier = Modifier.padding(vertical = 2.dp)
            )
        }

        // Q4: WHAT SHOULD I PRIORITIZE TODAY?
        item {
            DayosSectionHeader(
                title = "Priority Today",
                trailing = {
                    Text(
                        text = "All tasks",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.accent,
                        modifier = Modifier.clickable(onClick = onOpenTasks)
                    )
                }
            )
        }

        if (priorityTasks.isEmpty()) {
            item {
                DayosEmptyState(
                    icon = Icons.Outlined.CheckCircleOutline,
                    title = "All clear for today",
                    subtitle = "Add tasks or link goals to let DAYOS prioritize your day."
                )
            }
        } else {
            // Visually prominent #1 Priority Task Spotlight
            item(key = "top_${priorityTasks.first().id}") {
                val top = priorityTasks.first()
                DayosSurfaceContainer(elevated = true) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { vm.toggleTaskCompletion(top) }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(36.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(c.accent)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "TOP PRIORITY",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.accent
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = top.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = c.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${formatDurationShort(top.estimatedMinutes)}  ·  ${top.category}" +
                                    (top.dueDateIso?.let { "  ·  Due $it" } ?: ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textTertiary
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Outlined.RadioButtonUnchecked,
                            contentDescription = "Complete top task",
                            tint = c.accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            items(priorityTasks.drop(1), key = { it.id }) { task ->
                DashboardTaskRow(
                    task = task,
                    onToggle = { vm.toggleTaskCompletion(task) }
                )
                DayosHairline()
            }
        }

        // Compact Goals Progress Preview
        if (goals.isNotEmpty()) {
            item {
                DayosSectionHeader(
                    title = "Active Goals",
                    trailing = {
                        Text(
                            text = "Manage",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.accent,
                            modifier = Modifier.clickable(onClick = onOpenGoals)
                        )
                    }
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    goals.take(3).forEach { goal ->
                        val targetRatio = (goal.completedMinutesTotal.toFloat() /
                            maxOf(1, goal.weeklyCommitmentMinutes).toFloat()).coerceIn(0f, 1f)
                        val animatedRatio by animateFloatAsState(
                            targetValue = targetRatio,
                            animationSpec = tween(durationMillis = 350),
                            label = "goal_progress"
                        )
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = goal.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = c.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${formatDurationShort(goal.completedMinutesTotal)} / ${formatDurationShort(goal.weeklyCommitmentMinutes)}",
                                    style = TabularTimeStyle,
                                    color = c.textSecondary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { animatedRatio },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                                color = c.accent,
                                trackColor = c.surfaceSubtle
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }

    if (showFreeTimeDialog) {
        FreeTimeDialog(
            defaultStartMinute = nowMinute,
            onDismiss = { showFreeTimeDialog = false },
            onEvaluate = { start, dur ->
                vm.evaluateFreeTime(start, dur)
                showFreeTimeDialog = false
            }
        )
    }
}

@Composable
private fun NowFocusSurface(
    currentBlock: ScheduleBlockEntity?,
    onComplete: () -> Unit,
    onGenerateSchedule: () -> Unit,
    onCheckFreeTime: () -> Unit
) {
    val c = DayosTheme.colors
    DayosSurfaceContainer(elevated = true) {
        Column(modifier = Modifier.padding(16.dp)) {
            if (currentBlock != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(c.accent)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${formatMinuteOfDay(currentBlock.startMinute)} – ${formatMinuteOfDay(currentBlock.endMinute)}",
                            style = TabularTimeStyle,
                            color = c.accent
                        )
                    }
                    Text(
                        text = currentBlock.category,
                        style = MaterialTheme.typography.labelMedium,
                        color = c.textTertiary
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = currentBlock.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = c.textPrimary
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onComplete,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Complete", style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        onClick = onCheckFreeTime,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Free Time", style = MaterialTheme.typography.labelLarge, color = c.textPrimary, maxLines = 1, softWrap = false)
                    }
                }
            } else {
                Text(
                    text = "Open window",
                    style = MaterialTheme.typography.titleMedium,
                    color = c.textPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "No block is active right now. Let DAYOS plan your remaining hours or suggest the best task.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onGenerateSchedule,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Plan Today", style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        onClick = onCheckFreeTime,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Suggest Task", style = MaterialTheme.typography.labelLarge, color = c.textPrimary, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricColumn(label: String, value: String) {
    val c = DayosTheme.colors
    Column {
        Text(text = value, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = c.textTertiary)
    }
}

@Composable
private fun DashboardTaskRow(task: TaskEntity, onToggle: () -> Unit) {
    val c = DayosTheme.colors
    val priority = runCatching { PriorityLevel.valueOf(task.priority) }.getOrDefault(PriorityLevel.MEDIUM)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .border(1.5.dp, if (task.isCompleted) c.success else c.textTertiary, CircleShape)
                .background(if (task.isCompleted) c.successMuted else c.background),
            contentAlignment = Alignment.Center
        ) {
            if (task.isCompleted) {
                Icon(Icons.Outlined.Check, contentDescription = null, tint = c.success, modifier = Modifier.size(12.dp))
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = task.title,
                style = MaterialTheme.typography.bodyMedium,
                color = if (task.isCompleted) c.textTertiary else c.textPrimary,
                textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
            )
            val meta = buildString {
                append(formatDurationShort(task.estimatedMinutes))
                if (task.dueDateIso != null) append("  ·  Due ${task.dueDateIso}")
                append("  ·  ${task.category}")
            }
            Text(text = meta, style = MaterialTheme.typography.bodySmall, color = c.textTertiary)
        }
        Spacer(modifier = Modifier.width(8.dp))
        DayosPriorityDot(priority = priority)
    }
}

@Composable
private fun FreeTimeDialog(
    defaultStartMinute: Int,
    onDismiss: () -> Unit,
    onEvaluate: (Int, Int) -> Unit
) {
    var duration by remember { mutableStateOf(60) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Unexpected Free Time") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "How much free time do you have starting around ${formatMinuteOfDay(defaultStartMinute)}?",
                    style = MaterialTheme.typography.bodyMedium
                )
                DayosScrollableChipRow {
                    listOf(30, 45, 60, 90, 120).forEach { mins ->
                        FilterChip(
                            selected = duration == mins,
                            onClick = { duration = mins },
                            label = { Text(formatDurationShort(mins), maxLines = 1, softWrap = false) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onEvaluate(defaultStartMinute, duration) }) {
                Text("Recommend")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
