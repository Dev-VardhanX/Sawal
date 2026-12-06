package com.devvardhan.sawal.feature.quiz

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.QuizStatus
import com.devvardhan.sawal.domain.model.QuizSummary

@Composable
fun StudentQuizDetailRouteScreen(
    quizId: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: StudentQuizDetailViewModel = hiltViewModel(),
) {
    LaunchedEffect(quizId) {
        viewModel.configure(quizId)
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()

    StudentQuizDetailScreen(
        state = state,
        onBack = onBack,
        onRetry = viewModel::retry,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentQuizDetailScreen(
    state: UiState<QuizSummary>,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.student_quiz_detail_title)) },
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
            state = state,
            onRetry = onRetry,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) { quiz ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(
                        text = stringResource(R.string.label_quiz_kind_open),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }

                Text(
                    text = quiz.title,
                    style = MaterialTheme.typography.headlineSmall,
                )

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        QuizInfoRow(
                            label = stringResource(R.string.label_number_of_questions),
                            value = formatQuestionCount(quiz.questionCount),
                        )
                        QuizInfoRow(
                            label = stringResource(R.string.label_attempts_allowed),
                            value = formatAttemptsAllowed(quiz.maxAttempts),
                        )
                        QuizInfoRow(
                            label = stringResource(R.string.label_question_order),
                            value = formatShuffleSummary(
                                shuffleQuestions = quiz.shuffleQuestions,
                                shuffleOptions = quiz.shuffleOptions,
                            ),
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                Text(
                    text = stringResource(R.string.student_quiz_coming_soon_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Button(
                    onClick = {},
                    enabled = false,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = stringResource(R.string.action_start_coming_soon))
                }

                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun QuizInfoRow(
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
        )
    }
}

@Composable
fun formatQuestionCount(count: Int): String =
    if (count == 1) {
        stringResource(R.string.quiz_question_count_one)
    } else {
        stringResource(R.string.quiz_question_count_format, count)
    }

@Composable
fun formatAttemptsAllowed(maxAttempts: Int?): String =
    when {
        maxAttempts == null -> stringResource(R.string.quiz_attempts_unlimited)
        maxAttempts == 1 -> stringResource(R.string.quiz_attempts_limit_one)
        else -> stringResource(R.string.quiz_attempts_limit_format, maxAttempts)
    }

@Composable
fun formatShuffleSummary(
    shuffleQuestions: Boolean,
    shuffleOptions: Boolean,
): String {
    val parts = buildList {
        if (shuffleQuestions) add(stringResource(R.string.quiz_shuffle_questions_on))
        if (shuffleOptions) add(stringResource(R.string.quiz_shuffle_options_on))
    }
    return if (parts.isEmpty()) {
        stringResource(R.string.quiz_shuffle_none)
    } else {
        parts.joinToString(" · ")
    }
}

@Preview(showBackground = true)
@Composable
private fun StudentQuizDetailPreview() {
    SawalTheme {
        StudentQuizDetailScreen(
            state = UiState.Content(
                QuizSummary(
                    id = "qz-1",
                    title = "Sorting Algorithms Practice",
                    subjectId = "sub-1",
                    unitId = null,
                    kind = QuizKind.OPEN,
                    shuffleQuestions = true,
                    shuffleOptions = true,
                    maxAttempts = 3,
                    status = QuizStatus.PUBLISHED,
                    createdBy = "fac-1",
                    questionCount = 12,
                    updatedAt = "",
                ),
            ),
            onBack = {},
            onRetry = {},
        )
    }
}
