package com.devvardhan.sawal.domain.repository

import com.devvardhan.sawal.domain.model.SubjectUnit
import kotlinx.coroutines.flow.Flow

interface UnitRepository {
    fun observeUnits(subjectId: String): Flow<List<SubjectUnit>>

    suspend fun refreshUnits(subjectId: String)

    suspend fun createUnit(
        subjectId: String,
        name: String,
        position: Int,
    ): SubjectUnit

    suspend fun renameUnit(
        unitId: String,
        subjectId: String,
        name: String,
    ): SubjectUnit

    suspend fun reorderUnits(
        subjectId: String,
        orderedUnits: List<SubjectUnit>,
    )

    suspend fun deleteUnit(
        unitId: String,
        subjectId: String,
    )
}
