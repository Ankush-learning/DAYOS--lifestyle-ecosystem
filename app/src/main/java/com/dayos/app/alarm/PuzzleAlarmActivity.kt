package com.dayos.app.alarm

import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import com.dayos.app.DayosApplication
import com.dayos.app.data.local.entity.HabitLogEntity
import com.dayos.app.ui.theme.DayosTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

class PuzzleAlarmActivity : ComponentActivity() {

    private var solved = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val label = intent.getStringExtra(PuzzleAlarmReceiver.EXTRA_ALARM_LABEL) ?: "Wake Up"
        val puzzleType = intent.getStringExtra(PuzzleAlarmReceiver.EXTRA_PUZZLE_TYPE) ?: "ARITHMETIC"
        val difficulty = intent.getStringExtra(PuzzleAlarmReceiver.EXTRA_DIFFICULTY) ?: "MEDIUM"
        val puzzleCount = intent.getIntExtra(PuzzleAlarmReceiver.EXTRA_PUZZLE_COUNT, 2).coerceIn(1, 5)
        val linkedHabitId = intent.getStringExtra(PuzzleAlarmReceiver.EXTRA_LINKED_HABIT_ID)

        // Ensure high-volume looping video/audio foreground service is active
        AlarmPlaybackService.start(this, intent)

        val app = application as? DayosApplication

        setContent {
            val settings by (app?.preferencesStore?.settingsFlow
                ?.collectAsState(initial = com.dayos.app.data.local.DayosUserSettings())
                ?: remember { mutableStateOf(com.dayos.app.data.local.DayosUserSettings()) })

            DayosTheme(darkTheme = true) {
                // Block back button until puzzle is solved
                BackHandler(enabled = !solved) { /* Locked until solved */ }

                PuzzleDismissScreen(
                    label = label,
                    puzzleType = puzzleType,
                    difficulty = difficulty,
                    totalPuzzles = puzzleCount,
                    showVideoPreview = settings.alarmMediaIsVideo,
                    mediaLabel = settings.alarmMediaLabel,
                    onSolvedAll = {
                        solved = true
                        stopAlarmAndDismiss(linkedHabitId)
                    }
                )
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        // Prevent muting or lowering alarm volume while alarm is active
        if (!solved && (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_MUTE)) {
            runCatching {
                val am = getSystemService(AUDIO_SERVICE) as AudioManager
                val max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
                am.setStreamVolume(AudioManager.STREAM_ALARM, (max * 0.95f).toInt().coerceAtLeast(1), 0)
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun stopAlarmAndDismiss(linkedHabitId: String?) {
        AlarmPlaybackService.attachVideoSurface(null)
        AlarmPlaybackService.stopSolved(this)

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
        AlarmPlaybackService.attachVideoSurface(null)
        super.onDestroy()
    }
}

@Composable
private fun PuzzleDismissScreen(
    label: String,
    puzzleType: String,
    difficulty: String,
    totalPuzzles: Int,
    showVideoPreview: Boolean,
    mediaLabel: String,
    onSolvedAll: () -> Unit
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
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Continuous looping video surface bound to AlarmPlaybackService
        if (showVideoPreview) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, c.border, RoundedCornerShape(12.dp))
                    .background(c.surface)
            ) {
                AndroidView(
                    factory = { ctx ->
                        SurfaceView(ctx).apply {
                            holder.addCallback(object : SurfaceHolder.Callback {
                                override fun surfaceCreated(holder: SurfaceHolder) {
                                    AlarmPlaybackService.attachVideoSurface(holder)
                                }
                                override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                                    AlarmPlaybackService.attachVideoSurface(holder)
                                }
                                override fun surfaceDestroyed(holder: SurfaceHolder) {
                                    AlarmPlaybackService.attachVideoSurface(null)
                                }
                            })
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        } else {
            Text(
                text = mediaLabel,
                style = MaterialTheme.typography.bodySmall,
                color = c.textTertiary
            )
            Spacer(modifier = Modifier.height(16.dp))
        }

        Text(
            text = "PUZZLE ${solvedCount + 1} OF $totalPuzzles  ·  ${puzzle.type}",
            style = MaterialTheme.typography.labelMedium,
            color = c.accent
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.headlineMedium,
            color = c.textPrimary
        )
        Spacer(modifier = Modifier.height(18.dp))

        val displayedPrompt = if (puzzle.type == "MEMORY" && memoryHidden) {
            "Enter the code you memorized"
        } else {
            puzzle.prompt
        }
        Text(
            text = displayedPrompt,
            style = MaterialTheme.typography.displaySmall,
            color = c.textPrimary
        )
        if (puzzle.hint.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = puzzle.hint, style = MaterialTheme.typography.bodySmall, color = c.textTertiary)
        }

        Spacer(modifier = Modifier.height(18.dp))

        OutlinedTextField(
            value = answer,
            onValueChange = {
                answer = it.trim()
                errorMsg = null
            },
            label = { Text("Enter answer to stop alarm") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        if (errorMsg != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = errorMsg!!, style = MaterialTheme.typography.bodySmall, color = c.danger)
        }

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = {
                if (answer == puzzle.expectedAnswer) {
                    if (solvedCount + 1 >= totalPuzzles) {
                        onSolvedAll()
                    } else {
                        solvedCount++
                    }
                } else {
                    errorMsg = "Incorrect — alarm stays active until solved"
                }
            },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (solvedCount + 1 >= totalPuzzles) "Verify & Stop Alarm" else "Next Puzzle")
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Strict puzzle lock active — audio/video loops at high volume until solved.",
            style = MaterialTheme.typography.bodySmall,
            color = c.textTertiary
        )
    }
}
