package com.devvardhan.sawal.feature.subjects

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.devvardhan.sawal.core.time.CountdownFormatter
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.ui.UiStateContent
import com.devvardhan.sawal.domain.model.QuizDisplayState
import com.devvardhan.sawal.domain.model.Subject
import com.devvardhan.sawal.domain.model.UserProfile
import com.devvardhan.sawal.domain.model.UserRole
import com.devvardhan.sawal.feature.auth.InlineErrorCard
import kotlinx.coroutines.delay

@Composable
fun SubjectsRouteContent(
    profile: UserProfile,
    onSubjectClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    onQuizClick: (String) -> Unit = {},
    viewModel: SubjectsViewModel = hiltViewModel(),
) {
    LaunchedEffect(profile.id, profile.role) {
        viewModel.configure(profile)
    }

    if (profile.role == UserRole.STUDENT) {
        LaunchedEffect(viewModel) {
            while (true) {
                delay(1_000L)
                viewModel.onClockTick()
            }
        }
    }

    val state by viewModel.screenState.collectAsStateWithLifecycle()
    val canManage = profile.role == UserRole.FACULTY || profile.role == UserRole.ADMIN
    val isAdmin = profile.role == UserRole.ADMIN

    SubjectsBrowserContent(
        state = state,
        canManage = canManage,
        isAdmin = isAdmin,
        onRefresh = viewModel::refresh,
        onSelectSemester = viewModel::selectSemester,
        onSelectBranch = viewModel::selectBranch,
        onToggleShowArchived = viewModel::toggleShowArchived,
        onSubjectClick = onSubjectClick,
        onQuizClick = onQuizClick,
        onOpenCreateDialog = viewModel::openCreateDialog,
        onCloseCreateDialog = viewModel::closeCreateDialog,
        onCreateSemesterChange = viewModel::onCreateSemesterChange,
        onSelectExistingBranch = viewModel::onSelectExistingBranch,
        onChooseNewBranch = viewModel::onChooseNewBranch,
        onCreateBranchInputChange = viewModel::onCreateBranchInputChange,
        onCreateNameChange = viewModel::onCreateNameChange,
        onSubmitCreateSubject = viewModel::submitCreateSubject,
        modifier = modifier,
    )
}

