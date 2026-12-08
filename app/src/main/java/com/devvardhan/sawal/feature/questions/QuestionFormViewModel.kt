package com.devvardhan.sawal.feature.questions

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.error.ErrorMapper
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.image.ImageCompressor
import com.devvardhan.sawal.domain.model.QuestionOptionDraftInput
import com.devvardhan.sawal.domain.model.SaveQuestionParams
import com.devvardhan.sawal.domain.model.SubjectUnit
import com.devvardhan.sawal.domain.repository.QuestionImageStorage
import com.devvardhan.sawal.domain.repository.QuestionRepository
import com.devvardhan.sawal.domain.repository.UnitRepository
import com.devvardhan.sawal.domain.util.QuestionRules
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject

sealed interface ImageSelection {
    data object None : ImageSelection
    data class Remote(val path: String) : ImageSelection
    data class Local(val uriString: String) : ImageSelection
}

data class OptionDraft(
    val key: String = UUID.randomUUID().toString(),
    val existingId: String? = null,
    val body: String = "",
    val image: ImageSelection = ImageSelection.None,
)

data class QuestionFormUiState(
    val isInitialLoading: Boolean = false,
    val loadError: UiText? = null,
    val loadNoInternet: Boolean = false,
    val subjectId: String = "",
    val units: List<SubjectUnit> = emptyList(),
    val selectedUnitId: String? = null,
    val editingQuestionId: String? = null,
    val body: String = "",
    val questionImage: ImageSelection = ImageSelection.None,
    val options: List<OptionDraft> = defaultOptionDrafts(),
    val correctIndex: Int? = null,
    val explanation: String = "",
    val timeLimitInput: String = "",
    val lockOptionOrder: Boolean = false,
    val isSaving: Boolean = false,
    val statusBanner: UiText? = null,
    val errorMessage: UiText? = null,
    val isNoInternet: Boolean = false,
    val validationErrors: List<QuestionRules.ValidationError> = emptyList(),
) {
    val isEditing: Boolean
        get() = editingQuestionId != null

    val parsedPreviewTimeLimit: Int?
        get() = QuestionRules.parseOptionalTimeLimit(timeLimitInput)
            ?.takeIf { it in QuestionRules.MIN_TIME_LIMIT_SEC..QuestionRules.MAX_TIME_LIMIT_SEC }
}

sealed interface QuestionFormEvent {
    data object NavigateBackWithRefresh : QuestionFormEvent
}

private fun defaultOptionDrafts(): List<OptionDraft> =
    List(QuestionRules.MAX_OPTIONS) { OptionDraft(key = "opt-$it") }

