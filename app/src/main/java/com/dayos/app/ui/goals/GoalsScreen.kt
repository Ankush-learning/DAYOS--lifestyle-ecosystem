package com.dayos.app.ui.goals

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.dayos.app.data.local.entity.GoalAllocationEntity
import com.dayos.app.data.local.entity.GoalEntity
import com.dayos.app.ui.DayosViewModel
import com.dayos.app.ui.theme.*

@Composable
fun GoalsScreen(vm: DayosViewModel) {
    val c = DayosTheme.colors
    val goals by vm.activeGoals.collectAsState()
    val allocations by vm.goalAllocations.collectAsState()

    var showCreateDialog by remember { mutableStateOf(false) }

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
                    text = "Goals",
                    style = MaterialTheme.typography.displaySmall,
                    color = c.textPrimary
                )
                FilledTonalButton(
                    onClick = { vm.generateOrOptimizeToday(forceApply = false) },
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Schedule", style = MaterialTheme.typography.labelLarge)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (goals.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "No active goals",
                            style = MaterialTheme.typography.titleMedium,
                            color = c.textPrimary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Define weekly commitments (e.g. SWE Internship Prep: DSA 10h, Dev 6h) and DAYOS will distribute sessions across your week.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 84.dp)
                ) {
                    items(goals, key = { it.id }) { goal ->
                        GoalCard(
                            goal = goal,
                            tracks = allocations.filter { it.goalId == goal.id },
                            onDelete = { vm.deleteGoal(goal.id) }
                        )
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showCreateDialog = true },
            containerColor = c.accent,
            contentColor = c.background,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
        ) {
            Icon(Icons.Outlined.Add, contentDescription = "Add goal")
        }
    }

    if (showCreateDialog) {
        CreateGoalDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name, category, priority, weeklyHours, tracks ->
                vm.addGoal(name, category, priority, weeklyHours, tracks)
                showCreateDialog = false
            }
        )
    }
}

@Composable
private fun GoalCard(
    goal: GoalEntity,
    tracks: List<GoalAllocationEntity>,
    onDelete: () -> Unit
) {
    val c = DayosTheme.colors
    val progress = (goal.completedMinutesTotal.toFloat() /
        maxOf(1, goal.weeklyCommitmentMinutes).toFloat()).coerceIn(0f, 1f)

    DayosSurfaceContainer {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = goal.category.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = c.textTertiary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = goal.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = c.textPrimary
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete", tint = c.textTertiary, modifier = Modifier.size(17.dp))
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${formatDurationShort(goal.completedMinutesTotal)} logged",
                    style = TabularTimeStyle,
                    color = c.textSecondary
                )
                Text(
                    text = "${formatDurationShort(goal.weeklyCommitmentMinutes)} / week",
                    style = TabularTimeStyle,
                    color = c.accent
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = c.accent,
                trackColor = c.surfaceSubtle
            )

            if (tracks.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                DayosHairline()
                Spacer(modifier = Modifier.height(8.dp))
                tracks.forEach { track ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = track.trackName,
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary
                        )
                        Text(
                            text = "${track.weeklyMinutes / 60}h / wk",
                            style = TabularTimeStyle,
                            color = c.textTertiary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateGoalDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String, String, Int, List<Pair<String, Int>>) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var nameError by remember { mutableStateOf(false) }
    var category by remember { mutableStateOf("Career") }
    var priority by remember { mutableStateOf("HIGH") }
    var track1Name by remember { mutableStateOf("DSA") }
    var track1Hours by remember { mutableStateOf("10") }
    var track2Name by remember { mutableStateOf("Development") }
    var track2Hours by remember { mutableStateOf("6") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Goal") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        if (it.isNotBlank()) nameError = false
                    },
                    label = { Text("Goal name (required)") },
                    placeholder = { Text("e.g. SWE Internship Prep") },
                    isError = nameError,
                    supportingText = if (nameError) {
                        { Text("Please enter a goal name") }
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
                Text("Weekly tracks (optional)", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = track1Name,
                        onValueChange = { track1Name = it },
                        label = { Text("Track 1") },
                        singleLine = true,
                        modifier = Modifier.weight(2f)
                    )
                    OutlinedTextField(
                        value = track1Hours,
                        onValueChange = { track1Hours = it.filter(Char::isDigit).take(2) },
                        label = { Text("Hrs") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = track2Name,
                        onValueChange = { track2Name = it },
                        label = { Text("Track 2") },
                        singleLine = true,
                        modifier = Modifier.weight(2f)
                    )
                    OutlinedTextField(
                        value = track2Hours,
                        onValueChange = { track2Hours = it.filter(Char::isDigit).take(2) },
                        label = { Text("Hrs") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        nameError = true
                    } else {
                        val t1h = track1Hours.toIntOrNull() ?: 0
                        val t2h = track2Hours.toIntOrNull() ?: 0
                        val tracks = buildList {
                            if (track1Name.isNotBlank() && t1h > 0) add(track1Name.trim() to t1h)
                            if (track2Name.isNotBlank() && t2h > 0) add(track2Name.trim() to t2h)
                        }
                        val total = maxOf(1, tracks.sumOf { it.second })
                        onCreate(trimmed, category.trim(), priority, total, tracks)
                    }
                }
            ) {
                Text("Create Goal")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
