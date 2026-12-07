package com.devvardhan.sawal.data.repository

import com.devvardhan.sawal.core.di.BackendConfig
import com.devvardhan.sawal.core.di.DispatcherProvider
import com.devvardhan.sawal.core.error.ErrorReporter
import com.devvardhan.sawal.core.error.NoOpErrorReporter
import com.devvardhan.sawal.core.error.reportedCall
import com.devvardhan.sawal.data.local.dao.SubjectDao
import com.devvardhan.sawal.data.local.dao.UnitDao
import com.devvardhan.sawal.data.remote.dto.CreateSubjectRequest
import com.devvardhan.sawal.data.remote.dto.MergeSubjectsRequest
import com.devvardhan.sawal.data.remote.dto.SubjectDto
import com.devvardhan.sawal.domain.model.Subject
import com.devvardhan.sawal.domain.repository.SubjectRepository
import com.devvardhan.sawal.domain.util.SubjectRules
import dagger.Lazy
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SupabaseSubjectRepository @Inject constructor(
    private val supabaseClient: Lazy<SupabaseClient>,
    private val subjectDao: SubjectDao,
    private val unitDao: UnitDao,
    private val backendConfig: BackendConfig,
    private val dispatchers: DispatcherProvider,
    private val errorReporter: ErrorReporter = NoOpErrorReporter,
) : SubjectRepository {

    override fun observeSubjects(includeArchived: Boolean): Flow<List<Subject>> =
        subjectDao.observeSubjects(includeArchived)
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(dispatchers.io)

    override fun observeSubject(subjectId: String): Flow<Subject?> =
        subjectDao.observeSubjectById(subjectId)
            .map { it?.toDomain() }
            .flowOn(dispatchers.io)

    override suspend fun refreshSubjects() {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        reportedCall("subject.refresh", errorReporter) {
            withContext(dispatchers.io) {
                val remote = supabaseClient.get().postgrest
                    .from("subjects")
                    .select {
                        order("semester", Order.ASCENDING)
                        order("branch", Order.ASCENDING)
                        order("name", Order.ASCENDING)
                    }
                    .decodeList<SubjectDto>()
                subjectDao.replaceAll(remote.map { it.toEntity() })
            }
        }
    }

    override suspend fun createSubject(
        branch: String,
        semester: Int,
        name: String,
    ): Subject {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return reportedCall("subject.create", errorReporter) {
            withContext(dispatchers.io) {
                val client = supabaseClient.get()
                val userId = client.auth.currentUserOrNull()?.id
                    ?: client.auth.currentSessionOrNull()?.user?.id
                    ?: throw IllegalStateException("Authentication required")

                val normalizedBranch = SubjectRules.normalizeBranch(branch)
                val trimmedName = name.trim()
                val year = SubjectRules.yearForSemester(semester)

                val created = client.postgrest
                    .from("subjects")
                    .insert(
                        CreateSubjectRequest(
                            branch = normalizedBranch,
                            year = year,
                            semester = semester,
                            name = trimmedName,
                            createdBy = userId,
                        ),
                    ) {
                        select()
                    }
                    .decodeSingle<SubjectDto>()
                    .toDomain()

                refreshSubjects()
                created
            }
        }
    }

    override suspend fun renameSubject(subjectId: String, name: String): Subject {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return reportedCall("subject.rename", errorReporter) {
            withContext(dispatchers.io) {
                val updated = supabaseClient.get().postgrest
                    .from("subjects")
                    .update(
                        {
                            set("name", name.trim())
                        },
                    ) {
                        filter { eq("id", subjectId) }
                        select()
                    }
                    .decodeSingle<SubjectDto>()
                    .toDomain()

                refreshSubjects()
                updated
            }
        }
    }

    override suspend fun setSubjectArchived(subjectId: String, archived: Boolean): Subject {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return reportedCall("subject.setArchived", errorReporter) {
            withContext(dispatchers.io) {
                val updated = supabaseClient.get().postgrest
                    .from("subjects")
                    .update(
                        {
                            set("archived", archived)
                        },
                    ) {
                        filter { eq("id", subjectId) }
                        select()
                    }
                    .decodeSingle<SubjectDto>()
                    .toDomain()

                refreshSubjects()
                updated
            }
        }
    }

    override suspend fun mergeSubjects(sourceId: String, targetId: String) {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        reportedCall("subject.merge", errorReporter) {
            withContext(dispatchers.io) {
                val params = rpcJson.encodeToJsonElement(
                    MergeSubjectsRequest(
                        sourceId = sourceId,
                        targetId = targetId,
                    ),
                ).jsonObject

                supabaseClient.get().postgrest.rpc(
                    function = "merge_subjects",
                    parameters = params,
                )

                unitDao.deleteBySubject(sourceId)
                refreshSubjects()
            }
        }
    }

    private companion object {
        val rpcJson = Json { encodeDefaults = true }
    }
}
