package com.devvardhan.sawal.domain.repository

import com.devvardhan.sawal.domain.model.UserProfile
import kotlinx.coroutines.flow.StateFlow

interface ProfileRepository {
    val currentProfile: StateFlow<UserProfile?>

    suspend fun fetchMyProfile(userId: String): UserProfile

    suspend fun completeProfile(
        name: String,
        branch: String,
        year: Int,
        section: String,
        collegeRoll: String,
    ): UserProfile

    suspend fun requestFaculty(
        name: String,
        department: String?,
    ): UserProfile

    suspend fun listPendingFaculty(): List<UserProfile>

    suspend fun reviewFaculty(
        userId: String,
        approve: Boolean,
    ): UserProfile

    fun clearCachedProfile()
}
