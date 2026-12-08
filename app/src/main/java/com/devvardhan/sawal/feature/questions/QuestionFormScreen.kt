package com.devvardhan.sawal.feature.questions

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.designsystem.PrimaryButton
import com.devvardhan.sawal.core.designsystem.SawalCard
import com.devvardhan.sawal.core.designsystem.SawalScaffold
import com.devvardhan.sawal.core.designsystem.SawalSpacing
import com.devvardhan.sawal.core.designsystem.SawalRadioButton
import com.devvardhan.sawal.core.designsystem.SawalSwitch
import com.devvardhan.sawal.core.designsystem.SawalTextField
import com.devvardhan.sawal.core.designsystem.SawalTheme
import com.devvardhan.sawal.core.designsystem.SawalTopBar
import com.devvardhan.sawal.core.designsystem.SecondaryButton
import com.devvardhan.sawal.core.designsystem.SelectField
import com.devvardhan.sawal.core.designsystem.TertiaryButton
import com.devvardhan.sawal.core.ui.ErrorState
import com.devvardhan.sawal.core.ui.LoadingState
import com.devvardhan.sawal.domain.model.SubjectUnit
import com.devvardhan.sawal.domain.util.QuestionRules
import com.devvardhan.sawal.feature.auth.InlineErrorCard

@Composable
fun QuestionFormRouteScreen(
    subjectId: String,
    unitId: String,
    questionId: String?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: QuestionFormViewModel = hiltViewModel(),
) {
    LaunchedEffect(subjectId, unitId, questionId) {
        viewModel.configure(subjectId = subjectId, unitId = unitId, questionId = questionId)
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                QuestionFormEvent.NavigateBackWithRefresh -> onBack()
            }
        }
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()

    // Track which slot triggered the system Photo Picker (-1 = question image, 0..3 = option index).
    var pendingImageTarget by remember { mutableIntStateOf(-1) }
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            val uriString = uri.toString()
            if (pendingImageTarget == -1) {
                viewModel.onQuestionImagePicked(uriString)
            } else {
                viewModel.onOptionImagePicked(pendingImageTarget, uriString)
            }
        }
    }

    fun launchPickerFor(targetIndex: Int) {
        pendingImageTarget = targetIndex
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
        )
    }

    QuestionFormScreen(
        state = state,
        onBack = onBack,
        onRetryLoad = viewModel::retryLoad,
        onUnitSelected = viewModel::onUnitSelected,
        onBodyChange = viewModel::onBodyChange,
        onPickQuestionImage = { launchPickerFor(-1) },
        onRemoveQuestionImage = viewModel::onRemoveQuestionImage,
        onOptionBodyChange = viewModel::onOptionBodyChange,
        onPickOptionImage = { index -> launchPickerFor(index) },
        onRemoveOptionImage = viewModel::onRemoveOptionImage,
        onSelectCorrectIndex = viewModel::onSelectCorrectIndex,
        onAddOption = viewModel::onAddOption,
        onRemoveOption = viewModel::onRemoveOption,
        onExplanationChange = viewModel::onExplanationChange,
        onTimeLimitChange = viewModel::onTimeLimitChange,
        onLockOptionOrderChange = viewModel::onLockOptionOrderChange,
        onSave = { viewModel.onSave(addAnother = false) },
        onSaveAndAddNext = { viewModel.onSave(addAnother = true) },
        onDuplicate = viewModel::onDuplicate,
        modifier = modifier,
    )
}

