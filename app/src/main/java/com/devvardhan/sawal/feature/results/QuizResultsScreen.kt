package com.devvardhan.sawal.feature.results

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.designsystem.SawalTheme
import com.devvardhan.sawal.core.time.CountdownFormatter
import com.devvardhan.sawal.core.ui.EmptyState
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.ui.UiStateContent
import com.devvardhan.sawal.core.util.ExportFileStore
import com.devvardhan.sawal.core.util.PercentageRounding
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.model.AttemptStatus
import com.devvardhan.sawal.domain.model.QuestionOptionStat
import com.devvardhan.sawal.domain.model.QuestionStatItem
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.QuizResultRow
import com.devvardhan.sawal.domain.model.QuizResultsSummary
import com.devvardhan.sawal.domain.model.ScoreDistributionBucket
import com.devvardhan.sawal.feature.auth.InlineErrorCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileOutputStream
import java.util.Locale

@Composable
fun QuizResultsRouteScreen(
    quizId: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: QuizResultsViewModel = hiltViewModel(),
) {
    LaunchedEffect(quizId) {
        viewModel.configure(quizId)
    }

    val state by viewModel.screenState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val payload = viewModel.currentExportPayload() ?: return@rememberLauncherForActivityResult
        scope.launch {
            viewModel.setExportingPdf(true)
            val ok = runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        QuizResultsPdfRenderer.writePdf(context, payload.first, payload.second, out)
                    } ?: error("Cannot open destination URI")
                }
            }.isSuccess
            viewModel.setExportingPdf(false)
            if (ok) {
                viewModel.showNotice(UiText.Resource(R.string.results_pdf_saved_notice))
            } else {
                viewModel.showActionError(UiText.Resource(R.string.results_pdf_failed_error))
            }
        }
    }

    val shareLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        ExportFileStore.cleanupExports(context)
    }

    QuizResultsScreen(
        state = state,
        onBack = onBack,
        onRefresh = { viewModel.refresh(initialLoad = false) },
        onSelectTab = viewModel::selectTab,
        onSearchQueryChange = viewModel::onSearchQueryChange,
        onSelectSort = viewModel::selectSort,
        onToggleFlaggedOnly = viewModel::toggleFlaggedOnly,
        onDownloadPdf = {
            val payload = viewModel.currentExportPayload() ?: return@QuizResultsScreen
            createDocumentLauncher.launch(QuizResultsPdfRenderer.suggestedFileName(payload.first))
        },
        onSharePdf = {
            val payload = viewModel.currentExportPayload() ?: return@QuizResultsScreen
            scope.launch {
                viewModel.setExportingPdf(true)
                val shareUri = runCatching {
                    withContext(Dispatchers.IO) {
                        val file = ExportFileStore.prepareExportFile(
                            context,
                            QuizResultsPdfRenderer.suggestedFileName(payload.first),
                        )
                        FileOutputStream(file).use { out ->
                            QuizResultsPdfRenderer.writePdf(context, payload.first, payload.second, out)
                        }
                        ExportFileStore.getShareUri(context, file)
                    }
                }.getOrNull()
                viewModel.setExportingPdf(false)
                if (shareUri != null) {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/pdf"
                        putExtra(Intent.EXTRA_STREAM, shareUri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    shareLauncher.launch(Intent.createChooser(intent, resources.getString(R.string.results_share_pdf)))
                } else {
                    viewModel.showActionError(UiText.Resource(R.string.results_pdf_failed_error))
                }
            }
        },
        onNoticeConsumed = viewModel::clearNotice,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuizResultsScreen(
    state: QuizResultsScreenState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSelectTab: (QuizResultsTab) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectSort: (QuizResultsSort) -> Unit,
    onToggleFlaggedOnly: () -> Unit,
    onDownloadPdf: () -> Unit,
    onSharePdf: () -> Unit,
    onNoticeConsumed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    LaunchedEffect(state.noticeMessage) {
        val msg = state.noticeMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg.asString(context))
            onNoticeConsumed()
        }
    }

    val contentTitle = (state.contentState as? UiState.Content)?.data?.summary?.quizTitle
        ?.takeIf { it.isNotBlank() }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(text = contentTitle ?: stringResource(R.string.results_screen_title))
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_navigate_back),
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onRefresh, enabled = !state.isRefreshing) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.action_refresh),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (state.isRefreshing || state.isExportingPdf) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (state.actionError != null) {
                InlineErrorCard(
                    message = state.actionError.asString(),
                    isNoInternet = state.actionNoInternet,
                    onRetry = onRefresh,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }

            UiStateContent(
                state = state.contentState,
                onRetry = onRefresh,
                emptyTitle = stringResource(R.string.results_no_attempts_title),
                emptyMessage = stringResource(R.string.results_no_attempts_message),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) { model ->
                QuizResultsContent(
                    model = model,
                    state = state,
                    onSelectTab = onSelectTab,
                    onSearchQueryChange = onSearchQueryChange,
                    onSelectSort = onSelectSort,
                    onToggleFlaggedOnly = onToggleFlaggedOnly,
                    onDownloadPdf = onDownloadPdf,
                    onSharePdf = onSharePdf,
                )
            }
        }
    }
}

