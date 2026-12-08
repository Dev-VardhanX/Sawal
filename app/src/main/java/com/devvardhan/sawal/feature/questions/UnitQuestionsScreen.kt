package com.devvardhan.sawal.feature.questions

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.devvardhan.sawal.core.designsystem.ConfirmDialog
import com.devvardhan.sawal.core.designsystem.EmptyState
import com.devvardhan.sawal.core.designsystem.FormattedQuestionText
import com.devvardhan.sawal.core.designsystem.ListRow
import com.devvardhan.sawal.core.designsystem.PrimaryButton
import com.devvardhan.sawal.core.designsystem.SawalBottomSheet
import com.devvardhan.sawal.core.designsystem.SawalCard
import com.devvardhan.sawal.core.designsystem.SawalFab
import com.devvardhan.sawal.core.designsystem.SawalScaffold
import com.devvardhan.sawal.core.designsystem.SawalSnackbarHost
import com.devvardhan.sawal.core.designsystem.SawalSpacing
import com.devvardhan.sawal.core.designsystem.SawalTopBar
import com.devvardhan.sawal.core.designsystem.SawalTopBarAction
import com.devvardhan.sawal.core.designsystem.SecondaryButton
import com.devvardhan.sawal.core.designsystem.UiStateContent
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.designsystem.SawalTheme
import com.devvardhan.sawal.core.ui.EmptyState
import com.devvardhan.sawal.core.ui.ErrorState
import com.devvardhan.sawal.core.ui.LoadingState
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.domain.importer.ImportLimits
import com.devvardhan.sawal.domain.model.Question
import com.devvardhan.sawal.domain.model.QuestionOption
import com.devvardhan.sawal.domain.model.QuestionType
import com.devvardhan.sawal.domain.model.UserProfile
import com.devvardhan.sawal.domain.model.UserRole
import com.devvardhan.sawal.feature.auth.InlineErrorCard

