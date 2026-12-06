package com.devvardhan.sawal.feature.subjects

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.ui.UiStateContent
import com.devvardhan.sawal.domain.model.Subject
import com.devvardhan.sawal.domain.model.SubjectUnit
import com.devvardhan.sawal.domain.model.UserProfile
import com.devvardhan.sawal.domain.model.UserRole
import com.devvardhan.sawal.feature.auth.InlineErrorCard

@Composable
fun SubjectDetailRouteScreen(
    subjectId: String,
    profile: UserProfile,
    onBack: () -> Unit,
    onOpenUnitQuestions: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SubjectDetailViewModel = hiltViewModel(),
) {
    LaunchedEffect(subjectId, profile.id, profile.role) {
        viewModel.configure(
            subjectId = subjectId,
            viewerRole = profile.role,
            currentUserId = profile.id,
        )
    }

    val state by viewModel.screenState.collectAsStateWithLifecycle()

    LaunchedEffect(state.mergedCompleted) {
        if (state.mergedCompleted) {
            onBack()
        }
    }

    SubjectDetailScreen(
        state = state,
        onBack = onBack,
        onRetry = viewModel::refreshUnits,
        onOpenUnitQuestions = onOpenUnitQuestions,
        onOpenRenameSubject = viewModel::openRenameSubjectDialog,
        onRenameSubjectInput = viewModel::onRenameSubjectInputChange,
        onDismissRenameSubject = viewModel::dismissRenameSubjectDialog,
        onConfirmRenameSubject = viewModel::submitRenameSubject,
        onToggleArchiveSubject = viewModel::toggleArchiveSubject,
        onOpenAddUnit = viewModel::openAddUnitDialog,
        onAddUnitInput = viewModel::onAddUnitInputChange,
        onDismissAddUnit = viewModel::dismissAddUnitDialog,
        onConfirmAddUnit = viewModel::submitAddUnit,
        onOpenRenameUnit = viewModel::openRenameUnitDialog,
        onRenameUnitInput = viewModel::onRenameUnitInputChange,
        onDismissRenameUnit = viewModel::dismissRenameUnitDialog,
        onConfirmRenameUnit = viewModel::submitRenameUnit,
        onMoveUnitUp = viewModel::moveUnitUp,
        onMoveUnitDown = viewModel::moveUnitDown,
        onOpenDeleteUnit = viewModel::openDeleteUnitDialog,
        onDismissDeleteUnit = viewModel::dismissDeleteUnitDialog,
        onConfirmDeleteUnit = viewModel::confirmDeleteUnit,
        onOpenMergePicker = viewModel::openMergePicker,
        onDismissMergePicker = viewModel::dismissMergePicker,
        onSelectMergeTarget = viewModel::selectMergeTarget,
        onDismissMergeConfirm = viewModel::dismissMergeConfirm,
        onConfirmMerge = viewModel::confirmMerge,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubjectDetailScreen(
    state: SubjectDetailScreenState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onOpenUnitQuestions: (String) -> Unit,
    onOpenRenameSubject: () -> Unit,
    onRenameSubjectInput: (String) -> Unit,
    onDismissRenameSubject: () -> Unit,
    onConfirmRenameSubject: () -> Unit,
    onToggleArchiveSubject: () -> Unit,
    onOpenAddUnit: () -> Unit,
    onAddUnitInput: (String) -> Unit,
    onDismissAddUnit: () -> Unit,
    onConfirmAddUnit: () -> Unit,
    onOpenRenameUnit: (SubjectUnit) -> Unit,
    onRenameUnitInput: (String) -> Unit,
    onDismissRenameUnit: () -> Unit,
    onConfirmRenameUnit: () -> Unit,
    onMoveUnitUp: (String) -> Unit,
    onMoveUnitDown: (String) -> Unit,
    onOpenDeleteUnit: (SubjectUnit) -> Unit,
    onDismissDeleteUnit: () -> Unit,
    onConfirmDeleteUnit: () -> Unit,
    onOpenMergePicker: () -> Unit,
    onDismissMergePicker: () -> Unit,
    onSelectMergeTarget: (Subject) -> Unit,
    onDismissMergeConfirm: () -> Unit,
    onConfirmMerge: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val model = (state.contentState as? UiState.Content)?.data

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(text = model?.subject?.name ?: stringResource(R.string.section_units_title))
                },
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (state.isRefreshing || state.isMutating) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            UiStateContent(
                state = state.contentState,
                onRetry = onRetry,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) { detail ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                ) {
                    Text(
                        text = stringResource(
                            R.string.subject_meta_format,
                            detail.subject.branch,
                            detail.subject.semester,
                            detail.subject.year,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (detail.canEditSubject || detail.canMerge) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (detail.canEditSubject) {
                                OutlinedButton(onClick = onOpenRenameSubject, enabled = !state.isMutating) {
                                    Text(stringResource(R.string.action_rename_subject))
                                }
                                OutlinedButton(onClick = onToggleArchiveSubject, enabled = !state.isMutating) {
                                    Text(
                                        stringResource(
                                            if (detail.subject.archived) {
                                                R.string.action_unarchive_subject
                                            } else {
                                                R.string.action_archive_subject
                                            },
                                        ),
                                    )
                                }
                            }
                            if (detail.canMerge) {
                                OutlinedButton(onClick = onOpenMergePicker, enabled = !state.isMutating) {
                                    Text(stringResource(R.string.action_merge_into))
                                }
                            }
                        }
                    }

                    if (state.actionError != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        InlineErrorCard(
                            message = state.actionError.asString(),
                            isNoInternet = state.actionNoInternet,
                            onRetry = onRetry,
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.section_units_title),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        if (detail.canManageUnits && !detail.subject.archived) {
                            Button(onClick = onOpenAddUnit, enabled = !state.isMutating) {
                                Text(stringResource(R.string.action_add_unit))
                            }
                        }
                    }

                    if (detail.canManageUnits && detail.units.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.hint_tap_unit_questions),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    if (detail.units.isEmpty()) {
                        EmptyState(
                            title = stringResource(R.string.section_units_title),
                            message = stringResource(
                                if (detail.canManageUnits) R.string.units_empty_manage else R.string.units_empty_student,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            itemsIndexed(items = detail.units, key = { _, unit -> unit.id }) { index, unit ->
                                UnitRowCard(
                                    unit = unit,
                                    canManageUnits = detail.canManageUnits,
                                    canDeleteUnit = detail.canDeleteUnit,
                                    canMoveUp = index > 0 && !state.isMutating,
                                    canMoveDown = index < detail.units.lastIndex && !state.isMutating,
                                    onClick = if (detail.canManageUnits) {
                                        { onOpenUnitQuestions(unit.id) }
                                    } else {
                                        null
                                    },
                                    onMoveUp = { onMoveUnitUp(unit.id) },
                                    onMoveDown = { onMoveUnitDown(unit.id) },
                                    onRename = { onOpenRenameUnit(unit) },
                                    onDelete = { onOpenDeleteUnit(unit) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.renameSubjectInput != null) {
        NameInputDialog(
            title = stringResource(R.string.dialog_rename_subject_title),
            label = stringResource(R.string.label_subject_name),
            value = state.renameSubjectInput,
            duplicateWarning = if (state.duplicateSubjectWarning) {
                stringResource(R.string.warning_duplicate_subject)
            } else {
                null
            },
            errorMessage = state.actionError?.asString(),
            isSubmitting = state.isMutating,
            onValueChange = onRenameSubjectInput,
            onDismiss = onDismissRenameSubject,
            onConfirm = onConfirmRenameSubject,
        )
    }

    if (state.addUnitInput != null) {
        NameInputDialog(
            title = stringResource(R.string.dialog_add_unit_title),
            label = stringResource(R.string.label_unit_name),
            value = state.addUnitInput,
            duplicateWarning = if (state.duplicateUnitWarning) {
                stringResource(R.string.warning_duplicate_unit)
            } else {
                null
            },
            errorMessage = state.actionError?.asString(),
            isSubmitting = state.isMutating,
            onValueChange = onAddUnitInput,
            onDismiss = onDismissAddUnit,
            onConfirm = onConfirmAddUnit,
        )
    }

    if (state.renameUnitTarget != null) {
        NameInputDialog(
            title = stringResource(R.string.dialog_rename_unit_title),
            label = stringResource(R.string.label_unit_name),
            value = state.renameUnitInput,
            duplicateWarning = if (state.duplicateUnitWarning) {
                stringResource(R.string.warning_duplicate_unit)
            } else {
                null
            },
            errorMessage = state.actionError?.asString(),
            isSubmitting = state.isMutating,
            onValueChange = onRenameUnitInput,
            onDismiss = onDismissRenameUnit,
            onConfirm = onConfirmRenameUnit,
        )
    }

    val deleteTarget = state.deleteUnitTarget
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = onDismissDeleteUnit,
            title = { Text(stringResource(R.string.dialog_delete_unit_title)) },
            text = { Text(stringResource(R.string.dialog_delete_unit_message, deleteTarget.name)) },
            confirmButton = {
                Button(onClick = onConfirmDeleteUnit, enabled = !state.isMutating) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissDeleteUnit, enabled = !state.isMutating) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (state.isMergePickerOpen && model != null) {
        AlertDialog(
            onDismissRequest = onDismissMergePicker,
            title = { Text(stringResource(R.string.dialog_merge_pick_title)) },
            text = {
                if (model.mergeTargets.isEmpty()) {
                    Text(stringResource(R.string.merge_no_targets))
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(items = model.mergeTargets, key = { _, s -> s.id }) { _, candidate ->
                            Card(
                                onClick = { onSelectMergeTarget(candidate) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(text = candidate.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = stringResource(
                                            R.string.subject_meta_format,
                                            candidate.branch,
                                            candidate.semester,
                                            candidate.year,
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = onDismissMergePicker) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    val mergeTarget = state.mergeConfirmTarget
    if (mergeTarget != null && model != null) {
        AlertDialog(
            onDismissRequest = onDismissMergeConfirm,
            title = { Text(stringResource(R.string.dialog_merge_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.dialog_merge_confirm_message,
                        model.subject.name,
                        mergeTarget.name,
                    ),
                )
            },
            confirmButton = {
                Button(onClick = onConfirmMerge, enabled = !state.isMutating) {
                    Text(stringResource(R.string.action_confirm_merge))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissMergeConfirm, enabled = !state.isMutating) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun UnitRowCard(
    unit: SubjectUnit,
    canManageUnits: Boolean,
    canDeleteUnit: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onClick: (() -> Unit)?,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
    )
    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = unit.name,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            if (canManageUnits) {
                IconButton(onClick = onMoveUp, enabled = canMoveUp) {
                    Icon(
                        imageVector = Icons.Default.ArrowUpward,
                        contentDescription = stringResource(R.string.cd_move_unit_up),
                    )
                }
                IconButton(onClick = onMoveDown, enabled = canMoveDown) {
                    Icon(
                        imageVector = Icons.Default.ArrowDownward,
                        contentDescription = stringResource(R.string.cd_move_unit_down),
                    )
                }
                IconButton(onClick = onRename) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = stringResource(R.string.cd_rename_unit),
                    )
                }
                if (canDeleteUnit) {
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = stringResource(R.string.cd_delete_unit),
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.cd_open_unit_questions),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (onClick != null) {
        Card(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
            colors = colors,
        ) {
            content()
        }
    } else {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = colors,
        ) {
            content()
        }
    }
}

@Composable
private fun NameInputDialog(
    title: String,
    label: String,
    value: String,
    duplicateWarning: String?,
    errorMessage: String?,
    isSubmitting: Boolean,
    onValueChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = value,
                    onValueChange = onValueChange,
                    label = { Text(label) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (duplicateWarning != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = duplicateWarning,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (errorMessage != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = onConfirm, enabled = !isSubmitting) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Preview(showBackground = true)
@Composable
private fun SubjectDetailPreview() {
    SawalTheme {
        SubjectDetailScreen(
            state = SubjectDetailScreenState(
                contentState = UiState.Content(
                    SubjectDetailUiModel(
                        subject = Subject("1", "CSE", 2, 3, "Data Structures", "f1", false),
                        units = listOf(
                            SubjectUnit("u1", "1", "Arrays & Lists", 0),
                            SubjectUnit("u2", "1", "Trees & Graphs", 1),
                        ),
                        mergeTargets = emptyList(),
                        canEditSubject = true,
                        canManageUnits = true,
                        canDeleteUnit = true,
                        canMerge = true,
                    ),
                ),
            ),
            onBack = {},
            onRetry = {},
            onOpenUnitQuestions = {},
            onOpenRenameSubject = {},
            onRenameSubjectInput = {},
            onDismissRenameSubject = {},
            onConfirmRenameSubject = {},
            onToggleArchiveSubject = {},
            onOpenAddUnit = {},
            onAddUnitInput = {},
            onDismissAddUnit = {},
            onConfirmAddUnit = {},
            onOpenRenameUnit = {},
            onRenameUnitInput = {},
            onDismissRenameUnit = {},
            onConfirmRenameUnit = {},
            onMoveUnitUp = {},
            onMoveUnitDown = {},
            onOpenDeleteUnit = {},
            onDismissDeleteUnit = {},
            onConfirmDeleteUnit = {},
            onOpenMergePicker = {},
            onDismissMergePicker = {},
            onSelectMergeTarget = {},
            onDismissMergeConfirm = {},
            onConfirmMerge = {},
        )
    }
}
