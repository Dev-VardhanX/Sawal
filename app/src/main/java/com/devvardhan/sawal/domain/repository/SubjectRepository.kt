package com.devvardhan.sawal.domain.repository

import com.devvardhan.sawal.domain.model.Subject
import kotlinx.coroutines.flow.Flow

interface SubjectRepository {
    fun observeSubjects(includeArchived: Boolean = false): Flow<List<Subject>>

    fun observeSubject(subjectId: String): Flow<Subject?>

    suspend fun refreshSubjects()

    suspend fun createSubject(
        branch: String,
        semester: Int,
        name: String,
    ): Subject

    suspend fun renameSubject(
        subjectId: String,
        name: String,
    ): Subject

    suspend fun setSubjectArchived(
        subjectId: String,
        archived: Boolean,
    ): Subject

    suspend fun mergeSubjects(
        sourceId: String,
        targetId: String,
    )
}