@Composable
fun UnitQuestionsRouteScreen(
    subjectId: String,
    unitId: String,
    profile: UserProfile,
    onBack: () -> Unit,
    onAddQuestion: () -> Unit,
    onEditQuestion: (String) -> Unit,
    modifier: Modifier = Modifier,
    onImportPaste: () -> Unit = {},
    onImportDocx: (String) -> Unit = {},
    onImportPdf: (String) -> Unit = {},
    onImportPhotos: (List<String>) -> Unit = {},
    onOpenFormatGuide: () -> Unit = {},
    importAddedCount: Int? = null,
    onImportNoticeShown: () -> Unit = {},
    viewModel: UnitQuestionsViewModel = hiltViewModel(),
) {
    LaunchedEffect(subjectId, unitId, profile.id, profile.role) {
        viewModel.configure(
            subjectId = subjectId,
            unitId = unitId,
            viewerRole = profile.role,
            currentUserId = profile.id,
        )
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refresh()
    }

    val context = LocalContext.current
    val resources = LocalResources.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showImportSheet by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(importAddedCount) {
        if (importAddedCount != null && importAddedCount > 0) {
            viewModel.refresh()
            val msg = if (importAddedCount == 1) {
                resources.getString(R.string.import_added_one_success)
            } else {
                resources.getString(R.string.import_added_success_format, importAddedCount)
            }
            snackbarHostState.showSnackbar(msg)
            onImportNoticeShown()
        }
    }

    val docxLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            onImportDocx(uri.toString())
        }
    }

    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            onImportPdf(uri.toString())
        }
    }

    val photosLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(ImportLimits.MAX_OCR_PHOTOS),
    ) { uris ->
        if (uris.isNotEmpty()) {
            onImportPhotos(uris.map { it.toString() })
        }
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val canImport = profile.role == UserRole.FACULTY || profile.role == UserRole.ADMIN

    UnitQuestionsScreen(
        state = state,
        canImport = canImport,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onRefresh = viewModel::refresh,
        onAddQuestion = onAddQuestion,
        onEditQuestion = onEditQuestion,
        onOpenImportSheet = { showImportSheet = true },
        onOpenRemoveDialog = viewModel::openRemoveDialog,
        onDismissRemoveDialog = viewModel::dismissRemoveDialog,
        onConfirmRemove = viewModel::confirmRemove,
        modifier = modifier,
    )

    if (showImportSheet && canImport) {
        ImportSourceSheet(
            onDismiss = { showImportSheet = false },
            onPasteText = {
                showImportSheet = false
                onImportPaste()
            },
            onPickDocx = {
                showImportSheet = false
                docxLauncher.launch(
                    arrayOf("application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
                )
            },
            onPickPdf = {
                showImportSheet = false
                pdfLauncher.launch(arrayOf("application/pdf"))
            },
            onPickPhotos = {
                showImportSheet = false
                photosLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
            },
            onFormatGuide = {
                showImportSheet = false
                onOpenFormatGuide()
            },
        )
    }
}

@Composable
fun UnitQuestionsScreen(
    state: UnitQuestionsUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onAddQuestion: () -> Unit,
    onEditQuestion: (String) -> Unit,
    onOpenRemoveDialog: (QuestionItemUi) -> Unit,
    onDismissRemoveDialog: () -> Unit,
    onConfirmRemove: () -> Unit,
    modifier: Modifier = Modifier,
    canImport: Boolean = false,
    onOpenImportSheet: () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val topBarActions = buildList {
        if (canImport) {
            add(
                SawalTopBarAction(
                    label = stringResource(R.string.action_import),
                    onClick = onOpenImportSheet,
                ),
            )
        }
        add(
            SawalTopBarAction(
                label = stringResource(R.string.cd_refresh_questions),
                icon = Icons.Default.Refresh,
                onClick = onRefresh,
                enabled = !state.isRefreshing,
            ),
        )
    }

    SawalScaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SawalSnackbarHost(snackbarHostState) },
        topBar = {
            SawalTopBar(
                title = state.unitName.ifBlank { stringResource(R.string.questions_screen_title) },
                subtitle = state.subjectName.takeIf { it.isNotBlank() },
                onBack = onBack,
                actions = topBarActions,
            )
        },
        floatingActionButton = {
            SawalFab(
                icon = Icons.Default.Add,
                contentDescription = stringResource(R.string.action_add_question_short),
                onClick = onAddQuestion,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (state.isRefreshing || state.isRemoving) {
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

            when (val qState = state.questionsState) {
                is UiState.Loading -> LoadingState(modifier = Modifier.weight(1f))
                is UiState.NoInternet -> ErrorState(
                    title = stringResource(R.string.error_no_internet_title),
                    message = stringResource(R.string.error_no_internet),
                    onRetry = onRefresh,
                    modifier = Modifier.weight(1f),
                )
                is UiState.Error -> ErrorState(
                    message = qState.message.asString(),
                    onRetry = onRefresh,
                    modifier = Modifier.weight(1f),
                )
                is UiState.Empty -> Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    EmptyState(
                        title = stringResource(R.string.questions_empty_title),
                        message = stringResource(R.string.questions_empty_message),
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    PrimaryButton(
                        text = stringResource(R.string.action_add_question),
                        onClick = onAddQuestion,
                        modifier = Modifier.padding(horizontal = SawalSpacing.screenMargin),
                    )
                    if (canImport) {
                        Spacer(modifier = Modifier.height(SawalSpacing.sm))
                        SecondaryButton(
                            text = stringResource(R.string.import_source_sheet_title),
                            onClick = onOpenImportSheet,
                            modifier = Modifier.padding(horizontal = SawalSpacing.screenMargin),
                        )
                    }
                }
                is UiState.Content -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(items = qState.data, key = { it.question.id }) { item ->
                            QuestionBankCard(
                                item = item,
                                onEdit = { onEditQuestion(item.question.id) },
                                onRemove = { onOpenRemoveDialog(item) },
                            )
                        }
                        item {
                            Spacer(modifier = Modifier.height(72.dp))
                        }
                    }
                }
            }
        }
    }

    val removeTarget = state.removeTarget
    if (removeTarget != null) {
        ConfirmDialog(
            title = stringResource(R.string.dialog_remove_question_title),
            message = stringResource(R.string.dialog_remove_question_message),
            confirmLabel = stringResource(R.string.action_remove),
            onConfirm = onConfirmRemove,
            onDismiss = onDismissRemoveDialog,
            isDestructive = true,
            confirmEnabled = !state.isRemoving,
        )
    }
}

