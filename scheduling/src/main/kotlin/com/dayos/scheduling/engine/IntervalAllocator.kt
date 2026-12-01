package com.dayos.scheduling.engine

import com.dayos.scheduling.model.TimeWindow

/**
 * Pure interval arithmetic utilities for computing free windows by subtracting
 * busy commitments, meals, sleep, and required break buffers.
 */
object IntervalAllocator {

    /**
     * Merges overlapping or contiguous windows into sorted disjoint intervals.
     */
    fun merge(windows: List<TimeWindow>): List<TimeWindow> {
        if (windows.isEmpty()) return emptyList()
        val sorted = windows.sortedBy { it.startMinute }
        val result = mutableListOf<TimeWindow>()
        var current = sorted.first()
        for (i in 1 until sorted.size) {
            val next = sorted[i]
            if (next.startMinute <= current.endMinute) {
                current = TimeWindow(current.startMinute, maxOf(current.endMinute, next.endMinute))
            } else {
                result.add(current)
                current = next
            }
        }
        result.add(current)
        return result
    }

    /**
     * Subtracts [occupied] intervals from [bounds] and returns sorted free intervals.
     */
    fun subtract(bounds: TimeWindow, occupied: List<TimeWindow>): List<TimeWindow> {
        val clipped = occupied.mapNotNull { w ->
            val s = maxOf(bounds.startMinute, w.startMinute)
            val e = minOf(bounds.endMinute, w.endMinute)
            if (e > s) TimeWindow(s, e) else null
        }
        val merged = merge(clipped)
        if (merged.isEmpty()) return listOf(bounds)

        val free = mutableListOf<TimeWindow>()
        var cursor = bounds.startMinute
        for (busy in merged) {
            if (busy.startMinute > cursor) {
                free.add(TimeWindow(cursor, busy.startMinute))
            }
            cursor = maxOf(cursor, busy.endMinute)
        }
        if (cursor < bounds.endMinute) {
            free.add(TimeWindow(cursor, bounds.endMinute))
        }
        return free
    }

    /**
     * Rounds a minute timestamp up to the nearest [granularity] minutes.
     */
    fun ceilToGranularity(minute: Int, granularity: Int): Int {
        if (granularity <= 1) return minute
        val rem = minute % granularity
        return if (rem == 0) minute else minute + (granularity - rem)
    }

    /**
     * Expands a busy window by a trailing break buffer (clamped to 1440).
     */
    fun withBreakBuffer(window: TimeWindow, breakMinutes: Int): TimeWindow {
        if (breakMinutes <= 0) return window
        return TimeWindow(
            startMinute = window.startMinute,
            endMinute = minOf(1440, window.endMinute + breakMinutes)
        )
    }
}
