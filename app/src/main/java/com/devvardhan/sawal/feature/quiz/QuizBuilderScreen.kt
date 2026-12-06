package com.devvardhan.sawal.feature.quiz

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.designsystem.SawalTheme
import com.devvardhan.sawal.core.ui.ErrorState
import com.devvardhan.sawal.core.ui.LoadingState
import com.devvardhan.sawal.domain.model.Question
import com.devvardhan.sawal.domain.model.QuestionOption
import com.devvardhan.sawal.domain.model.QuestionType
import com.devvardhan.sawal.domain.model.QuizStatus
import com.devvardhan.sawal.domain.model.SubjectUnit
import com.devvardhan.sawal.domain.model.UserProfile
import com.devvardhan.sawal.domain.util.QuizRules
import com.devvardhan.sawal.feature.auth.InlineErrorCard

@Composable
fun QuizBuilderRouteScreen(
    subjectId: String,
    quizId: String?,
    profile: UserProfile,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: QuizBuilderViewModel = hiltViewModel(),
) {
    LaunchedEffect(subjectId, quizId, profile.id) {
        viewModel.configure(
            subjectId = subjectId,
            quizId = quizId,
            currentUserId = profile.id,
        )
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                QuizBuilderEvent.NavigateBackWithRefresh -> onBack()
            }
        }
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()

    QuizBuilderScreen(
        state = state,
        onBack = onBack,
        onRetryLoad = viewModel::retryLoad,
        onTitleChange = viewModel::onTitleChange,
        onQuizUnitSelected = viewModel::onQuizUnitSelected,
        onShuffleQuestionsChange = viewModel::onShuffleQuestionsChange,
        onShuffleOptionsChange = viewModel::onShuffleOptionsChange,
        onMaxAttemptsChange = viewModel::onMaxAttemptsChange,
        onPickerSearchChange = viewModel::onPickerSearchChange,
        onPickerUnitFilterSelected = viewModel::onPickerUnitFilterSelected,
        onToggleQuestion = viewModel::onToggleQuestion,
        onMoveSelectedUp = viewModel::onMoveSelectedUp,
        onMoveSelectedDown = viewModel::onMoveSelectedDown,
        onRemoveSelected = viewModel::onRemoveSelected,
        onSaveDraftOrChanges = { viewModel.onSave(publish = false) },
        onSaveAndPublish = { viewModel.onSave(publish = true) },
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuizBuilderScreen(
    state: QuizBuilderUiState,
    onBack: () -> Unit,
    onRetryLoad: () -> Unit,
    onTitleChange: (String) -> Unit,
    onQuizUnitSelected: (String?) -> Unit,
    onShuffleQuestionsChange: (Boolean) -> Unit,
    onShuffleOptionsChange: (Boolean) -> Unit,
    onMaxAttemptsChange: (String) -> Unit,
    onPickerSearchChange: (String) -> Unit,
    onPickerUnitFilterSelected: (String?) -> Unit,
    onToggleQuestion: (String) -> Unit,
    onMoveSelectedUp: (String) -> Unit,
    onMoveSelectedDown: (String) -> Unit,
    onRemoveSelected: (String) -> Unit,
    onSaveDraftOrChanges: () -> Unit,
    onSaveAndPublish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(
                            if (state.isEditing) {
                                R.string.quiz_builder_title_edit
                            } else {
                                R.string.quiz_builder_title_create
                            },
                        ),
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, enabled = !state.isSaving) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_navigate_back),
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
            if (state.isSaving) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            when {
                state.isInitialLoading -> LoadingState(modifier = Modifier.weight(1f))
                state.loadError != null -> ErrorState(
                    title = if (state.loadNoInternet) {
                        stringResource(R.string.error_no_internet_title)
                    } else {
                        null
                    },
                    message = state.loadError.asString(),
                    onRetry = onRetryLoad,
                    modifier = Modifier.weight(1f),
                )
                else -> QuizBuilderBody(
                    state = state,
                    onTitleChange = onTitleChange,
                    onQuizUnitSelected = onQuizUnitSelected,
                    onShuffleQuestionsChange = onShuffleQuestionsChange,
                    onShuffleOptionsChange = onShuffleOptionsChange,
                    onMaxAttemptsChange = onMaxAttemptsChange,
                    onPickerSearchChange = onPickerSearchChange,
                    onPickerUnitFilterSelected = onPickerUnitFilterSelected,
                    onToggleQuestion = onToggleQuestion,
                    onMoveSelectedUp = onMoveSelectedUp,
                    onMoveSelectedDown = onMoveSelectedDown,
                    onRemoveSelected = onRemoveSelected,
                    onSaveDraftOrChanges = onSaveDraftOrChanges,
                    onSaveAndPublish = onSaveAndPublish,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuizBuilderBody(
    state: QuizBuilderUiState,
    onTitleChange: (String) -> Unit,
    onQuizUnitSelected: (String?) -> Unit,
    onShuffleQuestionsChange: (Boolean) -> Unit,
    onShuffleOptionsChange: (Boolean) -> Unit,
    onMaxAttemptsChange: (String) -> Unit,
    onPickerSearchChange: (String) -> Unit,
    onPickerUnitFilterSelected: (String?) -> Unit,
    onToggleQuestion: (String) -> Unit,
    onMoveSelectedUp: (String) -> Unit,
    onMoveSelectedDown: (String) -> Unit,
    onRemoveSelected: (String) -> Unit,
    onSaveDraftOrChanges: () -> Unit,
    onSaveAndPublish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    val hasTitleError = state.validationErrors.any { it is QuizRules.InvalidTitleLength }
    val hasAttemptsError = state.validationErrors.any { it is QuizRules.InvalidMaxAttempts }

    Column(
        modifier = modifier
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.isQuestionSetLocked) {
            LockNoticeCard(
                message = stringResource(R.string.warning_quiz_attempts_locked),
                isError = true,
            )
        } else if (state.showPublishedLockNotice) {
            LockNoticeCard(
                message = stringResource(R.string.warning_published_quiz_lock_notice),
                isError = false,
            )
        }

        if (state.errorMessage != null) {
            InlineErrorCard(
                message = state.errorMessage.asString(),
                isNoInternet = state.isNoInternet,
                onRetry = onSaveDraftOrChanges,
            )
        }

        OutlinedTextField(
            value = state.title,
            onValueChange = onTitleChange,
            label = { Text(stringResource(R.string.label_quiz_title)) },
            isError = hasTitleError,
            singleLine = true,
            enabled = !state.isSaving,
            modifier = Modifier.fillMaxWidth(),
        )

        QuizUnitSelector(
            units = state.units,
            selectedUnitId = state.selectedQuizUnitId,
            enabled = !state.isSaving,
            onSelect = onQuizUnitSelected,
        )

        OutlinedTextField(
            value = state.maxAttemptsInput,
            onValueChange = onMaxAttemptsChange,
            label = { Text(stringResource(R.string.label_max_attempts_optional)) },
            isError = hasAttemptsError,
            singleLine = true,
            enabled = !state.isSaving,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.label_shuffle_questions),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = state.shuffleQuestions,
                onCheckedChange = onShuffleQuestionsChange,
                enabled = !state.isSaving,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.label_shuffle_options),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = state.shuffleOptions,
                onCheckedChange = onShuffleOptionsChange,
                enabled = !state.isSaving,
            )
        }

        HorizontalDivider()

        // Selected order list & count
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.section_selected_order),
                style = MaterialTheme.typography.titleMedium,
            )
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(
                    text = stringResource(
                        R.string.selected_questions_count_format,
                        state.selectedQuestionIds.size,
                        QuizRules.MAX_QUESTIONS,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }

        val selectedQuestions = state.selectedQuestions
        if (selectedQuestions.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                selectedQuestions.forEachIndexed { index, q ->
                    SelectedQuestionOrderRow(
                        position = index + 1,
                        question = q,
                        canMoveUp = index > 0 && !state.isQuestionSetLocked && !state.isSaving,
                        canMoveDown = index < selectedQuestions.lastIndex && !state.isQuestionSetLocked && !state.isSaving,
                        canRemove = !state.isQuestionSetLocked && !state.isSaving,
                        onMoveUp = { onMoveSelectedUp(q.id) },
                        onMoveDown = { onMoveSelectedDown(q.id) },
                        onRemove = { onRemoveSelected(q.id) },
                    )
                }
            }
        }

        HorizontalDivider()

        // Question picker (subject's shared bank grouped by unit)
        Text(
            text = stringResource(R.string.section_question_picker),
            style = MaterialTheme.typography.titleMedium,
        )

        OutlinedTextField(
            value = state.pickerSearchQuery,
            onValueChange = onPickerSearchChange,
            label = { Text(stringResource(R.string.label_search_questions)) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            enabled = !state.isSaving,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = state.pickerUnitFilterId == null,
                onClick = { onPickerUnitFilterSelected(null) },
                label = { Text(stringResource(R.string.filter_all_units)) },
            )
            state.units.sortedBy { it.position }.forEach { unit ->
                FilterChip(
                    selected = state.pickerUnitFilterId == unit.id,
                    onClick = { onPickerUnitFilterSelected(unit.id) },
                    label = { Text(unit.name) },
                )
            }
            if (state.bankQuestions.any { it.unitId == null }) {
                FilterChip(
                    selected = state.pickerUnitFilterId == PICKER_FILTER_UNASSIGNED,
                    onClick = { onPickerUnitFilterSelected(PICKER_FILTER_UNASSIGNED) },
                    label = { Text(stringResource(R.string.unit_unassigned)) },
                )
            }
        }

        val sections = state.groupedBankSections
        if (sections.isEmpty()) {
            Text(
                text = stringResource(R.string.picker_empty_questions),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            val selectedSet = state.selectedQuestionIds.toSet()
            sections.forEach { group ->
                Text(
                    text = group.unitName ?: stringResource(R.string.unit_unassigned),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 4.dp),
                )
                group.questions.forEach { q ->
                    PickerQuestionRow(
                        question = q,
                        isSelected = q.id in selectedSet,
                        isMine = q.createdBy == state.currentUserId,
                        enabled = !state.isQuestionSetLocked && !state.isSaving,
                        onToggle = { onToggleQuestion(q.id) },
                    )
                }
            }
        }

        HorizontalDivider()

        // Live summary
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = stringResource(R.string.section_quiz_summary),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(
                        R.string.quiz_summary_format,
                        state.title.trim().ifEmpty { stringResource(R.string.quiz_untitled_fallback) },
                        formatQuestionCount(state.selectedQuestionIds.size),
                        formatAttemptsAllowed(state.parsedMaxAttempts),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = formatShuffleSummary(state.shuffleQuestions, state.shuffleOptions),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onSaveDraftOrChanges,
                enabled = !state.isSaving,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = stringResource(
                        if (state.editingStatus == QuizStatus.PUBLISHED ||
                            state.editingStatus == QuizStatus.ARCHIVED
                        ) {
                            R.string.action_save_changes
                        } else {
                            R.string.action_save_as_draft
                        },
                    ),
                )
            }
            if (state.editingStatus != QuizStatus.PUBLISHED) {
                Button(
                    onClick = onSaveAndPublish,
                    enabled = !state.isSaving,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(text = stringResource(R.string.action_save_and_publish))
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun LockNoticeCard(
    message: String,
    isError: Boolean,
) {
    Surface(
        color = if (isError) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.secondaryContainer
        },
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = if (isError) {
                MaterialTheme.colorScheme.onErrorContainer
            } else {
                MaterialTheme.colorScheme.onSecondaryContainer
            },
            modifier = Modifier.padding(12.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuizUnitSelector(
    units: List<SubjectUnit>,
    selectedUnitId: String?,
    enabled: Boolean,
    onSelect: (String?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val label = units.firstOrNull { it.id == selectedUnitId }?.name
        ?: stringResource(R.string.quiz_unit_all_option)

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { if (enabled) expanded = !expanded },
    ) {
        OutlinedTextField(
            value = label,
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text(stringResource(R.string.label_quiz_unit_optional)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.quiz_unit_all_option)) },
                onClick = {
                    expanded = false
                    onSelect(null)
                },
            )
            units.sortedBy { it.position }.forEach { unit ->
                DropdownMenuItem(
                    text = { Text(unit.name) },
                    onClick = {
                        expanded = false
                        onSelect(unit.id)
                    },
                )
            }
        }
    }
}

@Composable
private fun SelectedQuestionOrderRow(
    position: Int,
    question: Question,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    canRemove: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "$position. ",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = question.body?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.question_image_only_fallback),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onMoveUp, enabled = canMoveUp) {
                Icon(
                    imageVector = Icons.Default.ArrowUpward,
                    contentDescription = stringResource(R.string.cd_move_question_up),
                )
            }
            IconButton(onClick = onMoveDown, enabled = canMoveDown) {
                Icon(
                    imageVector = Icons.Default.ArrowDownward,
                    contentDescription = stringResource(R.string.cd_move_question_down),
                )
            }
            IconButton(onClick = onRemove, enabled = canRemove) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.cd_remove_from_quiz),
                )
            }
        }
    }
}

