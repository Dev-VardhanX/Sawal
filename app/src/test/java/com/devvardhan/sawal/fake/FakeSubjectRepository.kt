package com.devvardhan.sawal.fake

import com.devvardhan.sawal.domain.model.Subject
import com.devvardhan.sawal.domain.repository.SubjectRepository
import com.devvardhan.sawal.domain.util.SubjectRules
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeSubjectRepository : SubjectRepository {
    val subjectsFlow = MutableStateFlow<List<Subject>>(emptyList())

    var refreshError: Throwable? = null
    var createError: Throwable? = null
    var renameError: Throwable? = null
    var archiveError: Throwable? = null
    var mergeError: Throwable? = null

    var createdByUserId: String = "faculty-1"
    var mergeCalls: MutableList<Pair<String, String>> = mutableListOf()
    private var nextId = 1

    override fun observeSubjects(includeArchived: Boolean): Flow<List<Subject>> =
        subjectsFlow.map { list ->
            if (includeArchived) list else list.filter { !it.archived }
        }

    override fun observeSubject(subjectId: String): Flow<Subject?> =
        subjectsFlow.map { list -> list.firstOrNull { it.id == subjectId } }

    override suspend fun refreshSubjects() {
        refreshError?.let { throw it }
    }

    override suspend fun createSubject(branch: String, semester: Int, name: String): Subject {
        createError?.let { throw it }
        val normalizedBranch = SubjectRules.normalizeBranch(branch)
        val trimmedName = name.trim()
        val subject = Subject(
            id = "sub-${nextId++}",
            branch = normalizedBranch,
            year = SubjectRules.yearForSemester(semester),
            semester = semester,
            name = trimmedName,
            createdBy = createdByUserId,
            archived = false,
        )
        subjectsFlow.value = subjectsFlow.value + subject
        return subject
    }

    override suspend fun renameSubject(subjectId: String, name: String): Subject {
        renameError?.let { throw it }
        var updated: Subject? = null
        subjectsFlow.value = subjectsFlow.value.map { sub ->
            if (sub.id == subjectId) {
                sub.copy(name = name.trim()).also { updated = it }
            } else {
                sub
            }
        }
        return updated ?: error("Subject not found")
    }

    override suspend fun setSubjectArchived(subjectId: String, archived: Boolean): Subject {
        archiveError?.let { throw it }
        var updated: Subject? = null
        subjectsFlow.value = subjectsFlow.value.map { sub ->
            if (sub.id == subjectId) {
                sub.copy(archived = archived).also { updated = it }
            } else {
                sub
            }
        }
        return updated ?: error("Subject not found")
    }

    override suspend fun mergeSubjects(sourceId: String, targetId: String) {
        mergeCalls.add(sourceId to targetId)
        mergeError?.let { throw it }
        subjectsFlow.value = subjectsFlow.value.filterNot { it.id == sourceId }
    }
}
