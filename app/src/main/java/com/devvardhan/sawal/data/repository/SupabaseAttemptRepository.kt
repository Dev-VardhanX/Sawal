package com.devvardhan.sawal.data.repository

import com.devvardhan.sawal.core.di.BackendConfig
import com.devvardhan.sawal.core.di.DispatcherProvider
import com.devvardhan.sawal.data.local.dao.AttemptHistoryDao
import com.devvardhan.sawal.data.remote.dto.AttemptHistoryDto
import com.devvardhan.sawal.data.remote.dto.AttemptReviewDto
import com.devvardhan.sawal.data.remote.dto.AttemptSessionDto
import com.devvardhan.sawal.data.remote.dto.CheckAnswerDto
import com.devvardhan.sawal.data.remote.dto.CheckAnswerRequest
import com.devvardhan.sawal.data.remote.dto.GetAttemptReviewRequest
import com.devvardhan.sawal.data.remote.dto.ListMyAttemptsRequest
import com.devvardhan.sawal.data.remote.dto.SaveAnswerRequest
import com.devvardhan.sawal.data.remote.dto.StartAttemptRequest
import com.devvardhan.sawal.data.remote.dto.SubmitAttemptDto
import com.devvardhan.sawal.data.remote.dto.SubmitAttemptRequest
import com.devvardhan.sawal.domain.model.AttemptHistoryItem
import com.devvardhan.sawal.domain.model.AttemptReview
import com.devvardhan.sawal.domain.model.AttemptSession
import com.devvardhan.sawal.domain.model.CheckAnswerResult
import com.devvardhan.sawal.domain.model.SubmitAttemptResult
import com.devvardhan.sawal.domain.repository.AttemptRepository
import dagger.Lazy
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SupabaseAttemptRepository @Inject constructor(
    private val supabaseClient: Lazy<SupabaseClient>,
    private val historyDao: AttemptHistoryDao,
    private val backendConfig: BackendConfig,
    private val dispatchers: DispatcherProvider,
) : AttemptRepository {

    override fun observeHistory(quizId: String?): Flow<List<AttemptHistoryItem>> {
        val source = if (quizId == null) {
            historyDao.observeAll()
        } else {
            historyDao.observeForQuiz(quizId)
        }
        return source
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(dispatchers.io)
    }

    override suspend fun refreshHistory(quizId: String?) {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        withContext(dispatchers.io) {
            val payload = rpcJson.encodeToJsonElement(
                ListMyAttemptsRequest(quizId = quizId),
            ).jsonObject

            val remote = supabaseClient.get().postgrest
                .rpc(function = "list_my_attempts", parameters = payload)
                .decodeAs<List<AttemptHistoryDto>>()

            val entities = remote.map { it.toEntity() }
            if (quizId == null) {
                historyDao.replaceAll(entities)
            } else {
                historyDao.replaceForQuiz(quizId, entities)
            }
        }
    }

    override suspend fun start(quizId: String): AttemptSession {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return withContext(dispatchers.io) {
            val payload = rpcJson.encodeToJsonElement(
                StartAttemptRequest(quizId = quizId),
            ).jsonObject

            supabaseClient.get().postgrest
                .rpc(function = "start_attempt", parameters = payload)
                .decodeAs<AttemptSessionDto>()
                .toDomain()
        }
    }

    override suspend fun saveAnswer(
        attemptId: String,
        questionId: String,
        selectedOptionIds: List<String>,
    ) {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        withContext(dispatchers.io) {
            val payload = rpcJson.encodeToJsonElement(
                SaveAnswerRequest(
                    attemptId = attemptId,
                    questionId = questionId,
                    selectedOptionIds = selectedOptionIds,
                ),
            ).jsonObject

            supabaseClient.get().postgrest
                .rpc(function = "save_answer", parameters = payload)
        }
    }

    override suspend fun checkAnswer(
        attemptId: String,
        questionId: String,
        optionId: String,
    ): CheckAnswerResult {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return withContext(dispatchers.io) {
            val payload = rpcJson.encodeToJsonElement(
                CheckAnswerRequest(
                    attemptId = attemptId,
                    questionId = questionId,
                    optionId = optionId,
                ),
            ).jsonObject

            supabaseClient.get().postgrest
                .rpc(function = "check_answer", parameters = payload)
                .decodeAs<CheckAnswerDto>()
                .toDomain()
        }
    }

    override suspend fun submit(attemptId: String, forfeit: Boolean): SubmitAttemptResult {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return withContext(dispatchers.io) {
            val payload = rpcJson.encodeToJsonElement(
                SubmitAttemptRequest(attemptId = attemptId, forfeit = forfeit),
            ).jsonObject

            val result = supabaseClient.get().postgrest
                .rpc(function = "submit_attempt", parameters = payload)
                .decodeAs<SubmitAttemptDto>()
                .toDomain()

            runCatching { refreshHistory(quizId = result.quizId) }
            result
        }
    }

    override suspend fun review(attemptId: String): AttemptReview {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return withContext(dispatchers.io) {
            val payload = rpcJson.encodeToJsonElement(
                GetAttemptReviewRequest(attemptId = attemptId),
            ).jsonObject

            supabaseClient.get().postgrest
                .rpc(function = "get_attempt_review", parameters = payload)
                .decodeAs<AttemptReviewDto>()
                .toDomain()
        }
    }

    private companion object {
        val rpcJson = Json { encodeDefaults = true }
    }
}
