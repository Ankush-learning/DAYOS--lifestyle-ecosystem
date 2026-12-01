package com.dayos.app.ui.insights

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.dayos.app.ui.DayosViewModel
import com.dayos.app.ui.theme.*
import com.dayos.scheduling.engine.HabitAnalytics
import com.dayos.scheduling.engine.InsightSeverity
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun InsightsScreen(
    vm: DayosViewModel,
    onBack: () -> Unit
) {
    val c = DayosTheme.colors
    val report by vm.intelligenceReport.collectAsState()
    val habits by vm.activeHabits.collectAsState()
    val allHabitLogs by vm.allHabitLogs.collectAsState()

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) vm.exportBackup(uri)
    }

    val dayFormatter = remember { DateTimeFormatter.ofPattern("EEE") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = c.textPrimary)
                    }
                    Text(
                        "Intelligence",
                        style = MaterialTheme.typography.headlineMedium,
                        color = c.textPrimary,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = { exportLauncher.launch("dayos-backup-${LocalDate.now()}.json") },
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(15.dp), tint = c.textPrimary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Export JSON", style = MaterialTheme.typography.labelLarge, color = c.textPrimary, maxLines = 1, softWrap = false)
                }
            }
        }

        // Focus & Workload Score
        item {
            DayosSurfaceContainer(elevated = true) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("DETERMINISTIC FOCUS SCORE", style = MaterialTheme.typography.labelMedium, color = c.textTertiary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${report.overallFocusScore} / 100",
                            style = MaterialTheme.typography.displaySmall,
                            color = when {
                                report.overallFocusScore >= 75 -> c.success
                                report.overallFocusScore >= 50 -> c.accent
                                else -> c.warning
                            }
                        )
                        Text(
                            text = "Computed locally from capacity, completion, and deadline risk",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary
                        )
                    }
                }
            }
        }

        // Live Actionable Insights
        item {
            DayosSectionHeader(title = "Schedule Intelligence (${report.insights.size})")
        }

        items(report.insights) { insight ->
            val accentColor = when (insight.severity) {
                InsightSeverity.CRITICAL -> c.danger
                InsightSeverity.WARNING -> c.warning
                InsightSeverity.INFO -> c.accent
            }
            val mutedBg = when (insight.severity) {
                InsightSeverity.CRITICAL -> c.dangerMuted
                InsightSeverity.WARNING -> c.warningMuted
                InsightSeverity.INFO -> c.accentMuted
            }

            DayosSurfaceContainer {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DayosStatusChip(
                        label = insight.severity.name,
                        color = accentColor,
                        backgroundColor = mutedBg
                    )
                    Text(insight.title, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                    Text(insight.detail, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                    Text(insight.actionableHint, style = MaterialTheme.typography.bodySmall, color = c.accent)
                }
            }
        }

        // 5-Day Workload Projection
        item {
            DayosSectionHeader(title = "5-Day Workload Balance")
            DayosSurfaceContainer {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    report.dailyWorkloads.forEach { day ->
                        val ratio = day.utilizationRatio.toFloat().coerceIn(0f, 1f)
                        Column {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    text = if (day.date == LocalDate.now()) "Today" else day.date.format(dayFormatter),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = c.textPrimary
                                )
                                Text(
                                    text = "${formatDurationShort(day.plannedMinutes)} / ${formatDurationShort(day.capacityMinutes)}",
                                    style = TabularTimeStyle,
                                    color = if (day.utilizationRatio > 1.0) c.danger else c.textSecondary
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { ratio },
                                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                                color = if (day.utilizationRatio > 1.0) c.danger else c.accent,
                                trackColor = c.surfaceSubtle
                            )
                        }
                    }
                }
            }
        }

        // Habit Consistency & 14-Day Heatmaps
        if (habits.isNotEmpty()) {
            item {
                DayosSectionHeader(title = "Habit Consistency (14-Day Heatmap)")
            }
            items(habits, key = { it.id }) { habit ->
                val dates = remember(allHabitLogs, habit.id) {
                    allHabitLogs
                        .filter { it.habitId == habit.id && it.completed }
                        .mapNotNull { runCatching { LocalDate.parse(it.dateIso) }.getOrNull() }
                        .toSet()
                }
                val stats = remember(dates) { HabitAnalytics.computeStats(habit.id, dates) }

                DayosSurfaceContainer {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(habit.name, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                            Text(
                                text = "${stats.currentStreak}d streak  ·  ${stats.consistency30DaysPercent}% (30d)",
                                style = TabularTimeStyle,
                                color = c.success
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            stats.last14DaysCompleted.forEach { done ->
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(if (done) c.success else c.surfaceSubtle)
                                        .border(0.5.dp, c.border, RoundedCornerShape(3.dp))
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}
