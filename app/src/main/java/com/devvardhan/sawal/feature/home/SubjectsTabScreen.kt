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
import com.devvardhan.sawal.domain.model.UserRole
import com.devvardhan.sawal.feature.subjects.SubjectsRouteContent

@Composable
fun SubjectsTabScreen(
    profile: UserProfile,
    onSubjectClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    onQuizClick: (String) -> Unit = {},
) {
    val titleRes = if (profile.role == UserRole.STUDENT) {
        R.string.subjects_title_student
    } else {
        R.string.subjects_title_manage
    }
    SawalScaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            SawalTopBar(title = stringResource(titleRes))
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
