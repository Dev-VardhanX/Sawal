package com.devvardhan.sawal.feature.quiz

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.designsystem.SawalTheme
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.ui.UiStateContent
import com.devvardhan.sawal.core.util.ExportFileStore
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.model.AttemptHistoryItem
import com.devvardhan.sawal.domain.model.AttemptStatus
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.ShareCardInput
import com.devvardhan.sawal.domain.model.ShareCardRules
import com.devvardhan.sawal.feature.auth.InlineErrorCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AttemptHistoryRouteScreen(
    onBack: () -> Unit,
    onOpenReview: (attemptId: String) -> Unit,
    onResumeOpenQuiz: (quizId: String) -> Unit,
    modifier: Modifier = Modifier,
    onResumeLiveQuiz: (quizId: String) -> Unit = {},
    viewModel: AttemptHistoryViewModel = hiltViewModel(),
) {
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refresh()
    }

    val state by viewModel.screenState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var activeShareInput by remember { mutableStateOf<ShareCardInput?>(null) }
    var showMyName by remember { mutableStateOf(true) }
    var isGeneratingShare by remember { mutableStateOf(false) }

    val shareLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        ExportFileStore.cleanupExports(context)
    }

    AttemptHistoryScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onRefresh = viewModel::refresh,
        onItemClick = { item ->
            when {
                item.canReview -> onOpenReview(item.id)
                item.status == AttemptStatus.IN_PROGRESS &&
                    (item.quizKind == QuizKind.OPEN || item.isReplay) -> {
                    onResumeOpenQuiz(item.quizId)
                }
                item.status == AttemptStatus.IN_PROGRESS && item.quizKind == QuizKind.LIVE -> {
                    onResumeLiveQuiz(item.quizId)
                }
                else -> viewModel.showReviewLockedNotice(
                    UiText.Resource(R.string.history_review_locked_notice),
                )
            }
        },
        onShareItem = { item ->
            val unlocked = item.quizKind == QuizKind.OPEN || item.canReview
            if (!unlocked || item.status == AttemptStatus.IN_PROGRESS) return@AttemptHistoryScreen
            showMyName = true
            activeShareInput = ShareCardInput(
                attemptId = item.id,
                quizTitle = item.quizTitle,
                subjectName = item.subjectName,
                score = item.score ?: 0,
                total = item.total,
                quizKind = item.quizKind,
                status = item.status,
                isReplay = item.isReplay,
                countsForLeaderboard = item.countsForLeaderboard,
                leaderboardVisibility = item.leaderboardVisibility,
                rank = item.rank,
                rankedTotal = item.rankedTotal,
                answersUnlocked = unlocked,
                studentName = state.studentName,
                showMyName = true,
            )
        },
        onNoticeConsumed = viewModel::clearNotice,
        modifier = modifier,
    )

    val shareInput = activeShareInput
    val shareModel = shareInput?.let {
        ShareCardRules.buildModel(
            input = it.copy(showMyName = showMyName),
            appTitle = resources.getString(R.string.app_name),
        )
    }
    if (shareModel != null) {
        ShareResultDialog(
            model = shareModel,
            showMyName = showMyName,
            isGenerating = isGeneratingShare,
            onToggleShowMyName = { showMyName = it },
            onDismiss = { if (!isGeneratingShare) activeShareInput = null },
            onConfirmShare = {
                scope.launch {
                    isGeneratingShare = true
                    val uri = runCatching {
                        withContext(Dispatchers.IO) {
                            StudentShareCardRenderer.renderToCacheUri(context, shareModel)
                        }
                    }.getOrNull()
                    isGeneratingShare = false
                    if (uri != null) {
                        activeShareInput = null
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "image/png"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        shareLauncher.launch(
                            Intent.createChooser(intent, resources.getString(R.string.action_share_result)),
                        )
                    } else {
                        snackbarHostState.showSnackbar(resources.getString(R.string.share_card_failed_error))
                    }
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttemptHistoryScreen(
    state: AttemptHistoryScreenState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onItemClick: (AttemptHistoryItem) -> Unit,
    onNoticeConsumed: () -> Unit,
    modifier: Modifier = Modifier,
    onShareItem: (AttemptHistoryItem) -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val context = LocalContext.current
    val notice = state.noticeMessage

    LaunchedEffect(notice) {
        if (notice != null) {
            snackbarHostState.showSnackbar(notice.asString(context))
            onNoticeConsumed()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.history_screen_title)) },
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
            if (state.isRefreshing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (state.actionError != null) {
                InlineErrorCard(
                    message = state.actionError.asString(),
                    isNoInternet = state.actionNoInternet,
                    onRetry = onRefresh,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            UiStateContent(
                state = state.contentState,
                onRetry = onRefresh,
                emptyTitle = stringResource(R.string.history_empty_title),
                emptyMessage = stringResource(R.string.history_empty_message),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) { items ->
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(items = items, key = { it.id }) { item ->
                        HistoryRowCard(
                            item = item,
                            onClick = { onItemClick(item) },
                            onShare = { onShareItem(item) },
                        )
                    }
                    item {
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryRowCard(
    item: AttemptHistoryItem,
    onClick: () -> Unit,
    onShare: () -> Unit,
) {
    val statusColor = when (item.status) {
        AttemptStatus.SUBMITTED -> MaterialTheme.colorScheme.primaryContainer
        AttemptStatus.IN_PROGRESS -> MaterialTheme.colorScheme.secondaryContainer
        AttemptStatus.AUTO_SUBMITTED,
        AttemptStatus.FORFEITED,
        -> MaterialTheme.colorScheme.errorContainer
    }
    val statusTextColor = when (item.status) {
        AttemptStatus.SUBMITTED -> MaterialTheme.colorScheme.onPrimaryContainer
        AttemptStatus.IN_PROGRESS -> MaterialTheme.colorScheme.onSecondaryContainer
        AttemptStatus.AUTO_SUBMITTED,
        AttemptStatus.FORFEITED,
        -> MaterialTheme.colorScheme.onErrorContainer
    }

    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = item.quizTitle,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    color = statusColor,
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        text = attemptStatusLabel(item.status),
                        style = MaterialTheme.typography.labelSmall,
                        color = statusTextColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = item.subjectName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val scoreToShow = if (item.quizKind == QuizKind.OPEN || item.canReview) item.score else null
                Text(
                    text = if (scoreToShow != null) {
                        stringResource(R.string.result_score_format, scoreToShow, item.total)
                    } else {
                        attemptStatusLabel(item.status)
                    },
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = formatShortDate(item.submittedAt ?: item.startedAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val canShare = ShareCardRules.canShare(
                quizKind = item.quizKind,
                status = item.status,
                answersUnlocked = item.quizKind == QuizKind.OPEN || item.canReview,
            )
            if (canShare) {
                Spacer(modifier = Modifier.height(4.dp))
                TextButton(onClick = onShare) {
                    Text(text = stringResource(R.string.action_share_result))
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun AttemptHistoryPreview() {
    SawalTheme {
        AttemptHistoryScreen(
            state = AttemptHistoryScreenState(
                contentState = UiState.Content(
                    listOf(
                        AttemptHistoryItem(
                            id = "a1",
                            quizId = "qz1",
                            quizTitle = "DBMS Basics",
                            subjectName = "Database Systems",
                            quizKind = QuizKind.OPEN,
                            status = AttemptStatus.SUBMITTED,
                            score = 8,
                            total = 10,
                            startedAt = "2026-12-06T00:00:00Z",
                            submittedAt = "2026-12-06T00:05:00Z",
                            isReplay = false,
                            canReview = true,
                        ),
                    ),
                ),
            ),
            onBack = {},
            onRefresh = {},
            onItemClick = {},
            onNoticeConsumed = {},
        )
    }
}
