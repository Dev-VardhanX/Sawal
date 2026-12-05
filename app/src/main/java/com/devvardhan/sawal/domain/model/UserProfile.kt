package com.devvardhan.sawal.domain.model

data class UserProfile(
    val id: String,
    val role: UserRole,
    val status: AccountStatus,
    val name: String? = null,
    val email: String? = null,
    val branch: String? = null,
    val year: Int? = null,
    val section: String? = null,
    val collegeRoll: String? = null,
    val department: String? = null,
)