@Composable
fun SubjectsBrowserContent(
    state: SubjectsScreenState,
    canManage: Boolean,
    isAdmin: Boolean,
    onRefresh: () -> Unit,
    onSelectSemester: (Int?) -> Unit,
    onSelectBranch: (String?) -> Unit,
    onToggleShowArchived: (Boolean) -> Unit,
    onSubjectClick: (String) -> Unit,
    onOpenCreateDialog: () -> Unit,
    onCloseCreateDialog: () -> Unit,
    onCreateSemesterChange: (Int) -> Unit,
    onSelectExistingBranch: (String) -> Unit,
    onChooseNewBranch: () -> Unit,
    onCreateBranchInputChange: (String) -> Unit,
    onCreateNameChange: (String) -> Unit,
    onSubmitCreateSubject: () -> Unit,
    modifier: Modifier = Modifier,
    onQuizClick: (String) -> Unit = {},
) {
    val contentModel = (state.listState as? UiState.Content)?.data

    Scaffold(
        modifier = modifier.fillMaxSize(),
        floatingActionButton = {
            if (canManage) {
                FloatingActionButton(onClick = onOpenCreateDialog) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.action_create_subject),
                    )
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (state.isRefreshing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (contentModel != null || state.listState is UiState.Empty) {
                SubjectsFilterHeader(
                    selectedSemester = contentModel?.selectedSemester,
                    selectedBranch = contentModel?.selectedBranch,
                    availableBranches = contentModel?.availableBranches.orEmpty(),
                    showSemesterAllChip = canManage,
                    isAdmin = isAdmin,
                    showArchived = contentModel?.showArchived ?: false,
                    onSelectSemester = onSelectSemester,
                    onSelectBranch = onSelectBranch,
                    onToggleShowArchived = onToggleShowArchived,
                )
            }

            if (state.refreshError != null) {
                InlineErrorCard(
                    message = state.refreshError.asString(),
                    isNoInternet = state.refreshNoInternet,
                    onRetry = onRefresh,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            UiStateContent(
                state = state.listState,
                onRetry = onRefresh,
                emptyTitle = stringResource(
                    if (canManage) R.string.subjects_empty_faculty_title else R.string.subjects_empty_student_title,
                ),
                emptyMessage = stringResource(
                    if (canManage) R.string.subjects_empty_faculty_message else R.string.subjects_empty_student_message,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) { model ->
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (model.liveNowQuizzes.isNotEmpty()) {
                        item(key = "header-live-now") {
                            Text(
                                text = stringResource(R.string.section_live_now),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        items(items = model.liveNowQuizzes, key = { "live-now-${it.quiz.id}" }) { item ->
                            HomeLiveQuizCard(item = item, onClick = { onQuizClick(item.quiz.id) })
                        }
                    }

                    if (model.upcomingQuizzes.isNotEmpty()) {
                        item(key = "header-upcoming") {
                            Text(
                                text = stringResource(R.string.section_upcoming_live),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        items(items = model.upcomingQuizzes, key = { "upcoming-${it.quiz.id}" }) { item ->
                            HomeLiveQuizCard(item = item, onClick = { onQuizClick(item.quiz.id) })
                        }
                    }

                    if ((model.liveNowQuizzes.isNotEmpty() || model.upcomingQuizzes.isNotEmpty()) &&
                        model.subjects.isNotEmpty()
                    ) {
                        item(key = "header-subjects") {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.subjects_title_manage),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                    }

                    items(items = model.subjects, key = { it.id }) { subject ->
                        SubjectCard(
                            subject = subject,
                            onClick = { onSubjectClick(subject.id) },
                        )
                    }
                    item { Spacer(modifier = Modifier.height(72.dp)) }
                }
            }
        }
    }

    if (state.createForm.isOpen) {
        CreateSubjectDialog(
            form = state.createForm,
            availableBranches = contentModel?.availableBranches.orEmpty(),
            onDismiss = onCloseCreateDialog,
            onSemesterChange = onCreateSemesterChange,
            onSelectExistingBranch = onSelectExistingBranch,
            onChooseNewBranch = onChooseNewBranch,
            onBranchInputChange = onCreateBranchInputChange,
            onNameChange = onCreateNameChange,
            onSubmit = onSubmitCreateSubject,
        )
    }
}

@Composable
private fun SubjectsFilterHeader(
    selectedSemester: Int?,
    selectedBranch: String?,
    availableBranches: List<String>,
    showSemesterAllChip: Boolean,
    isAdmin: Boolean,
    showArchived: Boolean,
    onSelectSemester: (Int?) -> Unit,
    onSelectBranch: (String?) -> Unit,
    onToggleShowArchived: (Boolean) -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (showSemesterAllChip) {
                FilterChip(
                    selected = selectedSemester == null,
                    onClick = { onSelectSemester(null) },
                    label = { Text(stringResource(R.string.filter_all_branches)) },
                )
            }
            (1..8).forEach { semester ->
                FilterChip(
                    selected = selectedSemester == semester,
                    onClick = { onSelectSemester(semester) },
                    label = { Text(stringResource(R.string.semester_chip_format, semester)) },
                )
            }
        }

        if (availableBranches.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = selectedBranch == null,
                    onClick = { onSelectBranch(null) },
                    label = { Text(stringResource(R.string.filter_all_branches)) },
                )
                availableBranches.forEach { branch ->
                    FilterChip(
                        selected = selectedBranch?.equals(branch, ignoreCase = true) == true,
                        onClick = { onSelectBranch(branch) },
                        label = { Text(branch) },
                    )
                }
            }
        }

        if (isAdmin) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.label_show_archived),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Switch(
                    checked = showArchived,
                    onCheckedChange = onToggleShowArchived,
                )
            }
        }
    }
}

