package com.dayos.app.ui.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.dayos.app.data.local.entity.GoalEntity
import com.dayos.app.data.local.entity.TaskEntity
import com.dayos.app.ui.DayosViewModel
import com.dayos.app.ui.theme.*
import com.dayos.scheduling.model.PriorityLevel
import java.time.LocalDate

private enum class TaskFilter(val label: String) {
    TODAY("Today"),
    UPCOMING("Upcoming"),
    INBOX("Inbox"),
    COMPLETED("Completed")
}

@Composable
fun TasksScreen(vm: DayosViewModel) {
    val c = DayosTheme.colors
    val activeTasks by vm.activeTasks.collectAsState()
    val completedTasks by vm.completedTasks.collectAsState()
    val goals by vm.activeGoals.collectAsState()

    var filter by remember { mutableStateOf(TaskFilter.TODAY) }
    var showAddDialog by remember { mutableStateOf(false) }

    val todayIso = remember { LocalDate.now().toString() }
    val filteredTasks = remember(activeTasks, completedTasks, filter) {
        when (filter) {
            TaskFilter.TODAY -> activeTasks.filter { it.dueDateIso == null || it.dueDateIso <= todayIso }
            TaskFilter.UPCOMING -> activeTasks.filter { it.dueDateIso != null && it.dueDateIso > todayIso }
            TaskFilter.INBOX -> activeTasks
            TaskFilter.COMPLETED -> completedTasks
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Tasks",
                    style = MaterialTheme.typography.displaySmall,
                    color = c.textPrimary
                )
                Text(
                    text = "${activeTasks.size} active",
                    style = TabularTimeStyle,
                    color = c.textTertiary
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TaskFilter.entries.forEach { tab ->
                    FilterChip(
                        selected = filter == tab,
                        onClick = { filter = tab },
                        label = { Text(tab.label, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (filteredTasks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (filter == TaskFilter.COMPLETED) "No completed tasks yet." else "Clear list. Tap + to quick-add a task.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textSecondary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 84.dp)
                ) {
                    items(filteredTasks, key = { it.id }) { task ->
                        TaskItemRow(
                            task = task,
                            goalName = goals.firstOrNull { it.id == task.goalId }?.name,
                            onToggle = { vm.toggleTaskCompletion(task) },
                            onDelete = { vm.deleteTask(task.id) }
                        )
                        DayosHairline()
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showAddDialog = true },
            containerColor = c.accent,
            contentColor = c.background,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
        ) {
            Icon(Icons.Outlined.Add, contentDescription = "Quick add task")
        }
    }

    if (showAddDialog) {
        QuickAddTaskDialog(
            goals = goals,
            onDismiss = { showAddDialog = false },
            onAdd = { title, priority, duration, dueDate, category, goalId ->
                vm.addTask(title, priority, duration, dueDate, category, goalId)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun TaskItemRow(
    task: TaskEntity,
    goalName: String?,
    onToggle: () -> Unit,
    onDelete: () -> Unit
) {
    val c = DayosTheme.colors
    val priority = runCatching { PriorityLevel.valueOf(task.priority) }.getOrDefault(PriorityLevel.MEDIUM)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .border(1.5.dp, if (task.isCompleted) c.success else c.textTertiary, CircleShape)
                .background(if (task.isCompleted) c.successMuted else c.background),
            contentAlignment = Alignment.Center
        ) {
            if (task.isCompleted) {
                Icon(Icons.Outlined.Check, contentDescription = null, tint = c.success, modifier = Modifier.size(13.dp))
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = task.title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (task.isCompleted) c.textTertiary else c.textPrimary,
                textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
            )
            val meta = buildString {
                append(formatDurationShort(task.estimatedMinutes))
                if (task.dueDateIso != null) append("  ·  ${task.dueDateIso}")
                if (goalName != null) append("  ·  $goalName")
                else append("  ·  ${task.category}")
            }
            Text(text = meta, style = MaterialTheme.typography.bodySmall, color = c.textTertiary)
        }
        if (task.isCompleted) {
            IconButton(onClick = onToggle, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.AutoMirrored.Outlined.Undo,
                    contentDescription = "Revert task",
                    tint = c.accent,
                    modifier = Modifier.size(18.dp)
                )
            }
        } else {
            DayosPriorityDot(priority = priority)
        }
        Spacer(modifier = Modifier.width(6.dp))
        IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
            Icon(
                Icons.Outlined.DeleteOutline,
                contentDescription = "Delete task",
                tint = c.textTertiary,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

@Composable
private fun QuickAddTaskDialog(
    goals: List<GoalEntity>,
    onDismiss: () -> Unit,
    onAdd: (String, String, Int, String?, String, String?) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var titleError by remember { mutableStateOf(false) }
    var priority by remember { mutableStateOf("HIGH") }
    var duration by remember { mutableStateOf(45) }
    var dueToday by remember { mutableStateOf(true) }
    var category by remember { mutableStateOf("Study") }
    var selectedGoalId by remember { mutableStateOf<String?>(goals.firstOrNull()?.id) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quick Add Task") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        if (it.isNotBlank()) titleError = false
                    },
                    label = { Text("Task title (required)") },
                    isError = titleError,
                    supportingText = if (titleError) {
                        { Text("Please enter a task title") }
                    } else null,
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
                Text("Priority", style = MaterialTheme.typography.labelMedium)
                DayosScrollableChipRow {
                    listOf("CRITICAL", "HIGH", "MEDIUM", "LOW").forEach { p ->
                        FilterChip(
                            selected = priority == p,
                            onClick = { priority = p },
                            label = { Text(p.lowercase().replaceFirstChar { it.uppercase() }, maxLines = 1, softWrap = false) }
                        )
                    }
                }
                Text("Estimated duration", style = MaterialTheme.typography.labelMedium)
                DayosScrollableChipRow {
                    listOf(30, 45, 60, 90).forEach { m ->
                        FilterChip(
                            selected = duration == m,
                            onClick = { duration = m },
                            label = { Text(formatDurationShort(m), maxLines = 1, softWrap = false) }
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Due today", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = dueToday, onCheckedChange = { dueToday = it })
                }
                if (goals.isNotEmpty()) {
                    Text("Link to goal", style = MaterialTheme.typography.labelMedium)
                    DayosScrollableChipRow {
                        goals.forEach { g ->
                            FilterChip(
                                selected = selectedGoalId == g.id,
                                onClick = { selectedGoalId = if (selectedGoalId == g.id) null else g.id },
                                label = { Text(g.name, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = title.trim()
                    if (trimmed.isEmpty()) {
                        titleError = true
                    } else {
                        val due = if (dueToday) LocalDate.now().toString() else null
                        onAdd(trimmed, priority, duration, due, category.trim(), selectedGoalId)
                    }
                }
            ) {
                Text("Add Task")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
