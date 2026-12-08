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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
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
import com.devvardhan.sawal.core.designsystem.PrimaryButton
import com.devvardhan.sawal.core.designsystem.SawalCard
import com.devvardhan.sawal.core.designsystem.SawalCheckbox
import com.devvardhan.sawal.core.designsystem.SawalDialog
import com.devvardhan.sawal.core.designsystem.SawalFilterChip
import com.devvardhan.sawal.core.designsystem.SawalScaffold
import com.devvardhan.sawal.core.designsystem.SawalSwitch
import com.devvardhan.sawal.core.designsystem.SawalTextField
import com.devvardhan.sawal.core.designsystem.SawalTopBar
import com.devvardhan.sawal.core.designsystem.SecondaryButton
import com.devvardhan.sawal.core.designsystem.SelectField
import com.devvardhan.sawal.core.designsystem.TertiaryButton
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.designsystem.SawalTheme
import com.devvardhan.sawal.core.time.CountdownFormatter
import com.devvardhan.sawal.core.ui.ErrorState
import com.devvardhan.sawal.core.ui.LoadingState
import com.devvardhan.sawal.domain.model.LeaderboardVisibility
import com.devvardhan.sawal.domain.model.Question
import com.devvardhan.sawal.domain.model.QuestionOption
import com.devvardhan.sawal.domain.model.QuestionType
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.QuizStatus
import com.devvardhan.sawal.domain.model.SubjectUnit
import com.devvardhan.sawal.domain.model.UserProfile
import com.devvardhan.sawal.domain.util.QuizRules
import com.devvardhan.sawal.feature.auth.InlineErrorCard
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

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
        onKindSelected = viewModel::onKindSelected,
        onTitleChange = viewModel::onTitleChange,
        onQuizUnitSelected = viewModel::onQuizUnitSelected,
        onShuffleQuestionsChange = viewModel::onShuffleQuestionsChange,
        onShuffleOptionsChange = viewModel::onShuffleOptionsChange,
        onMaxAttemptsChange = viewModel::onMaxAttemptsChange,
        onStartDatePicked = viewModel::onStartDatePicked,
        onStartTimePicked = viewModel::onStartTimePicked,
        onEndDatePicked = viewModel::onEndDatePicked,
        onEndTimePicked = viewModel::onEndTimePicked,
        onTotalTimeMinutesChange = viewModel::onTotalTimeMinutesChange,
        onDefaultQuestionTimeSecChange = viewModel::onDefaultQuestionTimeSecChange,
        onMaxViolationsChange = viewModel::onMaxViolationsChange,
        onGraceMinutesChange = viewModel::onGraceMinutesChange,
        onLeaderboardVisibilitySelected = viewModel::onLeaderboardVisibilitySelected,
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
    onKindSelected: (QuizKind) -> Unit,
    onTitleChange: (String) -> Unit,
    onQuizUnitSelected: (String?) -> Unit,
    onShuffleQuestionsChange: (Boolean) -> Unit,
    onShuffleOptionsChange: (Boolean) -> Unit,
    onMaxAttemptsChange: (String) -> Unit,
    onStartDatePicked: (LocalDate) -> Unit,
    onStartTimePicked: (LocalTime) -> Unit,
    onEndDatePicked: (LocalDate) -> Unit,
    onEndTimePicked: (LocalTime) -> Unit,
    onTotalTimeMinutesChange: (String) -> Unit,
    onDefaultQuestionTimeSecChange: (String) -> Unit,
    onMaxViolationsChange: (String) -> Unit,
    onGraceMinutesChange: (String) -> Unit,
    onLeaderboardVisibilitySelected: (LeaderboardVisibility) -> Unit,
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
    val titleRes = when {
        state.isEditing && state.kind == QuizKind.LIVE -> R.string.builder_edit_live_title
        state.isEditing -> R.string.quiz_builder_title_edit
        state.kind == QuizKind.LIVE -> R.string.builder_create_live_title
        else -> R.string.quiz_builder_title_create
    }

    SawalScaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            SawalTopBar(
                title = stringResource(titleRes),
                onBack = { if (!state.isSaving) onBack() },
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
                    onKindSelected = onKindSelected,
                    onTitleChange = onTitleChange,
                    onQuizUnitSelected = onQuizUnitSelected,
                    onShuffleQuestionsChange = onShuffleQuestionsChange,
                    onShuffleOptionsChange = onShuffleOptionsChange,
                    onMaxAttemptsChange = onMaxAttemptsChange,
                    onStartDatePicked = onStartDatePicked,
                    onStartTimePicked = onStartTimePicked,
                    onEndDatePicked = onEndDatePicked,
                    onEndTimePicked = onEndTimePicked,
                    onTotalTimeMinutesChange = onTotalTimeMinutesChange,
                    onDefaultQuestionTimeSecChange = onDefaultQuestionTimeSecChange,
                    onMaxViolationsChange = onMaxViolationsChange,
                    onGraceMinutesChange = onGraceMinutesChange,
                    onLeaderboardVisibilitySelected = onLeaderboardVisibilitySelected,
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

private enum class ActiveSchedulePicker {
    START_DATE,
    START_TIME,
    END_DATE,
    END_TIME,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuizBuilderBody(
    state: QuizBuilderUiState,
    onKindSelected: (QuizKind) -> Unit,
    onTitleChange: (String) -> Unit,
    onQuizUnitSelected: (String?) -> Unit,
    onShuffleQuestionsChange: (Boolean) -> Unit,
    onShuffleOptionsChange: (Boolean) -> Unit,
    onMaxAttemptsChange: (String) -> Unit,
    onStartDatePicked: (LocalDate) -> Unit,
    onStartTimePicked: (LocalTime) -> Unit,
    onEndDatePicked: (LocalDate) -> Unit,
    onEndTimePicked: (LocalTime) -> Unit,
    onTotalTimeMinutesChange: (String) -> Unit,
    onDefaultQuestionTimeSecChange: (String) -> Unit,
    onMaxViolationsChange: (String) -> Unit,
    onGraceMinutesChange: (String) -> Unit,
    onLeaderboardVisibilitySelected: (LeaderboardVisibility) -> Unit,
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
    val settingsEditable = !state.isSaving && !state.isLiveScheduleAndQuestionsLocked
    var activePicker by remember { mutableStateOf<ActiveSchedulePicker?>(null) }

    Column(
        modifier = modifier
            .imePadding()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.isLiveScheduleAndQuestionsLocked) {
            LockNoticeCard(
                message = stringResource(R.string.notice_live_locked_started),
                isError = true,
            )
        } else if (state.isQuestionSetLocked) {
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

        Text(
            text = stringResource(R.string.label_quiz_kind_selector),
            style = MaterialTheme.typography.titleSmall,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SawalFilterChip(
                selected = state.kind == QuizKind.OPEN,
                onClick = { onKindSelected(QuizKind.OPEN) },
                enabled = !state.isEditing && !state.isSaving,
                label = stringResource(R.string.quiz_kind_open),
            )
            SawalFilterChip(
                selected = state.kind == QuizKind.LIVE,
                onClick = { onKindSelected(QuizKind.LIVE) },
                enabled = !state.isEditing && !state.isSaving,
                label = stringResource(R.string.quiz_kind_live),
            )
        }

        SawalTextField(
            value = state.title,
            onValueChange = onTitleChange,
            label = stringResource(R.string.label_quiz_title),
            isError = hasTitleError,
            singleLine = true,
            enabled = !state.isSaving,
        )

        QuizUnitSelector(
            units = state.units,
            selectedUnitId = state.selectedQuizUnitId,
            enabled = settingsEditable,
            onSelect = onQuizUnitSelected,
        )

        if (state.kind == QuizKind.OPEN) {
            SawalTextField(
                value = state.maxAttemptsInput,
                onValueChange = onMaxAttemptsChange,
                label = stringResource(R.string.label_max_attempts_optional),
                isError = hasAttemptsError,
                singleLine = true,
                enabled = !state.isSaving,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        } else {
            LiveQuizConfigSection(
                state = state,
                settingsEditable = settingsEditable,
                onPickStartDate = { activePicker = ActiveSchedulePicker.START_DATE },
                onPickStartTime = { activePicker = ActiveSchedulePicker.START_TIME },
                onPickEndDate = { activePicker = ActiveSchedulePicker.END_DATE },
                onPickEndTime = { activePicker = ActiveSchedulePicker.END_TIME },
                onTotalTimeMinutesChange = onTotalTimeMinutesChange,
                onDefaultQuestionTimeSecChange = onDefaultQuestionTimeSecChange,
                onMaxViolationsChange = onMaxViolationsChange,
                onGraceMinutesChange = onGraceMinutesChange,
                onLeaderboardVisibilitySelected = onLeaderboardVisibilitySelected,
            )
        }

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
            SawalSwitch(
                checked = state.shuffleQuestions,
                onCheckedChange = onShuffleQuestionsChange,
                enabled = settingsEditable,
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
            SawalSwitch(
                checked = state.shuffleOptions,
                onCheckedChange = onShuffleOptionsChange,
                enabled = settingsEditable,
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

        SawalTextField(
            value = state.pickerSearchQuery,
            onValueChange = onPickerSearchChange,
            label = stringResource(R.string.label_search_questions),
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            enabled = !state.isSaving,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SawalFilterChip(
                selected = state.pickerUnitFilterId == null,
                onClick = { onPickerUnitFilterSelected(null) },
                label = stringResource(R.string.filter_all_units),
            )
            state.units.sortedBy { it.position }.forEach { unit ->
                SawalFilterChip(
                    selected = state.pickerUnitFilterId == unit.id,
                    onClick = { onPickerUnitFilterSelected(unit.id) },
                    label = unit.name,
                )
            }
            if (state.bankQuestions.any { it.unitId == null }) {
                SawalFilterChip(
                    selected = state.pickerUnitFilterId == PICKER_FILTER_UNASSIGNED,
                    onClick = { onPickerUnitFilterSelected(PICKER_FILTER_UNASSIGNED) },
                    label = stringResource(R.string.unit_unassigned),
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
        SawalCard(
            modifier = Modifier.fillMaxWidth(),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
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

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SecondaryButton(
                text = stringResource(
                    if (state.editingStatus == QuizStatus.PUBLISHED ||
                        state.editingStatus == QuizStatus.ARCHIVED
                    ) {
                        R.string.action_save_changes
                    } else {
                        R.string.action_save_as_draft
                    },
                ),
                onClick = onSaveDraftOrChanges,
                enabled = !state.isSaving,
                modifier = Modifier.weight(1f),
            )
            if (state.editingStatus != QuizStatus.PUBLISHED) {
                PrimaryButton(
                    text = stringResource(R.string.action_save_and_publish),
                    onClick = onSaveAndPublish,
                    enabled = !state.isSaving,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }

    when (activePicker) {
        ActiveSchedulePicker.START_DATE -> {
            BuilderDatePickerDialog(
                initialEpochMs = state.startsAtMillis,
                onDismiss = { activePicker = null },
                onConfirm = { pickedDate ->
                    onStartDatePicked(pickedDate)
                    activePicker = null
                },
            )
        }
        ActiveSchedulePicker.END_DATE -> {
            BuilderDatePickerDialog(
                initialEpochMs = state.endsAtMillis,
                onDismiss = { activePicker = null },
                onConfirm = { pickedDate ->
                    onEndDatePicked(pickedDate)
                    activePicker = null
                },
            )
        }
        ActiveSchedulePicker.START_TIME -> {
            BuilderTimePickerDialog(
                initialEpochMs = state.startsAtMillis,
                onDismiss = { activePicker = null },
                onConfirm = { pickedTime ->
                    onStartTimePicked(pickedTime)
                    activePicker = null
                },
            )
        }
        ActiveSchedulePicker.END_TIME -> {
            BuilderTimePickerDialog(
                initialEpochMs = state.endsAtMillis,
                onDismiss = { activePicker = null },
                onConfirm = { pickedTime ->
                    onEndTimePicked(pickedTime)
                    activePicker = null
                },
            )
        }
        null -> Unit
    }
}

@Composable
private fun LiveQuizConfigSection(
    state: QuizBuilderUiState,
    settingsEditable: Boolean,
    onPickStartDate: () -> Unit,
    onPickStartTime: () -> Unit,
    onPickEndDate: () -> Unit,
    onPickEndTime: () -> Unit,
    onTotalTimeMinutesChange: (String) -> Unit,
    onDefaultQuestionTimeSecChange: (String) -> Unit,
    onMaxViolationsChange: (String) -> Unit,
    onGraceMinutesChange: (String) -> Unit,
    onLeaderboardVisibilitySelected: (LeaderboardVisibility) -> Unit,
) {
    val hasTotalError = state.validationErrors.any {
        it is QuizRules.InvalidTotalTime || it is QuizRules.TotalTimeExceedsWindow || it is QuizRules.MissingTimingRule
    }
    val hasDefaultQError = state.validationErrors.any {
        it is QuizRules.InvalidDefaultQuestionTime || it is QuizRules.MissingTimingRule
    }
    val hasViolationsError = state.validationErrors.any { it is QuizRules.InvalidMaxViolations }
    val hasGraceError = state.validationErrors.any { it is QuizRules.InvalidGraceMinutes }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = stringResource(R.string.label_live_schedule_section),
            style = MaterialTheme.typography.titleMedium,
        )

        ScheduleRow(
            label = stringResource(R.string.label_start_datetime),
            formattedValue = state.startsAtMillis?.let { CountdownFormatter.formatLocalDateTime(it) }.orEmpty(),
            enabled = settingsEditable,
            onPickDate = onPickStartDate,
            onPickTime = onPickStartTime,
        )
        ScheduleRow(
            label = stringResource(R.string.label_end_datetime),
            formattedValue = state.endsAtMillis?.let { CountdownFormatter.formatLocalDateTime(it) }.orEmpty(),
            enabled = settingsEditable,
            onPickDate = onPickEndDate,
            onPickTime = onPickEndTime,
        )

        SawalTextField(
            value = state.totalTimeMinutesInput,
            onValueChange = onTotalTimeMinutesChange,
            label = stringResource(R.string.label_total_time_minutes),
            isError = hasTotalError,
            singleLine = true,
            enabled = settingsEditable,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )

        SawalTextField(
            value = state.defaultQuestionTimeSecInput,
            onValueChange = onDefaultQuestionTimeSecChange,
            label = stringResource(R.string.label_default_question_time_sec),
            isError = hasDefaultQError,
            singleLine = true,
            enabled = settingsEditable,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )

        SawalTextField(
            value = state.maxViolationsInput,
            onValueChange = onMaxViolationsChange,
            label = stringResource(R.string.label_max_violations),
            isError = hasViolationsError,
            singleLine = true,
            enabled = settingsEditable,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )

        SawalTextField(
            value = state.graceMinutesInput,
            onValueChange = onGraceMinutesChange,
            label = stringResource(R.string.label_grace_minutes),
            isError = hasGraceError,
            singleLine = true,
            enabled = settingsEditable,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )

        Text(
            text = stringResource(R.string.label_leaderboard_visibility),
            style = MaterialTheme.typography.titleSmall,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LeaderboardVisibility.entries.forEach { option ->
                val labelRes = when (option) {
                    LeaderboardVisibility.NAMES -> R.string.visibility_names
                    LeaderboardVisibility.INITIALS -> R.string.visibility_initials
                    LeaderboardVisibility.HIDDEN -> R.string.visibility_hidden
                }
                SawalFilterChip(
                    selected = state.leaderboardVisibility == option,
                    onClick = { onLeaderboardVisibilitySelected(option) },
                    enabled = !state.isSaving,
                    label = stringResource(labelRes),
                )
            }
        }
    }
}

@Composable
private fun ScheduleRow(
    label: String,
    formattedValue: String,
    enabled: Boolean,
    onPickDate: () -> Unit,
    onPickTime: () -> Unit,
) {
    SawalCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(text = label, style = MaterialTheme.typography.labelLarge)
            Text(
                text = formattedValue.ifEmpty { "-" },
                style = MaterialTheme.typography.bodyLarge,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(
                    text = stringResource(R.string.action_pick_date),
                    onClick = onPickDate,
                    enabled = enabled,
                    modifier = Modifier,
                )
                SecondaryButton(
                    text = stringResource(R.string.action_pick_time),
                    onClick = onPickTime,
                    enabled = enabled,
                    modifier = Modifier,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BuilderDatePickerDialog(
    initialEpochMs: Long?,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit,
) {
    val initialDate = initialEpochMs?.let { CountdownFormatter.toLocalDate(it) }
    val initialUtcMs = initialDate?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli()
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMs)

    val neo = SawalTheme.neo
    DatePickerDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.large,
        colors = DatePickerDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
        confirmButton = {
            TertiaryButton(
                text = stringResource(R.string.action_confirm),
                onClick = {
                    val millis = pickerState.selectedDateMillis
                    if (millis != null) {
                        val date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        onConfirm(date)
                    } else {
                        onDismiss()
                    }
                },
            )
        },
        dismissButton = {
            TertiaryButton(
                text = stringResource(R.string.action_cancel),
                onClick = onDismiss,
            )
        },
    ) {
        DatePicker(
            state = pickerState,
            colors = DatePickerDefaults.colors(
                containerColor = MaterialTheme.colorScheme.surface,
                selectedDayContainerColor = neo.lime,
                selectedDayContentColor = neo.onLime,
                todayDateBorderColor = neo.border,
                todayContentColor = MaterialTheme.colorScheme.onSurface,
            ),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BuilderTimePickerDialog(
    initialEpochMs: Long?,
    onDismiss: () -> Unit,
    onConfirm: (LocalTime) -> Unit,
) {
    val initialTime = initialEpochMs?.let { CountdownFormatter.toLocalTime(it) } ?: LocalTime.NOON
    val pickerState = rememberTimePickerState(
        initialHour = initialTime.hour,
        initialMinute = initialTime.minute,
        is24Hour = true,
    )

    SawalDialog(
        title = stringResource(R.string.action_pick_time),
        onDismiss = onDismiss,
        confirmButton = {
            TertiaryButton(
                text = stringResource(R.string.action_confirm),
                onClick = {
                    onConfirm(LocalTime.of(pickerState.hour, pickerState.minute))
                },
            )
        },
        dismissButton = {
            TertiaryButton(
                text = stringResource(R.string.action_cancel),
                onClick = onDismiss,
            )
        },
    ) {
        val neo = SawalTheme.neo
        TimePicker(
            state = pickerState,
            colors = TimePickerDefaults.colors(
                selectorColor = neo.lime,
                clockDialSelectedContentColor = neo.onLime,
                timeSelectorSelectedContainerColor = neo.lime,
                timeSelectorSelectedContentColor = neo.onLime,
            ),
        )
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

@Composable
private fun QuizUnitSelector(
    units: List<SubjectUnit>,
    selectedUnitId: String?,
    enabled: Boolean,
    onSelect: (String?) -> Unit,
) {
    val sortedUnits = units.sortedBy { it.position }
    val allOptionLabel = stringResource(R.string.quiz_unit_all_option)
    val options = listOf(allOptionLabel) + sortedUnits.map { it.name }
    val selectedLabel = sortedUnits.firstOrNull { it.id == selectedUnitId }?.name ?: allOptionLabel

    SelectField(
        label = stringResource(R.string.label_quiz_unit_optional),
        selectedLabel = selectedLabel,
        options = options,
        onSelectIndex = { idx ->
            onSelect(if (idx == 0) null else sortedUnits.getOrNull(idx - 1)?.id)
        },
        enabled = enabled,
    )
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
    SawalCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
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
    SawalCard(
        onClick = if (enabled) onToggle else null,
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SawalCheckbox(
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
            onKindSelected = {},
            onTitleChange = {},
            onQuizUnitSelected = {},
            onShuffleQuestionsChange = {},
            onShuffleOptionsChange = {},
            onMaxAttemptsChange = {},
            onStartDatePicked = {},
            onStartTimePicked = {},
            onEndDatePicked = {},
            onEndTimePicked = {},
            onTotalTimeMinutesChange = {},
            onDefaultQuestionTimeSecChange = {},
            onMaxViolationsChange = {},
            onGraceMinutesChange = {},
            onLeaderboardVisibilitySelected = {},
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
