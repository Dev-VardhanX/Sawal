package com.devvardhan.sawal.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.devvardhan.sawal.domain.model.Subject

@Entity(tableName = "subjects")
data class SubjectEntity(
    @PrimaryKey
    val id: String,
    val branch: String,
    val year: Int,
    val semester: Int,
    val name: String,
    @ColumnInfo(name = "created_by")
    val createdBy: String,
    val archived: Boolean,
    @ColumnInfo(name = "updated_at")
    val updatedAt: String,
) {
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
