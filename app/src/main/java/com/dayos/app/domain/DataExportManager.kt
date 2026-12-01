package com.dayos.app.domain

import android.content.Context
import android.net.Uri
import com.dayos.app.data.local.DayosDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant

@Serializable
private data class DayosBackupPayload(
    val schemaVersion: Int = 1,
    val exportedAtIso: String,
    val goalsCount: Int,
    val activeTasksCount: Int,
    val habitsCount: Int,
    val notesCount: Int,
    val transactionsCount: Int,
    val workoutsCount: Int,
    val goals: List<GoalBackup>,
    val tasks: List<TaskBackup>,
    val habits: List<HabitBackup>,
    val notes: List<NoteBackup>,
    val transactions: List<TransactionBackup>
)

@Serializable
private data class GoalBackup(val id: String, val name: String, val category: String, val weeklyMinutes: Int, val completedMinutes: Int)

@Serializable
private data class TaskBackup(val id: String, val title: String, val priority: String, val estimatedMinutes: Int, val dueDateIso: String?, val isCompleted: Boolean)

@Serializable
private data class HabitBackup(val id: String, val name: String, val frequencyPerWeek: Int, val estimatedMinutes: Int)

@Serializable
private data class NoteBackup(val id: String, val title: String, val folder: String, val tagsCsv: String, val contentMarkdown: String)

@Serializable
private data class TransactionBackup(val id: String, val dateIso: String, val type: String, val amount: Double, val category: String, val note: String)

/**
 * Local-first full data backup exporter using Android SAF CreateDocument.
 */
class DataExportManager(
    private val context: Context,
    private val db: DayosDatabase
) {
    private val json = Json { prettyPrint = true }

    suspend fun exportBackupToUri(destinationUri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val goals = db.goalDao().observeActiveGoals().first()
            val activeTasks = db.taskDao().observeActiveTasks().first()
            val completedTasks = db.taskDao().observeCompletedTasks().first()
            val habits = db.habitDao().observeActiveHabits().first()
            val notes = db.knowledgeDao().observeNotes().first()
            val txs = db.financeDao().observeTransactions().first()
            val workouts = db.fitnessDao().observeWorkouts().first()

            val allTasks = activeTasks + completedTasks
            val payload = DayosBackupPayload(
                exportedAtIso = Instant.now().toString(),
                goalsCount = goals.size,
                activeTasksCount = activeTasks.size,
                habitsCount = habits.size,
                notesCount = notes.size,
                transactionsCount = txs.size,
                workoutsCount = workouts.size,
                goals = goals.map { GoalBackup(it.id, it.name, it.category, it.weeklyCommitmentMinutes, it.completedMinutesTotal) },
                tasks = allTasks.map { TaskBackup(it.id, it.title, it.priority, it.estimatedMinutes, it.dueDateIso, it.isCompleted) },
                habits = habits.map { HabitBackup(it.id, it.name, it.frequencyPerWeek, it.estimatedMinutes) },
                notes = notes.map { NoteBackup(it.id, it.title, it.folder, it.tagsCsv, it.contentMarkdown) },
                transactions = txs.map { TransactionBackup(it.id, it.dateIso, it.type, it.amount, it.category, it.note) }
            )

            val encoded = json.encodeToString(payload)
            context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                out.write(encoded.toByteArray(Charsets.UTF_8))
            } ?: error("Could not open export destination")

            goals.size + allTasks.size + habits.size + notes.size + txs.size
        }
    }
}
