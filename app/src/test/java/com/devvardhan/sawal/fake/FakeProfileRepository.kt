package com.devvardhan.sawal.fake

import com.devvardhan.sawal.domain.model.AccountStatus
import com.devvardhan.sawal.domain.model.UserProfile
import com.devvardhan.sawal.domain.model.UserRole
import com.devvardhan.sawal.domain.repository.ProfileRepository
import kotlinx.coroutines.flow.MutableStateFlow

class FakeProfileRepository : ProfileRepository {
    override val currentProfile = MutableStateFlow<UserProfile?>(null)

    var completeProfileError: Throwable? = null
    var requestFacultyError: Throwable? = null
    var listPendingError: Throwable? = null
    var reviewFacultyError: Throwable? = null

    var lastCompleteArgs: List<Any>? = null
    var lastFacultyArgs: Pair<String, String?>? = null
    var pendingFacultyList: MutableList<UserProfile> = mutableListOf()

    override suspend fun fetchMyProfile(userId: String): UserProfile {
        val profile = currentProfile.value ?: UserProfile(
            id = userId,
            role = UserRole.STUDENT,
            status = AccountStatus.INCOMPLETE,
        )
        currentProfile.value = profile
        return profile
    }

    override suspend fun completeProfile(
        name: String,
        branch: String,
        year: Int,
        section: String,
        collegeRoll: String,
    ): UserProfile {
        lastCompleteArgs = listOf(name, branch, year, section, collegeRoll)
        completeProfileError?.let { throw it }
        val updated = UserProfile(
            id = "user-1",
            role = UserRole.STUDENT,
            status = AccountStatus.ACTIVE,
            name = name,
            branch = branch,
            year = year,
            section = section,
            collegeRoll = collegeRoll,
        )
        currentProfile.value = updated
        return updated
    }

    override suspend fun requestFaculty(name: String, department: String?): UserProfile {
        lastFacultyArgs = name to department
        requestFacultyError?.let { throw it }
        val updated = UserProfile(
            id = "user-1",
            role = UserRole.FACULTY,
            status = AccountStatus.PENDING,
            name = name,
            department = department,
        )
        currentProfile.value = updated
        return updated
    }

    override suspend fun listPendingFaculty(): List<UserProfile> {
        listPendingError?.let { throw it }
        return pendingFacultyList.toList()
    }

    override suspend fun reviewFaculty(userId: String, approve: Boolean): UserProfile {
        reviewFacultyError?.let { throw it }
        val index = pendingFacultyList.indexOfFirst { it.id == userId }
        val existing = if (index >= 0) pendingFacultyList.removeAt(index) else UserProfile(
            id = userId,
            role = UserRole.FACULTY,
            status = AccountStatus.PENDING,
        )
        return existing.copy(status = if (approve) AccountStatus.ACTIVE else AccountStatus.REJECTED)
    }

    override fun clearCachedProfile() {
        currentProfile.value = null
    }
}
