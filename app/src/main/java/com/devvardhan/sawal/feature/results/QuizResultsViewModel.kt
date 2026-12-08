package com.devvardhan.sawal.feature.results

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devvardhan.sawal.core.error.ErrorMapper
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.model.AttemptStatus
import com.devvardhan.sawal.domain.model.QuestionStatItem
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.QuizResultRow
import com.devvardhan.sawal.domain.model.QuizResultsAnalytics
import com.devvardhan.sawal.domain.model.QuizResultsSummary
import com.devvardhan.sawal.domain.repository.AttemptRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class QuizResultsTab {
    LIVE_ATTEMPTS,
    PRACTICE_AND_REPLAYS,
    QUESTIONS,
}

enum class QuizResultsSort {
    RANK,
    SCORE,
    NAME,
    ROLL,
    TIME,
}

data class QuizResultsUiModel(
    val summary: QuizResultsSummary,
    val allAttempts: List<QuizResultRow>,
    val filteredAttempts: List<QuizResultRow>,
    val questionStats: List<QuestionStatItem>,
)

data class QuizResultsScreenState(
    val contentState: UiState<QuizResultsUiModel> = UiState.Loading,
    val selectedTab: QuizResultsTab = QuizResultsTab.LIVE_ATTEMPTS,
    val searchQuery: String = "",
    val sort: QuizResultsSort = QuizResultsSort.RANK,
    val flaggedOnly: Boolean = false,
    val isRefreshing: Boolean = false,
    val isExportingPdf: Boolean = false,
    val actionError: UiText? = null,
    val actionNoInternet: Boolean = false,
    val noticeMessage: UiText? = null,
)

