package com.dayos.scheduling.engine

import com.dayos.scheduling.model.BlockStatus
import com.dayos.scheduling.model.ChangeType
import com.dayos.scheduling.model.EnergyPreference
import com.dayos.scheduling.model.FreeSlotRecommendation
import com.dayos.scheduling.model.ItemKind
import com.dayos.scheduling.model.SchedulableItem
import com.dayos.scheduling.model.ScheduleBlock
import com.dayos.scheduling.model.ScheduleChange
import com.dayos.scheduling.model.SchedulePlan
import com.dayos.scheduling.model.SchedulingMode
import com.dayos.scheduling.model.SchedulingPreferences
import com.dayos.scheduling.model.TimeWindow
import com.dayos.scheduling.model.UnscheduledItem
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID

/**
 * Core deterministic constraint-aware dynamic scheduling engine.
 * Independent of Android UI and database frameworks.
 */
class DynamicSchedulingEngine(
    private val scorer: PriorityScorer = PriorityScorer()
) {

    /**
     * Generates a complete realistic schedule for [date] respecting:
     * - Fixed commitments, locked blocks, completed & in-progress blocks
     * - Meals, sleep hours, minimum breaks, and max daily capacity
     * - Dependencies, priorities, deadline urgency, goal importance, and energy windows
     */
    fun generateDailySchedule(
        date: LocalDate,
        now: LocalDateTime,
        existingBlocks: List<ScheduleBlock>,
        pendingItems: List<SchedulableItem>,
        preferences: SchedulingPreferences,
        forceManualRun: Boolean = false
    ): SchedulePlan {
        val effectiveMode = preferences.mode
        val requiresApproval = effectiveMode == SchedulingMode.ASSISTED

        // In MANUAL mode without explicit user trigger, return current schedule unchanged
        if (effectiveMode == SchedulingMode.MANUAL && !forceManualRun) {
            return SchedulePlan(
                date = date,
                modeApplied = effectiveMode,
                blocks = existingBlocks.sortedBy { it.window.startMinute },
                previousBlocks = existingBlocks,
                changes = emptyList(),
                unscheduled = emptyList(),
                totalScheduledMinutes = existingBlocks.sumOf { it.window.durationMinutes },
                availableRemainingMinutes = computeRemainingMinutes(date, now, existingBlocks, preferences),
                requiresApproval = false
            )
        }

        val changes = mutableListOf<ScheduleChange>()
        val unscheduled = mutableListOf<UnscheduledItem>()

        // 1. Preserve immutable blocks: completed, in-progress, locked, external non-DAYOS, fixed commitments
        val protectedBlocks = existingBlocks.filter { !it.isMovable }.toMutableList()
        val previouslyMovableBySource = existingBlocks
            .filter { it.isMovable && it.sourceItemId != null }
            .associateBy { it.sourceItemId!! }

        // 2. Add any new FIXED_COMMITMENT items directly into protectedBlocks
        val newFixedItems = pendingItems.filter { it.kind == ItemKind.FIXED_COMMITMENT && it.fixedWindow != null }
        for (fixed in newFixedItems) {
            val alreadyExists = protectedBlocks.any { it.sourceItemId == fixed.id }
            if (!alreadyExists) {
                val fixedBlock = ScheduleBlock(
                    id = "blk_${fixed.id}",
                    date = date,
                    title = fixed.title,
                    kind = ItemKind.FIXED_COMMITMENT,
                    window = fixed.fixedWindow!!,
                    sourceItemId = fixed.id,
                    goalId = fixed.goalId,
                    isDayosManaged = true,
                    isLocked = true,
                    status = BlockStatus.PLANNED,
                    category = fixed.category,
                    priorityScore = 1000.0
                )
                protectedBlocks.add(fixedBlock)
                changes.add(
                    ScheduleChange(
                        blockId = fixedBlock.id,
                        title = fixedBlock.title,
                        type = ChangeType.ADDED,
                        previousWindow = null,
                        newWindow = fixedBlock.window,
                        reason = "Fixed commitment added"
                    )
                )
            }
        }

        // 3. Determine active scheduling horizon for this date
        val startMinute = computeSchedulingStartMinute(date, now, preferences)
        val endMinute = preferences.sleepMinute
        if (startMinute >= endMinute) {
            return SchedulePlan(
                date = date,
                modeApplied = effectiveMode,
                blocks = protectedBlocks.sortedBy { it.window.startMinute },
                previousBlocks = existingBlocks,
                changes = changes,
                unscheduled = pendingItems
                    .filter { it.kind != ItemKind.FIXED_COMMITMENT }
                    .map { UnscheduledItem(it, "Day's active hours have ended") },
                totalScheduledMinutes = protectedBlocks.sumOf { it.window.durationMinutes },
                availableRemainingMinutes = 0,
                requiresApproval = requiresApproval
            )
        }
        val dayBounds = TimeWindow(startMinute, endMinute)

        // 4. Build initial occupied intervals (protected blocks + meal windows)
        val occupied = mutableListOf<TimeWindow>()
        protectedBlocks.forEach { block ->
            val breakBuf = if (block.kind == ItemKind.FIXED_COMMITMENT) preferences.minBreakMinutes else 0
            occupied.add(IntervalAllocator.withBreakBuffer(block.window, breakBuf))
        }
        preferences.mealWindows.forEach { meal ->
            if (meal.overlaps(dayBounds)) occupied.add(meal)
        }

        // 5. Filter flexible items not already protected & order topologically + by weighted priority score
        val protectedSourceIds = protectedBlocks.mapNotNull { it.sourceItemId }.toSet()
        val eligibleItems = pendingItems
            .filter { it.kind != ItemKind.FIXED_COMMITMENT && it.id !in protectedSourceIds }

        val orderedItems = orderByDependenciesAndScore(eligibleItems, now)

        val scheduledBlocks = protectedBlocks.toMutableList()
        var plannedMinutesCount = scheduledBlocks
            .filter { it.status != BlockStatus.SKIPPED }
            .sumOf { it.window.durationMinutes }

        val scheduledEndByItemId = mutableMapOf<String, Int>()
        protectedBlocks.forEach { blk ->
            blk.sourceItemId?.let { scheduledEndByItemId[it] = blk.window.endMinute }
        }

        // 6. Place each item into the highest-scoring feasible free interval
        for (item in orderedItems) {
            if (plannedMinutesCount + item.estimatedMinutes > preferences.maxDailyScheduledMinutes &&
                item.kind != ItemKind.DEADLINE_DRIVEN
            ) {
                unscheduled.add(
                    UnscheduledItem(item, "Daily realistic capacity (${preferences.maxDailyScheduledMinutes / 60}h) reached")
                )
                continue
            }

            // Respect dependencies: earliest start must be after all scheduled dependencies
            val depMinStart = item.dependencyIds.mapNotNull { scheduledEndByItemId[it] }.maxOrNull() ?: startMinute
            val freeSlots = IntervalAllocator.subtract(dayBounds, occupied)
                .mapNotNull { slot ->
                    val adjStart = IntervalAllocator.ceilToGranularity(
                        maxOf(slot.startMinute, depMinStart),
                        preferences.slotGranularityMinutes
                    )
                    if (slot.endMinute - adjStart >= item.estimatedMinutes) {
                        TimeWindow(adjStart, slot.endMinute)
                    } else null
                }

            val bestCandidate = pickBestCandidateWindow(item, freeSlots, preferences)
            if (bestCandidate == null) {
                unscheduled.add(UnscheduledItem(item, "No contiguous ${item.estimatedMinutes}m slot available"))
                previouslyMovableBySource[item.id]?.let { prev ->
                    changes.add(
                        ScheduleChange(
                            blockId = prev.id,
                            title = prev.title,
                            type = ChangeType.UNSCHEDULED,
                            previousWindow = prev.window,
                            newWindow = null,
                            reason = "No available slot after rescheduling"
                        )
                    )
                }
                continue
            }

            val prevBlock = previouslyMovableBySource[item.id]
            val blockId = prevBlock?.id ?: "blk_${item.id}_${UUID.randomUUID().toString().take(6)}"
            val score = scorer.baseScore(item, now)

            val newBlock = ScheduleBlock(
                id = blockId,
                date = date,
                title = item.title,
                kind = item.kind,
                window = bestCandidate,
                sourceItemId = item.id,
                goalId = item.goalId,
                externalCalendarEventId = prevBlock?.externalCalendarEventId,
                isDayosManaged = true,
                isLocked = item.isLocked,
                status = BlockStatus.PLANNED,
                category = item.category,
                priorityScore = score
            )

            scheduledBlocks.add(newBlock)
            scheduledEndByItemId[item.id] = bestCandidate.endMinute
            plannedMinutesCount += bestCandidate.durationMinutes

            val breakMinutes = if (item.energyPreference == EnergyPreference.HIGH_FOCUS || item.estimatedMinutes >= 60) {
                preferences.deepWorkBreakMinutes
            } else {
                preferences.minBreakMinutes
            }
            occupied.add(IntervalAllocator.withBreakBuffer(bestCandidate, breakMinutes))

            if (prevBlock == null) {
                changes.add(
                    ScheduleChange(
                        blockId = newBlock.id,
                        title = newBlock.title,
                        type = ChangeType.ADDED,
                        previousWindow = null,
                        newWindow = bestCandidate,
                        reason = "Scheduled based on priority and available capacity"
                    )
                )
            } else if (prevBlock.window != bestCandidate) {
                changes.add(
                    ScheduleChange(
                        blockId = newBlock.id,
                        title = newBlock.title,
                        type = ChangeType.MOVED,
                        previousWindow = prevBlock.window,
                        newWindow = bestCandidate,
                        reason = "Rescheduled to resolve conflict or optimize day"
                    )
                )
            }
        }

        val sortedResult = scheduledBlocks.sortedBy { it.window.startMinute }
        return SchedulePlan(
            date = date,
            modeApplied = effectiveMode,
            blocks = sortedResult,
            previousBlocks = existingBlocks,
            changes = changes,
            unscheduled = unscheduled,
            totalScheduledMinutes = sortedResult.sumOf { it.window.durationMinutes },
            availableRemainingMinutes = computeRemainingMinutes(date, now, sortedResult, preferences),
            requiresApproval = requiresApproval && changes.isNotEmpty()
        )
    }

    /**
     * Handles an unexpected fixed commitment (e.g., "College class 09:30 - 11:30").
     * Detects conflicts, preserves the fixed event, protects completed/in-progress/locked blocks,
     * and dynamically moves affected future tasks to optimal alternative slots.
     */
    fun insertUnexpectedCommitmentAndReplan(
        date: LocalDate,
        now: LocalDateTime,
        existingBlocks: List<ScheduleBlock>,
        unexpectedCommitment: SchedulableItem,
        allPendingItems: List<SchedulableItem>,
        preferences: SchedulingPreferences
    ): SchedulePlan {
        require(unexpectedCommitment.fixedWindow != null) { "Unexpected commitment must have a fixedWindow" }
        val fixedWindow = unexpectedCommitment.fixedWindow

        val fixedBlock = ScheduleBlock(
            id = "blk_fixed_${unexpectedCommitment.id}",
            date = date,
            title = unexpectedCommitment.title,
            kind = ItemKind.FIXED_COMMITMENT,
            window = fixedWindow,
            sourceItemId = unexpectedCommitment.id,
            isDayosManaged = true,
            isLocked = true,
            status = BlockStatus.PLANNED,
            category = unexpectedCommitment.category,
            priorityScore = 1000.0
        )

        // Identify conflicts with existing blocks
        val conflictingMovable = existingBlocks.filter { it.isMovable && it.window.overlaps(fixedWindow) }
        val conflictingProtected = existingBlocks.filter { !it.isMovable && it.window.overlaps(fixedWindow) }

        // Keep all non-conflicting existing blocks + the new fixed block
        val keptBlocks = existingBlocks
            .filter { it !in conflictingMovable }
            .plus(fixedBlock)

        // Convert displaced movable blocks back into SchedulableItems so they get re-placed cleanly
        val pendingById = allPendingItems.associateBy { it.id }
        val displacedItems = conflictingMovable.map { blk ->
            blk.sourceItemId?.let { pendingById[it] } ?: SchedulableItem(
                id = blk.sourceItemId ?: blk.id,
                title = blk.title,
                kind = blk.kind,
                estimatedMinutes = blk.window.durationMinutes,
                goalId = blk.goalId,
                category = blk.category
            )
        }

        // Re-run placement only for displaced items while keeping unaffected blocks stable
        val startMinute = computeSchedulingStartMinute(date, now, preferences)
        val dayBounds = TimeWindow(minOf(startMinute, preferences.sleepMinute - 1), preferences.sleepMinute)
        val occupied = mutableListOf<TimeWindow>()
        keptBlocks.forEach {
            occupied.add(IntervalAllocator.withBreakBuffer(it.window, preferences.minBreakMinutes))
        }
        preferences.mealWindows.forEach { if (it.overlaps(dayBounds)) occupied.add(it) }

        val finalBlocks = keptBlocks.toMutableList()
        val changes = mutableListOf<ScheduleChange>()
        val unscheduled = mutableListOf<UnscheduledItem>()

        changes.add(
            ScheduleChange(
                blockId = fixedBlock.id,
                title = fixedBlock.title,
                type = ChangeType.ADDED,
                previousWindow = null,
                newWindow = fixedWindow,
                reason = "Unexpected fixed commitment added"
            )
        )

        conflictingProtected.forEach { prot ->
            changes.add(
                ScheduleChange(
                    blockId = prot.id,
                    title = prot.title,
                    type = ChangeType.CONFLICT_DETECTED,
                    previousWindow = prot.window,
                    newWindow = prot.window,
                    reason = "Overlaps with '${fixedBlock.title}' but is protected (${prot.status})"
                )
            )
        }

        val orderedDisplaced = orderByDependenciesAndScore(displacedItems, now)
        for (item in orderedDisplaced) {
            val prev = conflictingMovable.firstOrNull { (it.sourceItemId ?: it.id) == item.id }
            val freeSlots = IntervalAllocator.subtract(dayBounds, occupied)
                .mapNotNull { slot ->
                    val adjStart = IntervalAllocator.ceilToGranularity(slot.startMinute, preferences.slotGranularityMinutes)
                    if (slot.endMinute - adjStart >= item.estimatedMinutes) TimeWindow(adjStart, slot.endMinute) else null
                }

            val best = pickBestCandidateWindow(item, freeSlots, preferences)
            if (best != null) {
                val movedBlock = (prev ?: ScheduleBlock(
                    id = "blk_${item.id}",
                    date = date,
                    title = item.title,
                    kind = item.kind,
                    window = best,
                    sourceItemId = item.id,
                    goalId = item.goalId,
                    category = item.category
                )).copy(window = best)

                finalBlocks.add(movedBlock)
                occupied.add(IntervalAllocator.withBreakBuffer(best, preferences.minBreakMinutes))
                changes.add(
                    ScheduleChange(
                        blockId = movedBlock.id,
                        title = movedBlock.title,
                        type = ChangeType.MOVED,
                        previousWindow = prev?.window,
                        newWindow = best,
                        reason = "Moved because of '${fixedBlock.title}'"
                    )
                )
            } else {
                unscheduled.add(UnscheduledItem(item, "Displaced by '${fixedBlock.title}' and no remaining slot today"))
                changes.add(
                    ScheduleChange(
                        blockId = prev?.id ?: item.id,
                        title = item.title,
                        type = ChangeType.UNSCHEDULED,
                        previousWindow = prev?.window,
                        newWindow = null,
                        reason = "Displaced by '${fixedBlock.title}'; move to tomorrow"
                    )
                )
            }
        }

        val sorted = finalBlocks.sortedBy { it.window.startMinute }
        return SchedulePlan(
            date = date,
            modeApplied = preferences.mode,
            blocks = sorted,
            previousBlocks = existingBlocks,
            changes = changes,
            unscheduled = unscheduled,
            totalScheduledMinutes = sorted.sumOf { it.window.durationMinutes },
            availableRemainingMinutes = computeRemainingMinutes(date, now, sorted, preferences),
            requiresApproval = preferences.mode == SchedulingMode.ASSISTED
        )
    }

    /**
     * Evaluates pending tasks for an unexpected free window (e.g. "I have 2 free hours this afternoon")
     * and returns ranked recommendations with clear rationale.
     */
    fun suggestForFreeWindow(
        freeWindow: TimeWindow,
        now: LocalDateTime,
        pendingItems: List<SchedulableItem>,
        preferences: SchedulingPreferences,
        limit: Int = 5
    ): List<FreeSlotRecommendation> {
        return pendingItems
            .filter { it.kind != ItemKind.FIXED_COMMITMENT }
            .filter { it.estimatedMinutes <= freeWindow.durationMinutes || it.minChunkMinutes <= freeWindow.durationMinutes }
            .map { item ->
                val dur = minOf(item.estimatedMinutes, freeWindow.durationMinutes)
                val proposed = TimeWindow(freeWindow.startMinute, freeWindow.startMinute + dur)
                val totalScore = scorer.baseScore(item, now) +
                    scorer.slotFitScore(item, proposed, freeWindow, preferences)
                val rationale = buildString {
                    append(item.priority.name.lowercase().replaceFirstChar { it.uppercase() })
                    append(" priority")
                    if (item.deadline != null) append(" • Deadline-sensitive")
                    if (item.goalId != null) append(" • Advances goal")
                    append(" • Fits ${dur}m cleanly")
                }
                FreeSlotRecommendation(
                    item = item,
                    score = totalScore,
                    suggestedWindow = proposed,
                    rationale = rationale
                )
            }
            .sortedByDescending { it.score }
            .take(limit)
    }

    /**
     * Handles completing a block early: trims its end time to [completedAt], marks it COMPLETED,
     * and recommends the best pending task for the newly freed time if >= 20 minutes remain.
     */
    fun handleEarlyCompletion(
        blockId: String,
        completedAt: LocalTime,
        existingBlocks: List<ScheduleBlock>,
        pendingItems: List<SchedulableItem>,
        preferences: SchedulingPreferences,
        now: LocalDateTime
    ): Pair<List<ScheduleBlock>, List<FreeSlotRecommendation>> {
        val target = existingBlocks.firstOrNull { it.id == blockId }
            ?: return existingBlocks to emptyList()
        val finishMin = completedAt.hour * 60 + completedAt.minute
        val clampedFinish = finishMin.coerceIn(target.window.startMinute + 5, target.window.endMinute)
        val freedMinutes = target.window.endMinute - clampedFinish

        val updatedBlocks = existingBlocks.map { blk ->
            if (blk.id == blockId) {
                blk.copy(
                    window = TimeWindow(blk.window.startMinute, clampedFinish),
                    status = BlockStatus.COMPLETED
                )
            } else blk
        }

        val recommendations = if (freedMinutes >= 20) {
            val freeStart = IntervalAllocator.ceilToGranularity(
                clampedFinish + preferences.minBreakMinutes,
                preferences.slotGranularityMinutes
            )
            if (target.window.endMinute - freeStart >= 15) {
                val freedWindow = TimeWindow(freeStart, target.window.endMinute)
                val alreadyScheduledSources = updatedBlocks.mapNotNull { it.sourceItemId }.toSet()
                suggestForFreeWindow(
                    freeWindow = freedWindow,
                    now = now,
                    pendingItems = pendingItems.filter { it.id !in alreadyScheduledSources },
                    preferences = preferences
                )
            } else emptyList()
        } else emptyList()

        return updatedBlocks to recommendations
    }

    private fun pickBestCandidateWindow(
        item: SchedulableItem,
        freeSlots: List<TimeWindow>,
        preferences: SchedulingPreferences
    ): TimeWindow? {
        var bestWindow: TimeWindow? = null
        var bestScore = Double.NEGATIVE_INFINITY

        for (slot in freeSlots) {
            val duration = item.estimatedMinutes
            if (slot.durationMinutes < duration) continue

            // Evaluate start-of-slot, preferred-aligned start, and peak-aligned start inside this slot
            val candidateStarts = linkedSetOf(slot.startMinute)
            item.preferredWindow?.let { pref ->
                if (pref.startMinute in slot.startMinute..(slot.endMinute - duration)) {
                    candidateStarts.add(
                        IntervalAllocator.ceilToGranularity(pref.startMinute, preferences.slotGranularityMinutes)
                            .coerceAtMost(slot.endMinute - duration)
                    )
                }
            }
            preferences.peakFocusWindows.forEach { peak ->
                if (peak.startMinute in slot.startMinute..(slot.endMinute - duration)) {
                    candidateStarts.add(peak.startMinute)
                }
            }

            for (start in candidateStarts) {
                if (start + duration <= slot.endMinute) {
                    val candidate = TimeWindow(start, start + duration)
                    val score = scorer.slotFitScore(item, candidate, slot, preferences)
                    if (score > bestScore) {
                        bestScore = score
                        bestWindow = candidate
                    }
                }
            }
        }
        return bestWindow
    }

    private fun orderByDependenciesAndScore(
        items: List<SchedulableItem>,
        now: LocalDateTime
    ): List<SchedulableItem> {
        val byId = items.associateBy { it.id }
        val scores = items.associate { it.id to scorer.baseScore(it, now) }
        val inDegree = items.associate { it.id to it.dependencyIds.count { dep -> dep in byId } }.toMutableMap()
        val dependents = mutableMapOf<String, MutableList<String>>()
        items.forEach { item ->
            item.dependencyIds.filter { it in byId }.forEach { dep ->
                dependents.getOrPut(dep) { mutableListOf() }.add(item.id)
            }
        }

        val ready = items.filter { (inDegree[it.id] ?: 0) == 0 }.toMutableList()
        val result = mutableListOf<SchedulableItem>()
        val visited = mutableSetOf<String>()

        while (ready.isNotEmpty()) {
            ready.sortByDescending { scores[it.id] ?: 0.0 }
            val next = ready.removeAt(0)
            if (visited.add(next.id)) {
                result.add(next)
                dependents[next.id].orEmpty().forEach { depId ->
                    val deg = (inDegree[depId] ?: 1) - 1
                    inDegree[depId] = deg
                    if (deg == 0) {
                        byId[depId]?.let { ready.add(it) }
                    }
                }
            }
        }

        // Append any cyclic items gracefully sorted by score
        items.filter { it.id !in visited }
            .sortedByDescending { scores[it.id] ?: 0.0 }
            .forEach { result.add(it) }

        return result
    }

    private fun computeSchedulingStartMinute(
        date: LocalDate,
        now: LocalDateTime,
        preferences: SchedulingPreferences
    ): Int {
        return if (date == now.toLocalDate()) {
            val nowMin = now.hour * 60 + now.minute
            val rounded = IntervalAllocator.ceilToGranularity(nowMin, preferences.slotGranularityMinutes)
            maxOf(preferences.wakeUpMinute, rounded)
        } else {
            preferences.wakeUpMinute
        }
    }

    private fun computeRemainingMinutes(
        date: LocalDate,
        now: LocalDateTime,
        blocks: List<ScheduleBlock>,
        preferences: SchedulingPreferences
    ): Int {
        val start = computeSchedulingStartMinute(date, now, preferences)
        if (start >= preferences.sleepMinute) return 0
        val bounds = TimeWindow(start, preferences.sleepMinute)
        val busy = blocks.map { it.window } + preferences.mealWindows
        return IntervalAllocator.subtract(bounds, busy).sumOf { it.durationMinutes }
    }
}
