package com.dayos.app.ui.stats

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dayos.app.ui.DayosViewModel
import com.dayos.app.ui.goals.GoalsScreen
import com.dayos.app.ui.theme.*
import com.dayos.scheduling.engine.HabitAnalytics
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private enum class StatsSubTab(val label: String) {
    DASHBOARD("Dashboard"),
    GOALS("Goals")
}

private data class CategoryProgress(
    val category: String,
    val loggedMinutes: Int,
    val targetMinutes: Int,
    val ratio: Float
)

@Composable
fun ProgressDashboardScreen(
    vm: DayosViewModel,
    initialShowGoals: Boolean = false
) {
    val c = DayosTheme.colors
    var subTab by remember(initialShowGoals) {
        mutableStateOf(if (initialShowGoals) StatsSubTab.GOALS else StatsSubTab.DASHBOARD)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background)
    ) {
        // Clean segmented switch: Dashboard | Goals
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatsSubTab.entries.forEach { tab ->
                val selected = subTab == tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) c.accentMuted else c.surface)
                        .border(
                            width = if (selected) 1.dp else 0.75.dp,
                            color = if (selected) c.accent else c.border,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable { subTab = tab }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) c.accent else c.textSecondary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        when (subTab) {
            StatsSubTab.DASHBOARD -> VisualProgressContent(vm = vm)
            StatsSubTab.GOALS -> GoalsScreen(vm = vm)
        }
    }
}

