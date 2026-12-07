package com.devvardhan.sawal.data.repository

import com.devvardhan.sawal.core.di.BackendConfig
import com.devvardhan.sawal.core.di.DispatcherProvider
import com.devvardhan.sawal.core.error.ErrorReporter
import com.devvardhan.sawal.core.error.NoOpErrorReporter
import com.devvardhan.sawal.core.error.reportedCall
import com.devvardhan.sawal.data.local.dao.UnitDao
import com.devvardhan.sawal.data.remote.dto.CreateUnitRequest
import com.devvardhan.sawal.data.remote.dto.UnitDto
import com.devvardhan.sawal.domain.model.SubjectUnit
import com.devvardhan.sawal.domain.repository.UnitRepository
import dagger.Lazy
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SupabaseUnitRepository @Inject constructor(
    private val supabaseClient: Lazy<SupabaseClient>,
    private val unitDao: UnitDao,
    private val backendConfig: BackendConfig,
    private val dispatchers: DispatcherProvider,
    private val errorReporter: ErrorReporter = NoOpErrorReporter,
) : UnitRepository {

    override fun observeUnits(subjectId: String): Flow<List<SubjectUnit>> =
        unitDao.observeUnitsForSubject(subjectId)
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(dispatchers.io)

    override suspend fun refreshUnits(subjectId: String) {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        reportedCall("unit.refresh", errorReporter) {
            withContext(dispatchers.io) {
                val remote = supabaseClient.get().postgrest
                    .from("units")
                    .select {
                        filter { eq("subject_id", subjectId) }
                        order("position", Order.ASCENDING)
                        order("name", Order.ASCENDING)
                    }
                    .decodeList<UnitDto>()
                unitDao.replaceForSubject(subjectId, remote.map { it.toEntity() })
            }
        }
    }

    override suspend fun createUnit(
        subjectId: String,
        name: String,
        position: Int,
    ): SubjectUnit {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return reportedCall("unit.create", errorReporter) {
            withContext(dispatchers.io) {
                val created = supabaseClient.get().postgrest
                    .from("units")
                    .insert(
                        CreateUnitRequest(
                            subjectId = subjectId,
                            name = name.trim(),
                            position = position,
                        ),
                    ) {
                        select()
                    }
                    .decodeSingle<UnitDto>()
                    .toDomain()

                refreshUnits(subjectId)
                created
            }
        }
    }

    override suspend fun renameUnit(
        unitId: String,
        subjectId: String,
        name: String,
    ): SubjectUnit {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return reportedCall("unit.rename", errorReporter) {
            withContext(dispatchers.io) {
                val updated = supabaseClient.get().postgrest
                    .from("units")
                    .update(
                        {
                            set("name", name.trim())
                        },
                    ) {
                        filter { eq("id", unitId) }
                        select()
                    }
                    .decodeSingle<UnitDto>()
                    .toDomain()

                refreshUnits(subjectId)
                updated
            }
        }
    }

    override suspend fun reorderUnits(
        subjectId: String,
        orderedUnits: List<SubjectUnit>,
    ) {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        reportedCall("unit.reorder", errorReporter) {
            withContext(dispatchers.io) {
                val postgrest = supabaseClient.get().postgrest
                orderedUnits.forEachIndexed { index, unit ->
                    if (unit.position != index) {
                        postgrest.from("units").update(
                            {
                                set("position", index)
                            },
                        ) {
                            filter { eq("id", unit.id) }
                        }
                    }
                }
                refreshUnits(subjectId)
            }
        }
    }

    override suspend fun deleteUnit(unitId: String, subjectId: String) {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        reportedCall("unit.delete", errorReporter) {
            withContext(dispatchers.io) {
                supabaseClient.get().postgrest
                    .from("units")
                    .delete {
                        filter { eq("id", unitId) }
                    }
                refreshUnits(subjectId)
            }
        }
    }
}
