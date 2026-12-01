package com.dayos.app.alarm

import kotlin.random.Random

data class AlarmPuzzle(
    val type: String,          // ARITHMETIC, PATTERN, MEMORY
    val prompt: String,
    val expectedAnswer: String,
    val hint: String = ""
)

object PuzzleGenerator {

    fun generate(type: String, difficulty: String, random: Random = Random.Default): AlarmPuzzle {
        return when (type.uppercase()) {
            "PATTERN" -> generatePattern(difficulty, random)
            "MEMORY" -> generateMemory(difficulty, random)
            else -> generateArithmetic(difficulty, random)
        }
    }

    private fun generateArithmetic(difficulty: String, random: Random): AlarmPuzzle {
        return when (difficulty.uppercase()) {
            "EASY" -> {
                val a = random.nextInt(12, 49)
                val b = random.nextInt(8, 35)
                AlarmPuzzle("ARITHMETIC", "$a + $b = ?", (a + b).toString())
            }
            "HARD" -> {
                val a = random.nextInt(12, 26)
                val b = random.nextInt(6, 15)
                val c = random.nextInt(15, 60)
                val ans = a * b - c
                AlarmPuzzle("ARITHMETIC", "($a × $b) − $c = ?", ans.toString())
            }
            else -> { // MEDIUM
                val a = random.nextInt(7, 19)
                val b = random.nextInt(4, 13)
                val c = random.nextInt(10, 40)
                val ans = a * b + c
                AlarmPuzzle("ARITHMETIC", "($a × $b) + $c = ?", ans.toString())
            }
        }
    }

    private fun generatePattern(difficulty: String, random: Random): AlarmPuzzle {
        val start = random.nextInt(3, 18)
        return when (difficulty.uppercase()) {
            "EASY" -> {
                val step = random.nextInt(3, 9)
                val seq = (0..3).map { start + it * step }
                AlarmPuzzle("PATTERN", "${seq.joinToString(", ")}, ?", (start + 4 * step).toString(), "Constant step")
            }
            "HARD" -> {
                val baseStep = random.nextInt(2, 6)
                // Increasing differences: +d, +2d, +3d, +4d
                val s0 = start
                val s1 = s0 + baseStep
                val s2 = s1 + baseStep * 2
                val s3 = s2 + baseStep * 3
                val s4 = s3 + baseStep * 4
                AlarmPuzzle("PATTERN", "$s0, $s1, $s2, $s3, ?", s4.toString(), "Growing difference")
            }
            else -> {
                val mult = 2
                val add = random.nextInt(1, 5)
                val s0 = start
                val s1 = s0 * mult + add
                val s2 = s1 * mult + add
                val s3 = s2 * mult + add
                AlarmPuzzle("PATTERN", "$s0, $s1, $s2, ?", s3.toString(), "Multiply & add")
            }
        }
    }

    private fun generateMemory(difficulty: String, random: Random): AlarmPuzzle {
        val len = when (difficulty.uppercase()) {
            "EASY" -> 4
            "HARD" -> 7
            else -> 5
        }
        val digits = (1..len).map { random.nextInt(1, 10) }.joinToString("")
        return AlarmPuzzle(
            type = "MEMORY",
            prompt = digits,
            expectedAnswer = digits,
            hint = "Memorize and re-enter the $len-digit code"
        )
    }
}