@Composable
private fun VisualProgressContent(vm: DayosViewModel) {
    val c = DayosTheme.colors
    val goals by vm.activeGoals.collectAsState()
    val completedTasks by vm.completedTasks.collectAsState()
    val focusSessions by vm.allFocusSessions.collectAsState()
    val habits by vm.activeHabits.collectAsState()
    val allHabitLogs by vm.allHabitLogs.collectAsState()
    val workouts by vm.workouts.collectAsState()
    val transactions by vm.transactions.collectAsState()

    val today = remember { LocalDate.now() }
    val monday = remember(today) { today.with(DayOfWeek.MONDAY) }
    val weekDates = remember(monday) { (0L..6L).map { monday.plusDays(it) } }
    val zone = remember { ZoneId.systemDefault() }

    // 1. Compute real daily output minutes for Mon..Sun (completed tasks + focus sessions + completed workouts)
    val dailyMinutesMap = remember(completedTasks, focusSessions, workouts, weekDates) {
        val map = weekDates.associateWith { 0 }.toMutableMap()

        completedTasks.forEach { task ->
            val ts = task.completedAtEpochMs ?: return@forEach
            val d = Instant.ofEpochMilli(ts).atZone(zone).toLocalDate()
            if (d in map) {
                val mins = if (task.actualMinutesSpent > 0) task.actualMinutesSpent else task.estimatedMinutes
                map[d] = (map[d] ?: 0) + mins
            }
        }
        focusSessions.forEach { sess ->
            val d = runCatching { LocalDate.parse(sess.dateIso) }.getOrNull() ?: return@forEach
            if (d in map) {
                map[d] = (map[d] ?: 0) + sess.actualMinutes
            }
        }
        workouts.filter { it.completed }.forEach { w ->
            val d = runCatching { LocalDate.parse(w.dateIso) }.getOrNull() ?: return@forEach
            if (d in map) {
                map[d] = (map[d] ?: 0) + maxOf(30, w.durationMinutes)
            }
        }
        map
    }

    val maxDayMinutes = maxOf(60, dailyMinutesMap.values.maxOrNull() ?: 60)
    val totalWeekMinutes = dailyMinutesMap.values.sum()
    val todayMinutes = dailyMinutesMap[today] ?: 0

    // 2. Compute Every-Category Breakdown strictly from real goal logged minutes vs weekly targets
    val categoryBreakdown = remember(goals) {
        goals.groupBy { it.category }
            .map { (cat, list) ->
                val logged = list.sumOf { it.completedMinutesTotal }
                val target = maxOf(60, list.sumOf { it.weeklyCommitmentMinutes })
                CategoryProgress(
                    category = cat,
                    loggedMinutes = logged,
                    targetMinutes = target,
                    ratio = (logged.toFloat() / target.toFloat()).coerceIn(0f, 1f)
                )
            }
            .sortedByDescending { it.targetMinutes }
    }

    val monthPrefix = remember(today) { today.toString().take(7) }
    val monthlyExpense = remember(transactions, monthPrefix) {
        transactions.filter { it.type == "EXPENSE" && it.dateIso.startsWith(monthPrefix) }.sumOf { it.amount }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("THIS WEEK", style = MaterialTheme.typography.labelMedium, color = c.textTertiary)
                    Text(
                        text = "${formatDurationShort(totalWeekMinutes)} logged",
                        style = MaterialTheme.typography.displaySmall,
                        color = c.textPrimary
                    )
                }
                IconButton(onClick = { vm.recalculateGoalProgressFromRealData() }) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Sync real data", tint = c.textSecondary)
                }
            }
        }

        // Real-Data Summary Strip
        item {
            DayosSurfaceContainer(elevated = true) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    DashStat("Today", formatDurationShort(todayMinutes))
                    DashStat("Tasks", "${completedTasks.size}")
                    DashStat("Workouts", "${workouts.count { it.completed }}")
                    DashStat("Spend", "₹%.0f".format(monthlyExpense))
                }
            }
        }

        // 7-Day Live Animated Output Bar Graph
        item {
            DayosSectionHeader(
                title = "Daily Work Output (Mon–Sun)",
                trailing = {
                    Text(
                        text = "Moves live as you complete work",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textTertiary
                    )
                }
            )
            DayosSurfaceContainer(elevated = true) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(168.dp)
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    weekDates.forEach { d ->
                        val mins = dailyMinutesMap[d] ?: 0
                        val targetFraction = if (mins == 0) 0.04f else (mins.toFloat() / maxDayMinutes.toFloat()).coerceIn(0.08f, 1f)
                        val animatedFraction by animateFloatAsState(
                            targetValue = targetFraction,
                            animationSpec = tween(durationMillis = 450),
                            label = "day_bar_$d"
                        )
                        val isToday = d == today

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom
                        ) {
                            if (mins > 0) {
                                Text(
                                    text = formatDurationShort(mins),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isToday) c.accent else c.textTertiary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(20.dp)
                                        .fillMaxHeight(animatedFraction)
                                        .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                                        .background(
                                            when {
                                                mins == 0 -> c.surfaceSubtle
                                                isToday -> c.accent
                                                else -> c.success
                                            }
                                        )
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = d.dayOfWeek.name.take(3),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isToday) c.textPrimary else c.textTertiary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }

        // Every Category Animated Progress Bars
        item {
            DayosSectionHeader(title = "Progress by Category")
        }

        if (categoryBreakdown.isEmpty()) {
            item {
                DayosEmptyState(
                    icon = Icons.Outlined.BarChart,
                    title = "No categories yet",
                    subtitle = "Create goals in the Goals tab to track every category live."
                )
            }
        } else {
            item {
                DayosSurfaceContainer {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        categoryBreakdown.forEach { cat ->
                            val animRatio by animateFloatAsState(
                                targetValue = cat.ratio,
                                animationSpec = tween(durationMillis = 450),
                                label = "cat_${cat.category}"
                            )
                            val pct = (cat.ratio * 100).toInt()
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = cat.category,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = c.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "${formatDurationShort(cat.loggedMinutes)} / ${formatDurationShort(cat.targetMinutes)}  ·  $pct%",
                                        style = TabularTimeStyle,
                                        color = if (cat.loggedMinutes > 0) c.accent else c.textTertiary,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { animRatio },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = if (pct >= 100) c.success else c.accent,
                                    trackColor = c.surfaceSubtle
                                )
                            }
                        }
                    }
                }
            }
        }

        // Habit Consistency 14-Day Grid
        if (habits.isNotEmpty()) {
            item {
                DayosSectionHeader(title = "Habit Consistency (14 Days)")
            }
            items(habits.take(6), key = { it.id }) { habit ->
                val dates = remember(allHabitLogs, habit.id) {
                    allHabitLogs
                        .filter { it.habitId == habit.id && it.completed }
                        .mapNotNull { runCatching { LocalDate.parse(it.dateIso) }.getOrNull() }
                        .toSet()
                }
                val stats = remember(dates) { HabitAnalytics.computeStats(habit.id, dates) }
                DayosSurfaceContainer {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = habit.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${stats.currentStreak}d  ·  ${stats.consistency30DaysPercent}%",
                                style = TabularTimeStyle,
                                color = if (stats.currentStreak > 0) c.success else c.textTertiary,
                                maxLines = 1,
                                softWrap = false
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

@Composable
private fun DashStat(label: String, value: String) {
    val c = DayosTheme.colors
    Column {
        Text(text = value, style = MaterialTheme.typography.titleMedium, color = c.textPrimary, maxLines = 1, softWrap = false)
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = c.textTertiary, maxLines = 1, softWrap = false)
    }
}
