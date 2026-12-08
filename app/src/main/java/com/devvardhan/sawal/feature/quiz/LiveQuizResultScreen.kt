package com.devvardhan.sawal.feature.quiz

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.designsystem.PrimaryButton
import com.devvardhan.sawal.core.designsystem.SawalCard
import com.devvardhan.sawal.core.designsystem.SawalScaffold
import com.devvardhan.sawal.core.designsystem.SawalSnackbarHost
import com.devvardhan.sawal.core.designsystem.SawalTheme
import com.devvardhan.sawal.core.designsystem.SawalTopBar
import com.devvardhan.sawal.core.designsystem.SecondaryButton
import com.devvardhan.sawal.core.designsystem.TertiaryButton
import com.devvardhan.sawal.core.designsystem.motion.NeoConfettiBurst
import com.devvardhan.sawal.core.designsystem.motion.rememberAnimatedScoreCounter
import com.devvardhan.sawal.core.time.CountdownFormatter
import com.devvardhan.sawal.core.util.ExportFileStore
import com.devvardhan.sawal.core.util.PercentageRounding
import com.devvardhan.sawal.domain.model.ShareCardInput
import com.devvardhan.sawal.domain.model.ShareCardRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun LiveQuizResultRouteScreen(
    quizId: String,
    attemptId: String,
    reason: LiveSubmitReason,
    score: Int,
    total: Int,
    countsForLeaderboard: Boolean,
    isReplay: Boolean,
    onOpenLeaderboard: (String) -> Unit,
    onOpenReview: (String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LiveQuizResultViewModel = hiltViewModel(),
) {
    LaunchedEffect(attemptId) {
        viewModel.configure(
            quizId = quizId,
            attemptId = attemptId,
            reason = reason,
            score = score,
            total = total,
            countsForLeaderboard = countsForLeaderboard,
            isReplay = isReplay,
        )
    }

    LaunchedEffect(viewModel) {
        while (true) {
            delay(1_000L)
            viewModel.onClockTick()
        }
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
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

    LiveQuizResultScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onOpenLeaderboard = { onOpenLeaderboard(quizId) },
        onOpenReview = { onOpenReview(attemptId) },
        onShareResult = { input ->
            showMyName = true
            activeShareInput = input
        },
        onDone = onDone,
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

@Composable
fun LiveQuizResultScreen(
    state: LiveQuizResultUiState,
    onOpenLeaderboard: () -> Unit,
    onOpenReview: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    onShareResult: (ShareCardInput) -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val reasonHeadline = stringResource(
        when (state.reason) {
            LiveSubmitReason.SUBMITTED -> R.string.live_result_status_submitted
            LiveSubmitReason.TIME_UP -> R.string.live_result_status_time_up
            LiveSubmitReason.AUTO_VIOLATIONS -> R.string.live_player_auto_submitted_violation
            LiveSubmitReason.FORFEITED -> R.string.live_result_status_forfeited
        },
    )

    SawalScaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SawalSnackbarHost(snackbarHostState) },
        topBar = {
            SawalTopBar(title = stringResource(R.string.live_result_title))
        },
    ) { innerPadding ->
        val neo = SawalTheme.neo
        val percent = if (state.answersUnlocked) PercentageRounding.fromRatio(state.score, state.total) else 0
        val animatedScore = rememberAnimatedScoreCounter(state.score)
        val animatedPercent = rememberAnimatedScoreCounter(percent)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.quizTitle.isNotBlank()) {
                Text(
                    text = state.quizTitle,
                    style = MaterialTheme.typography.headlineSmall,
                )
            }

            SawalCard(
                containerColor = if (state.reason == LiveSubmitReason.AUTO_VIOLATIONS ||
                    state.reason == LiveSubmitReason.FORFEITED
                ) {
                    neo.coralSurface
                } else {
                    neo.purple
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = reasonHeadline,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (state.reason == LiveSubmitReason.AUTO_VIOLATIONS ||
                        state.reason == LiveSubmitReason.FORFEITED
                    ) {
                        neo.onCoralSurface
                    } else {
                        neo.onPurple
                    },
                )
            }

            if (state.answersUnlocked) {
                SawalCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = neo.lime,
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.result_score_format, animatedScore, state.total),
                            style = MaterialTheme.typography.displaySmall,
                            color = neo.onLime,
                        )
                        Text(
                            text = stringResource(R.string.result_percentage_format, animatedPercent),
                            style = MaterialTheme.typography.titleMedium,
                            color = neo.onLime,
                        )
                    }
                }
            } else {
                SawalCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (state.unlockAtFormatted != null) {
                            Text(
                                text = stringResource(
                                    R.string.live_result_unlocks_at_format,
                                    state.unlockAtFormatted,
                                ),
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }
                        state.unlockRemainingMs?.let { rem ->
                            Text(
                                text = stringResource(
                                    R.string.countdown_unlocks_in_format,
                                    CountdownFormatter.formatCountdownMillis(rem),
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }

            if (!state.countsForLeaderboard || state.reason == LiveSubmitReason.AUTO_VIOLATIONS ||
                state.reason == LiveSubmitReason.FORFEITED
            ) {
                Text(
                    text = stringResource(R.string.live_result_unranked_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            if (state.answersUnlocked) {
                PrimaryButton(
                    text = stringResource(R.string.action_open_review),
                    onClick = onOpenReview,
                    modifier = Modifier.fillMaxWidth(),
                )
                state.shareCardInput?.let { shareInput ->
                    SecondaryButton(
                        text = stringResource(R.string.action_share_result),
                        onClick = { onShareResult(shareInput) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (state.canShowLeaderboard) {
                SecondaryButton(
                    text = stringResource(R.string.action_view_leaderboard),
                    onClick = onOpenLeaderboard,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            TertiaryButton(
                text = stringResource(R.string.action_done),
                onClick = onDone,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
            NeoConfettiBurst(trigger = state.answersUnlocked && percent >= 80)
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun LiveQuizResultLockedPreview() {
    SawalTheme {
        LiveQuizResultScreen(
            state = LiveQuizResultUiState(
                quizId = "qz-1",
                attemptId = "att-1",
                quizTitle = "OS Midterm Live",
                reason = LiveSubmitReason.SUBMITTED,
                score = 3,
                total = 4,
                countsForLeaderboard = true,
                answersUnlocked = false,
                unlockAtFormatted = "18:10:30",
                unlockRemainingMs = 240_000L,
            ),
            onOpenLeaderboard = {},
            onOpenReview = {},
            onDone = {},
        )
    }
}