@Composable
private fun QuizResultsContent(
    model: QuizResultsUiModel,
    state: QuizResultsScreenState,
    onSelectTab: (QuizResultsTab) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectSort: (QuizResultsSort) -> Unit,
    onToggleFlaggedOnly: () -> Unit,
    onDownloadPdf: () -> Unit,
    onSharePdf: () -> Unit,
) {
    val tabs = listOf(
        QuizResultsTab.LIVE_ATTEMPTS to stringResource(R.string.results_tab_live_attempts),
        QuizResultsTab.PRACTICE_AND_REPLAYS to stringResource(R.string.results_tab_practice_replays),
        QuizResultsTab.QUESTIONS to stringResource(R.string.results_tab_questions),
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "summary") {
            Spacer(modifier = Modifier.height(4.dp))
            SummaryCardsBlock(summary = model.summary)
        }

        item(key = "distribution") {
            ScoreDistributionCard(buckets = model.summary.scoreBuckets)
        }

        item(key = "export-bar") {
            ExportPdfBlock(
                isExporting = state.isExportingPdf,
                onDownloadPdf = onDownloadPdf,
                onSharePdf = onSharePdf,
            )
        }

        item(key = "tabs") {
            PrimaryTabRow(selectedTabIndex = tabs.indexOfFirst { it.first == state.selectedTab }.coerceAtLeast(0)) {
                tabs.forEach { (tab, label) ->
                    Tab(
                        selected = state.selectedTab == tab,
                        onClick = { onSelectTab(tab) },
                        text = { Text(label, maxLines = 1) },
                    )
                }
            }
        }

        if (state.selectedTab != QuizResultsTab.QUESTIONS) {
            item(key = "filters") {
                AttemptFiltersBlock(
                    searchQuery = state.searchQuery,
                    sort = state.sort,
                    flaggedOnly = state.flaggedOnly,
                    onSearchQueryChange = onSearchQueryChange,
                    onSelectSort = onSelectSort,
                    onToggleFlaggedOnly = onToggleFlaggedOnly,
                )
            }

            if (model.filteredAttempts.isEmpty()) {
                item(key = "empty-attempts") {
                    EmptyState(
                        title = stringResource(R.string.results_no_attempts_title),
                        message = stringResource(R.string.results_no_attempts_message),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                    )
                }
            } else {
                items(items = model.filteredAttempts, key = { it.attemptId }) { row ->
                    AttemptResultRowCard(row = row)
                }
            }
        } else {
            if (model.questionStats.isEmpty()) {
                item(key = "empty-questions") {
                    EmptyState(
                        title = stringResource(R.string.results_tab_questions),
                        message = stringResource(R.string.results_no_questions_message),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                    )
                }
            } else {
                items(items = model.questionStats, key = { it.questionId }) { qstat ->
                    QuestionStatCard(item = qstat)
                }
            }
        }

        item { Spacer(modifier = Modifier.height(20.dp)) }
    }
}

