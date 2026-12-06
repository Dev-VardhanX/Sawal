package com.devvardhan.sawal.data.remote.dto

import com.devvardhan.sawal.data.local.entity.SubjectEntity
import com.devvardhan.sawal.domain.model.Subject
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SubjectDto(
    val id: String,
    val branch: String,
    val year: Int,
    val semester: Int,
    val name: String,
    @SerialName("created_by")
    val createdBy: String,
    val archived: Boolean = false,
    @SerialName("updated_at")
    val updatedAt: String = "",
) {
    fun toEntity(): SubjectEntity = SubjectEntity(
        id = id,
        branch = branch,
        year = year,
        semester = semester,
        name = name,
        createdBy = createdBy,
        archived = archived,
        updatedAt = updatedAt,
    )

    fun toDomain(): Subject = Subject(
        id = id,
        branch = branch,
        year = year,
        semester = semester,
        name = name,
        createdBy = createdBy,
        archived = archived,
    )
}
