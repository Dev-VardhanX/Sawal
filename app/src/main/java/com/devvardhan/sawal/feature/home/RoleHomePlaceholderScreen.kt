package com.devvardhan.sawal.feature.home

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.designsystem.SawalScaffold
import com.devvardhan.sawal.core.designsystem.SawalTopBar
import com.devvardhan.sawal.domain.model.UserProfile
import com.devvardhan.sawal.feature.subjects.SubjectsRouteContent

@Composable
fun StudentHomeScreen(
    profile: UserProfile,
    onSubjectClick: (String) -> Unit,
    onQuizClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    SubjectsHomeScaffold(
        title = stringResource(R.string.subjects_title_student),
        userName = profile.name.orEmpty().ifBlank { stringResource(R.string.role_label_student) },
        roleLabel = stringResource(R.string.role_label_student),
        profile = profile,
        onSubjectClick = onSubjectClick,
        onQuizClick = onQuizClick,
        modifier = modifier,
    )
}

@Composable
fun FacultyHomeScreen(
    profile: UserProfile,
    onSubjectClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    SubjectsHomeScaffold(
        title = stringResource(R.string.subjects_title_manage),
        userName = profile.name.orEmpty().ifBlank { stringResource(R.string.role_label_faculty) },
        roleLabel = stringResource(R.string.role_label_faculty),
        profile = profile,
        onSubjectClick = onSubjectClick,
        onQuizClick = {},
        modifier = modifier,
    )
}

@Composable
private fun SubjectsHomeScaffold(
    title: String,
    userName: String,
    roleLabel: String,
    profile: UserProfile,
    onSubjectClick: (String) -> Unit,
    onQuizClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    SawalScaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            SawalTopBar(
                title = title,
                subtitle = stringResource(R.string.home_signed_in_user_format, userName, roleLabel),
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
