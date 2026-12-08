package com.devvardhan.sawal.feature.quiz

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.designsystem.PrimaryButton
import com.devvardhan.sawal.core.designsystem.SawalCard
import com.devvardhan.sawal.core.designsystem.SawalScaffold
import com.devvardhan.sawal.core.designsystem.SawalSnackbarHost
import com.devvardhan.sawal.core.designsystem.SawalTheme
import com.devvardhan.sawal.core.designsystem.SawalTopBar
import com.devvardhan.sawal.core.designsystem.SecondaryButton
import com.devvardhan.sawal.core.designsystem.UiStateContent
import com.devvardhan.sawal.core.designsystem.motion.NeoConfettiBurst
import com.devvardhan.sawal.core.designsystem.motion.rememberAnimatedScoreCounter
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.util.ExportFileStore
import com.devvardhan.sawal.domain.model.ShareCardInput
import com.devvardhan.sawal.domain.model.ShareCardRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun OpenQuizResultRouteScreen(
    quizId: String,
    attemptId: String,
    onReviewMistakes: (String) -> Unit,
    onRetake: (String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: OpenQuizResultViewModel = hiltViewModel(),
) {
    LaunchedEffect(quizId, attemptId) {
        viewModel.configure(quizId = quizId, attemptId = attemptId)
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

    OpenQuizResultScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onRetry = viewModel::load,
        onReviewMistakes = { onReviewMistakes(attemptId) },
        onRetake = { onRetake(quizId) },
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
fun OpenQuizResultScreen(
    state: UiState<OpenQuizResultUiModel>,
    onRetry: () -> Unit,
    onReviewMistakes: () -> Unit,
    onRetake: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    onShareResult: (ShareCardInput) -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    SawalScaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SawalSnackbarHost(snackbarHostState) },
        topBar = {
            SawalTopBar(title = stringResource(R.string.result_screen_title))
        },
    ) { innerPadding ->
        UiStateContent(
            state = state,
            onRetry = onRetry,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) { result ->
            Box(modifier = Modifier.fillMaxSize()) {
                val animatedScore = rememberAnimatedScoreCounter(result.score)
                val animatedPct = rememberAnimatedScoreCounter(result.percentage)
                val neo = SawalTheme.neo
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = result.quizTitle,
                        style = MaterialTheme.typography.headlineSmall,
                    )

                    SawalCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = neo.lime,
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = stringResource(R.string.result_score_format, animatedScore, result.total),
                                style = MaterialTheme.typography.displaySmall,
                                color = neo.onLime,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.result_percentage_format, animatedPct),
                                style = MaterialTheme.typography.titleLarge,
                                color = neo.onLime,
                            )
                        }
                    }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BreakdownCard(
                        label = stringResource(R.string.result_correct_label),
                        count = result.correctCount,
                        modifier = Modifier.weight(1f),
                    )
                    BreakdownCard(
                        label = stringResource(R.string.result_wrong_label),
                        count = result.wrongCount,
                        modifier = Modifier.weight(1f),
                    )
                    BreakdownCard(
                        label = stringResource(R.string.result_unanswered_label),
                        count = result.unansweredCount,
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                PrimaryButton(
                    text = stringResource(R.string.action_review_mistakes),
                    onClick = onReviewMistakes,
                    modifier = Modifier.fillMaxWidth(),
                )

                result.shareCardInput?.let { shareInput ->
                    SecondaryButton(
                        text = stringResource(R.string.action_share_result),
                        onClick = { onShareResult(shareInput) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (result.canRetake) {
                    SecondaryButton(
                        text = stringResource(R.string.action_retake_quiz),
                        onClick = onRetake,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                SecondaryButton(
                    text = stringResource(R.string.action_done),
                    onClick = onDone,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            NeoConfettiBurst(trigger = result.percentage >= 80)
        }
        }
    }
}

@Composable
private fun BreakdownCard(
    label: String,
    count: Int,
    modifier: Modifier = Modifier,
) {
    SawalCard(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surface,
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 12.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenQuizResultPreview() {
    SawalTheme {
        OpenQuizResultScreen(
            state = UiState.Content(
                OpenQuizResultUiModel(
                    quizId = "qz-1",
                    attemptId = "att-1",
                    quizTitle = "Databases Basics",
                    score = 7,
                    total = 10,
                    percentage = 70,
                    correctCount = 7,
                    wrongCount = 2,
                    unansweredCount = 1,
                    canRetake = true,
                ),
            ),
            onRetry = {},
            onReviewMistakes = {},
            onRetake = {},
            onDone = {},
        )
    }
}
