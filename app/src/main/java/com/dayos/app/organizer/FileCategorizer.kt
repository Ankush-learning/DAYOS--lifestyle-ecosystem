package com.dayos.app.organizer

import com.dayos.app.data.local.entity.FileRuleEntity

enum class ClassificationConfidence {
    CONFIRMED_RULE,
    INFERRED_KEYWORD,
    DEFAULT_INBOX
}

data class FileClassification(
    val suggestedRelativePath: String,
    val matchedRuleName: String,
    val confidence: ClassificationConfidence,
    val createMarkdownIndex: Boolean,
    val rationale: String
)

/**
 * Deterministic rule + keyword document classifier for DAYOS Smart File Organizer.
 * Distinguishes confirmed user rules from inferred filename/keyword classifications.
 */
object FileCategorizer {

    val defaultSuggestedFolders: List<String> = listOf(
        "Academics/DSA",
        "Academics/Machine Learning",
        "Academics/Computer Networks",
        "Academics/Computer Networks/Assignments",
        "Academics/DBMS",
        "Academics/Assignments",
        "Academics/Question Papers",
        "Academics/Lecture Notes",
        "Academics/Reference Material",
        "Career/Internships",
        "Career/Interview Preparation",
        "Career/Resume",
        "Projects/Research",
        "Projects/Documentation",
        "Projects/Resources",
        "Personal/Reading",
        "Personal/Ideas",
        "Personal/Journal"
    )

    val defaultRules: List<FileRuleEntity> = listOf(
        FileRuleEntity(
            id = "rule_ml",
            name = "Machine Learning",
            keywordPattern = "machine learning,decision tree,neural,regression,svm,clustering,ml ,unit ",
            fileExtensionsCsv = "pdf,pptx,ppt,docx,doc,ipynb",
            destinationRelativePath = "Academics/Machine Learning",
            createMarkdownIndex = true
        ),
        FileRuleEntity(
            id = "rule_cn_assign",
            name = "CN Assignments",
            keywordPattern = "cn assignment,computer network assignment,networks lab",
            fileExtensionsCsv = "pdf,docx,doc,zip",
            destinationRelativePath = "Academics/Computer Networks/Assignments",
            createMarkdownIndex = true
        ),
        FileRuleEntity(
            id = "rule_cn",
            name = "Computer Networks",
            keywordPattern = "computer network,tcp,udp,routing,osi,subnet,cn ",
            fileExtensionsCsv = "pdf,pptx,docx",
            destinationRelativePath = "Academics/Computer Networks",
            createMarkdownIndex = true
        ),
        FileRuleEntity(
            id = "rule_dsa",
            name = "DSA",
            keywordPattern = "dsa,binary tree,graph,dp ,dynamic programming,leetcode,algorithm,linked list",
            fileExtensionsCsv = "pdf,pptx,docx,md,txt",
            destinationRelativePath = "Academics/DSA",
            createMarkdownIndex = true
        ),
        FileRuleEntity(
            id = "rule_dbms",
            name = "DBMS",
            keywordPattern = "dbms,sql,normalization,b-tree,transaction,er diagram,database",
            fileExtensionsCsv = "pdf,pptx,docx",
            destinationRelativePath = "Academics/DBMS",
            createMarkdownIndex = true
        ),
        FileRuleEntity(
            id = "rule_interview",
            name = "Interview & Internship Prep",
            keywordPattern = "step,internship,interview,placement,resume,cv,coding round,system design",
            fileExtensionsCsv = "pdf,docx,doc,pptx",
            destinationRelativePath = "Career/Interview Preparation",
            createMarkdownIndex = true
        ),
        FileRuleEntity(
            id = "rule_assignments",
            name = "General Assignments",
            keywordPattern = "assignment,lab ,homework,submission,report",
            fileExtensionsCsv = "pdf,docx,doc,pptx,zip",
            destinationRelativePath = "Academics/Assignments",
            createMarkdownIndex = false
        ),
        FileRuleEntity(
            id = "rule_qpapers",
            name = "Question Papers",
            keywordPattern = "question paper,exam,midterm,endsem,pyq,quiz,cie,see",
            fileExtensionsCsv = "pdf,jpg,jpeg,png",
            destinationRelativePath = "Academics/Question Papers",
            createMarkdownIndex = false
        )
    )

    fun classify(
        fileName: String,
        userRules: List<FileRuleEntity>,
        confirmedSourceLabel: String? = null
    ): FileClassification {
        val lowerName = fileName.lowercase()
        val ext = fileName.substringAfterLast('.', "").lowercase()

        // 1. Evaluate explicit user-configured rules first (highest precedence)
        for (rule in userRules.filter { it.isEnabled }) {
            if (matchesRule(lowerName, ext, rule)) {
                return FileClassification(
                    suggestedRelativePath = rule.destinationRelativePath,
                    matchedRuleName = rule.name,
                    confidence = ClassificationConfidence.CONFIRMED_RULE,
                    createMarkdownIndex = rule.createMarkdownIndex,
                    rationale = buildString {
                        append("Matched user rule '${rule.name}'")
                        if (!confirmedSourceLabel.isNullOrBlank()) append(" • Source: $confirmedSourceLabel")
                    }
                )
            }
        }

        // 2. Evaluate built-in academic/career keyword heuristics
        for (rule in defaultRules) {
            if (matchesRule(lowerName, ext, rule)) {
                return FileClassification(
                    suggestedRelativePath = rule.destinationRelativePath,
                    matchedRuleName = rule.name,
                    confidence = ClassificationConfidence.INFERRED_KEYWORD,
                    createMarkdownIndex = rule.createMarkdownIndex,
                    rationale = "Inferred from filename keywords ('${rule.name}')"
                )
            }
        }

        // 3. Fallback by file type into Academics/Inbox or Personal/Reading
        val fallbackFolder = when (ext) {
            "pdf", "epub" -> "Academics/Reference Material"
            "ppt", "pptx" -> "Academics/Lecture Notes"
            "doc", "docx" -> "Academics/Assignments"
            "png", "jpg", "jpeg", "webp" -> "Projects/Resources"
            else -> "Academics/Inbox"
        }
        return FileClassification(
            suggestedRelativePath = fallbackFolder,
            matchedRuleName = "Default ($ext)",
            confidence = ClassificationConfidence.DEFAULT_INBOX,
            createMarkdownIndex = false,
            rationale = "No keyword match; routed by extension .$ext"
        )
    }

    private fun matchesRule(lowerName: String, ext: String, rule: FileRuleEntity): Boolean {
        val allowedExts = rule.fileExtensionsCsv
            .split(",")
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
        if (allowedExts.isNotEmpty() && ext.isNotEmpty() && ext !in allowedExts) {
            return false
        }
        val keywords = rule.keywordPattern
            .split(",")
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
        return keywords.any { kw -> lowerName.contains(kw) }
    }
}
