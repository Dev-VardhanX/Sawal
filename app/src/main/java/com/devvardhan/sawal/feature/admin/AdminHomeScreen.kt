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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.ui.UiStateContent
import com.devvardhan.sawal.domain.model.AccountStatus
import com.devvardhan.sawal.domain.model.UserProfile
import com.devvardhan.sawal.domain.model.UserRole
import com.devvardhan.sawal.feature.auth.InlineErrorCard

@Composable
fun AdminHomeRouteScreen(
    adminProfile: UserProfile,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AdminHomeViewModel = hiltViewModel(),
) {
    val queueState by viewModel.queueState.collectAsStateWithLifecycle()
    val actionState by viewModel.actionState.collectAsStateWithLifecycle()

    AdminHomeScreen(
        adminProfile = adminProfile,
        queueState = queueState,
        actionState = actionState,
        onRefresh = viewModel::loadPendingFaculty,
        onApprove = { userId -> viewModel.reviewFaculty(userId = userId, approve = true) },
        onReject = { userId -> viewModel.reviewFaculty(userId = userId, approve = false) },
        onSignOut = onSignOut,
        modifier = modifier,
    )
}

@Composable
fun AdminHomeScreen(
    adminProfile: UserProfile,
    queueState: UiState<List<UserProfile>>,
    actionState: AdminQueueActionState,
    onRefresh: () -> Unit,
    onApprove: (String) -> Unit,
    onReject: (String) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val adminName = adminProfile.name.orEmpty().ifBlank { stringResource(R.string.role_label_admin) }

    Scaffold(modifier = modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.home_admin_title),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text(
                        text = stringResource(
                            R.string.home_signed_in_user_format,
                            adminName,
                            stringResource(R.string.role_label_admin),
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                OutlinedButton(onClick = onSignOut) {
                    Text(text = stringResource(R.string.action_sign_out))
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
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
private fun AdminHomeScreenPreview() {
    SawalTheme {
        AdminHomeScreen(
            adminProfile = UserProfile(
                id = "admin1",
                role = UserRole.ADMIN,
                status = AccountStatus.ACTIVE,
                name = "HOD Admin",
            ),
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
            onSignOut = {},
        )
    }
}
