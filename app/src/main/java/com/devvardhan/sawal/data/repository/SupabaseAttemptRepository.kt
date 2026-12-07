package com.devvardhan.sawal.data.repository

import com.devvardhan.sawal.core.di.BackendConfig
import com.devvardhan.sawal.core.di.DispatcherProvider
import com.devvardhan.sawal.core.error.ErrorReporter
import com.devvardhan.sawal.core.error.NoOpErrorReporter
import com.devvardhan.sawal.core.error.reportedCall
import com.devvardhan.sawal.core.time.ServerClock
import com.devvardhan.sawal.data.local.dao.AttemptHistoryDao
import com.devvardhan.sawal.data.remote.dto.AttemptHistoryDto
import com.devvardhan.sawal.data.remote.dto.AttemptReviewDto
import com.devvardhan.sawal.data.remote.dto.AttemptSessionDto
import com.devvardhan.sawal.data.remote.dto.CheckAnswerDto
import com.devvardhan.sawal.data.remote.dto.CheckAnswerRequest
import com.devvardhan.sawal.data.remote.dto.GetAttemptReviewRequest
import com.devvardhan.sawal.data.remote.dto.GetLeaderboardRequest
import com.devvardhan.sawal.data.remote.dto.GetQuizResultsRequest
import com.devvardhan.sawal.data.remote.dto.LeaderboardEntryDto
import com.devvardhan.sawal.data.remote.dto.ListMyAttemptsRequest
import com.devvardhan.sawal.data.remote.dto.LogViolationDto
import com.devvardhan.sawal.data.remote.dto.LogViolationRequest
import com.devvardhan.sawal.data.remote.dto.QuestionStatDto
import com.devvardhan.sawal.data.remote.dto.QuizResultRowDto
import com.devvardhan.sawal.data.remote.dto.QuizResultsSummaryDto
import com.devvardhan.sawal.data.remote.dto.SaveAnswerRequest
import com.devvardhan.sawal.data.remote.dto.ShowQuestionDto
import com.devvardhan.sawal.data.remote.dto.ShowQuestionRequest
import com.devvardhan.sawal.data.remote.dto.StartAttemptRequest
import com.devvardhan.sawal.data.remote.dto.SubmitAttemptDto
import com.devvardhan.sawal.data.remote.dto.SubmitAttemptRequest
import com.devvardhan.sawal.domain.model.AttemptHistoryItem
import com.devvardhan.sawal.domain.model.AttemptReview
import com.devvardhan.sawal.domain.model.AttemptSession
import com.devvardhan.sawal.domain.model.CheckAnswerResult
import com.devvardhan.sawal.domain.model.LeaderboardEntry
import com.devvardhan.sawal.domain.model.LogViolationResult
import com.devvardhan.sawal.domain.model.QuizResultsAnalytics
import com.devvardhan.sawal.domain.model.ShowQuestionResult
import com.devvardhan.sawal.domain.model.SubmitAttemptResult
import com.devvardhan.sawal.domain.repository.AttemptRepository
import dagger.Lazy
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
    private val serverClock: ServerClock,
    private val backendConfig: BackendConfig,
    private val dispatchers: DispatcherProvider,
    private val errorReporter: ErrorReporter = NoOpErrorReporter,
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
        reportedCall("attempt.refreshHistory", errorReporter) {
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
    }

    override suspend fun getServerTime(): String {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return reportedCall("attempt.getServerTime", errorReporter) {
            withContext(dispatchers.io) {
                val iso = supabaseClient.get().postgrest
                    .rpc(function = "get_server_time")
                    .decodeAs<String>()
                serverClock.updateFromServerIso(iso)
                iso
            }
        }
    }

    override suspend fun start(quizId: String): AttemptSession {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return reportedCall("attempt.start", errorReporter) {
            withContext(dispatchers.io) {
                val payload = rpcJson.encodeToJsonElement(
                    StartAttemptRequest(quizId = quizId),
                ).jsonObject

                val session = supabaseClient.get().postgrest
                    .rpc(function = "start_attempt", parameters = payload)
                    .decodeAs<AttemptSessionDto>()
                    .toDomain()
                serverClock.updateFromServerIso(session.attempt.serverNow)
                session
            }
        }
    }

    override suspend fun showQuestion(attemptId: String, position: Int): ShowQuestionResult {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return reportedCall("attempt.showQuestion", errorReporter) {
            withContext(dispatchers.io) {
                val payload = rpcJson.encodeToJsonElement(
                    ShowQuestionRequest(attemptId = attemptId, position = position),
                ).jsonObject

                val result = supabaseClient.get().postgrest
                    .rpc(function = "show_question", parameters = payload)
                    .decodeAs<ShowQuestionDto>()
                    .toDomain()
                serverClock.updateFromServerIso(result.serverNow)
                result
            }
        }
    }

    override suspend fun saveAnswer(
        attemptId: String,
        questionId: String,
        selectedOptionIds: List<String>,
    ) {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        reportedCall("attempt.saveAnswer", errorReporter) {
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
    }

    override suspend fun logViolation(attemptId: String): LogViolationResult {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return reportedCall("attempt.logViolation", errorReporter) {
            withContext(dispatchers.io) {
                val payload = rpcJson.encodeToJsonElement(
                    LogViolationRequest(attemptId = attemptId),
                ).jsonObject

                supabaseClient.get().postgrest
                    .rpc(function = "log_violation", parameters = payload)
                    .decodeAs<LogViolationDto>()
                    .toDomain()
            }
        }
    }

    override suspend fun checkAnswer(
        attemptId: String,
        questionId: String,
        optionId: String,
    ): CheckAnswerResult {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return reportedCall("attempt.checkAnswer", errorReporter) {
            withContext(dispatchers.io) {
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
    }

    override suspend fun submit(attemptId: String, forfeit: Boolean): SubmitAttemptResult {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return reportedCall("attempt.submit", errorReporter) {
            withContext(dispatchers.io) {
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
    }

    override suspend fun review(attemptId: String): AttemptReview {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return reportedCall("attempt.review", errorReporter) {
            withContext(dispatchers.io) {
                val payload = rpcJson.encodeToJsonElement(
                    GetAttemptReviewRequest(attemptId = attemptId),
                ).jsonObject

                supabaseClient.get().postgrest
                    .rpc(function = "get_attempt_review", parameters = payload)
                    .decodeAs<AttemptReviewDto>()
                    .toDomain()
            }
        }
    }

    override suspend fun getLeaderboard(quizId: String): List<LeaderboardEntry> {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return reportedCall("attempt.getLeaderboard", errorReporter) {
            withContext(dispatchers.io) {
                val payload = rpcJson.encodeToJsonElement(
                    GetLeaderboardRequest(quizId = quizId),
                ).jsonObject

                supabaseClient.get().postgrest
                    .rpc(function = "get_leaderboard", parameters = payload)
                    .decodeList<LeaderboardEntryDto>()
                    .map { it.toDomain() }
            }
        }
    }

    override suspend fun getQuizResultsAnalytics(quizId: String): QuizResultsAnalytics {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return reportedCall("attempt.getQuizResultsAnalytics", errorReporter) {
            withContext(dispatchers.io) {
                coroutineScope {
                    val payload = rpcJson.encodeToJsonElement(
                        GetQuizResultsRequest(quizId = quizId),
                    ).jsonObject
                    val postgrest = supabaseClient.get().postgrest

                    val summaryDeferred = async {
                        postgrest.rpc(function = "get_quiz_summary", parameters = payload)
                            .decodeAs<QuizResultsSummaryDto>()
                            .toDomain()
                    }
                    val rowsDeferred = async {
                        postgrest.rpc(function = "get_quiz_results", parameters = payload)
                            .decodeList<QuizResultRowDto>()
                            .map { it.toDomain() }
                    }
                    val statsDeferred = async {
                        postgrest.rpc(function = "get_question_stats", parameters = payload)
                            .decodeAs<List<QuestionStatDto>>()
                            .map { it.toDomain() }
                    }

                    QuizResultsAnalytics(
                        summary = summaryDeferred.await(),
                        attempts = rowsDeferred.await(),
                        questionStats = statsDeferred.await(),
                    )
                }
            }
        }
    }

    private companion object {
        val rpcJson = Json { encodeDefaults = true }
    }
}
