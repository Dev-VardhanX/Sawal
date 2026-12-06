package com.devvardhan.sawal.domain.util

import com.devvardhan.sawal.domain.model.Subject
import com.devvardhan.sawal.domain.model.SubjectUnit

enum class NameValidationError {
    TOO_SHORT,
    TOO_LONG,
}

enum class BranchValidationError {
    EMPTY,
    TOO_LONG,
}

object SubjectRules {
    const val MIN_NAME_LENGTH = 2
    const val MAX_NAME_LENGTH = 100
    const val MAX_BRANCH_LENGTH = 80
    private val COLLAPSE_SPACES_REGEX = Regex("\\s+")

    fun normalizeBranch(raw: String): String =
        raw.trim().replace(COLLAPSE_SPACES_REGEX, " ")

    fun yearForSemester(semester: Int): Int = (semester + 1) / 2

    fun defaultSemesterForYear(year: Int?): Int =
        if (year != null && year in 1..4) (year - 1) * 2 + 1 else 1

    fun defaultBranchForStudent(
        studentBranch: String?,
        availableBranches: List<String>,
    ): String? {
        val normalized = normalizeBranch(studentBranch.orEmpty())
        if (normalized.isEmpty()) return null
        return availableBranches.firstOrNull { candidate ->
            normalizeBranch(candidate).equals(normalized, ignoreCase = true)
        }
    }

    fun validateName(raw: String): NameValidationError? {
        val trimmed = raw.trim()
        return when {
            trimmed.length < MIN_NAME_LENGTH -> NameValidationError.TOO_SHORT
            trimmed.length > MAX_NAME_LENGTH -> NameValidationError.TOO_LONG
            else -> null
        }
    }

    fun validateBranch(raw: String): BranchValidationError? {
        val normalized = normalizeBranch(raw)
        return when {
            normalized.isEmpty() -> BranchValidationError.EMPTY
            normalized.length > MAX_BRANCH_LENGTH -> BranchValidationError.TOO_LONG
            else -> null
        }
    }

    fun hasDuplicateSubject(
        subjects: List<Subject>,
        branch: String,
        semester: Int,
        name: String,
        excludeSubjectId: String? = null,
    ): Boolean {
        val normalizedBranch = normalizeBranch(branch)
        val trimmedName = name.trim()
        if (normalizedBranch.isEmpty() || trimmedName.isEmpty()) return false
        return subjects.any { existing ->
            !existing.archived &&
                existing.id != excludeSubjectId &&
                existing.semester == semester &&
                normalizeBranch(existing.branch).equals(normalizedBranch, ignoreCase = true) &&
                existing.name.trim().equals(trimmedName, ignoreCase = true)
        }
    }

    fun hasDuplicateUnit(
        units: List<SubjectUnit>,
        name: String,
        excludeUnitId: String? = null,
    ): Boolean {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) return false
        return units.any { existing ->
            existing.id != excludeUnitId &&
                existing.name.trim().equals(trimmedName, ignoreCase = true)
        }
    }
}
