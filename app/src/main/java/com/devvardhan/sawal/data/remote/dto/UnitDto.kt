package com.devvardhan.sawal.data.remote.dto

import com.devvardhan.sawal.data.local.entity.UnitEntity
import com.devvardhan.sawal.domain.model.SubjectUnit
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class UnitDto(
    val id: String,
    @SerialName("subject_id")
    val subjectId: String,
    val name: String,
    val position: Int,
    @SerialName("updated_at")
    val updatedAt: String = "",
) {
    fun toEntity(): UnitEntity = UnitEntity(
        id = id,
        subjectId = subjectId,
        name = name,
        position = position,
        updatedAt = updatedAt,
    )

    fun toDomain(): SubjectUnit = SubjectUnit(
        id = id,
        subjectId = subjectId,
        name = name,
        position = position,
    )
}
