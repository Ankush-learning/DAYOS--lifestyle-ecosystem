package com.dayos.app.organizer

import com.dayos.app.data.local.entity.FileRuleEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FileCategorizerTest {

    @Test
    fun `classifies Machine Learning PDF accurately`() {
        val res = FileCategorizer.classify("Unit 3 Decision Trees.pdf", emptyList())
        assertEquals("Academics/Machine Learning", res.suggestedRelativePath)
        assertEquals(ClassificationConfidence.INFERRED_KEYWORD, res.confidence)
        assertTrue(res.createMarkdownIndex)
    }

    @Test
    fun `classifies Computer Networks assignment accurately`() {
        val res = FileCategorizer.classify("CN Assignment 2.docx", emptyList())
        assertEquals("Academics/Computer Networks/Assignments", res.suggestedRelativePath)
    }

    @Test
    fun `classifies internship preparation PDF accurately`() {
        val res = FileCategorizer.classify("Google STEP Preparation.pdf", emptyList())
        assertEquals("Career/Interview Preparation", res.suggestedRelativePath)
    }

    @Test
    fun `user-defined rule overrides inferred heuristics with CONFIRMED_RULE confidence`() {
        val customRule = FileRuleEntity(
            name = "Research Lab",
            keywordPattern = "transformer,attention",
            fileExtensionsCsv = "pdf",
            destinationRelativePath = "Projects/Research",
            createMarkdownIndex = true
        )
        val res = FileCategorizer.classify("Attention Is All You Need.pdf", listOf(customRule), "WhatsApp shared file")
        assertEquals("Projects/Research", res.suggestedRelativePath)
        assertEquals(ClassificationConfidence.CONFIRMED_RULE, res.confidence)
        assertTrue(res.rationale.contains("WhatsApp shared file"))
    }
}
