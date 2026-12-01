package com.dayos.app.alarm

import android.app.NotificationManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.dayos.app.DayosApplication
import com.dayos.app.data.local.entity.HabitLogEntity
import com.dayos.app.ui.theme.DayosTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

class PuzzleAlarmActivity : ComponentActivity() {

    private var ringtone: Ringtone? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }

        val alarmId = intent.getStringExtra(PuzzleAlarmReceiver.EXTRA_ALARM_ID) ?: "alarm"
        val label = intent.getStringExtra(PuzzleAlarmReceiver.EXTRA_ALARM_LABEL) ?: "Wake Up"
        val puzzleType = intent.getStringExtra(PuzzleAlarmReceiver.EXTRA_PUZZLE_TYPE) ?: "ARITHMETIC"
        val difficulty = intent.getStringExtra(PuzzleAlarmReceiver.EXTRA_DIFFICULTY) ?: "MEDIUM"
        val puzzleCount = intent.getIntExtra(PuzzleAlarmReceiver.EXTRA_PUZZLE_COUNT, 2).coerceIn(1, 5)
        val snoozeMins = intent.getIntExtra(PuzzleAlarmReceiver.EXTRA_SNOOZE_MINUTES, 5)
        val linkedHabitId = intent.getStringExtra(PuzzleAlarmReceiver.EXTRA_LINKED_HABIT_ID)

        startAlarmSound()

        setContent {
            DayosTheme(darkTheme = true) {
                PuzzleDismissScreen(
                    label = label,
                    puzzleType = puzzleType,
                    difficulty = difficulty,
                    totalPuzzles = puzzleCount,
                    snoozeMinutes = snoozeMins,
                    onSolvedAll = {
                        stopAlarmAndDismiss(linkedHabitId)
                    },
                    onSnooze = {
                        stopAlarmSound()
                        AlarmScheduler(this).scheduleSnooze(
                            alarmId, label, puzzleType, difficulty, puzzleCount, snoozeMins, linkedHabitId
                        )
                        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                        nm.cancel(PuzzleAlarmReceiver.ALARM_NOTIFICATION_ID)
                        finish()
                    }
                )
            }
        }
    }

    private fun startAlarmSound() {
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ringtone = RingtoneManager.getRingtone(this, uri)?.apply { play() }
        }
    }

    private fun stopAlarmSound() {
        runCatching { ringtone?.stop() }
        ringtone = null
    }

    private fun stopAlarmAndDismiss(linkedHabitId: String?) {
        stopAlarmSound()
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(PuzzleAlarmReceiver.ALARM_NOTIFICATION_ID)

        // Log verified wake-up completion if linked to a wake-up habit
        val app = application as? DayosApplication
        if (app != null && !linkedHabitId.isNullOrBlank()) {
            lifecycleScope.launch {
                app.database.habitDao().upsertLog(
                    HabitLogEntity(
                        habitId = linkedHabitId,
                        dateIso = LocalDate.now().toString(),
                        completed = true,
                        verifiedSource = "ALARM"
                    )
                )
            }
        }
        finish()
    }

    override fun onDestroy() {
        stopAlarmSound()
        super.onDestroy()
    }
}

@Composable
private fun PuzzleDismissScreen(
    label: String,
    puzzleType: String,
    difficulty: String,
    totalPuzzles: Int,
    snoozeMinutes: Int,
    onSolvedAll: () -> Unit,
    onSnooze: () -> Unit
) {
    val c = DayosTheme.colors
    var solvedCount by remember { mutableStateOf(0) }
    var puzzle by remember(solvedCount) { mutableStateOf(PuzzleGenerator.generate(puzzleType, difficulty)) }
    var answer by remember(solvedCount) { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var memoryHidden by remember(solvedCount) { mutableStateOf(false) }

    LaunchedEffect(solvedCount, puzzle) {
        if (puzzle.type == "MEMORY") {
            memoryHidden = false
            delay(3500L)
            memoryHidden = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "PUZZLE ${solvedCount + 1} OF $totalPuzzles  ·  ${puzzle.type}",
            style = MaterialTheme.typography.labelMedium,
            color = c.accent
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.displaySmall,
            color = c.textPrimary
        )
        Spacer(modifier = Modifier.height(28.dp))

        val displayedPrompt = if (puzzle.type == "MEMORY" && memoryHidden) {
            "Enter the code you memorized"
        } else {
            puzzle.prompt
        }
        Text(
            text = displayedPrompt,
            style = MaterialTheme.typography.headlineMedium,
            color = c.textPrimary
        )
        if (puzzle.hint.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = puzzle.hint, style = MaterialTheme.typography.bodySmall, color = c.textTertiary)
        }

        Spacer(modifier = Modifier.height(24.dp))

        OutlinedTextField(
            value = answer,
            onValueChange = {
                answer = it.trim()
                errorMsg = null
            },
            label = { Text("Your answer") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        if (errorMsg != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = errorMsg!!, style = MaterialTheme.typography.bodySmall, color = c.danger)
        }

        Spacer(modifier = Modifier.height(20.dp))

        Button(
            onClick = {
                if (answer == puzzle.expectedAnswer) {
                    if (solvedCount + 1 >= totalPuzzles) {
                        onSolvedAll()
                    } else {
                        solvedCount++
                    }
                } else {
                    errorMsg = "Incorrect — try again"
                }
            },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (solvedCount + 1 >= totalPuzzles) "Verify & Dismiss Alarm" else "Next Puzzle")
        }

        Spacer(modifier = Modifier.height(12.dp))

        TextButton(onClick = onSnooze) {
            Text("Snooze ${snoozeMinutes}m", color = c.textSecondary)
        }
    }
}