@Composable
fun QuestionFormScreen(
    state: QuestionFormUiState,
    onBack: () -> Unit,
    onRetryLoad: () -> Unit,
    onUnitSelected: (String?) -> Unit,
    onBodyChange: (String) -> Unit,
    onPickQuestionImage: () -> Unit,
    onRemoveQuestionImage: () -> Unit,
    onOptionBodyChange: (Int, String) -> Unit,
    onPickOptionImage: (Int) -> Unit,
    onRemoveOptionImage: (Int) -> Unit,
    onSelectCorrectIndex: (Int) -> Unit,
    onAddOption: () -> Unit,
    onRemoveOption: (Int) -> Unit,
    onExplanationChange: (String) -> Unit,
    onTimeLimitChange: (String) -> Unit,
    onLockOptionOrderChange: (Boolean) -> Unit,
    onSave: () -> Unit,
    onSaveAndAddNext: () -> Unit,
    onDuplicate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SawalScaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            SawalTopBar(
                title = stringResource(
                    if (state.isEditing) {
                        R.string.question_form_title_edit
                    } else {
                        R.string.question_form_title_create
                    },
                ),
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
                Text(
                    text = stringResource(R.string.status_saving_question),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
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
                else -> {
                    QuestionFormBody(
                        state = state,
                        onUnitSelected = onUnitSelected,
                        onBodyChange = onBodyChange,
                        onPickQuestionImage = onPickQuestionImage,
                        onRemoveQuestionImage = onRemoveQuestionImage,
                        onOptionBodyChange = onOptionBodyChange,
                        onPickOptionImage = onPickOptionImage,
                        onRemoveOptionImage = onRemoveOptionImage,
                        onSelectCorrectIndex = onSelectCorrectIndex,
                        onAddOption = onAddOption,
                        onRemoveOption = onRemoveOption,
                        onExplanationChange = onExplanationChange,
                        onTimeLimitChange = onTimeLimitChange,
                        onLockOptionOrderChange = onLockOptionOrderChange,
                        onSave = onSave,
                        onSaveAndAddNext = onSaveAndAddNext,
                        onDuplicate = onDuplicate,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun QuestionFormBody(
    state: QuestionFormUiState,
    onUnitSelected: (String?) -> Unit,
    onBodyChange: (String) -> Unit,
    onPickQuestionImage: () -> Unit,
    onRemoveQuestionImage: () -> Unit,
    onOptionBodyChange: (Int, String) -> Unit,
    onPickOptionImage: (Int) -> Unit,
    onRemoveOptionImage: (Int) -> Unit,
    onSelectCorrectIndex: (Int) -> Unit,
    onAddOption: () -> Unit,
    onRemoveOption: (Int) -> Unit,
    onExplanationChange: (String) -> Unit,
    onTimeLimitChange: (String) -> Unit,
    onLockOptionOrderChange: (Boolean) -> Unit,
    onSave: () -> Unit,
    onSaveAndAddNext: () -> Unit,
    onDuplicate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    val hasQuestionBodyError = state.validationErrors.any {
        it is QuestionRules.MissingQuestionContent || it is QuestionRules.QuestionBodyTooLong
    }
    val hasExplanationError = state.validationErrors.any { it is QuestionRules.ExplanationTooLong }
    val hasTimeLimitError = state.validationErrors.any { it is QuestionRules.InvalidTimeLimit }

    Column(
        modifier = modifier
            .imePadding()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.statusBanner != null) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = state.statusBanner.asString(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        if (state.errorMessage != null) {
            InlineErrorCard(
                message = state.errorMessage.asString(),
                isNoInternet = state.isNoInternet,
                onRetry = onSave,
            )
        }

        if (state.units.isNotEmpty()) {
            UnitSelectorDropdown(
                units = state.units,
                selectedUnitId = state.selectedUnitId,
                enabled = !state.isSaving,
                onSelect = onUnitSelected,
            )
        }

        SawalTextField(
            value = state.body,
            onValueChange = onBodyChange,
            label = stringResource(R.string.label_question_text),
            isError = hasQuestionBodyError,
            singleLine = false,
            minLines = 3,
            maxLines = 8,
            enabled = !state.isSaving,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            SecondaryButton(
                text = stringResource(R.string.action_insert_code),
                leadingIcon = Icons.Default.Code,
                enabled = !state.isSaving,
                onClick = {
                    val trimmed = state.body.trimEnd()
                    val snippet = "```\n\n```"
                    val updated = if (trimmed.isEmpty()) snippet else "$trimmed\n$snippet"
                    onBodyChange(updated)
                },
            )
        }

        QuestionImagePickerBlock(
            title = stringResource(R.string.label_question_image_section),
            image = state.questionImage,
            contentDescription = stringResource(R.string.cd_question_image_preview),
            enabled = !state.isSaving,
            onPickImage = onPickQuestionImage,
            onRemoveImage = onRemoveQuestionImage,
        )

        HorizontalDivider()

        Text(
            text = stringResource(R.string.label_options_section),
            style = MaterialTheme.typography.titleMedium,
        )

        state.options.forEachIndexed { index, option ->
            val letter = ('A' + index).toString()
            val optionError = state.validationErrors.any { it.optionIndex == index }
            val radioCd = stringResource(R.string.cd_mark_option_correct, letter)

            SawalCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SawalRadioButton(
                            selected = state.correctIndex == index,
                            onClick = { onSelectCorrectIndex(index) },
                            enabled = !state.isSaving,
                            modifier = Modifier.semantics { contentDescription = radioCd },
                        )
                        SawalTextField(
                            value = option.body,
                            onValueChange = { onOptionBodyChange(index, it) },
                            label = stringResource(R.string.option_label_format, letter),
                            placeholder = stringResource(R.string.label_option_text_hint),
                            isError = optionError,
                            singleLine = false,
                            maxLines = 3,
                            enabled = !state.isSaving,
                            modifier = Modifier.weight(1f),
                        )
                        if (state.options.size > QuestionRules.MIN_OPTIONS) {
                            IconButton(
                                onClick = { onRemoveOption(index) },
                                enabled = !state.isSaving,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = stringResource(R.string.cd_remove_option),
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    if (option.image !is ImageSelection.None) {
                        QuestionImageView(
                            image = option.image,
                            contentDescription = stringResource(R.string.cd_option_image_preview, index + 1),
                            maxHeight = 120.dp,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TertiaryButton(
                            text = stringResource(
                                if (option.image is ImageSelection.None) {
                                    R.string.action_pick_image
                                } else {
                                    R.string.action_change_image
                                },
                            ),
                            onClick = { onPickOptionImage(index) },
                            enabled = !state.isSaving,
                        )
                        if (option.image !is ImageSelection.None) {
                            TertiaryButton(
                                text = stringResource(R.string.action_remove_image),
                                onClick = { onRemoveOptionImage(index) },
                                enabled = !state.isSaving,
                            )
                        }
                    }
            }
        }

        if (state.options.size < QuestionRules.MAX_OPTIONS) {
            SecondaryButton(
                text = stringResource(R.string.action_add_option),
                leadingIcon = Icons.Default.Add,
                onClick = onAddOption,
                enabled = !state.isSaving,
            )
        }

        HorizontalDivider()

        SawalTextField(
            value = state.explanation,
            onValueChange = onExplanationChange,
            label = stringResource(R.string.label_explanation_optional),
            isError = hasExplanationError,
            singleLine = false,
            minLines = 2,
            maxLines = 4,
            enabled = !state.isSaving,
            supportingText = stringResource(
                R.string.char_counter_format,
                state.explanation.trim().length,
                QuestionRules.MAX_EXPLANATION_LENGTH,
            ),
        )

        SawalTextField(
            value = state.timeLimitInput,
            onValueChange = onTimeLimitChange,
            label = stringResource(R.string.label_time_limit_optional),
            isError = hasTimeLimitError,
            singleLine = true,
            enabled = !state.isSaving,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.label_lock_option_order),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = stringResource(R.string.hint_lock_option_order),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SawalSwitch(
                checked = state.lockOptionOrder,
                onCheckedChange = onLockOptionOrderChange,
                enabled = !state.isSaving,
            )
        }

        HorizontalDivider()

        QuestionStudentPreviewCard(
            body = state.body,
            questionImage = state.questionImage,
            options = state.options,
            timeLimitSec = state.parsedPreviewTimeLimit,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SawalSpacing.sm),
        ) {
            PrimaryButton(
                text = stringResource(R.string.action_save),
                onClick = onSave,
                enabled = !state.isSaving,
                modifier = Modifier.weight(1f),
            )
            SecondaryButton(
                text = stringResource(R.string.action_save_and_add_next),
                onClick = onSaveAndAddNext,
                enabled = !state.isSaving,
                modifier = Modifier.weight(1f),
            )
        }

        if (state.isEditing) {
            SecondaryButton(
                text = stringResource(R.string.action_duplicate),
                leadingIcon = Icons.Default.ContentCopy,
                onClick = onDuplicate,
                enabled = !state.isSaving,
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun UnitSelectorDropdown(
    units: List<SubjectUnit>,
    selectedUnitId: String?,
    enabled: Boolean,
    onSelect: (String?) -> Unit,
) {
    val selectedName = units.firstOrNull { it.id == selectedUnitId }?.name
        ?: stringResource(R.string.unit_unassigned)

    SelectField(
        label = stringResource(R.string.label_unit),
        selectedLabel = selectedName,
        options = units.map { it.name },
        onSelectIndex = { idx -> onSelect(units.getOrNull(idx)?.id) },
        enabled = enabled,
    )
}

@Composable
private fun QuestionImagePickerBlock(
    title: String,
    image: ImageSelection,
    contentDescription: String,
    enabled: Boolean,
    onPickImage: () -> Unit,
    onRemoveImage: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (image !is ImageSelection.None) {
            Spacer(modifier = Modifier.height(6.dp))
            QuestionImageView(
                image = image,
                contentDescription = contentDescription,
                maxHeight = 180.dp,
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton(
                text = stringResource(
                    if (image is ImageSelection.None) {
                        R.string.action_pick_image
                    } else {
                        R.string.action_change_image
                    },
                ),
                leadingIcon = Icons.Default.Image,
                onClick = onPickImage,
                enabled = enabled,
                modifier = Modifier,
            )
            if (image !is ImageSelection.None) {
                TertiaryButton(
                    text = stringResource(R.string.action_remove_image),
                    onClick = onRemoveImage,
                    enabled = enabled,
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun QuestionFormPreview() {
    SawalTheme {
        QuestionFormScreen(
            state = QuestionFormUiState(
                subjectId = "s1",
                units = listOf(SubjectUnit("u1", "s1", "Process Scheduling", 0)),
                selectedUnitId = "u1",
                body = "Which scheduling algorithm gives minimum average waiting time?",
                options = listOf(
                    OptionDraft(key = "1", body = "SJF"),
                    OptionDraft(key = "2", body = "FCFS"),
                    OptionDraft(key = "3", body = "Round Robin"),
                    OptionDraft(key = "4", body = "All of the above"),
                ),
                correctIndex = 0,
                explanation = "Shortest Job First is provably optimal for average waiting time.",
                timeLimitInput = "60",
                lockOptionOrder = true,
            ),
            onBack = {},
            onRetryLoad = {},
            onUnitSelected = {},
            onBodyChange = {},
            onPickQuestionImage = {},
            onRemoveQuestionImage = {},
            onOptionBodyChange = { _, _ -> },
            onPickOptionImage = {},
            onRemoveOptionImage = {},
            onSelectCorrectIndex = {},
            onAddOption = {},
            onRemoveOption = {},
            onExplanationChange = {},
            onTimeLimitChange = {},
            onLockOptionOrderChange = {},
            onSave = {},
            onSaveAndAddNext = {},
            onDuplicate = {},
        )
    }
}