@Composable
private fun ImportSourceSheet(
    onDismiss: () -> Unit,
    onPasteText: () -> Unit,
    onPickDocx: () -> Unit,
    onPickPdf: () -> Unit,
    onPickPhotos: () -> Unit,
    onFormatGuide: () -> Unit,
) {
    SawalBottomSheet(
        onDismissRequest = onDismiss,
    ) {
        Text(
            text = stringResource(R.string.import_source_sheet_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = SawalSpacing.lg, vertical = SawalSpacing.sm),
        )
        ListRow(
            title = stringResource(R.string.import_source_paste),
            leadingIcon = Icons.Default.ContentPaste,
            onClick = onPasteText,
        )
        ListRow(
            title = stringResource(R.string.import_source_docx),
            leadingIcon = Icons.Default.Description,
            onClick = onPickDocx,
        )
        ListRow(
            title = stringResource(R.string.import_source_pdf),
            leadingIcon = Icons.Default.PictureAsPdf,
            onClick = onPickPdf,
        )
        ListRow(
            title = stringResource(R.string.import_source_photos),
            leadingIcon = Icons.Default.Image,
            onClick = onPickPhotos,
        )
        ListRow(
            title = stringResource(R.string.import_source_guide),
            leadingIcon = Icons.AutoMirrored.Filled.HelpOutline,
            onClick = onFormatGuide,
        )
    }
}

@Composable
private fun QuestionBankCard(
    item: QuestionItemUi,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
) {
    val question = item.question
    SawalCard(
        modifier = Modifier.fillMaxWidth(),
    ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (item.isMine) {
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
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = stringResource(
                                R.string.question_options_count_format,
                                question.options.size,
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                    if (question.timeLimitSec != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.question_time_limit_badge_format,
                                    question.timeLimitSec,
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }

                if (item.canEditOrRemove) {
                    Row {
                        IconButton(onClick = onEdit) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = stringResource(R.string.cd_edit_question),
                            )
                        }
                        IconButton(onClick = onRemove) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = stringResource(R.string.cd_remove_question),
                            )
                        }
                    }
                }
            }

            if (question.imagePath != null) {
                Spacer(modifier = Modifier.height(6.dp))
                QuestionImageView(
                    image = ImageSelection.Remote(question.imagePath),
                    contentDescription = stringResource(R.string.cd_question_image_preview),
                    maxHeight = 140.dp,
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            val bodyText = question.body?.takeIf { it.isNotBlank() }
                ?: stringResource(R.string.question_image_only_fallback)
            FormattedQuestionText(
                text = bodyText,
                textStyle = MaterialTheme.typography.titleMedium,
            )

            Spacer(modifier = Modifier.height(6.dp))
            question.options.forEachIndexed { index, opt ->
                val letter = ('A' + index).toString()
                val label = opt.body?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.option_image_only_fallback, letter)
                Text(
                    text = "$letter. $label",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (question.lockOptionOrder) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.badge_locked_order),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
    }
}

@Preview(showBackground = true)
@Composable
private fun UnitQuestionsPreview() {
    SawalTheme {
        UnitQuestionsScreen(
            state = UnitQuestionsUiState(
                subjectName = "Operating Systems",
                unitName = "CPU Scheduling",
                questionsState = UiState.Content(
                    listOf(
                        QuestionItemUi(
                            question = Question(
                                id = "q1",
                                subjectId = "s1",
                                unitId = "u1",
                                body = "Which scheduling algorithm can cause starvation?",
                                imagePath = null,
                                type = QuestionType.SINGLE,
                                timeLimitSec = 45,
                                lockOptionOrder = false,
                                createdBy = "f1",
                                removed = false,
                                updatedAt = "",
                                options = listOf(
                                    QuestionOption("o1", "q1", "FCFS", null, 0),
                                    QuestionOption("o2", "q1", "Priority Scheduling", null, 1),
                                    QuestionOption("o3", "q1", "Round Robin", null, 2),
                                ),
                            ),
                            isMine = true,
                            canEditOrRemove = true,
                        ),
                    ),
                ),
            ),
            onBack = {},
            onRefresh = {},
            onAddQuestion = {},
            onEditQuestion = {},
            onOpenRemoveDialog = {},
            onDismissRemoveDialog = {},
            onConfirmRemove = {},
        )
    }
}
