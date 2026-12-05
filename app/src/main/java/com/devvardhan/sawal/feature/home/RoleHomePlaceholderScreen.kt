package com.devvardhan.sawal.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.designsystem.SawalTheme
import com.devvardhan.sawal.domain.model.AccountStatus
import com.devvardhan.sawal.domain.model.UserProfile
import com.devvardhan.sawal.domain.model.UserRole

@Composable
fun StudentHomeScreen(
    profile: UserProfile,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    RoleHomePlaceholderScreen(
        title = stringResource(R.string.home_student_title),
        userName = profile.name.orEmpty().ifBlank { stringResource(R.string.role_label_student) },
        roleLabel = stringResource(R.string.role_label_student),
        onSignOut = onSignOut,
        modifier = modifier,
    )
}

@Composable
fun FacultyHomeScreen(
    profile: UserProfile,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    RoleHomePlaceholderScreen(
        title = stringResource(R.string.home_faculty_title),
        userName = profile.name.orEmpty().ifBlank { stringResource(R.string.role_label_faculty) },
        roleLabel = stringResource(R.string.role_label_faculty),
        onSignOut = onSignOut,
        modifier = modifier,
    )
}

@Composable
private fun RoleHomePlaceholderScreen(
    title: String,
    userName: String,
    roleLabel: String,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(modifier = modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.home_signed_in_user_format, userName, roleLabel),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.home_quizzes_coming_soon),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = stringResource(R.string.action_sign_out))
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun StudentHomePreview() {
    SawalTheme {
        StudentHomeScreen(
            profile = UserProfile(
                id = "1",
                role = UserRole.STUDENT,
                status = AccountStatus.ACTIVE,
                name = "Aarav Sharma",
            ),
            onSignOut = {},
        )
    }
}