@HiltViewModel
class QuestionFormViewModel @Inject constructor(
    private val questionRepository: QuestionRepository,
    private val unitRepository: UnitRepository,
    private val imageCompressor: ImageCompressor,
    private val imageStorage: QuestionImageStorage,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {

    @Serializable
    private data class SavedOptionDraft(
        val key: String,
        val existingId: String? = null,
        val body: String = "",
        val imageKind: String = "none",
        val imageValue: String = "",
    )

    private var configured = false
    private val _uiState = MutableStateFlow(QuestionFormUiState())
    val uiState: StateFlow<QuestionFormUiState> = _uiState.asStateFlow()

    private val _events = Channel<QuestionFormEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    fun configure(subjectId: String, unitId: String, questionId: String?) {
        if (configured) return
        configured = true
        val draftScope = "$subjectId|$unitId|${questionId.orEmpty()}"
        val savedScope: String? = savedStateHandle[KEY_DRAFT_SCOPE]
        if (savedScope == draftScope && savedStateHandle.get<Boolean>(KEY_HAS_DRAFT) == true) {
            restoreDraftFromSavedState(subjectId, unitId, questionId)
            loadUnits(subjectId)
            return
        }
        savedStateHandle[KEY_DRAFT_SCOPE] = draftScope
        _uiState.update {
            it.copy(
                subjectId = subjectId,
                selectedUnitId = unitId,
                editingQuestionId = questionId,
            )
        }
        loadUnits(subjectId)
        if (questionId != null) {
            loadQuestionForEdit(questionId)
        }
    }

    fun retryLoad() {
        val qid = _uiState.value.editingQuestionId ?: return
        loadQuestionForEdit(qid)
    }

    private fun loadUnits(subjectId: String) {
        viewModelScope.launch {
            val units = unitRepository.observeUnits(subjectId).firstOrNull().orEmpty()
            _uiState.update { it.copy(units = units) }
        }
    }

    private fun loadQuestionForEdit(questionId: String) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(isInitialLoading = true, loadError = null, loadNoInternet = false)
            }
            try {
                val withKey = questionRepository.getQuestionForEdit(questionId)
                val q = withKey.question
                val drafts = q.options.sortedBy { it.position }.map { opt ->
                    OptionDraft(
                        key = opt.id,
                        existingId = opt.id,
                        body = opt.body.orEmpty(),
                        image = opt.imagePath?.let { ImageSelection.Remote(it) } ?: ImageSelection.None,
                    )
                }.ifEmpty { defaultOptionDrafts() }

                val correctIdx = drafts.indexOfFirst { it.existingId in withKey.correctOptionIds }
                    .takeIf { it >= 0 }

                _uiState.update { state ->
                    state.copy(
                        isInitialLoading = false,
                        subjectId = q.subjectId,
                        selectedUnitId = q.unitId ?: state.selectedUnitId,
                        editingQuestionId = q.id,
                        body = q.body.orEmpty(),
                        questionImage = q.imagePath?.let { ImageSelection.Remote(it) } ?: ImageSelection.None,
                        options = drafts,
                        correctIndex = correctIdx,
                        explanation = withKey.explanation.orEmpty(),
                        timeLimitInput = q.timeLimitSec?.toString().orEmpty(),
                        lockOptionOrder = q.lockOptionOrder,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isInitialLoading = false,
                        loadError = ErrorMapper.map(t),
                        loadNoInternet = ErrorMapper.isConnectivityError(t),
                    )
                }
            }
        }
    }

    fun onUnitSelected(unitId: String?) {
        updateDraftState { it.copy(selectedUnitId = unitId, errorMessage = null) }
    }

    fun onBodyChange(value: String) {
        updateDraftState {
            it.copy(body = value, errorMessage = null, validationErrors = emptyList())
        }
    }

    fun onQuestionImagePicked(uriString: String) {
        updateDraftState {
            it.copy(
                questionImage = ImageSelection.Local(uriString),
                errorMessage = null,
                validationErrors = emptyList(),
            )
        }
    }

    fun onRemoveQuestionImage() {
        updateDraftState {
            it.copy(questionImage = ImageSelection.None, errorMessage = null, validationErrors = emptyList())
        }
    }

    fun onOptionBodyChange(index: Int, value: String) {
        updateDraftState { state ->
            if (index !in state.options.indices) return@updateDraftState state
            val updated = state.options.mapIndexed { i, opt ->
                if (i == index) opt.copy(body = value) else opt
            }
            state.copy(options = updated, errorMessage = null, validationErrors = emptyList())
        }
    }

    fun onOptionImagePicked(index: Int, uriString: String) {
        updateDraftState { state ->
            if (index !in state.options.indices) return@updateDraftState state
            val updated = state.options.mapIndexed { i, opt ->
                if (i == index) opt.copy(image = ImageSelection.Local(uriString)) else opt
            }
            state.copy(options = updated, errorMessage = null, validationErrors = emptyList())
        }
    }

    fun onRemoveOptionImage(index: Int) {
        updateDraftState { state ->
            if (index !in state.options.indices) return@updateDraftState state
            val updated = state.options.mapIndexed { i, opt ->
                if (i == index) opt.copy(image = ImageSelection.None) else opt
            }
            state.copy(options = updated, errorMessage = null, validationErrors = emptyList())
        }
    }

    fun onSelectCorrectIndex(index: Int) {
        updateDraftState { state ->
            if (index !in state.options.indices) return@updateDraftState state
            state.copy(correctIndex = index, errorMessage = null, validationErrors = emptyList())
        }
    }

    fun onAddOption() {
        updateDraftState { state ->
            if (state.options.size >= QuestionRules.MAX_OPTIONS) return@updateDraftState state
            state.copy(
                options = state.options + OptionDraft(),
                errorMessage = null,
                validationErrors = emptyList(),
            )
        }
    }

    fun onRemoveOption(index: Int) {
        updateDraftState { state ->
            if (state.options.size <= QuestionRules.MIN_OPTIONS || index !in state.options.indices) {
                return@updateDraftState state
            }
            val updated = state.options.filterIndexed { i, _ -> i != index }
            val nextCorrect = when (val prev = state.correctIndex) {
                null -> null
                index -> null
                else -> if (prev > index) prev - 1 else prev
            }
            state.copy(
                options = updated,
                correctIndex = nextCorrect,
                errorMessage = null,
                validationErrors = emptyList(),
            )
        }
    }

    fun onExplanationChange(value: String) {
        updateDraftState {
            it.copy(explanation = value, errorMessage = null, validationErrors = emptyList())
        }
    }

    fun onTimeLimitChange(value: String) {
        val digitsOnly = value.filter { it.isDigit() }
        updateDraftState {
            it.copy(timeLimitInput = digitsOnly, errorMessage = null, validationErrors = emptyList())
        }
    }

    fun onLockOptionOrderChange(locked: Boolean) {
        updateDraftState { it.copy(lockOptionOrder = locked) }
    }

    /**
     * Converts the current question in Edit mode into a brand-new unsaved copy
     * (`editingQuestionId = null`, option IDs cleared) so saving creates a new question
     * without modifying the original or deleting its saved images.
     */
    fun onDuplicate() {
        _uiState.update { state ->
            if (!state.isEditing || state.isSaving) return@update state
            state.copy(
                editingQuestionId = null,
                options = state.options.map { it.copy(existingId = null) },
                statusBanner = UiText.Resource(R.string.question_duplicated_notice),
                errorMessage = null,
                validationErrors = emptyList(),
            )
        }
    }

    fun onSave(addAnother: Boolean) {
        val snapshot = _uiState.value
        if (snapshot.isSaving) return

        val errors = QuestionRules.validate(
            body = snapshot.body,
            hasQuestionImage = snapshot.questionImage !is ImageSelection.None,
            options = snapshot.options.map {
                QuestionRules.OptionValidationInput(
                    body = it.body,
                    hasImage = it.image !is ImageSelection.None,
                )
            },
            correctIndex = snapshot.correctIndex,
            explanation = snapshot.explanation,
            timeLimitRaw = snapshot.timeLimitInput,
        )

        if (errors.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    validationErrors = errors,
                    errorMessage = UiText.Resource(errors.first().messageRes),
                    statusBanner = null,
                )
            }
            return
        }

        val correctIndex = snapshot.correctIndex ?: return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSaving = true,
                    errorMessage = null,
                    isNoInternet = false,
                    statusBanner = null,
                    validationErrors = emptyList(),
                )
            }

            val uploadedPathsInAttempt = mutableListOf<String>()

            try {
                suspend fun resolveImage(selection: ImageSelection): String? = when (selection) {
                    is ImageSelection.None -> null
                    is ImageSelection.Remote -> selection.path
                    is ImageSelection.Local -> {
                        val compressed = imageCompressor.compress(selection.uriString)
                        val uploadedPath = imageStorage.uploadQuestionImage(compressed)
                        uploadedPathsInAttempt += uploadedPath
                        uploadedPath
                    }
                }

                val questionImagePath = resolveImage(snapshot.questionImage)
                val optionInputs = snapshot.options.map { opt ->
                    QuestionOptionDraftInput(
                        existingId = if (snapshot.isEditing) opt.existingId else null,
                        body = QuestionRules.normalizeOptionalText(opt.body),
                        imagePath = resolveImage(opt.image),
                    )
                }

                val params = SaveQuestionParams(
                    subjectId = snapshot.subjectId,
                    unitId = snapshot.selectedUnitId,
                    body = QuestionRules.normalizeOptionalText(snapshot.body),
                    imagePath = questionImagePath,
                    options = optionInputs,
                    correctIndex = correctIndex,
                    explanation = QuestionRules.normalizeOptionalText(snapshot.explanation),
                    timeLimitSec = QuestionRules.parseOptionalTimeLimit(snapshot.timeLimitInput),
                    lockOptionOrder = snapshot.lockOptionOrder,
                )

                val existingId = snapshot.editingQuestionId
                if (existingId != null) {
                    questionRepository.updateQuestion(existingId, params)
                } else {
                    questionRepository.createQuestion(params)
                }

                if (addAnother) {
                    clearSavedDraft()
                    _uiState.update { state ->
                        state.copy(
                            isSaving = false,
                            editingQuestionId = null,
                            body = "",
                            questionImage = ImageSelection.None,
                            options = defaultOptionDrafts(),
                            correctIndex = null,
                            explanation = "",
                            timeLimitInput = "",
                            lockOptionOrder = false,
                            statusBanner = UiText.Resource(R.string.question_saved_next_notice),
                            errorMessage = null,
                            validationErrors = emptyList(),
                        )
                    }
                } else {
                    clearSavedDraft()
                    _uiState.update { it.copy(isSaving = false) }
                    _events.send(QuestionFormEvent.NavigateBackWithRefresh)
                }
            } catch (e: CancellationException) {
                rollbackUploadedImages(uploadedPathsInAttempt)
                throw e
            } catch (t: Throwable) {
                rollbackUploadedImages(uploadedPathsInAttempt)
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = ErrorMapper.map(t),
                        isNoInternet = ErrorMapper.isConnectivityError(t),
                    )
                }
            }
        }
    }

    private suspend fun rollbackUploadedImages(paths: List<String>) {
        if (paths.isEmpty()) return
        withContext(NonCancellable) {
            runCatching { imageStorage.deleteImages(paths) }
        }
    }

    private inline fun updateDraftState(transform: (QuestionFormUiState) -> QuestionFormUiState) {
        _uiState.update { prev ->
            val next = transform(prev)
            persistDraftToSavedState(next)
            next
        }
    }

    private fun persistDraftToSavedState(state: QuestionFormUiState) {
        savedStateHandle[KEY_HAS_DRAFT] = true
        savedStateHandle[KEY_SELECTED_UNIT] = state.selectedUnitId
        savedStateHandle[KEY_EDITING_ID] = state.editingQuestionId
        savedStateHandle[KEY_BODY] = state.body
        savedStateHandle[KEY_EXPLANATION] = state.explanation
        savedStateHandle[KEY_TIME_LIMIT] = state.timeLimitInput
        savedStateHandle[KEY_LOCK_ORDER] = state.lockOptionOrder
        savedStateHandle[KEY_CORRECT_INDEX] = state.correctIndex ?: -1
        val (qKind, qVal) = encodeImageSelection(state.questionImage)
        savedStateHandle[KEY_Q_IMAGE_KIND] = qKind
        savedStateHandle[KEY_Q_IMAGE_VAL] = qVal
        val encodedOptions = draftJson.encodeToString(
            ListSerializer(SavedOptionDraft.serializer()),
            state.options.map { opt ->
                val (kind, value) = encodeImageSelection(opt.image)
                SavedOptionDraft(
                    key = opt.key,
                    existingId = opt.existingId,
                    body = opt.body,
                    imageKind = kind,
                    imageValue = value,
                )
            },
        )
        savedStateHandle[KEY_OPTIONS_JSON] = encodedOptions
    }

    private fun restoreDraftFromSavedState(
        subjectId: String,
        unitId: String,
        questionId: String?,
    ) {
        val decodedOptions = savedStateHandle.get<String>(KEY_OPTIONS_JSON)?.let { raw ->
            runCatching {
                draftJson.decodeFromString(ListSerializer(SavedOptionDraft.serializer()), raw)
                    .map { s ->
                        OptionDraft(
                            key = s.key,
                            existingId = s.existingId,
                            body = s.body,
                            image = decodeImageSelection(s.imageKind, s.imageValue),
                        )
                    }
            }.getOrNull()
        }?.takeIf { it.isNotEmpty() } ?: defaultOptionDrafts()

        val savedCorrect = savedStateHandle.get<Int>(KEY_CORRECT_INDEX)?.takeIf { it in decodedOptions.indices }
        val qImage = decodeImageSelection(
            savedStateHandle.get<String>(KEY_Q_IMAGE_KIND),
            savedStateHandle.get<String>(KEY_Q_IMAGE_VAL),
        )
        _uiState.update {
            it.copy(
                subjectId = subjectId,
                selectedUnitId = savedStateHandle.get<String?>(KEY_SELECTED_UNIT) ?: unitId,
                editingQuestionId = savedStateHandle.get<String?>(KEY_EDITING_ID) ?: questionId,
                body = savedStateHandle.get<String>(KEY_BODY).orEmpty(),
                questionImage = qImage,
                options = decodedOptions,
                correctIndex = savedCorrect,
                explanation = savedStateHandle.get<String>(KEY_EXPLANATION).orEmpty(),
                timeLimitInput = savedStateHandle.get<String>(KEY_TIME_LIMIT).orEmpty(),
                lockOptionOrder = savedStateHandle.get<Boolean>(KEY_LOCK_ORDER) ?: false,
            )
        }
    }

    private fun clearSavedDraft() {
        savedStateHandle[KEY_HAS_DRAFT] = false
        savedStateHandle.remove<String>(KEY_BODY)
        savedStateHandle.remove<String>(KEY_EXPLANATION)
        savedStateHandle.remove<String>(KEY_TIME_LIMIT)
        savedStateHandle.remove<Boolean>(KEY_LOCK_ORDER)
        savedStateHandle.remove<Int>(KEY_CORRECT_INDEX)
        savedStateHandle.remove<String>(KEY_OPTIONS_JSON)
        savedStateHandle.remove<String>(KEY_Q_IMAGE_KIND)
        savedStateHandle.remove<String>(KEY_Q_IMAGE_VAL)
    }

    private fun encodeImageSelection(sel: ImageSelection): Pair<String, String> = when (sel) {
        ImageSelection.None -> "none" to ""
        is ImageSelection.Remote -> "remote" to sel.path
        is ImageSelection.Local -> "local" to sel.uriString
    }

    private fun decodeImageSelection(kind: String?, value: String?): ImageSelection = when (kind) {
        "remote" -> if (!value.isNullOrBlank()) ImageSelection.Remote(value) else ImageSelection.None
        "local" -> if (!value.isNullOrBlank()) ImageSelection.Local(value) else ImageSelection.None
        else -> ImageSelection.None
    }

    private companion object {
        val draftJson = Json { ignoreUnknownKeys = true }
        const val KEY_DRAFT_SCOPE = "qf_scope"
        const val KEY_HAS_DRAFT = "qf_has_draft"
        const val KEY_SELECTED_UNIT = "qf_unit"
        const val KEY_EDITING_ID = "qf_editing_id"
        const val KEY_BODY = "qf_body"
        const val KEY_EXPLANATION = "qf_explanation"
        const val KEY_TIME_LIMIT = "qf_time_limit"
        const val KEY_LOCK_ORDER = "qf_lock_order"
        const val KEY_CORRECT_INDEX = "qf_correct_idx"
        const val KEY_OPTIONS_JSON = "qf_options_json"
        const val KEY_Q_IMAGE_KIND = "qf_q_img_kind"
        const val KEY_Q_IMAGE_VAL = "qf_q_img_val"
    }
}
