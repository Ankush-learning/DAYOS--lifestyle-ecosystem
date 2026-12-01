package com.dayos.app.ui.fitness

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dayos.app.data.local.entity.WorkoutEntity
import com.dayos.app.ui.DayosViewModel
import com.dayos.app.ui.theme.*
import kotlinx.coroutines.delay

@Composable
fun FitnessScreen(
    vm: DayosViewModel,
    onBack: () -> Unit
) {
    val c = DayosTheme.colors
    val workouts by vm.workouts.collectAsState()
    val habits by vm.activeHabits.collectAsState()
    val goals by vm.activeGoals.collectAsState()

    var showCreateWorkout by remember { mutableStateOf(false) }
    var activeWorkoutForSet by remember { mutableStateOf<WorkoutEntity?>(null) }

    // Rest timer state
    var restSeconds by remember { mutableStateOf(0) }
    LaunchedEffect(restSeconds) {
        if (restSeconds > 0) {
            delay(1000L)
            restSeconds--
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = c.textPrimary)
                        }
                        Text("Fitness", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
                    }
                    if (restSeconds > 0) {
                        DayosStatusChip(
                            label = "Rest %02d:%02d".format(restSeconds / 60, restSeconds % 60),
                            color = c.accent,
                            backgroundColor = c.accentMuted,
                            onClick = { restSeconds = 0 }
                        )
                    } else {
                        OutlinedButton(
                            onClick = { restSeconds = 90 },
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("90s Rest", style = MaterialTheme.typography.labelLarge, color = c.textPrimary)
                        }
                    }
                }
            }

            item {
                val completedThisWeek = workouts.count { it.completed }
                DayosSurfaceContainer(elevated = true) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("WORKOUTS", style = MaterialTheme.typography.labelMedium, color = c.textTertiary)
                            Text("$completedThisWeek completed", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("INTEGRATION", style = MaterialTheme.typography.labelMedium, color = c.textTertiary)
                            Text("Syncs Habit & Goal", style = MaterialTheme.typography.bodySmall, color = c.success)
                        }
                    }
                }
            }

            item {
                DayosSectionHeader(title = "Workout Log")
                if (workouts.isEmpty()) {
                    Text(
                        text = "No workouts logged yet. Tap + to start a session, log sets/reps/weight, and auto-sync your fitness habit.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary
                    )
                }
            }

            items(workouts, key = { it.id }) { workout ->
                WorkoutCard(
                    vm = vm,
                    workout = workout,
                    onAddSet = { activeWorkoutForSet = workout },
                    onComplete = { vm.completeWorkout(workout, 45) }
                )
            }

            item { Spacer(modifier = Modifier.height(84.dp)) }
        }

        FloatingActionButton(
            onClick = { showCreateWorkout = true },
            containerColor = c.accent,
            contentColor = c.background,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
        ) {
            Icon(Icons.Outlined.Add, contentDescription = "Start workout")
        }
    }

    if (showCreateWorkout) {
        CreateWorkoutDialog(
            defaultHabitId = habits.firstOrNull { it.name.contains("exercise", true) || it.name.contains("workout", true) }?.id,
            defaultGoalId = goals.firstOrNull { it.category.equals("Fitness", true) || it.name.contains("fitness", true) }?.id,
            onDismiss = { showCreateWorkout = false },
            onCreate = { name, habitId, goalId ->
                vm.createWorkout(name, habitId, goalId)
                showCreateWorkout = false
            }
        )
    }

    activeWorkoutForSet?.let { workout ->
        AddSetDialog(
            workoutName = workout.name,
            onDismiss = { activeWorkoutForSet = null },
            onAdd = { exercise, reps, weight ->
                vm.addWorkoutSet(workout.id, exercise, setNumber = 1, reps = reps, weightKg = weight)
                restSeconds = 90
                activeWorkoutForSet = null
            }
        )
    }
}

@Composable
private fun WorkoutCard(
    vm: DayosViewModel,
    workout: WorkoutEntity,
    onAddSet: () -> Unit,
    onComplete: () -> Unit
) {
    val c = DayosTheme.colors
    val sets by vm.observeSetsForWorkout(workout.id).collectAsState(initial = emptyList())

    DayosSurfaceContainer {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(workout.name, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                    Text("${workout.dateIso}  ·  ${sets.size} set(s)", style = MaterialTheme.typography.bodySmall, color = c.textTertiary)
                }
                if (workout.completed) {
                    DayosStatusChip("Completed", c.success, c.successMuted)
                }
            }

            sets.forEach { set ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(set.exerciseName, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                    Text(
                        text = "${set.weightKg} kg × ${set.reps}" + if (set.isPersonalRecord) "  PR" else "",
                        style = TabularTimeStyle,
                        color = if (set.isPersonalRecord) c.warning else c.textPrimary
                    )
                }
            }

            if (!workout.completed) {
                DayosScrollableChipRow {
                    OutlinedButton(onClick = onAddSet, shape = RoundedCornerShape(8.dp)) {
                        Text("+ Log Set", color = c.textPrimary, maxLines = 1, softWrap = false)
                    }
                    Button(onClick = onComplete, shape = RoundedCornerShape(8.dp)) {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Finish Workout", maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateWorkoutDialog(
    defaultHabitId: String?,
    defaultGoalId: String?,
    onDismiss: () -> Unit,
    onCreate: (String, String?, String?) -> Unit
) {
    var name by remember { mutableStateOf("Push Day") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Start Workout") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Workout name (e.g. Push Day, Legs, Run)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(onClick = { if (name.isNotBlank()) onCreate(name, defaultHabitId, defaultGoalId) }) {
                Text("Start")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun AddSetDialog(
    workoutName: String,
    onDismiss: () -> Unit,
    onAdd: (String, Int, Double) -> Unit
) {
    var exercise by remember { mutableStateOf("Bench Press") }
    var reps by remember { mutableStateOf("10") }
    var weight by remember { mutableStateOf("60") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log Set · $workoutName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = exercise, onValueChange = { exercise = it }, label = { Text("Exercise") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = weight,
                        onValueChange = { weight = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("Weight (kg)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = reps,
                        onValueChange = { reps = it.filter(Char::isDigit) },
                        label = { Text("Reps") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val r = reps.toIntOrNull() ?: 0
                val w = weight.toDoubleOrNull() ?: 0.0
                if (exercise.isNotBlank() && r > 0) onAdd(exercise, r, w)
            }) { Text("Add Set") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
