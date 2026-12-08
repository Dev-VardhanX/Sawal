package com.devvardhan.sawal.data.repository

import com.devvardhan.sawal.core.di.BackendConfig
import com.devvardhan.sawal.core.di.DispatcherProvider
import com.devvardhan.sawal.core.error.ErrorReporter
import com.devvardhan.sawal.core.error.NoOpErrorReporter
import com.devvardhan.sawal.core.error.ServerErrorException
import com.devvardhan.sawal.core.error.reportedCall
import com.devvardhan.sawal.data.local.dao.QuizDao
import com.devvardhan.sawal.data.remote.dto.AttemptIdOnlyDto
import com.devvardhan.sawal.data.remote.dto.AttemptQuizIdOnlyDto
import com.devvardhan.sawal.data.remote.dto.CreateQuizRequest
import com.devvardhan.sawal.data.remote.dto.DeleteQuizRequest
import com.devvardhan.sawal.data.remote.dto.QuizDto
import com.devvardhan.sawal.data.remote.dto.QuizRpcDto
import com.devvardhan.sawal.data.remote.dto.SetQuizStatusRequest
import com.devvardhan.sawal.data.remote.dto.UpdateQuizRequest
import com.devvardhan.sawal.domain.model.QuizEditDetail
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.QuizStatus
import com.devvardhan.sawal.domain.model.QuizSummary
import com.devvardhan.sawal.domain.model.SaveQuizParams
import com.devvardhan.sawal.domain.repository.QuizRepository
import com.devvardhan.sawal.domain.util.QuizRules
import dagger.Lazy
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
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
class SupabaseQuizRepository @Inject constructor(
    private val supabaseClient: Lazy<SupabaseClient>,
    private val quizDao: QuizDao,
    private val backendConfig: BackendConfig,
    private val dispatchers: DispatcherProvider,
    private val errorReporter: ErrorReporter = NoOpErrorReporter,
) : QuizRepository {

    override fun observeQuizzes(subjectId: String): Flow<List<QuizSummary>> =
        quizDao.observeQuizzesForSubject(subjectId)
            .map { list -> list.map { it.toDomain() } }
            .flowOn(dispatchers.io)

    override fun observePublishedLiveQuizzes(): Flow<List<QuizSummary>> =
        quizDao.observeAllPublishedLive()
            .map { list -> list.map { it.toDomain() } }
            .flowOn(dispatchers.io)

    override fun observeAllQuizzes(): Flow<List<QuizSummary>> =
        quizDao.observeAllQuizzes()
            .map { list -> list.map { it.toDomain() } }
            .flowOn(dispatchers.io)

    override fun observeQuiz(quizId: String): Flow<QuizSummary?> =
        quizDao.observeQuizById(quizId)
            .map { it?.toDomain() }
            .flowOn(dispatchers.io)

    override suspend fun refreshQuizzes(subjectId: String) {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        reportedCall("quiz.refresh", errorReporter) {
            withContext(dispatchers.io) {
                val remote = supabaseClient.get().postgrest
                    .from("quizzes")
                    .select(columns = QUIZ_LIST_COLUMNS) {
                        filter { eq("subject_id", subjectId) }
                        order("updated_at", Order.DESCENDING)
                    }
                    .decodeList<QuizDto>()
                val quizIdsWithAttempts: Set<String> = if (remote.isEmpty()) {
                    emptySet()
                } else {
                    val ids = remote.map { it.id }
                    runCatching {
                        supabaseClient.get().postgrest
                            .from("quiz_attempts")
                            .select(columns = Columns.list("quiz_id")) {
                                filter { isIn("quiz_id", ids) }
                            }
                            .decodeList<AttemptQuizIdOnlyDto>()
                            .map { it.quizId }
                            .toSet()
                    }.getOrDefault(emptySet())
                }
                quizDao.replaceForSubject(
                    subjectId,
                    remote.map { dto -> dto.toEntity(hasAttempts = dto.id in quizIdsWithAttempts) },
                )
            }
        }
    }

    override suspend fun refreshPublishedLiveQuizzes() {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        reportedCall("quiz.refreshPublishedLive", errorReporter) {
            withContext(dispatchers.io) {
                val remote = supabaseClient.get().postgrest
                    .from("quizzes")
                    .select(columns = QUIZ_LIST_COLUMNS) {
                        filter {
                            eq("kind", QuizKind.LIVE.wireValue)
                            eq("status", QuizStatus.PUBLISHED.wireValue)
                        }
                        order("starts_at", Order.ASCENDING)
                    }
                    .decodeList<QuizDto>()
                quizDao.replacePublishedLive(remote.map { it.toEntity() })
            }
        }
    }

    override suspend fun refreshAllQuizzes() {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        reportedCall("quiz.refreshAll", errorReporter) {
            withContext(dispatchers.io) {
                val remote = supabaseClient.get().postgrest
                    .from("quizzes")
                    .select(columns = QUIZ_LIST_COLUMNS) {
                        order("updated_at", Order.DESCENDING)
                    }
                    .decodeList<QuizDto>()
                val quizIdsWithAttempts: Set<String> = if (remote.isEmpty()) {
                    emptySet()
                } else {
                    val ids = remote.map { it.id }
                    runCatching {
                        supabaseClient.get().postgrest
                            .from("quiz_attempts")
                            .select(columns = Columns.list("quiz_id")) {
                                filter { isIn("quiz_id", ids) }
                            }
                            .decodeList<AttemptQuizIdOnlyDto>()
                            .map { it.quizId }
                            .toSet()
                    }.getOrDefault(emptySet())
                }
                quizDao.replaceAll(
                    remote.map { dto -> dto.toEntity(hasAttempts = dto.id in quizIdsWithAttempts) },
                )
            }
        }
    }

    override suspend fun getQuizForEdit(quizId: String): QuizEditDetail {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return reportedCall("quiz.getForEdit", errorReporter) {
            withContext(dispatchers.io) {
                val postgrest = supabaseClient.get().postgrest
                val dto = postgrest
                    .from("quizzes")
                    .select(columns = QUIZ_EDIT_COLUMNS) {
                        filter { eq("id", quizId) }
                    }
                    .decodeSingleOrNull<QuizDto>()
                    ?: throw ServerErrorException(statusCode = 404, message = "Quiz not found")

                val hasAttempts = postgrest
                    .from("quiz_attempts")
                    .select(columns = Columns.list("id")) {
                        filter { eq("quiz_id", quizId) }
                        limit(1)
                    }
                    .decodeList<AttemptIdOnlyDto>()
                    .isNotEmpty()

                QuizEditDetail(
                    quiz = dto.toDomain(),
                    questionIds = dto.links
                        .sortedBy { it.position }
                        .map { it.questionId },
                    hasAttempts = hasAttempts,
                )
            }
        }
    }

    override suspend fun createQuiz(params: SaveQuizParams): QuizEditDetail {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return reportedCall("quiz.create", errorReporter) {
            withContext(dispatchers.io) {
                val isLive = params.kind == QuizKind.LIVE
                val payload = rpcJson.encodeToJsonElement(
                    CreateQuizRequest(
                        title = QuizRules.normalizeTitle(params.title),
                        subjectId = params.subjectId,
                        unitId = params.unitId,
                        shuffleQuestions = params.shuffleQuestions,
                        shuffleOptions = params.shuffleOptions,
                        maxAttempts = if (isLive) null else params.maxAttempts,
                        questionIds = params.questionIds,
                        kind = params.kind.wireValue,
                        startsAt = if (isLive) params.startsAt else null,
                        endsAt = if (isLive) params.endsAt else null,
                        totalTimeSec = if (isLive) params.totalTimeSec else null,
                        defaultTimePerQuestionSec = if (isLive) params.defaultTimePerQuestionSec else null,
                        maxViolations = if (isLive) params.maxViolations else null,
                        graceMinutes = if (isLive) params.graceMinutes else null,
                        leaderboardVisibility = if (isLive) params.leaderboardVisibility?.wireValue else null,
                    ),
                ).jsonObject

                val detail = supabaseClient.get().postgrest
                    .rpc(function = "create_quiz", parameters = payload)
                    .decodeAs<QuizRpcDto>()
                    .toDomain()

                refreshQuizzes(params.subjectId)
                detail
            }
        }
    }

    override suspend fun updateQuiz(quizId: String, params: SaveQuizParams): QuizEditDetail {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return reportedCall("quiz.update", errorReporter) {
            withContext(dispatchers.io) {
                val isLive = params.kind == QuizKind.LIVE
                val payload = rpcJson.encodeToJsonElement(
                    UpdateQuizRequest(
                        quizId = quizId,
                        title = QuizRules.normalizeTitle(params.title),
                        subjectId = params.subjectId,
                        unitId = params.unitId,
                        shuffleQuestions = params.shuffleQuestions,
                        shuffleOptions = params.shuffleOptions,
                        maxAttempts = if (isLive) null else params.maxAttempts,
                        questionIds = params.questionIds,
                        kind = params.kind.wireValue,
                        startsAt = if (isLive) params.startsAt else null,
                        endsAt = if (isLive) params.endsAt else null,
                        totalTimeSec = if (isLive) params.totalTimeSec else null,
                        defaultTimePerQuestionSec = if (isLive) params.defaultTimePerQuestionSec else null,
                        maxViolations = if (isLive) params.maxViolations else null,
                        graceMinutes = if (isLive) params.graceMinutes else null,
                        leaderboardVisibility = if (isLive) params.leaderboardVisibility?.wireValue else null,
                    ),
                ).jsonObject

                val detail = supabaseClient.get().postgrest
                    .rpc(function = "update_quiz", parameters = payload)
                    .decodeAs<QuizRpcDto>()
                    .toDomain()

                refreshQuizzes(params.subjectId)
                detail
            }
        }
    }

    override suspend fun setQuizStatus(quizId: String, subjectId: String, status: QuizStatus) {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        reportedCall("quiz.setStatus", errorReporter) {
            withContext(dispatchers.io) {
                val payload = rpcJson.encodeToJsonElement(
                    SetQuizStatusRequest(
                        quizId = quizId,
                        status = status.wireValue,
                    ),
                ).jsonObject

                supabaseClient.get().postgrest
                    .rpc(function = "set_quiz_status", parameters = payload)

                refreshQuizzes(subjectId)
            }
        }
    }

    override suspend fun deleteQuiz(quizId: String, subjectId: String) {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        reportedCall("quiz.delete", errorReporter) {
            withContext(dispatchers.io) {
                val payload = rpcJson.encodeToJsonElement(
                    DeleteQuizRequest(quizId = quizId),
                ).jsonObject

                supabaseClient.get().postgrest
                    .rpc(function = "delete_quiz", parameters = payload)

                refreshQuizzes(subjectId)
            }
        }
    }

    private companion object {
        val rpcJson = Json { encodeDefaults = true }
        val QUIZ_LIST_COLUMNS = Columns.raw(
            "id, title, subject_id, unit_id, kind, shuffle_questions, shuffle_options, max_attempts, status, created_by, updated_at, starts_at, ends_at, total_time_sec, default_time_per_question_sec, max_violations, grace_minutes, leaderboard_visibility, quiz_quiz_questions(question_id)",
        )
        val QUIZ_EDIT_COLUMNS = Columns.raw(
            "id, title, subject_id, unit_id, kind, shuffle_questions, shuffle_options, max_attempts, status, created_by, updated_at, starts_at, ends_at, total_time_sec, default_time_per_question_sec, max_violations, grace_minutes, leaderboard_visibility, quiz_quiz_questions(question_id, position)",
        )
    }
}
