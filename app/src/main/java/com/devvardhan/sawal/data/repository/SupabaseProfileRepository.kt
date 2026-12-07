package com.devvardhan.sawal.data.repository

import com.devvardhan.sawal.core.di.BackendConfig
import com.devvardhan.sawal.core.di.DispatcherProvider
import com.devvardhan.sawal.core.error.ErrorReporter
import com.devvardhan.sawal.core.error.NoOpErrorReporter
import com.devvardhan.sawal.core.error.reportedCall
import com.devvardhan.sawal.data.remote.dto.CompleteProfileRequest
import com.devvardhan.sawal.data.remote.dto.ProfileDto
import com.devvardhan.sawal.data.remote.dto.RequestFacultyRequest
import com.devvardhan.sawal.data.remote.dto.ReviewFacultyRequest
import com.devvardhan.sawal.domain.model.UserProfile
import com.devvardhan.sawal.domain.repository.ProfileRepository
import dagger.Lazy
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SupabaseProfileRepository @Inject constructor(
    private val supabaseClient: Lazy<SupabaseClient>,
    private val backendConfig: BackendConfig,
    private val dispatchers: DispatcherProvider,
    private val errorReporter: ErrorReporter = NoOpErrorReporter,
) : ProfileRepository {

    private val _currentProfile = MutableStateFlow<UserProfile?>(null)
    override val currentProfile: StateFlow<UserProfile?> = _currentProfile.asStateFlow()

    override suspend fun fetchMyProfile(userId: String): UserProfile {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return reportedCall("profile.fetchMyProfile", errorReporter) {
            withContext(dispatchers.io) {
                val profile = supabaseClient.get().postgrest
                    .from("profiles")
                    .select {
                        filter { eq("id", userId) }
                    }
                    .decodeSingle<ProfileDto>()
                    .toDomain()
                _currentProfile.value = profile
                profile
            }
        }
    }

    override suspend fun completeProfile(
        name: String,
        branch: String,
        year: Int,
        section: String,
        collegeRoll: String,
    ): UserProfile {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return reportedCall("profile.completeProfile", errorReporter) {
            withContext(dispatchers.io) {
                val params = rpcJson.encodeToJsonElement(
                    CompleteProfileRequest(
                        name = name.trim(),
                        branch = branch.trim(),
                        year = year,
                        section = section.trim(),
                        collegeRoll = collegeRoll.trim(),
                    ),
                ).jsonObject
                val profile = supabaseClient.get().postgrest
                    .rpc(
                        function = "complete_profile",
                        parameters = params,
                    )
                    .decodeAs<ProfileDto>()
                    .toDomain()
                _currentProfile.value = profile
                profile
            }
        }
    }

    override suspend fun requestFaculty(
        name: String,
        department: String?,
    ): UserProfile {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return reportedCall("profile.requestFaculty", errorReporter) {
            withContext(dispatchers.io) {
                val normalizedDepartment = department?.trim()?.takeIf { it.isNotEmpty() }
                val params = rpcJson.encodeToJsonElement(
                    RequestFacultyRequest(
                        name = name.trim(),
                        department = normalizedDepartment,
                    ),
                ).jsonObject
                val profile = supabaseClient.get().postgrest
                    .rpc(
                        function = "request_faculty",
                        parameters = params,
                    )
                    .decodeAs<ProfileDto>()
                    .toDomain()
                _currentProfile.value = profile
                profile
            }
        }
    }

    override suspend fun listPendingFaculty(): List<UserProfile> {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return reportedCall("profile.listPendingFaculty", errorReporter) {
            withContext(dispatchers.io) {
                supabaseClient.get().postgrest
                    .from("profiles")
                    .select {
                        filter {
                            eq("role", "faculty")
                            eq("status", "pending")
                        }
                        order("created_at", Order.ASCENDING)
                    }
                    .decodeList<ProfileDto>()
                    .map { it.toDomain() }
            }
        }
    }

    override suspend fun reviewFaculty(
        userId: String,
        approve: Boolean,
    ): UserProfile {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return reportedCall("profile.reviewFaculty", errorReporter) {
            withContext(dispatchers.io) {
                val params = rpcJson.encodeToJsonElement(
                    ReviewFacultyRequest(
                        userId = userId,
                        approve = approve,
                    ),
                ).jsonObject
                supabaseClient.get().postgrest
                    .rpc(
                        function = "review_faculty",
                        parameters = params,
                    )
                    .decodeAs<ProfileDto>()
                    .toDomain()
            }
        }
    }

    override fun clearCachedProfile() {
        _currentProfile.value = null
    }

    private companion object {
        val rpcJson = Json { encodeDefaults = true }
    }
}
