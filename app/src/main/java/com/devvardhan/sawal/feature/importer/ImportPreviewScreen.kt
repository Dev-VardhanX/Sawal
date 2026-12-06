package com.devvardhan.sawal.feature.importer

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.designsystem.SawalTheme
import com.devvardhan.sawal.core.ui.EmptyState
import com.devvardhan.sawal.core.ui.ErrorState
import com.devvardhan.sawal.core.ui.LoadingState
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.domain.importer.ImportIssue
import com.devvardhan.sawal.domain.importer.ImportQuestionDraft
import com.devvardhan.sawal.domain.importer.ImportSourceKind
import com.devvardhan.sawal.domain.importer.ImportWarning
import com.devvardhan.sawal.feature.auth.InlineErrorCard

@Composable
fun ImportPreviewRouteScreen(
    subjectId: String,
    unitId: String,
    sourceKind: ImportSourceKind,
    uriStrings: List<String>,
    draftKey: String,
    onCompleted: (addedCount: Int) -> Unit,
    onCancelled: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ImportPreviewViewModel = hiltViewModel(),
) {
    LaunchedEffect(subjectId, unitId, sourceKind, uriStrings, draftKey) {
        viewModel.configure(
            subjectId = subjectId,
            unitId = unitId,
            sourceKind = sourceKind,
            uriStrings = uriStrings,
            draftKey = draftKey,
        )
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is ImportPreviewEvent.Completed -> onCompleted(event.addedCount)
                ImportPreviewEvent.Cancelled -> onCancelled()
            }
        }
    }

    val state by viewModel.screenState.collectAsStateWithLifecycle()

    BackHandler(enabled = !state.isSaving) {
        viewModel.requestCancel()
    }

    ImportPreviewScreen(
        state = state,
        onBack = viewModel::requestCancel,
        onRetryLoad = viewModel::retryLoad,
        onToggleNeedsAttentionOnly = viewModel::toggleNeedsAttentionOnly,
        onUpdateBody = viewModel::updateBody,
        onUpdateOption = viewModel::updateOption,
        onAddOption = viewModel::addOption,
        onRemoveOption = viewModel::removeOption,
        onSelectCorrectOption = viewModel::selectCorrectOption,
        onUpdateExplanation = viewModel::updateExplanation,
        onSetLockOptionOrder = viewModel::setLockOptionOrder,
        onToggleInclude = viewModel::toggleInclude,
        onDeleteDraft = viewModel::deleteDraft,
        onSaveIncluded = viewModel::saveIncluded,
        onStopSaving = viewModel::cancelSaving,
        onDismissDiscardConfirm = viewModel::dismissDiscardConfirm,
        onConfirmDiscard = viewModel::confirmDiscard,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportPreviewScreen(
    state: ImportPreviewScreenState,
    onBack: () -> Unit,
    onRetryLoad: () -> Unit,
    onToggleNeedsAttentionOnly: () -> Unit,
    onUpdateBody: (String, String) -> Unit,
    onUpdateOption: (String, Int, String) -> Unit,
    onAddOption: (String) -> Unit,
    onRemoveOption: (String, Int) -> Unit,
    onSelectCorrectOption: (String, Int) -> Unit,
    onUpdateExplanation: (String, String) -> Unit,
    onSetLockOptionOrder: (String, Boolean) -> Unit,
    onToggleInclude: (String) -> Unit,
    onDeleteDraft: (String) -> Unit,
    onSaveIncluded: () -> Unit,
    onStopSaving: () -> Unit,
    onDismissDiscardConfirm: () -> Unit,
    onConfirmDiscard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val content = (state.contentState as? UiState.Content)?.data

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.import_preview_title)) },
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
        bottomBar = {
            if (content != null) {
                ImportBottomActionBar(
                    isSaving = state.isSaving,
                    saveProgressDone = state.saveProgressDone,
                    saveProgressTotal = state.saveProgressTotal,
                    includedReadyCount = content.includedReadyCount,
                    hasPartialFailure = content.hasPartialFailure,
                    onCancel = onBack,
                    onSaveIncluded = onSaveIncluded,
                    onStopSaving = onStopSaving,
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (state.isSaving) {
                val progress = if (state.saveProgressTotal > 0) {
                    state.saveProgressDone.toFloat() / state.saveProgressTotal.toFloat()
                } else {
                    0f
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (state.actionError != null) {
                InlineErrorCard(
                    message = state.actionError.asString(),
                    isNoInternet = state.actionNoInternet,
                    onRetry = if (!state.isSaving) onSaveIncluded else null,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }

            when (val loadState = state.contentState) {
                is UiState.Loading -> LoadingState(modifier = Modifier.weight(1f))
                is UiState.NoInternet -> ErrorState(
                    title = stringResource(R.string.error_no_internet_title),
                    message = stringResource(R.string.error_no_internet),
                    onRetry = onRetryLoad,
                    modifier = Modifier.weight(1f),
                )
                is UiState.Error -> ErrorState(
                    message = loadState.message.asString(),
                    onRetry = onRetryLoad,
                    modifier = Modifier.weight(1f),
                )
                is UiState.Empty -> EmptyState(
                    title = stringResource(R.string.import_empty_title),
                    message = stringResource(R.string.import_empty_message),
                    modifier = Modifier.weight(1f),
                )
                is UiState.Content -> {
                    ImportPreviewContentList(
                        content = loadState.data,
                        isSaving = state.isSaving,
                        onToggleNeedsAttentionOnly = onToggleNeedsAttentionOnly,
                        onUpdateBody = onUpdateBody,
                        onUpdateOption = onUpdateOption,
                        onAddOption = onAddOption,
                        onRemoveOption = onRemoveOption,
                        onSelectCorrectOption = onSelectCorrectOption,
                        onUpdateExplanation = onUpdateExplanation,
                        onSetLockOptionOrder = onSetLockOptionOrder,
                        onToggleInclude = onToggleInclude,
                        onDeleteDraft = onDeleteDraft,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }

    if (state.showDiscardConfirm) {
        AlertDialog(
            onDismissRequest = onDismissDiscardConfirm,
            title = { Text(stringResource(R.string.import_discard_title)) },
            text = { Text(stringResource(R.string.import_discard_message)) },
            confirmButton = {
                Button(onClick = onConfirmDiscard) {
                    Text(stringResource(R.string.import_discard_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissDiscardConfirm) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun ImportPreviewContentList(
    content: ImportPreviewContent,
    isSaving: Boolean,
    onToggleNeedsAttentionOnly: () -> Unit,
    onUpdateBody: (String, String) -> Unit,
    onUpdateOption: (String, Int, String) -> Unit,
    onAddOption: (String) -> Unit,
    onRemoveOption: (String, Int) -> Unit,
    onSelectCorrectOption: (String, Int) -> Unit,
    onUpdateExplanation: (String, String) -> Unit,
    onSetLockOptionOrder: (String, Boolean) -> Unit,
    onToggleInclude: (String) -> Unit,
    onDeleteDraft: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "summary-header") {
            Spacer(modifier = Modifier.height(6.dp))
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(
                            R.string.import_summary_format,
                            content.totalFound,
                            content.readyCount,
                            content.needsAttentionCount,
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    if (content.imagesSkipped > 0) {
                        Text(
                            text = stringResource(
                                R.string.import_images_skipped_format,
                                content.imagesSkipped,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                    content.warnings.forEach { warning ->
                        val msgRes = when (warning) {
                            ImportWarning.PASTED_TEXT_TRUNCATED -> R.string.import_warning_pasted_truncated
                            ImportWarning.PDF_PAGES_TRUNCATED -> R.string.import_warning_pdf_pages_truncated
                            ImportWarning.OCR_PAGES_TRUNCATED -> R.string.import_warning_ocr_pages_truncated
                            ImportWarning.PHOTOS_TRUNCATED -> R.string.import_warning_photos_truncated
                            ImportWarning.QUESTIONS_CAPPED -> R.string.import_warning_questions_capped
                        }
                        Text(
                            text = stringResource(msgRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
        }

        item(key = "filter-row") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = content.needsAttentionOnly,
                    onClick = onToggleNeedsAttentionOnly,
                    enabled = !isSaving,
                    label = { Text(stringResource(R.string.import_filter_needs_attention)) },
                )
            }
        }

        if (content.visibleDrafts.isEmpty()) {
            item(key = "empty-filtered") {
                EmptyState(
                    title = stringResource(R.string.import_preview_title),
                    message = stringResource(R.string.import_empty_filter_message),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                )
            }
        } else {
            itemsIndexed(
                items = content.visibleDrafts,
                key = { _, item -> item.draftId },
            ) { index, draft ->
                ImportQuestionCard(
                    displayIndex = index + 1,
                    draft = draft,
                    enabled = !isSaving,
                    onUpdateBody = { onUpdateBody(draft.draftId, it) },
                    onUpdateOption = { optIdx, value -> onUpdateOption(draft.draftId, optIdx, value) },
                    onAddOption = { onAddOption(draft.draftId) },
                    onRemoveOption = { optIdx -> onRemoveOption(draft.draftId, optIdx) },
                    onSelectCorrectOption = { optIdx -> onSelectCorrectOption(draft.draftId, optIdx) },
                    onUpdateExplanation = { onUpdateExplanation(draft.draftId, it) },
                    onSetLockOptionOrder = { locked -> onSetLockOptionOrder(draft.draftId, locked) },
                    onToggleInclude = { onToggleInclude(draft.draftId) },
                    onDelete = { onDeleteDraft(draft.draftId) },
                )
            }
        }

        item(key = "bottom-pad") { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ImportQuestionCard(
    displayIndex: Int,
    draft: ImportQuestionDraft,
    enabled: Boolean,
    onUpdateBody: (String) -> Unit,
    onUpdateOption: (Int, String) -> Unit,
    onAddOption: () -> Unit,
    onRemoveOption: (Int) -> Unit,
    onSelectCorrectOption: (Int) -> Unit,
    onUpdateExplanation: (String) -> Unit,
    onSetLockOptionOrder: (Boolean) -> Unit,
    onToggleInclude: () -> Unit,
    onDelete: () -> Unit,
) {
    var showSourceText by remember(draft.draftId) { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (draft.saveErrorMessage != null) {
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            },
        ),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = draft.isIncluded && !draft.hasBlockingIssues,
                        onCheckedChange = { onToggleInclude() },
                        enabled = enabled && !draft.hasBlockingIssues,
                    )
                    Column {
                        Text(
                            text = stringResource(
                                R.string.import_card_title_format,
                                draft.questionNumber ?: displayIndex,
                            ),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = if (draft.hasBlockingIssues) {
                                stringResource(R.string.import_blocked_hint)
                            } else {
                                stringResource(R.string.import_include_checkbox)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (draft.hasBlockingIssues) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
                IconButton(onClick = onDelete, enabled = enabled) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = stringResource(R.string.import_cd_delete_card),
                    )
                }
            }

            if (draft.issues.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    draft.issues.forEach { issue ->
                        SuggestionChip(
                            onClick = {},
                            label = {
                                Text(
                                    text = stringResource(issueLabelRes(issue)),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            },
                            colors = SuggestionChipDefaults.suggestionChipColors(
                                containerColor = if (issue.isBlocking) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    MaterialTheme.colorScheme.tertiaryContainer
                                },
                                labelColor = if (issue.isBlocking) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                },
                            ),
                        )
                    }
                }
            }

            val saveErrorResId = ImportPreviewViewModel.decodeSaveErrorResId(draft.saveErrorMessage)
            if (draft.saveErrorMessage != null) {
                Text(
                    text = if (saveErrorResId != null) {
                        stringResource(saveErrorResId)
                    } else {
                        draft.saveErrorMessage
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            if (draft.sourceText.isNotBlank()) {
                TextButton(onClick = { showSourceText = !showSourceText }) {
                    Text(
                        text = stringResource(
                            if (showSourceText) {
                                R.string.import_source_text_toggle_hide
                            } else {
                                R.string.import_source_text_toggle_show
                            },
                        ),
                    )
                }
                if (showSourceText) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = draft.sourceText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(8.dp),
                        )
                    }
                }
            }

            OutlinedTextField(
                value = draft.body,
                onValueChange = onUpdateBody,
                enabled = enabled,
                label = { Text(stringResource(R.string.label_question_text)) },
                modifier = Modifier.fillMaxWidth(),
            )

            draft.options.forEachIndexed { optIdx, optText ->
                val optionLetter = ('A' + optIdx).toString()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    RadioButton(
                        selected = draft.correctIndex == optIdx,
                        onClick = { onSelectCorrectOption(optIdx) },
                        enabled = enabled,
                    )
                    OutlinedTextField(
                        value = optText,
                        onValueChange = { onUpdateOption(optIdx, it) },
                        enabled = enabled,
                        label = {
                            Text(stringResource(R.string.import_option_label_format, optionLetter))
                        },
                        modifier = Modifier.weight(1f),
                    )
                    if (draft.options.size > 2 || optIdx >= 2) {
                        IconButton(
                            onClick = { onRemoveOption(optIdx) },
                            enabled = enabled,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.cd_remove_option),
                            )
                        }
                    }
                }
            }

            if (draft.options.size < 4) {
                TextButton(onClick = onAddOption, enabled = enabled) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                    )
                    Text(stringResource(R.string.import_add_option))
                }
            }

            OutlinedTextField(
                value = draft.explanation,
                onValueChange = onUpdateExplanation,
                enabled = enabled,
                label = { Text(stringResource(R.string.label_explanation_optional)) },
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.import_lock_option_order),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Switch(
                    checked = draft.lockOptionOrder,
                    onCheckedChange = onSetLockOptionOrder,
                    enabled = enabled,
                )
            }
        }
    }
}

@Composable
private fun ImportBottomActionBar(
    isSaving: Boolean,
    saveProgressDone: Int,
    saveProgressTotal: Int,
    includedReadyCount: Int,
    hasPartialFailure: Boolean,
    onCancel: () -> Unit,
    onSaveIncluded: () -> Unit,
    onStopSaving: () -> Unit,
) {
    Surface(
        tonalElevation = 3.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (isSaving) {
                Text(
                    text = stringResource(
                        R.string.import_saving_progress_format,
                        saveProgressDone,
                        saveProgressTotal,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(onClick = onStopSaving) {
                    Text(stringResource(R.string.import_stop_saving))
                }
            } else {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = onSaveIncluded,
                    enabled = includedReadyCount > 0,
                    modifier = Modifier.weight(1.6f),
                ) {
                    val label = when {
                        hasPartialFailure -> stringResource(R.string.import_retry_failed_format, includedReadyCount)
                        includedReadyCount == 1 -> stringResource(R.string.import_add_one_question)
                        else -> stringResource(R.string.import_add_questions_format, includedReadyCount)
                    }
                    Text(label)
                }
            }
        }
    }
}

private fun issueLabelRes(issue: ImportIssue): Int = when (issue) {
    ImportIssue.EMPTY_QUESTION -> R.string.import_issue_empty_question
    ImportIssue.MISSING_ANSWER -> R.string.import_issue_missing_answer
    ImportIssue.AMBIGUOUS_ANSWER -> R.string.import_issue_ambiguous_answer
    ImportIssue.FEWER_THAN_TWO_OPTIONS -> R.string.import_issue_fewer_options
    ImportIssue.MORE_THAN_FOUR_OPTIONS -> R.string.import_issue_more_options
    ImportIssue.TOO_LONG -> R.string.import_issue_too_long
    ImportIssue.DUPLICATE_IN_FILE -> R.string.import_issue_dup_file
    ImportIssue.DUPLICATE_IN_BANK -> R.string.import_issue_dup_bank
}

@Preview(showBackground = true)
@Composable
private fun ImportPreviewScreenPreview() {
    SawalTheme {
        val sample = ImportQuestionDraft(
            draftId = "d-1",
            questionNumber = 1,
            body = "Which structure uses FIFO?",
            options = listOf("Stack", "Queue", "Tree", "Graph"),
            correctIndex = 1,
            explanation = "First-in first-out.",
            sourceText = "1. Which structure uses FIFO?\nA) Stack B) Queue C) Tree D) Graph\nAns: B",
            issues = emptyList(),
        )
        ImportPreviewScreen(
            state = ImportPreviewScreenState(
                contentState = UiState.Content(
                    ImportPreviewContent(
                        drafts = listOf(sample),
                        visibleDrafts = listOf(sample),
                        totalFound = 1,
                        readyCount = 1,
                        needsAttentionCount = 0,
                        includedReadyCount = 1,
                        needsAttentionOnly = false,
                        imagesSkipped = 0,
                        warnings = emptyList(),
                        hasMadeEdits = false,
                        hasPartialFailure = false,
                    ),
                ),
            ),
            onBack = {},
            onRetryLoad = {},
            onToggleNeedsAttentionOnly = {},
            onUpdateBody = { _, _ -> },
            onUpdateOption = { _, _, _ -> },
            onAddOption = {},
            onRemoveOption = { _, _ -> },
            onSelectCorrectOption = { _, _ -> },
            onUpdateExplanation = { _, _ -> },
            onSetLockOptionOrder = { _, _ -> },
            onToggleInclude = {},
            onDeleteDraft = {},
            onSaveIncluded = {},
            onStopSaving = {},
            onDismissDiscardConfirm = {},
            onConfirmDiscard = {},
        )
    }
}
