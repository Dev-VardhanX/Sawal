package com.devvardhan.sawal.fake

import com.devvardhan.sawal.domain.model.SubjectUnit
import com.devvardhan.sawal.domain.repository.UnitRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeUnitRepository : UnitRepository {
    val unitsFlow = MutableStateFlow<List<SubjectUnit>>(emptyList())

    var refreshError: Throwable? = null
    var createError: Throwable? = null
    var renameError: Throwable? = null
    var reorderError: Throwable? = null
    var deleteError: Throwable? = null
    private var nextId = 1

    override fun observeUnits(subjectId: String): Flow<List<SubjectUnit>> =
        unitsFlow.map { list ->
            list.filter { it.subjectId == subjectId }.sortedBy { it.position }
        }

    override suspend fun refreshUnits(subjectId: String) {
        refreshError?.let { throw it }
    }

    override suspend fun createUnit(subjectId: String, name: String, position: Int): SubjectUnit {
        createError?.let { throw it }
        val unit = SubjectUnit(
            id = "unit-${nextId++}",
            subjectId = subjectId,
            name = name.trim(),
            position = position,
        )
        unitsFlow.value = unitsFlow.value + unit
        return unit
    }

    override suspend fun renameUnit(unitId: String, subjectId: String, name: String): SubjectUnit {
        renameError?.let { throw it }
        var updated: SubjectUnit? = null
        unitsFlow.value = unitsFlow.value.map { unit ->
            if (unit.id == unitId) {
                unit.copy(name = name.trim()).also { updated = it }
            } else {
                unit
            }
        }
        return updated ?: error("Unit not found")
    }

    override suspend fun reorderUnits(subjectId: String, orderedUnits: List<SubjectUnit>) {
        reorderError?.let { throw it }
        val positions = orderedUnits.mapIndexed { idx, unit -> unit.id to idx }.toMap()
        unitsFlow.value = unitsFlow.value.map { unit ->
            val newPos = positions[unit.id]
            if (newPos != null) unit.copy(position = newPos) else unit
        }
    }

    override suspend fun deleteUnit(unitId: String, subjectId: String) {
        deleteError?.let { throw it }
        unitsFlow.value = unitsFlow.value.filterNot { it.id == unitId }
    }
}
