package com.devvardhan.sawal.data.remote.dto

import com.devvardhan.sawal.domain.model.AccountStatus
import com.devvardhan.sawal.domain.model.UserProfile
import com.devvardhan.sawal.domain.model.UserRole
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ProfileDto(
    val id: String,
    val role: UserRole,
    val status: AccountStatus,
    val name: String? = null,
    val email: String? = null,
    val branch: String? = null,
    val year: Int? = null,
    val section: String? = null,
    @SerialName("college_roll")
    val collegeRoll: String? = null,
    val department: String? = null,
) {
    fun toDomain(): UserProfile = UserProfile(
        id = id,
        role = role,
        status = status,
        name = name,
        email = email,
        branch = branch,
        year = year,
        section = section,
        collegeRoll = collegeRoll,
        department = department,
    )
}
