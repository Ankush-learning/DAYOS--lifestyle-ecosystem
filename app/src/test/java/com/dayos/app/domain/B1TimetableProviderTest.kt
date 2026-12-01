package com.dayos.app.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class B1TimetableProviderTest {

    @Test
    fun `includes only B1 labs and excludes B2 across the entire week`() {
        val monday = LocalDate.of(2026, 11, 30)
        val allTitles = (0L..6L).flatMap { offset ->
            B1TimetableProvider.getProtectedSlots(monday.plusDays(offset)).map { it.title }
        }
        assertTrue(allTitles.any { it.contains("DL LAB — B1") })
        assertTrue(allTitles.any { it.contains("PGC LAB — B1") })
        assertTrue(allTitles.any { it.contains("CC LAB — B1") })
        assertFalse(allTitles.any { it.contains("B2") })
    }

    @Test
    fun `sunday has no college classes and timetable expires after 29 Dec 2026`() {
        val sunday = LocalDate.of(2026, 12, 6)
        assertTrue(B1TimetableProvider.getProtectedSlots(sunday).isEmpty())

        val validLastDay = LocalDate.of(2026, 12, 29)
        assertFalse(B1TimetableProvider.isExpired(validLastDay))

        val expiredDay = LocalDate.of(2026, 12, 30)
        assertTrue(B1TimetableProvider.isExpired(expiredDay))
        assertTrue(B1TimetableProvider.getProtectedSlots(expiredDay).isEmpty())
    }
}
