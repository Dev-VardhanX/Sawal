package com.devvardhan.sawal.domain.util

import androidx.annotation.StringRes
import com.devvardhan.sawal.R

/**
 * Pure domain validation rules matching the SQL constraints in
 * `20261206000001_enums_and_tables.sql` and `20261206000010_question_images_and_remove.sql`.
 */
object QuestionRules {
    const val MIN_OPTIONS = 2
    const val MAX_OPTIONS = 4
    const val MAX_BODY_LENGTH = 4000
    const val MAX_OPTION_BODY_LENGTH = 1000
    const val MAX_EXPLANATION_LENGTH = 1000
    const val MIN_TIME_LIMIT_SEC = 5
    const val MAX_TIME_LIMIT_SEC = 600

    data class OptionValidationInput(
        val body: String,
        val hasImage: Boolean,
    )

    sealed interface ValidationError {
        @get:StringRes
        val messageRes: Int
        val optionIndex: Int? get() = null
    }

    data object MissingQuestionContent : ValidationError {
        override val messageRes: Int = R.string.error_question_content_required
    }

    data object QuestionBodyTooLong : ValidationError {
        override val messageRes: Int = R.string.error_question_body_too_long
    }

    data object InvalidOptionCount : ValidationError {
        override val messageRes: Int = R.string.error_option_count
    }

    data class MissingOptionContent(override val optionIndex: Int) : ValidationError {
        override val messageRes: Int = R.string.error_option_content_required
    }

    data class OptionBodyTooLong(override val optionIndex: Int) : ValidationError {
        override val messageRes: Int = R.string.error_option_body_too_long
    }

    data object InvalidCorrectOption : ValidationError {
        override val messageRes: Int = R.string.error_correct_option_required
    }

    data object ExplanationTooLong : ValidationError {
        override val messageRes: Int = R.string.error_explanation_too_long
    }

    data object InvalidTimeLimit : ValidationError {
        override val messageRes: Int = R.string.error_question_time_limit_range
    }

    fun normalizeOptionalText(raw: String?): String? =
        raw?.trim()?.takeIf { it.isNotEmpty() }

    fun parseOptionalTimeLimit(raw: String): Int? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return trimmed.toIntOrNull()
    }

    fun isValidStoragePath(path: String?): Boolean {
        val clean = normalizeOptionalText(path) ?: return true
        if (clean.length > 1000) return false
        val lower = clean.lowercase()
        if (lower.startsWith("http://") ||
            lower.startsWith("https://") ||
            lower.startsWith("data:") ||
            lower.startsWith("file:") ||
            lower.startsWith("content:") ||
            lower.startsWith("/")
        ) {
            return false
        }
        return !clean.contains("..")
    }

    fun validate(
        body: String,
        hasQuestionImage: Boolean,
        options: List<OptionValidationInput>,
        correctIndex: Int?,
        explanation: String,
        timeLimitRaw: String,
    ): List<ValidationError> {
        val errors = mutableListOf<ValidationError>()
        val normBody = normalizeOptionalText(body)
        if (normBody == null && !hasQuestionImage) {
            errors += MissingQuestionContent
        } else if (normBody != null && normBody.length > MAX_BODY_LENGTH) {
            errors += QuestionBodyTooLong
        }

        if (options.size !in MIN_OPTIONS..MAX_OPTIONS) {
            errors += InvalidOptionCount
        }

        options.forEachIndexed { index, opt ->
            val normOpt = normalizeOptionalText(opt.body)
            if (normOpt == null && !opt.hasImage) {
                errors += MissingOptionContent(index)
            } else if (normOpt != null && normOpt.length > MAX_OPTION_BODY_LENGTH) {
                errors += OptionBodyTooLong(index)
            }
        }

        if (correctIndex == null || correctIndex !in options.indices) {
            errors += InvalidCorrectOption
        }

        val normExp = normalizeOptionalText(explanation)
        if (normExp != null && normExp.length > MAX_EXPLANATION_LENGTH) {
            errors += ExplanationTooLong
        }

        val trimmedTime = timeLimitRaw.trim()
        if (trimmedTime.isNotEmpty()) {
            val parsed = trimmedTime.toIntOrNull()
            if (parsed == null || parsed !in MIN_TIME_LIMIT_SEC..MAX_TIME_LIMIT_SEC) {
                errors += InvalidTimeLimit
            }
        }

        return errors
    }
}