@HiltViewModel
class QuizResultsViewModel @Inject constructor(
    private val attemptRepository: AttemptRepository,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {

    private data class FilterState(
        val selectedTab: QuizResultsTab? = null,
        val searchQuery: String = "",
        val sort: QuizResultsSort = QuizResultsSort.RANK,
        val flaggedOnly: Boolean = false,
    )

    private data class LoadState(
        val isLoading: Boolean = true,
        val isRefreshing: Boolean = false,
        val isExportingPdf: Boolean = false,
        val error: UiText? = null,
        val noInternet: Boolean = false,
        val noticeMessage: UiText? = null,
    )

    private val quizIdFlow = MutableStateFlow<String?>(null)
    private val analyticsFlow = MutableStateFlow<QuizResultsAnalytics?>(null)
    private val filterState = MutableStateFlow(FilterState())
    private val loadState = MutableStateFlow(LoadState())

    private val _screenState = MutableStateFlow(QuizResultsScreenState())
    val screenState: StateFlow<QuizResultsScreenState> = _screenState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(analyticsFlow, filterState, loadState) { analytics, filters, load ->
                buildScreenState(analytics, filters, load)
            }.collect { state ->
                _screenState.value = state
            }
        }
    }

    fun configure(quizId: String) {
        if (quizIdFlow.value == quizId) return
        quizIdFlow.value = quizId
        analyticsFlow.value = null
        val sameSavedQuiz = savedStateHandle.get<String>(KEY_QUIZ_ID) == quizId
        filterState.value = if (sameSavedQuiz) {
            restoreFilters()
        } else {
            savedStateHandle[KEY_QUIZ_ID] = quizId
            clearSavedFilters()
            FilterState()
        }
        refresh(initialLoad = true)
    }

    fun refresh(initialLoad: Boolean = false) {
        val qid = quizIdFlow.value ?: return
        viewModelScope.launch {
            loadState.update {
                it.copy(
                    isLoading = initialLoad && analyticsFlow.value == null,
                    isRefreshing = true,
                    error = null,
                    noInternet = false,
                )
            }
            try {
                val loaded = attemptRepository.getQuizResultsAnalytics(qid)
                analyticsFlow.value = loaded
                filterState.update { current ->
                    if (current.selectedTab == null) {
                        val defaultTab = if (loaded.summary.kind == QuizKind.OPEN) {
                            QuizResultsTab.PRACTICE_AND_REPLAYS
                        } else {
                            QuizResultsTab.LIVE_ATTEMPTS
                        }
                        val defaultSort = if (loaded.summary.kind == QuizKind.OPEN) {
                            QuizResultsSort.SCORE
                        } else {
                            QuizResultsSort.RANK
                        }
                        current.copy(selectedTab = defaultTab, sort = defaultSort)
                    } else {
                        current
                    }
                }
                loadState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = null,
                        noInternet = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                loadState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = ErrorMapper.map(t),
                        noInternet = ErrorMapper.isConnectivityError(t),
                    )
                }
            }
        }
    }

    fun selectTab(tab: QuizResultsTab) {
        filterState.update {
            val next = it.copy(selectedTab = tab)
            persistFilters(next)
            next
        }
    }

    fun onSearchQueryChange(query: String) {
        filterState.update {
            val next = it.copy(searchQuery = query)
            persistFilters(next)
            next
        }
    }

    fun selectSort(sort: QuizResultsSort) {
        filterState.update {
            val next = it.copy(sort = sort)
            persistFilters(next)
            next
        }
    }

    fun toggleFlaggedOnly() {
        filterState.update {
            val next = it.copy(flaggedOnly = !it.flaggedOnly)
            persistFilters(next)
            next
        }
    }

    fun setExportingPdf(exporting: Boolean) {
        loadState.update { it.copy(isExportingPdf = exporting) }
    }

    fun showNotice(message: UiText) {
        loadState.update { it.copy(noticeMessage = message, error = null) }
    }

    fun showActionError(message: UiText) {
        loadState.update { it.copy(error = message, noInternet = false) }
    }

    fun clearNotice() {
        loadState.update { it.copy(noticeMessage = null) }
    }

    fun currentExportPayload(): Pair<QuizResultsSummary, List<QuizResultRow>>? {
        val data = analyticsFlow.value ?: return null
        return data.summary to data.attempts
    }

    private fun buildScreenState(
        analytics: QuizResultsAnalytics?,
        filters: FilterState,
        load: LoadState,
    ): QuizResultsScreenState {
        val activeTab = filters.selectedTab ?: QuizResultsTab.LIVE_ATTEMPTS
        val contentState: UiState<QuizResultsUiModel> = when {
            analytics == null && load.isLoading -> UiState.Loading
            analytics == null && load.error != null -> {
                if (load.noInternet) UiState.NoInternet else UiState.Error(load.error)
            }
            analytics == null -> UiState.Empty
            else -> {
                val filtered = filterAndSortAttempts(
                    attempts = analytics.attempts,
                    tab = activeTab,
                    query = filters.searchQuery,
                    sort = filters.sort,
                    flaggedOnly = filters.flaggedOnly,
                )
                UiState.Content(
                    QuizResultsUiModel(
                        summary = analytics.summary,
                        allAttempts = analytics.attempts,
                        filteredAttempts = filtered,
                        questionStats = analytics.questionStats,
                    ),
                )
            }
        }

        return QuizResultsScreenState(
            contentState = contentState,
            selectedTab = activeTab,
            searchQuery = filters.searchQuery,
            sort = filters.sort,
            flaggedOnly = filters.flaggedOnly,
            isRefreshing = load.isRefreshing,
            isExportingPdf = load.isExportingPdf,
            actionError = if (analytics != null) load.error else null,
            actionNoInternet = analytics != null && load.noInternet,
            noticeMessage = load.noticeMessage,
        )
    }

    companion object {
        private const val KEY_QUIZ_ID = "qr_quiz_id"
        private const val KEY_TAB = "qr_tab"
        private const val KEY_QUERY = "qr_query"
        private const val KEY_SORT = "qr_sort"
        private const val KEY_FLAGGED = "qr_flagged"

        fun filterAndSortAttempts(
            attempts: List<QuizResultRow>,
            tab: QuizResultsTab,
            query: String,
            sort: QuizResultsSort,
            flaggedOnly: Boolean,
        ): List<QuizResultRow> {
            val tabFiltered = when (tab) {
                QuizResultsTab.LIVE_ATTEMPTS ->
                    attempts.filter { it.kind == QuizKind.LIVE && !it.isReplay }
                QuizResultsTab.PRACTICE_AND_REPLAYS ->
                    attempts.filter { it.kind == QuizKind.OPEN || it.isReplay }
                QuizResultsTab.QUESTIONS -> return emptyList()
            }

            val trimmed = query.trim()
            val afterSearch = if (trimmed.isEmpty()) {
                tabFiltered
            } else {
                tabFiltered.filter { row ->
                    row.studentName.contains(trimmed, ignoreCase = true) ||
                        row.collegeRoll.orEmpty().contains(trimmed, ignoreCase = true)
                }
            }

            val afterFlag = if (flaggedOnly) {
                afterSearch.filter { it.violations > 0 }
            } else {
                afterSearch
            }

            val comparator = when (sort) {
                QuizResultsSort.RANK ->
                    compareBy<QuizResultRow> { it.rank ?: Long.MAX_VALUE }
                        .thenByDescending { if (it.status == AttemptStatus.IN_PROGRESS) Int.MIN_VALUE else (it.score ?: Int.MIN_VALUE) }
                        .thenBy { it.timeTakenSec ?: Int.MAX_VALUE }
                        .thenBy { it.studentName.lowercase() }
                QuizResultsSort.SCORE ->
                    compareByDescending<QuizResultRow> {
                        if (it.status == AttemptStatus.IN_PROGRESS) Int.MIN_VALUE else (it.score ?: Int.MIN_VALUE)
                    }
                        .thenBy { it.timeTakenSec ?: Int.MAX_VALUE }
                        .thenBy { it.studentName.lowercase() }
                QuizResultsSort.NAME ->
                    compareBy<QuizResultRow> { it.studentName.lowercase() }
                        .thenBy { it.collegeRoll.orEmpty().lowercase() }
                QuizResultsSort.ROLL ->
                    compareBy<QuizResultRow> { it.collegeRoll.orEmpty().ifEmpty { "zzzzzz" }.lowercase() }
                        .thenBy { it.studentName.lowercase() }
                QuizResultsSort.TIME ->
                    compareBy<QuizResultRow> { it.timeTakenSec ?: Int.MAX_VALUE }
                        .thenByDescending { if (it.status == AttemptStatus.IN_PROGRESS) Int.MIN_VALUE else (it.score ?: Int.MIN_VALUE) }
            }

            return afterFlag.sortedWith(comparator)
        }
    }

    private fun persistFilters(filters: FilterState) {
        savedStateHandle[KEY_TAB] = filters.selectedTab?.name
        savedStateHandle[KEY_QUERY] = filters.searchQuery
        savedStateHandle[KEY_SORT] = filters.sort.name
        savedStateHandle[KEY_FLAGGED] = filters.flaggedOnly
    }

    private fun restoreFilters(): FilterState {
        val tabName = savedStateHandle.get<String>(KEY_TAB)
        val sortName = savedStateHandle.get<String>(KEY_SORT)
        return FilterState(
            selectedTab = tabName?.let { n -> QuizResultsTab.entries.firstOrNull { it.name == n } },
            searchQuery = savedStateHandle.get<String>(KEY_QUERY).orEmpty(),
            sort = sortName?.let { n -> QuizResultsSort.entries.firstOrNull { it.name == n } }
                ?: QuizResultsSort.RANK,
            flaggedOnly = savedStateHandle.get<Boolean>(KEY_FLAGGED) ?: false,
        )
    }

    private fun clearSavedFilters() {
        savedStateHandle.remove<String>(KEY_TAB)
        savedStateHandle.remove<String>(KEY_QUERY)
        savedStateHandle.remove<String>(KEY_SORT)
        savedStateHandle.remove<Boolean>(KEY_FLAGGED)
    }
}
