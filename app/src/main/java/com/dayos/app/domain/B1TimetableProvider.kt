package com.dayos.app.domain

import com.dayos.scheduling.model.ItemKind
import com.dayos.scheduling.model.SchedulableItem
import com.dayos.scheduling.model.TimeWindow
import java.time.DayOfWeek
import java.time.LocalDate

data class TimetableSlot(
    val id: String,
    val title: String,
    val startMinute: Int,
    val endMinute: Int,
    val category: String
)

data class DayDevelopmentProfile(
    val preferredWindow: TimeWindow?,
    val focusThemes: List<String>,
    val maxPersonalDevMinutes: Int
)

/**
 * Confirmed KLE Technological University, Hubballi — Sem V, CSE (AI), Div A, Lab Group B1.
 * Valid through 29 December 2026. Only B1 labs are included (B2 labs excluded).
 */
object B1TimetableProvider {

    val VALID_UNTIL: LocalDate = LocalDate.of(2026, 12, 29)

    fun isExpired(date: LocalDate): Boolean = date.isAfter(VALID_UNTIL)

    fun getProtectedSlots(date: LocalDate): List<TimetableSlot> {
        if (isExpired(date)) return emptyList()
        return when (date.dayOfWeek) {
            DayOfWeek.MONDAY -> listOf(
                TimetableSlot("b1_mon_go", "Commute to KLE Tech", 8 * 60 + 30, 9 * 60, "Commute"),
                TimetableSlot("b1_mon_1", "DL", 9 * 60, 10 * 60, "College"),
                TimetableSlot("b1_mon_2", "CNS", 10 * 60 + 15, 11 * 60 + 15, "College"),
                TimetableSlot("b1_mon_3", "DL", 11 * 60 + 15, 12 * 60 + 15, "College"),
                TimetableSlot("b1_mon_lunch", "Lunch & Afternoon Break", 12 * 60 + 15, 13 * 60 + 30, "Break"),
                TimetableSlot("b1_mon_4", "DL LAB — B1", 13 * 60 + 30, 16 * 60 + 30, "College Lab"),
                TimetableSlot("b1_mon_ret", "Commute Home", 16 * 60 + 30, 17 * 60, "Commute")
            )
            DayOfWeek.TUESDAY -> listOf(
                TimetableSlot("b1_tue_go", "Commute to KLE Tech", 8 * 60 + 30, 9 * 60, "Commute"),
                TimetableSlot("b1_tue_1", "PGC LAB — B1", 9 * 60, 11 * 60 + 15, "College Lab"),
                TimetableSlot("b1_tue_2", "CC", 11 * 60 + 15, 12 * 60 + 15, "College"),
                TimetableSlot("b1_tue_lunch", "Lunch & Afternoon Break", 12 * 60 + 15, 13 * 60 + 30, "Break"),
                TimetableSlot("b1_tue_3", "PGC", 13 * 60 + 30, 14 * 60 + 30, "College"),
                TimetableSlot("b1_tue_4", "AISD", 14 * 60 + 30, 15 * 60 + 30, "College"),
                TimetableSlot("b1_tue_ret", "Commute Home", 15 * 60 + 30, 16 * 60, "Commute")
            )
            DayOfWeek.WEDNESDAY -> listOf(
                TimetableSlot("b1_wed_go", "Commute to KLE Tech", 8 * 60 + 30, 9 * 60, "Commute"),
                TimetableSlot("b1_wed_1", "PGC", 9 * 60, 10 * 60, "College"),
                TimetableSlot("b1_wed_2", "DL", 10 * 60 + 15, 11 * 60 + 15, "College"),
                TimetableSlot("b1_wed_3", "CNS", 11 * 60 + 15, 12 * 60 + 15, "College"),
                TimetableSlot("b1_wed_lunch", "Lunch & Afternoon Break", 12 * 60 + 15, 13 * 60 + 30, "Break"),
                TimetableSlot("b1_wed_4", "MP", 13 * 60 + 30, 16 * 60 + 15, "College"),
                TimetableSlot("b1_wed_ret", "Commute Home", 16 * 60 + 15, 16 * 60 + 45, "Commute")
            )
            DayOfWeek.THURSDAY -> listOf(
                TimetableSlot("b1_thu_go", "Commute to KLE Tech", 8 * 60 + 30, 9 * 60, "Commute"),
                TimetableSlot("b1_thu_1", "CC LAB — B1", 9 * 60, 11 * 60, "College Lab"),
                TimetableSlot("b1_thu_2", "CC", 11 * 60 + 15, 12 * 60 + 15, "College"),
                TimetableSlot("b1_thu_lunch", "Lunch & Afternoon Break", 12 * 60 + 15, 13 * 60 + 30, "Break"),
                TimetableSlot("b1_thu_3", "AISD", 13 * 60 + 30, 16 * 60 + 15, "College"),
                TimetableSlot("b1_thu_ret", "Commute Home", 16 * 60 + 15, 16 * 60 + 45, "Commute")
            )
            DayOfWeek.FRIDAY -> listOf(
                TimetableSlot("b1_fri_go", "Commute to KLE Tech", 8 * 60 + 30, 9 * 60, "Commute"),
                TimetableSlot("b1_fri_1", "PGC LAB — B1", 9 * 60, 11 * 60 + 15, "College Lab"),
                TimetableSlot("b1_fri_2", "DL", 11 * 60 + 15, 12 * 60 + 15, "College"),
                TimetableSlot("b1_fri_lunch", "Lunch & Afternoon Break", 12 * 60 + 15, 13 * 60 + 30, "Break"),
                TimetableSlot("b1_fri_3", "CNS", 13 * 60 + 30, 14 * 60 + 30, "College"),
                TimetableSlot("b1_fri_ret", "Commute Home", 14 * 60 + 30, 15 * 60, "Commute")
            )
            DayOfWeek.SATURDAY -> listOf(
                TimetableSlot("b1_sat_go", "Commute to KLE Tech", 8 * 60 + 30, 9 * 60, "Commute"),
                TimetableSlot("b1_sat_1", "PGC", 9 * 60, 10 * 60, "College"),
                TimetableSlot("b1_sat_2", "CC", 10 * 60 + 15, 11 * 60 + 15, "College"),
                TimetableSlot("b1_sat_ret", "Commute Home", 11 * 60 + 15, 11 * 60 + 45, "Commute")
            )
            DayOfWeek.SUNDAY -> emptyList()
        }
    }

