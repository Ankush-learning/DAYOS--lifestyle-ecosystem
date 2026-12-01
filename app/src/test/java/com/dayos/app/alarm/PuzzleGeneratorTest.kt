package com.dayos.app.alarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PuzzleGeneratorTest {

    @Test
    fun `arithmetic puzzle produces valid integer answer`() {
        val puzzle = PuzzleGenerator.generate("ARITHMETIC", "MEDIUM", Random(42))
        assertEquals("ARITHMETIC", puzzle.type)
        assertTrue(puzzle.expectedAnswer.toIntOrNull() != null)
    }

    @Test
    fun `pattern puzzle produces valid next term`() {
        val puzzle = PuzzleGenerator.generate("PATTERN", "HARD", Random(7))
        assertEquals("PATTERN", puzzle.type)
        assertTrue(puzzle.expectedAnswer.toIntOrNull() != null)
    }

    @Test
    fun `memory puzzle length matches difficulty`() {
        assertEquals(4, PuzzleGenerator.generate("MEMORY", "EASY", Random(1)).expectedAnswer.length)
        assertEquals(5, PuzzleGenerator.generate("MEMORY", "MEDIUM", Random(1)).expectedAnswer.length)
        assertEquals(7, PuzzleGenerator.generate("MEMORY", "HARD", Random(1)).expectedAnswer.length)
    }
}
