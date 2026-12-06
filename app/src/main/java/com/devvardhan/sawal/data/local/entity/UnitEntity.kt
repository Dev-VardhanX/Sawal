package com.devvardhan.sawal.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.devvardhan.sawal.domain.model.SubjectUnit

@Entity(
    tableName = "units",
    indices = [Index(value = ["subject_id"])],
)
data class UnitEntity(
    @PrimaryKey
    val id: String,
    @ColumnInfo(name = "subject_id")
    val subjectId: String,
    val name: String,
    val position: Int,
    @ColumnInfo(name = "updated_at")
    val updatedAt: String,
) {
    fun toDomain(): SubjectUnit = SubjectUnit(
        id = id,
        subjectId = subjectId,
        name = name,
        position = position,
    )
}