    fun getPersonalDevProfile(dayOfWeek: DayOfWeek): DayDevelopmentProfile = when (dayOfWeek) {
        DayOfWeek.MONDAY -> DayDevelopmentProfile(
            preferredWindow = TimeWindow(17 * 60, 20 * 60),
            focusThemes = listOf("DSA", "Core CS", "Fitness"),
            maxPersonalDevMinutes = 180
        )
        DayOfWeek.TUESDAY -> DayDevelopmentProfile(
            preferredWindow = TimeWindow(16 * 60, 19 * 60),
            focusThemes = listOf("DSA", "Backend Development", "Fitness"),
            maxPersonalDevMinutes = 180
        )
        DayOfWeek.WEDNESDAY -> DayDevelopmentProfile(
            preferredWindow = TimeWindow(16 * 60 + 45, 19 * 60 + 45),
            focusThemes = listOf("DSA", "Project Development", "Academics"),
            maxPersonalDevMinutes = 180
        )
        DayOfWeek.THURSDAY -> DayDevelopmentProfile(
            preferredWindow = TimeWindow(16 * 60 + 45, 19 * 60 + 45),
            focusThemes = listOf("Backend Development", "Core CS", "Career Admin"),
            maxPersonalDevMinutes = 180
        )
        DayOfWeek.FRIDAY -> DayDevelopmentProfile(
            preferredWindow = TimeWindow(15 * 60, 18 * 60),
            focusThemes = listOf("DSA", "Revision", "Creative Work"),
            maxPersonalDevMinutes = 180
        )
        DayOfWeek.SATURDAY -> DayDevelopmentProfile(
            preferredWindow = TimeWindow(12 * 60, 15 * 60),
            focusThemes = listOf("Project Development", "Internship Applications", "Fitness"),
            maxPersonalDevMinutes = 180
        )
        DayOfWeek.SUNDAY -> DayDevelopmentProfile(
            preferredWindow = TimeWindow(10 * 60 + 30, 13 * 60 + 30),
            focusThemes = listOf("Weekly Review", "Revision", "Recovery & Planning"),
            maxPersonalDevMinutes = 150
        )
    }

    fun toProtectedSchedulableItems(date: LocalDate): List<SchedulableItem> {
        return getProtectedSlots(date).map { slot ->
            SchedulableItem(
                id = "${slot.id}_$date",
                title = slot.title,
                kind = ItemKind.FIXED_COMMITMENT,
                estimatedMinutes = slot.endMinute - slot.startMinute,
                fixedWindow = TimeWindow(slot.startMinute, slot.endMinute),
                isLocked = true,
                category = slot.category
            )
        }
    }
}
