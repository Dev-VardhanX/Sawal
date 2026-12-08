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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.devvardhan.sawal.core.designsystem.PrimaryButton
import com.devvardhan.sawal.core.designsystem.SawalCard
import com.devvardhan.sawal.core.designsystem.SawalDialog
import com.devvardhan.sawal.core.designsystem.SawalFab
import com.devvardhan.sawal.core.designsystem.SawalFilterChip
import com.devvardhan.sawal.core.designsystem.SawalScaffold
import com.devvardhan.sawal.core.designsystem.SawalSpacing
import com.devvardhan.sawal.core.designsystem.SawalSwitchRow
import com.devvardhan.sawal.core.designsystem.SawalTextField
import com.devvardhan.sawal.core.designsystem.SawalTheme
import com.devvardhan.sawal.core.designsystem.StatusChip
import com.devvardhan.sawal.core.designsystem.StatusChipKind
import com.devvardhan.sawal.core.designsystem.TertiaryButton
import com.devvardhan.sawal.core.designsystem.UiStateContent
import com.devvardhan.sawal.core.time.CountdownFormatter
import com.devvardhan.sawal.core.ui.UiState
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

    SawalScaffold(
        modifier = modifier.fillMaxSize(),
        floatingActionButton = {
            if (canManage) {
                SawalFab(
                    icon = Icons.Default.Add,
                    contentDescription = stringResource(R.string.action_create_subject),
                    onClick = onOpenCreateDialog,
                )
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
                SawalFilterChip(
                    selected = selectedSemester == null,
                    onClick = { onSelectSemester(null) },
                    label = stringResource(R.string.filter_all_branches),
                )
            }
            (1..8).forEach { semester ->
                SawalFilterChip(
                    selected = selectedSemester == semester,
                    onClick = { onSelectSemester(semester) },
                    label = stringResource(R.string.semester_chip_format, semester),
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
                SawalFilterChip(
                    selected = selectedBranch == null,
                    onClick = { onSelectBranch(null) },
                    label = stringResource(R.string.filter_all_branches),
                )
                availableBranches.forEach { branch ->
                    SawalFilterChip(
                        selected = selectedBranch?.equals(branch, ignoreCase = true) == true,
                        onClick = { onSelectBranch(branch) },
                        label = branch,
                    )
                }
            }
        }

        if (isAdmin) {
            Spacer(modifier = Modifier.height(6.dp))
            SawalSwitchRow(
                title = stringResource(R.string.label_show_archived),
                checked = showArchived,
                onCheckedChange = onToggleShowArchived,
            )
        }
    }
}

@Composable
private fun HomeLiveQuizCard(
    item: HomeLiveQuizUi,
    onClick: () -> Unit,
) {
    val isLiveNow = item.displayState == QuizDisplayState.LIVE_NOW
    val countdownText = stringResource(
        if (isLiveNow) R.string.countdown_ends_in_format else R.string.countdown_starts_in_format,
        CountdownFormatter.formatCountdownMillis(item.remainingMillis),
    )

    SawalCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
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
            StatusChip(
                kind = if (isLiveNow) StatusChipKind.LIVE_NOW else StatusChipKind.UPCOMING,
                label = stringResource(
                    if (isLiveNow) R.string.quiz_status_live_now else R.string.quiz_status_upcoming,
                ),
            )
        }
        Spacer(modifier = Modifier.height(SawalSpacing.xs))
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

@Composable
private fun SubjectCard(
    subject: Subject,
    onClick: () -> Unit,
) {
    SawalCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = subject.name,
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(modifier = Modifier.height(SawalSpacing.xs))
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
                StatusChip(
                    kind = StatusChipKind.ARCHIVED,
                    label = stringResource(R.string.badge_archived),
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
    SawalDialog(
        title = stringResource(R.string.dialog_create_subject_title),
        onDismiss = onDismiss,
        confirmButton = {
            PrimaryButton(
                text = stringResource(R.string.action_save),
                onClick = onSubmit,
                enabled = !form.isSubmitting,
                modifier = Modifier,
            )
        },
        dismissButton = {
            TertiaryButton(
                text = stringResource(R.string.action_cancel),
                onClick = onDismiss,
                enabled = !form.isSubmitting,
            )
        },
    ) {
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
                    SawalFilterChip(
                        selected = form.semester == sem,
                        onClick = { onSemesterChange(sem) },
                        label = stringResource(R.string.semester_chip_format, sem),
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
                    SawalFilterChip(
                        selected = !form.isNewBranch && form.branch.equals(branch, ignoreCase = true),
                        onClick = { onSelectExistingBranch(branch) },
                        label = branch,
                    )
                }
                SawalFilterChip(
                    selected = form.isNewBranch,
                    onClick = onChooseNewBranch,
                    label = stringResource(R.string.option_new_branch),
                )
            }

            if (form.isNewBranch || availableBranches.isEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                SawalTextField(
                    value = form.branch,
                    onValueChange = onBranchInputChange,
                    label = stringResource(R.string.label_new_branch),
                    singleLine = true,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            SawalTextField(
                value = form.name,
                onValueChange = onNameChange,
                label = stringResource(R.string.label_subject_name),
                singleLine = true,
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
    }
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
