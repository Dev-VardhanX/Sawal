package com.devvardhan.sawal.feature.admin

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.designsystem.SawalTheme
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.ui.UiStateContent
import com.devvardhan.sawal.domain.model.AccountStatus
import com.devvardhan.sawal.domain.model.UserProfile
import com.devvardhan.sawal.domain.model.UserRole
import com.devvardhan.sawal.feature.auth.InlineErrorCard
import com.devvardhan.sawal.feature.subjects.SubjectsRouteContent

private enum class AdminTab {
    APPROVALS,
    SUBJECTS,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminHomeRouteScreen(
    adminProfile: UserProfile,
    onSubjectClick: (String) -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AdminHomeViewModel = hiltViewModel(),
) {
    val queueState by viewModel.queueState.collectAsStateWithLifecycle()
    val actionState by viewModel.actionState.collectAsStateWithLifecycle()
    var selectedTab by rememberSaveable { mutableStateOf(AdminTab.APPROVALS) }

    val adminName = adminProfile.name.orEmpty().ifBlank { stringResource(R.string.role_label_admin) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(
                                if (selectedTab == AdminTab.APPROVALS) {
                                    R.string.home_admin_title
                                } else {
                                    R.string.subjects_title_manage
                                },
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(
                                R.string.home_signed_in_user_format,
                                adminName,
                                stringResource(R.string.role_label_admin),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onSettingsClick) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = stringResource(R.string.action_settings),
                        )
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == AdminTab.APPROVALS,
                    onClick = { selectedTab = AdminTab.APPROVALS },
                    icon = {
                        Icon(
                            imageVector = Icons.Default.VerifiedUser,
                            contentDescription = stringResource(R.string.nav_admin_approvals),
                        )
                    },
                    label = { Text(stringResource(R.string.nav_admin_approvals)) },
                )
                NavigationBarItem(
                    selected = selectedTab == AdminTab.SUBJECTS,
                    onClick = { selectedTab = AdminTab.SUBJECTS },
                    icon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.MenuBook,
                            contentDescription = stringResource(R.string.nav_admin_subjects),
                        )
                    },
                    label = { Text(stringResource(R.string.nav_admin_subjects)) },
                )
            }
        },
    ) { innerPadding ->
        when (selectedTab) {
            AdminTab.APPROVALS -> AdminApprovalsContent(
                queueState = queueState,
                actionState = actionState,
                onRefresh = viewModel::loadPendingFaculty,
                onApprove = { userId -> viewModel.reviewFaculty(userId = userId, approve = true) },
                onReject = { userId -> viewModel.reviewFaculty(userId = userId, approve = false) },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            )
            AdminTab.SUBJECTS -> SubjectsRouteContent(
                profile = adminProfile,
                onSubjectClick = onSubjectClick,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            )
        }
    }
}

@Composable
fun AdminApprovalsContent(
    queueState: UiState<List<UserProfile>>,
    actionState: AdminQueueActionState,
    onRefresh: () -> Unit,
    onApprove: (String) -> Unit,
    onReject: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.admin_pending_queue_title),
                style = MaterialTheme.typography.titleLarge,
            )
            TextButton(onClick = onRefresh) {
                Text(text = stringResource(R.string.action_refresh))
            }
        }

        if (actionState.actionError != null) {
            Spacer(modifier = Modifier.height(8.dp))
            InlineErrorCard(
                message = actionState.actionError.asString(),
                isNoInternet = actionState.actionNoInternet,
                onRetry = null,
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        UiStateContent(
            state = queueState,
            onRetry = onRefresh,
            emptyTitle = stringResource(R.string.admin_pending_empty_title),
            emptyMessage = stringResource(R.string.admin_pending_empty_message),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) { pendingList ->
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(items = pendingList, key = { it.id }) { faculty ->
                    PendingFacultyCard(
                        faculty = faculty,
                        isBusy = actionState.reviewingUserId == faculty.id,
                        actionsEnabled = actionState.reviewingUserId == null,
                        onApprove = { onApprove(faculty.id) },
                        onReject = { onReject(faculty.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PendingFacultyCard(
    faculty: UserProfile,
    isBusy: Boolean,
    actionsEnabled: Boolean,
    onApprove: () -> Unit,
    onReject: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = faculty.name.orEmpty().ifBlank { stringResource(R.string.role_label_faculty) },
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = faculty.email.orEmpty().ifBlank { stringResource(R.string.admin_no_email) },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = faculty.department.orEmpty().ifBlank { stringResource(R.string.admin_no_department) },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = onApprove,
                    enabled = actionsEnabled && !isBusy,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(text = stringResource(R.string.action_approve))
                }
                OutlinedButton(
                    onClick = onReject,
                    enabled = actionsEnabled && !isBusy,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(text = stringResource(R.string.action_reject))
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun AdminApprovalsPreview() {
    SawalTheme {
        AdminApprovalsContent(
            queueState = UiState.Content(
                listOf(
                    UserProfile(
                        id = "f1",
                        role = UserRole.FACULTY,
                        status = AccountStatus.PENDING,
                        name = "Dr. Meera Iyer",
                        email = "meera@college.edu",
                        department = "Computer Science",
                    ),
                ),
            ),
            actionState = AdminQueueActionState(),
            onRefresh = {},
            onApprove = {},
            onReject = {},
        )
    }
}
