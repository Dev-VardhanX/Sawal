package com.devvardhan.sawal.feature.quiz

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.designsystem.SawalTheme
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.ui.UiStateContent
import com.devvardhan.sawal.domain.model.QuizDisplayState
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.QuizStatus
import com.devvardhan.sawal.domain.model.QuizSummary
import com.devvardhan.sawal.domain.util.QuizRules
import kotlinx.coroutines.delay

@Composable
fun LiveQuizLobbyRouteScreen(
    quizId: String,
    onBack: () -> Unit,
    onStartLiveQuiz: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: StudentQuizDetailViewModel = hiltViewModel(),
) {
    LaunchedEffect(quizId) {
        viewModel.configure(quizId)
    }

    LaunchedEffect(viewModel) {
        while (true) {
            delay(1_000L)
            viewModel.onClockTick()
        }
    }

    val state by viewModel.screenState.collectAsStateWithLifecycle()

    LiveQuizLobbyScreen(
        state = state,
        onBack = onBack,
        onRetry = viewModel::refresh,
        onStartClick = { onStartLiveQuiz(quizId) },
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveQuizLobbyScreen(
    state: StudentQuizDetailScreenState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onStartClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.live_lobby_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_navigate_back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        UiStateContent(
            state = state.contentState,
            onRetry = onRetry,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) { model ->
            val quiz = model.quiz
            val maxViol = quiz.maxViolations ?: QuizRules.DEFAULT_MAX_VIOLATIONS
            val canStart = model.displayState == QuizDisplayState.LIVE_NOW

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = quiz.title,
                    style = MaterialTheme.typography.headlineSmall,
                )

                Text(
                    text = formatQuestionCount(quiz.questionCount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        LobbyRuleItem(text = stringResource(R.string.live_lobby_rule_fullscreen))
                        LobbyRuleItem(text = stringResource(R.string.live_lobby_rule_forward_only))
                        LobbyRuleItem(text = stringResource(R.string.live_lobby_rule_timers))
                        LobbyRuleItem(
                            text = stringResource(R.string.live_lobby_rule_violations_format, maxViol),
                        )
                        LobbyRuleItem(text = stringResource(R.string.live_lobby_rule_leave))
                    }
                }

                if (canStart) {
                    Surface(
                        color = if (model.withinRankingGrace) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.errorContainer
                        },
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = if (model.withinRankingGrace) {
                                stringResource(R.string.grace_join_within_format, model.remainingGraceMinutes)
                            } else {
                                stringResource(R.string.grace_join_unranked)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (model.withinRankingGrace) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onErrorContainer
                            },
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = onStartClick,
                    enabled = canStart,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.action_start_live_quiz))
                }
            }
        }
    }
}

@Composable
private fun LobbyRuleItem(text: String) {
    Text(
        text = "• $text",
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Preview(showBackground = true)
@Composable
private fun LiveQuizLobbyPreview() {
    SawalTheme {
        LiveQuizLobbyScreen(
            state = StudentQuizDetailScreenState(
                contentState = UiState.Content(
                    StudentQuizDetailUiModel(
                        quiz = QuizSummary(
                            id = "qz-live",
                            title = "Midterm OS Live Quiz",
                            subjectId = "sub-1",
                            unitId = null,
                            kind = QuizKind.LIVE,
                            shuffleQuestions = true,
                            shuffleOptions = true,
                            maxAttempts = null,
                            status = QuizStatus.PUBLISHED,
                            createdBy = "fac-1",
                            questionCount = 10,
                            updatedAt = "",
                            maxViolations = 3,
                            graceMinutes = 5,
                        ),
                        displayState = QuizDisplayState.LIVE_NOW,
                        attemptsUsed = 0,
                        hasInProgress = false,
                        noAttemptsLeft = false,
                        pastAttempts = emptyList(),
                        withinRankingGrace = true,
                        remainingGraceMinutes = 4,
                    ),
                ),
            ),
            onBack = {},
            onRetry = {},
            onStartClick = {},
        )
    }
}
