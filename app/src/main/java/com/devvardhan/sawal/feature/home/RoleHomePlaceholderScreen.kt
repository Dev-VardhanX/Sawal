package com.devvardhan.sawal.feature.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.devvardhan.sawal.R
import com.devvardhan.sawal.domain.model.UserProfile
import com.devvardhan.sawal.feature.subjects.SubjectsRouteContent

@Composable
fun StudentHomeScreen(
    profile: UserProfile,
    onSubjectClick: (String) -> Unit,
    onQuizClick: (String) -> Unit,
    onHistoryClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SubjectsHomeScaffold(
        title = stringResource(R.string.subjects_title_student),
        userName = profile.name.orEmpty().ifBlank { stringResource(R.string.role_label_student) },
        roleLabel = stringResource(R.string.role_label_student),
        profile = profile,
        onSubjectClick = onSubjectClick,
        onQuizClick = onQuizClick,
        onHistoryClick = onHistoryClick,
        onSettingsClick = onSettingsClick,
        modifier = modifier,
    )
}

@Composable
fun FacultyHomeScreen(
    profile: UserProfile,
    onSubjectClick: (String) -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SubjectsHomeScaffold(
        title = stringResource(R.string.subjects_title_manage),
        userName = profile.name.orEmpty().ifBlank { stringResource(R.string.role_label_faculty) },
        roleLabel = stringResource(R.string.role_label_faculty),
        profile = profile,
        onSubjectClick = onSubjectClick,
        onQuizClick = {},
        onHistoryClick = null,
        onSettingsClick = onSettingsClick,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubjectsHomeScaffold(
    title: String,
    userName: String,
    roleLabel: String,
    profile: UserProfile,
    onSubjectClick: (String) -> Unit,
    onQuizClick: (String) -> Unit,
    onHistoryClick: (() -> Unit)?,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(R.string.home_signed_in_user_format, userName, roleLabel),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                actions = {
                    if (onHistoryClick != null) {
                        IconButton(onClick = onHistoryClick) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = stringResource(R.string.action_history),
                            )
                        }
                    }
                    IconButton(onClick = onSettingsClick) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = stringResource(R.string.action_settings),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        SubjectsRouteContent(
            profile = profile,
            onSubjectClick = onSubjectClick,
            onQuizClick = onQuizClick,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        )
    }
}