@Composable
private fun PickerQuestionRow(
    question: Question,
    isSelected: Boolean,
    isMine: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
) {
    Card(
        onClick = { if (enabled) onToggle() },
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = { if (enabled) onToggle() },
                enabled = enabled,
            )
            Spacer(modifier = Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = question.body?.takeIf { it.isNotBlank() }
                        ?: stringResource(R.string.question_image_only_fallback),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.question_options_count_format, question.options.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (isMine) {
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.badge_mine),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun QuizBuilderPreview() {
    SawalTheme {
        QuizBuilderScreen(
            state = QuizBuilderUiState(
                isInitialLoading = false,
                subjectId = "sub-1",
                currentUserId = "fac-1",
                title = "Unit 1 Practice",
                shuffleQuestions = true,
                units = listOf(SubjectUnit("u-1", "sub-1", "Scheduling", 0)),
                bankQuestions = listOf(
                    Question(
                        id = "q-1",
                        subjectId = "sub-1",
                        unitId = "u-1",
                        body = "Which scheduler picks from ready queue?",
                        imagePath = null,
                        type = QuestionType.SINGLE,
                        timeLimitSec = null,
                        lockOptionOrder = false,
                        createdBy = "fac-1",
                        removed = false,
                        updatedAt = "",
                        options = listOf(
                            QuestionOption("o-1", "q-1", "Short-term", null, 0),
                            QuestionOption("o-2", "q-1", "Long-term", null, 1),
                        ),
                    ),
                ),
                selectedQuestionIds = listOf("q-1"),
            ),
            onBack = {},
            onRetryLoad = {},
            onTitleChange = {},
            onQuizUnitSelected = {},
            onShuffleQuestionsChange = {},
            onShuffleOptionsChange = {},
            onMaxAttemptsChange = {},
            onPickerSearchChange = {},
            onPickerUnitFilterSelected = {},
            onToggleQuestion = {},
            onMoveSelectedUp = {},
            onMoveSelectedDown = {},
            onRemoveSelected = {},
            onSaveDraftOrChanges = {},
            onSaveAndPublish = {},
        )
    }
}
