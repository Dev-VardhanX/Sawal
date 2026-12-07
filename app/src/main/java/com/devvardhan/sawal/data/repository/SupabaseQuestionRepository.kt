package com.devvardhan.sawal.data.repository

import com.devvardhan.sawal.core.di.BackendConfig
import com.devvardhan.sawal.core.di.DispatcherProvider
import com.devvardhan.sawal.core.error.ErrorReporter
import com.devvardhan.sawal.core.error.NoOpErrorReporter
import com.devvardhan.sawal.core.error.ServerErrorException
import com.devvardhan.sawal.core.error.reportedCall
import com.devvardhan.sawal.data.remote.dto.CreateQuestionRequest
import com.devvardhan.sawal.data.remote.dto.QuestionAnswerKeyDto
import com.devvardhan.sawal.data.remote.dto.QuestionDto
import com.devvardhan.sawal.data.remote.dto.QuestionOptionInputDto
import com.devvardhan.sawal.data.remote.dto.QuestionWithKeyRpcDto
import com.devvardhan.sawal.data.remote.dto.RemoveQuestionRequest
import com.devvardhan.sawal.data.remote.dto.UpdateQuestionRequest
import com.devvardhan.sawal.domain.model.Question
import com.devvardhan.sawal.domain.model.QuestionType
import com.devvardhan.sawal.domain.model.QuestionWithKey
import com.devvardhan.sawal.domain.model.SaveQuestionParams
import com.devvardhan.sawal.domain.repository.QuestionRepository
import com.devvardhan.sawal.domain.util.QuestionRules
import dagger.Lazy
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SupabaseQuestionRepository @Inject constructor(
    private val supabaseClient: Lazy<SupabaseClient>,
    private val backendConfig: BackendConfig,
    private val dispatchers: DispatcherProvider,
    private val errorReporter: ErrorReporter = NoOpErrorReporter,
) : QuestionRepository {

    override suspend fun getQuestionsForSubject(subjectId: String): List<Question> {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return reportedCall("question.getForSubject", errorReporter) {
            withContext(dispatchers.io) {
                supabaseClient.get().postgrest
                    .from("quiz_questions")
                    .select(columns = QUESTION_WITH_OPTIONS_COLUMNS) {
                        filter {
                            eq("subject_id", subjectId)
                            eq("removed", false)
                        }
                        order("created_at", Order.DESCENDING)
                    }
                    .decodeList<QuestionDto>()
                    .map { it.toDomain() }
            }
        }
    }

    override suspend fun getQuestionsForUnit(subjectId: String, unitId: String): List<Question> {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return reportedCall("question.getForUnit", errorReporter) {
            withContext(dispatchers.io) {
                supabaseClient.get().postgrest
                    .from("quiz_questions")
                    .select(columns = QUESTION_WITH_OPTIONS_COLUMNS) {
                        filter {
                            eq("subject_id", subjectId)
                            eq("unit_id", unitId)
                            eq("removed", false)
                        }
                        order("created_at", Order.DESCENDING)
                    }
                    .decodeList<QuestionDto>()
                    .map { it.toDomain() }
            }
        }
    }

    override suspend fun getQuestionForEdit(questionId: String): QuestionWithKey {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return reportedCall("question.getForEdit", errorReporter) {
            withContext(dispatchers.io) {
                val postgrest = supabaseClient.get().postgrest
                val question = postgrest
                    .from("quiz_questions")
                    .select(columns = QUESTION_WITH_OPTIONS_COLUMNS) {
                        filter { eq("id", questionId) }
                    }
                    .decodeSingleOrNull<QuestionDto>()
                    ?.toDomain()
                    ?: throw ServerErrorException(statusCode = 404, message = "Question not found")

                val key = postgrest
                    .from("quiz_answer_keys")
                    .select {
                        filter { eq("question_id", questionId) }
                    }
                    .decodeSingleOrNull<QuestionAnswerKeyDto>()
                    ?: throw ServerErrorException(
                        statusCode = 403,
                        message = "Faculty can only edit their own active questions",
                    )

                QuestionWithKey(
                    question = question,
                    correctOptionIds = key.correctOptionIds,
                    explanation = key.explanation,
                )
            }
        }
    }

    override suspend fun createQuestion(params: SaveQuestionParams): QuestionWithKey {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return reportedCall("question.create", errorReporter) {
            withContext(dispatchers.io) {
                val request = CreateQuestionRequest(
                    subjectId = params.subjectId,
                    unitId = params.unitId,
                    body = QuestionRules.normalizeOptionalText(params.body),
                    options = params.options.map { opt ->
                        QuestionOptionInputDto(
                            id = null,
                            body = QuestionRules.normalizeOptionalText(opt.body),
                            imageUrl = QuestionRules.normalizeOptionalText(opt.imagePath),
                        )
                    },
                    correctIndices = listOf(params.correctIndex),
                    explanation = QuestionRules.normalizeOptionalText(params.explanation),
                    imageUrl = QuestionRules.normalizeOptionalText(params.imagePath),
                    type = QuestionType.SINGLE.wireValue,
                    timeLimitSec = params.timeLimitSec,
                    lockOptionOrder = params.lockOptionOrder,
                )

                val parameters = rpcJson.encodeToJsonElement(request).jsonObject

                supabaseClient.get().postgrest
                    .rpc(
                        function = "create_question",
                        parameters = parameters,
                    )
                    .decodeAs<QuestionWithKeyRpcDto>()
                    .toDomain()
            }
        }
    }

    override suspend fun updateQuestion(questionId: String, params: SaveQuestionParams): QuestionWithKey {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return reportedCall("question.update", errorReporter) {
            withContext(dispatchers.io) {
                val request = UpdateQuestionRequest(
                    questionId = questionId,
                    unitId = params.unitId,
                    body = QuestionRules.normalizeOptionalText(params.body),
                    options = params.options.map { opt ->
                        QuestionOptionInputDto(
                            id = opt.existingId,
                            body = QuestionRules.normalizeOptionalText(opt.body),
                            imageUrl = QuestionRules.normalizeOptionalText(opt.imagePath),
                        )
                    },
                    correctIndices = listOf(params.correctIndex),
                    explanation = QuestionRules.normalizeOptionalText(params.explanation),
                    imageUrl = QuestionRules.normalizeOptionalText(params.imagePath),
                    type = QuestionType.SINGLE.wireValue,
                    timeLimitSec = params.timeLimitSec,
                    lockOptionOrder = params.lockOptionOrder,
                )

                val parameters = rpcJson.encodeToJsonElement(request).jsonObject

                supabaseClient.get().postgrest
                    .rpc(
                        function = "update_question",
                        parameters = parameters,
                    )
                    .decodeAs<QuestionWithKeyRpcDto>()
                    .toDomain()
            }
        }
    }

    override suspend fun removeQuestion(questionId: String) {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        reportedCall("question.remove", errorReporter) {
            withContext(dispatchers.io) {
                val parameters = rpcJson.encodeToJsonElement(
                    RemoveQuestionRequest(questionId),
                ).jsonObject

                supabaseClient.get().postgrest
                    .rpc(
                        function = "remove_question",
                        parameters = parameters,
                    )
            }
        }
    }

    private companion object {
        val rpcJson = Json { encodeDefaults = true }
        val QUESTION_WITH_OPTIONS_COLUMNS = Columns.raw(
            "id, subject_id, unit_id, body, image_url, type, time_limit_sec, lock_option_order, created_by, removed, updated_at, quiz_options(id, question_id, body, image_url, position)",
        )
    }
}
