package com.devvardhan.sawal.data.repository

import com.devvardhan.sawal.core.di.BackendConfig
import com.devvardhan.sawal.core.di.DispatcherProvider
import com.devvardhan.sawal.core.error.ServerErrorException
import com.devvardhan.sawal.data.local.dao.QuizDao
import com.devvardhan.sawal.data.remote.dto.AttemptIdOnlyDto
import com.devvardhan.sawal.data.remote.dto.CreateQuizRequest
import com.devvardhan.sawal.data.remote.dto.DeleteQuizRequest
import com.devvardhan.sawal.data.remote.dto.QuizDto
import com.devvardhan.sawal.data.remote.dto.QuizRpcDto
import com.devvardhan.sawal.data.remote.dto.SetQuizStatusRequest
import com.devvardhan.sawal.data.remote.dto.UpdateQuizRequest
import com.devvardhan.sawal.domain.model.QuizEditDetail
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
) : QuizRepository {

    override fun observeQuizzes(subjectId: String): Flow<List<QuizSummary>> =
        quizDao.observeQuizzesForSubject(subjectId)
            .map { list -> list.map { it.toDomain() } }
            .flowOn(dispatchers.io)

    override fun observeQuiz(quizId: String): Flow<QuizSummary?> =
        quizDao.observeQuizById(quizId)
            .map { it?.toDomain() }
            .flowOn(dispatchers.io)

    override suspend fun refreshQuizzes(subjectId: String) {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        withContext(dispatchers.io) {
            val remote = supabaseClient.get().postgrest
                .from("quizzes")
                .select(columns = QUIZ_LIST_COLUMNS) {
                    filter { eq("subject_id", subjectId) }
                    order("updated_at", Order.DESCENDING)
                }
                .decodeList<QuizDto>()
            quizDao.replaceForSubject(subjectId, remote.map { it.toEntity() })
        }
    }

    override suspend fun getQuizForEdit(quizId: String): QuizEditDetail {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return withContext(dispatchers.io) {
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

    override suspend fun createQuiz(params: SaveQuizParams): QuizEditDetail {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return withContext(dispatchers.io) {
            val payload = rpcJson.encodeToJsonElement(
                CreateQuizRequest(
                    title = QuizRules.normalizeTitle(params.title),
                    subjectId = params.subjectId,
                    unitId = params.unitId,
                    shuffleQuestions = params.shuffleQuestions,
                    shuffleOptions = params.shuffleOptions,
                    maxAttempts = params.maxAttempts,
                    questionIds = params.questionIds,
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

    override suspend fun updateQuiz(quizId: String, params: SaveQuizParams): QuizEditDetail {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return withContext(dispatchers.io) {
            val payload = rpcJson.encodeToJsonElement(
                UpdateQuizRequest(
                    quizId = quizId,
                    title = QuizRules.normalizeTitle(params.title),
                    subjectId = params.subjectId,
                    unitId = params.unitId,
                    shuffleQuestions = params.shuffleQuestions,
                    shuffleOptions = params.shuffleOptions,
                    maxAttempts = params.maxAttempts,
                    questionIds = params.questionIds,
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

    override suspend fun setQuizStatus(quizId: String, subjectId: String, status: QuizStatus) {
        check(backendConfig.isConfigured) { "Backend is not configured" }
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

    override suspend fun deleteQuiz(quizId: String, subjectId: String) {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        withContext(dispatchers.io) {
            val payload = rpcJson.encodeToJsonElement(
                DeleteQuizRequest(quizId = quizId),
            ).jsonObject

            supabaseClient.get().postgrest
                .rpc(function = "delete_quiz", parameters = payload)

            refreshQuizzes(subjectId)
        }
    }

    private companion object {
        val rpcJson = Json { encodeDefaults = true }
        val QUIZ_LIST_COLUMNS = Columns.raw(
            "id, title, subject_id, unit_id, kind, shuffle_questions, shuffle_options, max_attempts, status, created_by, updated_at, quiz_quiz_questions(question_id)",
        )
        val QUIZ_EDIT_COLUMNS = Columns.raw(
            "id, title, subject_id, unit_id, kind, shuffle_questions, shuffle_options, max_attempts, status, created_by, updated_at, quiz_quiz_questions(question_id, position)",
        )
    }
}
