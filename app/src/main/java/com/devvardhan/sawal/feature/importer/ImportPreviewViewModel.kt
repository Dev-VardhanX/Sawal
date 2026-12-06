package com.devvardhan.sawal.feature.importer

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.di.DispatcherProvider
import com.devvardhan.sawal.core.error.ErrorMapper
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.importer.ImportDraftStore
import com.devvardhan.sawal.domain.importer.ImportLimits
import com.devvardhan.sawal.domain.importer.ImportQuestionDraft
import com.devvardhan.sawal.domain.importer.ImportSourceKind
import com.devvardhan.sawal.domain.importer.ImportSourceReader
import com.devvardhan.sawal.domain.importer.ImportWarning
import com.devvardhan.sawal.domain.importer.QuestionExtractor
import com.devvardhan.sawal.domain.importer.QuestionImportParser
import com.devvardhan.sawal.domain.model.QuestionOptionDraftInput
import com.devvardhan.sawal.domain.model.SaveQuestionParams
import com.devvardhan.sawal.domain.repository.QuestionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.SetSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import javax.inject.Inject

data class ImportPreviewContent(
    val drafts: List<ImportQuestionDraft>,
    val visibleDrafts: List<ImportQuestionDraft>,
    val totalFound: Int,
    val readyCount: Int,
    val needsAttentionCount: Int,
    val includedReadyCount: Int,
    val needsAttentionOnly: Boolean,
    val imagesSkipped: Int,
    val warnings: List<ImportWarning>,
    val hasMadeEdits: Boolean,
    val hasPartialFailure: Boolean,
)

data class ImportPreviewScreenState(
    val contentState: UiState<ImportPreviewContent> = UiState.Loading,
    val isSaving: Boolean = false,
    val saveProgressDone: Int = 0,
    val saveProgressTotal: Int = 0,
    val actionError: UiText? = null,
    val actionNoInternet: Boolean = false,
    val showDiscardConfirm: Boolean = false,
)

sealed interface ImportPreviewEvent {
    data class Completed(val addedCount: Int) : ImportPreviewEvent
    data object Cancelled : ImportPreviewEvent
}

