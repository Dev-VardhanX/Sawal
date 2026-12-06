package com.devvardhan.sawal.domain.model

enum class QuizKind(val wireValue: String) {
    LIVE("live"),
    OPEN("open"),
    ;

    companion object {
        fun fromWire(value: String): QuizKind =
            entries.firstOrNull { it.wireValue == value.lowercase() } ?: OPEN
    }
}

enum class QuizStatus(val wireValue: String) {
    DRAFT("draft"),
    PUBLISHED("published"),
    ARCHIVED("archived"),
    ;

    companion object {
        fun fromWire(value: String): QuizStatus =
            entries.firstOrNull { it.wireValue == value.lowercase() } ?: DRAFT
    }
}

data class QuizSummary(
    val id: String,
    val title: String,
    val subjectId: String,
    val unitId: String?,
    val kind: QuizKind,
    val shuffleQuestions: Boolean,
    val shuffleOptions: Boolean,
    val maxAttempts: Int?,
    val status: QuizStatus,
    val createdBy: String,
    val questionCount: Int,
    val updatedAt: String,
)

data class QuizEditDetail(
    val quiz: QuizSummary,
    val questionIds: List<String>,
    val hasAttempts: Boolean,
)

data class SaveQuizParams(
    val title: String,
    val subjectId: String,
    val unitId: String?,
    val shuffleQuestions: Boolean,
    val shuffleOptions: Boolean,
    val maxAttempts: Int?,
    val questionIds: List<String>,
)