@Composable
private fun SummaryCardsBlock(summary: QuizResultsSummary) {
    val avgDisplay = if (summary.averageScore != null && summary.averagePercentage != null) {
        val currentLocale = LocalConfiguration.current.locales.get(0) ?: Locale.US
        String.format(
            currentLocale,
            "%.1f (%d%%)",
            summary.averageScore,
            PercentageRounding.fromDouble(summary.averagePercentage),
        )
    } else {
        "—"
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MetricCard(
                label = stringResource(R.string.results_metric_attempted),
                value = summary.attemptedCount.toString(),
                modifier = Modifier.weight(1f),
            )
            MetricCard(
                label = stringResource(R.string.results_metric_submitted),
                value = summary.submittedCount.toString(),
                modifier = Modifier.weight(1f),
            )
            MetricCard(
                label = stringResource(R.string.results_metric_flagged),
                value = summary.flaggedCount.toString(),
                highlightError = summary.flaggedCount > 0,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MetricCard(
                label = stringResource(R.string.results_metric_average),
                value = avgDisplay,
                modifier = Modifier.weight(1f),
            )
            MetricCard(
                label = stringResource(R.string.results_metric_highest),
                value = summary.highestScore?.toString() ?: "—",
                modifier = Modifier.weight(1f),
            )
            MetricCard(
                label = stringResource(R.string.results_metric_lowest),
                value = summary.lowestScore?.toString() ?: "—",
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MetricCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    highlightError: Boolean = false,
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = if (highlightError) {
                MaterialTheme.colorScheme.errorContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = if (highlightError) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (highlightError) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

@Composable
private fun ScoreDistributionCard(buckets: List<ScoreDistributionBucket>) {
    val maxCount = (buckets.maxOfOrNull { it.count } ?: 0).coerceAtLeast(1)
    val barColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.results_score_distribution),
                style = MaterialTheme.typography.titleSmall,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                buckets.forEach { b ->
                    Text(
                        text = b.count.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                    )
                }
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp),
            ) {
                val count = buckets.size.coerceAtLeast(1)
                val slotWidth = size.width / count
                val barWidth = (slotWidth * 0.56f).coerceAtLeast(8f)
                buckets.forEachIndexed { idx, bucket ->
                    val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset(left, 0f),
                        size = Size(barWidth, size.height),
                        cornerRadius = CornerRadius(6f, 6f),
                    )
                    val fraction = bucket.count.toFloat() / maxCount.toFloat()
                    val barHeight = (size.height * fraction).coerceAtLeast(if (bucket.count > 0) 6f else 0f)
                    if (barHeight > 0f) {
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(left, size.height - barHeight),
                            size = Size(barWidth, barHeight),
                            cornerRadius = CornerRadius(6f, 6f),
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                buckets.forEach { b ->
                    Text(
                        text = b.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun ExportPdfBlock(
    isExporting: Boolean,
    onDownloadPdf: () -> Unit,
    onSharePdf: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = onDownloadPdf,
                enabled = !isExporting,
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Default.Download, contentDescription = null)
                Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                Text(stringResource(R.string.results_download_pdf))
            }
            OutlinedButton(
                onClick = onSharePdf,
                enabled = !isExporting,
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Default.Share, contentDescription = null)
                Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                Text(stringResource(R.string.results_share_pdf))
            }
        }
        Text(
            text = stringResource(R.string.results_privacy_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AttemptFiltersBlock(
    searchQuery: String,
    sort: QuizResultsSort,
    flaggedOnly: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onSelectSort: (QuizResultsSort) -> Unit,
    onToggleFlaggedOnly: () -> Unit,
) {
    val sortItems = listOf(
        QuizResultsSort.RANK to stringResource(R.string.results_sort_rank),
        QuizResultsSort.SCORE to stringResource(R.string.results_sort_score),
        QuizResultsSort.NAME to stringResource(R.string.results_sort_name),
        QuizResultsSort.ROLL to stringResource(R.string.results_sort_roll),
        QuizResultsSort.TIME to stringResource(R.string.results_sort_time),
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            label = { Text(stringResource(R.string.results_search_hint)) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = flaggedOnly,
                onClick = onToggleFlaggedOnly,
                label = { Text(stringResource(R.string.results_filter_flagged_only)) },
            )
            sortItems.forEach { (itemSort, label) ->
                FilterChip(
                    selected = sort == itemSort,
                    onClick = { onSelectSort(itemSort) },
                    label = { Text(label) },
                )
            }
        }
    }
}

@Composable
private fun AttemptResultRowCard(row: QuizResultRow) {
    val isAlertStatus = row.status == AttemptStatus.AUTO_SUBMITTED ||
        row.status == AttemptStatus.FORFEITED
    val statusLabel = when (row.status) {
        AttemptStatus.SUBMITTED -> stringResource(R.string.attempt_status_submitted)
        AttemptStatus.AUTO_SUBMITTED -> stringResource(R.string.attempt_status_auto_submitted)
        AttemptStatus.FORFEITED -> stringResource(R.string.attempt_status_forfeited)
        AttemptStatus.IN_PROGRESS -> stringResource(R.string.attempt_status_in_progress)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = row.studentName.ifBlank { stringResource(R.string.results_anonymous_student) },
                        style = MaterialTheme.typography.titleMedium,
                    )
                    val meta = listOfNotNull(
                        row.collegeRoll?.takeIf { it.isNotBlank() },
                        row.section?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.results_section_format, it) },
                    ).joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (row.rank != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.results_rank_badge_format, row.rank.toInt()),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val scoreDisplay = if (row.status == AttemptStatus.IN_PROGRESS || row.score == null || row.percentage == null) {
                    stringResource(R.string.results_in_progress_score)
                } else {
                    stringResource(R.string.results_score_percentage_format, row.score, row.total, row.percentage)
                }
                Text(
                    text = scoreDisplay,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = row.timeTakenSec?.let { CountdownFormatter.formatDurationSeconds(it.toLong()) } ?: "—",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = if (isAlertStatus) {
                        MaterialTheme.colorScheme.errorContainer
                    } else if (row.status == AttemptStatus.IN_PROGRESS) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                    },
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isAlertStatus) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }

                if (row.isReplay) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.results_replay_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                } else if (row.kind == QuizKind.LIVE && !row.countsForLeaderboard && row.status == AttemptStatus.SUBMITTED) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.results_unranked_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }

                if (row.violations > 0) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.results_violations_badge_format, row.violations),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuestionStatCard(item: QuestionStatItem) {
    val isLowAccuracy = item.totalSubmitted > 0 && item.percentCorrect < 30

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isLowAccuracy) {
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
        ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Q${item.position + 1}",
                    style = MaterialTheme.typography.titleSmall,
                )
                if (isLowAccuracy) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.results_question_low_accuracy_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }
            Text(
                text = item.body?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.question_image_only_fallback),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = stringResource(
                    R.string.results_question_stats_summary_format,
                    item.percentCorrect,
                    item.answeredCount,
                    item.skippedCount,
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item.options.forEachIndexed { idx, opt ->
                    val label = opt.body?.takeIf { it.isNotBlank() } ?: "Option ${'A' + idx}"
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.results_option_picks_format, label, opt.pickCount),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun QuizResultsPreview() {
    SawalTheme {
        QuizResultsScreen(
            state = QuizResultsScreenState(
                contentState = UiState.Content(
                    QuizResultsUiModel(
                        summary = QuizResultsSummary(
                            quizId = "qz-1",
                            quizTitle = "OS Live Quiz 1",
                            subjectName = "Operating Systems",
                            kind = QuizKind.LIVE,
                            startsAt = null,
                            endsAt = null,
                            totalMarks = 4,
                            attemptedCount = 10,
                            submittedCount = 8,
                            inProgressCount = 0,
                            autoSubmittedCount = 1,
                            forfeitedCount = 1,
                            flaggedCount = 2,
                            averageScore = 3.1,
                            averagePercentage = 78.0,
                            highestScore = 4,
                            lowestScore = 1,
                            scoreBuckets = listOf(
                                ScoreDistributionBucket("0-19%", 0, 19, 0),
                                ScoreDistributionBucket("20-39%", 20, 39, 1),
                                ScoreDistributionBucket("40-59%", 40, 59, 1),
                                ScoreDistributionBucket("60-79%", 60, 79, 2),
                                ScoreDistributionBucket("80-100%", 80, 100, 4),
                            ),
                        ),
                        allAttempts = emptyList(),
                        filteredAttempts = listOf(
                            QuizResultRow(
                                attemptId = "a1",
                                userId = "u1",
                                studentName = "Aarav Sharma",
                                collegeRoll = "23CSE001",
                                branch = "CSE",
                                year = 2,
                                section = "A",
                                kind = QuizKind.LIVE,
                                isReplay = false,
                                status = AttemptStatus.SUBMITTED,
                                score = 4,
                                total = 4,
                                percentage = 100,
                                timeTakenSec = 95,
                                violations = 0,
                                countsForLeaderboard = true,
                                startedAt = "",
                                submittedAt = "",
                                rank = 1,
                            ),
                        ),
                        questionStats = listOf(
                            QuestionStatItem(
                                questionId = "q1",
                                position = 0,
                                body = "Which scheduler is non-preemptive?",
                                removed = false,
                                totalSubmitted = 8,
                                answeredCount = 8,
                                correctCount = 2,
                                skippedCount = 0,
                                percentCorrect = 25,
                                options = listOf(
                                    QuestionOptionStat("o1", "FCFS", 2),
                                    QuestionOptionStat("o2", "Round Robin", 6),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
            onBack = {},
            onRefresh = {},
            onSelectTab = {},
            onSearchQueryChange = {},
            onSelectSort = {},
            onToggleFlaggedOnly = {},
            onDownloadPdf = {},
            onSharePdf = {},
            onNoticeConsumed = {},
        )
    }
}