@Composable
private fun HomeLiveQuizCard(
    item: HomeLiveQuizUi,
    onClick: () -> Unit,
) {
    val isLiveNow = item.displayState == QuizDisplayState.LIVE_NOW
    val chipContainer = if (isLiveNow) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val chipContent = if (isLiveNow) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }
    val countdownText = stringResource(
        if (isLiveNow) R.string.countdown_ends_in_format else R.string.countdown_starts_in_format,
        CountdownFormatter.formatCountdownMillis(item.remainingMillis),
    )

    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isLiveNow) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = item.quiz.title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                Surface(color = chipContainer, shape = RoundedCornerShape(8.dp)) {
                    Text(
                        text = stringResource(
                            if (isLiveNow) R.string.quiz_status_live_now else R.string.quiz_status_upcoming,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = chipContent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            val meta = buildString {
                item.subjectName?.let { append(it).append(" · ") }
                append(countdownText)
            }
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SubjectCard(
    subject: Subject,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = subject.name,
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(
                        R.string.subject_meta_format,
                        subject.branch,
                        subject.semester,
                        subject.year,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (subject.archived) {
                AssistChip(
                    onClick = onClick,
                    label = { Text(stringResource(R.string.badge_archived)) },
                )
            }
        }
    }
}

@Composable
private fun CreateSubjectDialog(
    form: CreateSubjectFormState,
    availableBranches: List<String>,
    onDismiss: () -> Unit,
    onSemesterChange: (Int) -> Unit,
    onSelectExistingBranch: (String) -> Unit,
    onChooseNewBranch: () -> Unit,
    onBranchInputChange: (String) -> Unit,
    onNameChange: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.dialog_create_subject_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(R.string.label_semester),
                    style = MaterialTheme.typography.labelLarge,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    (1..8).forEach { sem ->
                        FilterChip(
                            selected = form.semester == sem,
                            onClick = { onSemesterChange(sem) },
                            label = { Text(stringResource(R.string.semester_chip_format, sem)) },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.label_branch),
                    style = MaterialTheme.typography.labelLarge,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    availableBranches.forEach { branch ->
                        FilterChip(
                            selected = !form.isNewBranch && form.branch.equals(branch, ignoreCase = true),
                            onClick = { onSelectExistingBranch(branch) },
                            label = { Text(branch) },
                        )
                    }
                    FilterChip(
                        selected = form.isNewBranch,
                        onClick = onChooseNewBranch,
                        label = { Text(stringResource(R.string.option_new_branch)) },
                    )
                }

                if (form.isNewBranch || availableBranches.isEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = form.branch,
                        onValueChange = onBranchInputChange,
                        label = { Text(stringResource(R.string.label_new_branch)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = form.name,
                    onValueChange = onNameChange,
                    label = { Text(stringResource(R.string.label_subject_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (form.duplicateWarning) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.warning_duplicate_subject),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                if (form.error != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = form.error.asString(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onSubmit,
                enabled = !form.isSubmitting,
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !form.isSubmitting) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Preview(showBackground = true)
@Composable
private fun SubjectsBrowserPreview() {
    SawalTheme {
        SubjectsBrowserContent(
            state = SubjectsScreenState(
                listState = UiState.Content(
                    SubjectsContentModel(
                        subjects = listOf(
                            Subject("1", "CSE", 2, 3, "Data Structures", "f1", false),
                            Subject("2", "CSE", 2, 3, "Discrete Math", "f1", false),
                        ),
                        availableBranches = listOf("CSE", "ECE"),
                        selectedSemester = 3,
                        selectedBranch = "CSE",
                        showArchived = false,
                    ),
                ),
            ),
            canManage = true,
            isAdmin = false,
            onRefresh = {},
            onSelectSemester = {},
            onSelectBranch = {},
            onToggleShowArchived = {},
            onSubjectClick = {},
            onOpenCreateDialog = {},
            onCloseCreateDialog = {},
            onCreateSemesterChange = {},
            onSelectExistingBranch = {},
            onChooseNewBranch = {},
            onCreateBranchInputChange = {},
            onCreateNameChange = {},
            onSubmitCreateSubject = {},
        )
    }
}