@HiltViewModel
class ImportPreviewViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val sourceReader: ImportSourceReader,
    private val questionExtractor: QuestionExtractor,
    private val questionRepository: QuestionRepository,
    private val draftStore: ImportDraftStore,
    private val dispatchers: DispatcherProvider,
) : ViewModel() {

    private var subjectId: String = ""
    private var unitId: String = ""
    private var sourceKind: ImportSourceKind = ImportSourceKind.PASTE
    private var uriStrings: List<String> = emptyList()
    private var draftKey: String = ""
    private var configuredKey: String? = null

    private var existingNormalizedBodies: MutableSet<String> = HashSet()
    private var savedDraftIds: MutableSet<String> = HashSet()
    private var allDrafts: List<ImportQuestionDraft> = emptyList()
    private var imagesSkipped: Int = 0
    private var warnings: List<ImportWarning> = emptyList()
    private var needsAttentionOnly: Boolean = false
    private var hasMadeEdits: Boolean = false
    private var cumulativeAddedCount: Int = 0

    private var saveJob: Job? = null

    private val _screenState = MutableStateFlow(ImportPreviewScreenState())
    val screenState: StateFlow<ImportPreviewScreenState> = _screenState.asStateFlow()

    private val eventsChannel = Channel<ImportPreviewEvent>(Channel.BUFFERED)
    val events = eventsChannel.receiveAsFlow()

    private val json = Json { ignoreUnknownKeys = true }

    fun configure(
        subjectId: String,
        unitId: String,
        sourceKind: ImportSourceKind,
        uriStrings: List<String>,
        draftKey: String,
    ) {
        val nextKey = "$subjectId|$unitId|${sourceKind.name}|$draftKey|${uriStrings.joinToString(",")}"
        if (configuredKey == nextKey) return
        configuredKey = nextKey
        this.subjectId = subjectId
        this.unitId = unitId
        this.sourceKind = sourceKind
        this.uriStrings = uriStrings
        this.draftKey = draftKey

        restoreOrParse()
    }

    fun retryLoad() {
        loadFromSource()
    }

    private fun restoreOrParse() {
        val savedIdsJson = savedStateHandle.get<String>(KEY_SAVED_IDS)
        if (!savedIdsJson.isNullOrEmpty()) {
            runCatching {
                json.decodeFromString(SetSerializer(String.serializer()), savedIdsJson)
            }.getOrNull()?.let { savedDraftIds = it.toMutableSet() }
        }
        cumulativeAddedCount = savedStateHandle.get<Int>(KEY_ADDED_COUNT) ?: 0
        hasMadeEdits = savedStateHandle.get<Boolean>(KEY_HAS_EDITS) ?: false
        needsAttentionOnly = savedStateHandle.get<Boolean>(KEY_NEEDS_ATTENTION) ?: false
        imagesSkipped = savedStateHandle.get<Int>(KEY_IMAGES_SKIPPED) ?: 0
        warnings = savedStateHandle.get<String>(KEY_WARNINGS)?.let { encoded ->
            runCatching {
                json.decodeFromString(ListSerializer(String.serializer()), encoded)
                    .mapNotNull { name -> ImportWarning.entries.firstOrNull { it.name == name } }
            }.getOrNull()
        } ?: emptyList()

        val inlineSnapshot = savedStateHandle.get<String>(KEY_INLINE_DRAFTS)?.let { encoded ->
            runCatching {
                json.decodeFromString(ListSerializer(ImportQuestionDraft.serializer()), encoded)
            }.getOrNull()
        }
        val persistedSnapshot = inlineSnapshot ?: draftStore.readDraftsSnapshot(draftKey)
        if (persistedSnapshot != null) {
            allDrafts = persistedSnapshot.filterNot { savedDraftIds.contains(it.draftId) }
            publishContent()
            // Refresh existing subject bank hashes quietly for accurate duplicate indicators.
            viewModelScope.launch {
                runCatching { questionRepository.getQuestionsForSubject(subjectId) }
                    .getOrNull()?.let { bank ->
                        updateExistingBank(bank.mapNotNull { q -> q.body?.takeIf { !q.removed } })
                    }
            }
            return
        }

        loadFromSource()
    }

    private fun loadFromSource() {
        viewModelScope.launch {
            _screenState.update {
                it.copy(
                    contentState = UiState.Loading,
                    actionError = null,
                    actionNoInternet = false,
                )
            }
            try {
                val readResult = when (sourceKind) {
                    ImportSourceKind.PASTE -> {
                        val pasted = draftStore.readPendingPasteText(draftKey).orEmpty()
                        sourceReader.readPastedText(pasted)
                    }
                    ImportSourceKind.DOCX -> {
                        val uri = uriStrings.firstOrNull().orEmpty()
                        sourceReader.readDocx(uri)
                    }
                    ImportSourceKind.PDF -> {
                        val uri = uriStrings.firstOrNull().orEmpty()
                        sourceReader.readPdf(uri)
                    }
                    ImportSourceKind.PHOTOS -> sourceReader.readPhotos(uriStrings)
                }

                val existingBank = runCatching {
                    questionRepository.getQuestionsForSubject(subjectId)
                }.getOrElse { throwable ->
                    if (throwable is CancellationException) throw throwable
                    emptyList()
                }

                existingNormalizedBodies = existingBank
                    .asSequence()
                    .filter { !it.removed }
                    .mapNotNull { it.body?.let(QuestionImportParser::normalizeForDuplicate) }
                    .filter { it.isNotEmpty() }
                    .toMutableSet()

                val outcome = questionExtractor.extractFromBlocks(readResult, existingBank)
                imagesSkipped = outcome.imagesSkipped
                warnings = outcome.warnings
                allDrafts = outcome.drafts
                hasMadeEdits = false
                persistSnapshot()
                publishContent()
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val mapped = ErrorMapper.map(t)
                val noNet = ErrorMapper.isConnectivityError(t)
                _screenState.update {
                    it.copy(
                        contentState = if (noNet) UiState.NoInternet else UiState.Error(mapped),
                    )
                }
            }
        }
    }

    private fun updateExistingBank(activeBodies: List<String>) {
        existingNormalizedBodies = activeBodies
            .asSequence()
            .map(QuestionImportParser::normalizeForDuplicate)
            .filter { it.isNotEmpty() }
            .toMutableSet()
        allDrafts = QuestionImportParser.recomputeAllIssues(allDrafts, existingNormalizedBodies)
        persistSnapshot()
        publishContent()
    }

    fun toggleNeedsAttentionOnly() {
        needsAttentionOnly = !needsAttentionOnly
        savedStateHandle[KEY_NEEDS_ATTENTION] = needsAttentionOnly
        publishContent()
    }

    fun updateBody(draftId: String, body: String) {
        editDraft(draftId) { it.copy(body = body, saveErrorMessage = null) }
    }

    fun updateOption(draftId: String, optionIndex: Int, value: String) {
        editDraft(draftId) { draft ->
            if (optionIndex !in draft.options.indices) return@editDraft draft
            val updated = draft.options.toMutableList()
            updated[optionIndex] = value
            draft.copy(options = updated, saveErrorMessage = null)
        }
    }

    fun addOption(draftId: String) {
        editDraft(draftId) { draft ->
            if (draft.options.size >= 4) return@editDraft draft
            draft.copy(options = draft.options + "", saveErrorMessage = null)
        }
    }

    fun removeOption(draftId: String, optionIndex: Int) {
        editDraft(draftId) { draft ->
            if (optionIndex !in draft.options.indices) return@editDraft draft
            val updatedOptions = draft.options.toMutableList().apply { removeAt(optionIndex) }
            val updatedCorrect = when (val cur = draft.correctIndex) {
                null -> null
                optionIndex -> null
                else -> if (cur > optionIndex) cur - 1 else cur
            }
            draft.copy(
                options = updatedOptions,
                correctIndex = updatedCorrect,
                saveErrorMessage = null,
            )
        }
    }

    fun selectCorrectOption(draftId: String, optionIndex: Int) {
        editDraft(draftId) { draft ->
            if (optionIndex !in draft.options.indices) return@editDraft draft
            draft.copy(
                correctIndex = optionIndex,
                hasUserEditedAnswer = true,
                saveErrorMessage = null,
            )
        }
    }

    fun updateExplanation(draftId: String, explanation: String) {
        editDraft(draftId) { it.copy(explanation = explanation, saveErrorMessage = null) }
    }

    fun setLockOptionOrder(draftId: String, locked: Boolean) {
        hasMadeEdits = true
        allDrafts = allDrafts.map { draft ->
            if (draft.draftId == draftId) draft.copy(lockOptionOrder = locked) else draft
        }
        persistSnapshot()
        publishContent()
    }

    fun toggleInclude(draftId: String) {
        hasMadeEdits = true
        allDrafts = allDrafts.map { draft ->
            if (draft.draftId == draftId && !draft.hasBlockingIssues) {
                draft.copy(isIncluded = !draft.isIncluded)
            } else {
                draft
            }
        }
        persistSnapshot()
        publishContent()
    }

    fun deleteDraft(draftId: String) {
        hasMadeEdits = true
        allDrafts = QuestionImportParser.recomputeAllIssues(
            drafts = allDrafts.filterNot { it.draftId == draftId },
            existingNormalizedBodies = existingNormalizedBodies,
        )
        persistSnapshot()
        publishContent()
    }

    private fun editDraft(
        draftId: String,
        transform: (ImportQuestionDraft) -> ImportQuestionDraft,
    ) {
        hasMadeEdits = true
        val prevBlocked = allDrafts.firstOrNull { it.draftId == draftId }?.hasBlockingIssues == true
        val mapped = allDrafts.map { draft ->
            if (draft.draftId == draftId) transform(draft) else draft
        }
        var recomputed = QuestionImportParser.recomputeAllIssues(mapped, existingNormalizedBodies)
        if (prevBlocked) {
            recomputed = recomputed.map { draft ->
                if (draft.draftId == draftId && !draft.hasBlockingIssues) {
                    draft.copy(isIncluded = true)
                } else {
                    draft
                }
            }
        }
        allDrafts = recomputed
        persistSnapshot()
        publishContent()
    }

    fun saveIncluded() {
        if (_screenState.value.isSaving) return
        val targets = allDrafts.filter {
            it.isReady && it.isIncluded && !savedDraftIds.contains(it.draftId)
        }
        if (targets.isEmpty()) return

        saveJob = viewModelScope.launch {
            _screenState.update {
                it.copy(
                    isSaving = true,
                    saveProgressDone = 0,
                    saveProgressTotal = targets.size,
                    actionError = null,
                    actionNoInternet = false,
                )
            }

            val semaphore = Semaphore(ImportLimits.MAX_PARALLEL_SAVES)
            val mutex = Mutex()
            val newlySucceededIds = HashSet<String>()
            val failuresById = HashMap<String, String>()
            var doneCount = 0
            var anyNoInternet = false

            try {
                coroutineScope {
                    targets.map { draft ->
                        async(dispatchers.io) {
                            semaphore.withPermit {
                                val correctIdx = draft.correctIndex ?: return@withPermit
                                val params = SaveQuestionParams(
                                    subjectId = subjectId,
                                    unitId = unitId,
                                    body = draft.body.trim(),
                                    imagePath = null,
                                    options = draft.options.map { opt ->
                                        QuestionOptionDraftInput(
                                            existingId = null,
                                            body = opt.trim(),
                                            imagePath = null,
                                        )
                                    },
                                    correctIndex = correctIdx,
                                    explanation = draft.explanation.trim().takeIf { it.isNotEmpty() },
                                    timeLimitSec = null,
                                    lockOptionOrder = draft.lockOptionOrder,
                                )
                                try {
                                    questionRepository.createQuestion(params)
                                    mutex.withLock {
                                        newlySucceededIds += draft.draftId
                                        savedDraftIds += draft.draftId
                                        existingNormalizedBodies += QuestionImportParser.normalizeForDuplicate(draft.body)
                                        cumulativeAddedCount++
                                        doneCount++
                                        _screenState.update { it.copy(saveProgressDone = doneCount) }
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (t: Throwable) {
                                    val mappedRes = ErrorMapper.map(t)
                                    val isNet = ErrorMapper.isConnectivityError(t)
                                    val fallbackCode = when (mappedRes) {
                                        is UiText.Plain -> mappedRes.value
                                        is UiText.Resource -> "res:${mappedRes.resId}"
                                    }
                                    mutex.withLock {
                                        failuresById[draft.draftId] = fallbackCode
                                        if (isNet) anyNoInternet = true
                                        doneCount++
                                        _screenState.update { it.copy(saveProgressDone = doneCount) }
                                    }
                                }
                            }
                        }
                    }.awaitAll()
                }
            } catch (e: CancellationException) {
                // User cancelled in-flight save: drop anything that already succeeded so retrying never duplicates.
                if (newlySucceededIds.isNotEmpty()) {
                    allDrafts = allDrafts.filterNot { newlySucceededIds.contains(it.draftId) }
                    allDrafts = QuestionImportParser.recomputeAllIssues(allDrafts, existingNormalizedBodies)
                    persistSnapshot()
                    publishContent()
                }
                _screenState.update { it.copy(isSaving = false) }
                throw e
            }

            allDrafts = allDrafts
                .filterNot { newlySucceededIds.contains(it.draftId) }
                .map { draft ->
                    val errMarker = failuresById[draft.draftId]
                    if (errMarker != null) {
                        draft.copy(saveErrorMessage = errMarker)
                    } else {
                        draft.copy(saveErrorMessage = null)
                    }
                }
            allDrafts = QuestionImportParser.recomputeAllIssues(allDrafts, existingNormalizedBodies)
            persistSnapshot()

            if (failuresById.isEmpty() && newlySucceededIds.isNotEmpty()) {
                val totalAdded = cumulativeAddedCount
                cleanupStorage()
                _screenState.update { it.copy(isSaving = false) }
                eventsChannel.send(ImportPreviewEvent.Completed(totalAdded))
            } else {
                _screenState.update {
                    it.copy(
                        isSaving = false,
                        actionError = UiText.Resource(R.string.import_partial_failure_notice),
                        actionNoInternet = anyNoInternet,
                    )
                }
                publishContent()
            }
        }
    }

    fun cancelSaving() {
        saveJob?.cancel()
        saveJob = null
        allDrafts = allDrafts.filterNot { savedDraftIds.contains(it.draftId) }
        allDrafts = QuestionImportParser.recomputeAllIssues(allDrafts, existingNormalizedBodies)
        persistSnapshot()
        _screenState.update { it.copy(isSaving = false) }
        publishContent()
    }

    fun requestCancel() {
        if (hasMadeEdits || allDrafts.isNotEmpty()) {
            _screenState.update { it.copy(showDiscardConfirm = true) }
        } else {
            confirmDiscard()
        }
    }

    fun dismissDiscardConfirm() {
        _screenState.update { it.copy(showDiscardConfirm = false) }
    }

    fun confirmDiscard() {
        saveJob?.cancel()
        cleanupStorage()
        _screenState.update { it.copy(showDiscardConfirm = false) }
        viewModelScope.launch {
            eventsChannel.send(ImportPreviewEvent.Cancelled)
        }
    }

    private fun cleanupStorage() {
        draftStore.clearDraftsSnapshot(draftKey)
        draftStore.clearPendingPasteText(draftKey)
        savedStateHandle.remove<String>(KEY_INLINE_DRAFTS)
        savedStateHandle.remove<String>(KEY_SAVED_IDS)
        savedStateHandle.remove<Int>(KEY_ADDED_COUNT)
        savedStateHandle.remove<Boolean>(KEY_HAS_EDITS)
        savedStateHandle.remove<Boolean>(KEY_NEEDS_ATTENTION)
        savedStateHandle.remove<Int>(KEY_IMAGES_SKIPPED)
        savedStateHandle.remove<String>(KEY_WARNINGS)
    }

    private fun persistSnapshot() {
        if (draftKey.isBlank()) return
        draftStore.saveDraftsSnapshot(draftKey, allDrafts)

        val encodedDrafts = runCatching {
            json.encodeToString(ListSerializer(ImportQuestionDraft.serializer()), allDrafts)
        }.getOrNull()
        if (encodedDrafts != null && encodedDrafts.length <= MAX_SAVED_STATE_INLINE_CHARS) {
            savedStateHandle[KEY_INLINE_DRAFTS] = encodedDrafts
        } else {
            savedStateHandle.remove<String>(KEY_INLINE_DRAFTS)
        }

        savedStateHandle[KEY_SAVED_IDS] = json.encodeToString(
            SetSerializer(String.serializer()),
            savedDraftIds.toSet(),
        )
        savedStateHandle[KEY_ADDED_COUNT] = cumulativeAddedCount
        savedStateHandle[KEY_HAS_EDITS] = hasMadeEdits
        savedStateHandle[KEY_IMAGES_SKIPPED] = imagesSkipped
        savedStateHandle[KEY_WARNINGS] = json.encodeToString(
            ListSerializer(String.serializer()),
            warnings.map { it.name },
        )
    }

    private fun publishContent() {
        if (allDrafts.isEmpty() && savedDraftIds.isEmpty()) {
            _screenState.update { it.copy(contentState = UiState.Empty) }
            return
        }
        val readyCount = allDrafts.count { it.isReady }
        val needsAttentionCount = allDrafts.count { it.needsAttention }
        val includedReadyCount = allDrafts.count { it.isReady && it.isIncluded }
        val visibleDrafts = if (needsAttentionOnly) {
            allDrafts.filter { it.needsAttention }
        } else {
            allDrafts
        }
        val content = ImportPreviewContent(
            drafts = allDrafts,
            visibleDrafts = visibleDrafts,
            totalFound = allDrafts.size,
            readyCount = readyCount,
            needsAttentionCount = needsAttentionCount,
            includedReadyCount = includedReadyCount,
            needsAttentionOnly = needsAttentionOnly,
            imagesSkipped = imagesSkipped,
            warnings = warnings,
            hasMadeEdits = hasMadeEdits,
            hasPartialFailure = allDrafts.any { it.saveErrorMessage != null },
        )
        _screenState.update { it.copy(contentState = UiState.Content(content)) }
    }

    companion object {
        private const val MAX_SAVED_STATE_INLINE_CHARS = 120_000
        private const val KEY_INLINE_DRAFTS = "import_inline_drafts"
        private const val KEY_SAVED_IDS = "import_saved_ids"
        private const val KEY_ADDED_COUNT = "import_added_count"
        private const val KEY_HAS_EDITS = "import_has_edits"
        private const val KEY_NEEDS_ATTENTION = "import_needs_attention"
        private const val KEY_IMAGES_SKIPPED = "import_images_skipped"
        private const val KEY_WARNINGS = "import_warnings"

        fun decodeSaveErrorResId(marker: String?): Int? {
            if (marker == null || !marker.startsWith("res:")) return null
            return marker.removePrefix("res:").toIntOrNull()
        }
    }
}
