package com.devvardhan.sawal.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class CompleteProfileRequest(
    val name: String,
    val branch: String,
    val year: Int,
    val section: String,
    @SerialName("college_roll")
    val collegeRoll: String,
)

@Serializable
data class RequestFacultyRequest(
    val name: String,
    val department: String? = null,
)

@Serializable
data class ReviewFacultyRequest(
    @SerialName("user_id")
    val userId: String,
    val approve: Boolean,
)

@Serializable
data class CreateSubjectRequest(
    val branch: String,
    val year: Int,
    val semester: Int,
    val name: String,
    @SerialName("created_by")
    val createdBy: String,
)

@Serializable
data class CreateUnitRequest(
    @SerialName("subject_id")
    val subjectId: String,
    val name: String,
    val position: Int,
)

@Serializable
data class MergeSubjectsRequest(
    @SerialName("source_id")
    val sourceId: String,
    @SerialName("target_id")
    val targetId: String,
)
