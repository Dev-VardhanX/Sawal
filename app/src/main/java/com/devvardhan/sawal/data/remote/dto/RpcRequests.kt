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
