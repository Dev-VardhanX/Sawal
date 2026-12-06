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

enum class LeaderboardVisibility(val wireValue: String) {
    NAMES("names"),
    INITIALS("initials"),
    HIDDEN("hidden"),
    ;

    companion object {
        fun fromWire(value: String?): LeaderboardVisibility =
            entries.firstOrNull { it.wireValue == value?.lowercase() } ?: NAMES
    }
}

enum class QuizDisplayState {
    DRAFT,
    UPCOMING,
    LIVE_NOW,
    ENDED,
    OPEN_PUBLISHED,
    ARCHIVED,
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
    val startsAt: String? = null,
    val endsAt: String? = null,
    val totalTimeSec: Int? = null,
    val defaultTimePerQuestionSec: Int? = null,
    val maxViolations: Int? = null,
    val graceMinutes: Int = 5,
    val leaderboardVisibility: LeaderboardVisibility = LeaderboardVisibility.NAMES,
    val hasAttempts: Boolean = false,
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
    val kind: QuizKind = QuizKind.OPEN,
    val startsAt: String? = null,
    val endsAt: String? = null,
    val totalTimeSec: Int? = null,
    val defaultTimePerQuestionSec: Int? = null,
    val maxViolations: Int? = null,
    val graceMinutes: Int? = null,
    val leaderboardVisibility: LeaderboardVisibility? = null,
)
