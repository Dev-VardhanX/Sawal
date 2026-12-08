package com.devvardhan.sawal.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.designsystem.LoadingState
import com.devvardhan.sawal.core.designsystem.PrimaryButton
import com.devvardhan.sawal.core.designsystem.SawalScaffold
import com.devvardhan.sawal.core.designsystem.SawalSpacing
import com.devvardhan.sawal.core.designsystem.SawalTextField
import com.devvardhan.sawal.core.designsystem.SawalTheme
import com.devvardhan.sawal.core.designsystem.SawalTopBar

@Composable
fun FacultyRequestRouteScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: FacultyRequestViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    FacultyRequestScreen(
        uiState = uiState,
        onNameChange = viewModel::onNameChange,
        onDepartmentChange = viewModel::onDepartmentChange,
        onSubmit = viewModel::submit,
        onBack = onBack,
        modifier = modifier,
    )
}

@Composable
fun FacultyRequestScreen(
    uiState: FacultyRequestUiState,
    onNameChange: (String) -> Unit,
    onDepartmentChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SawalScaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            SawalTopBar(
                title = stringResource(R.string.faculty_request_title),
                onBack = onBack,
            )
        },
        bottomBar = {
            if (!uiState.isSubmitting) {
                Surface(
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(
                                horizontal = SawalSpacing.screenMargin,
                                vertical = SawalSpacing.md,
                            ),
                    ) {
                        PrimaryButton(
                            text = stringResource(R.string.action_submit_faculty_request),
                            onClick = onSubmit,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        if (uiState.isSubmitting) {
            LoadingState(modifier = Modifier.padding(innerPadding))
            return@SawalScaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = SawalSpacing.screenMargin, vertical = SawalSpacing.md),
            verticalArrangement = Arrangement.spacedBy(SawalSpacing.md),
        ) {
            Text(
                text = stringResource(R.string.faculty_request_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SawalTextField(
                value = uiState.name,
                onValueChange = onNameChange,
                label = stringResource(R.string.label_full_name),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            )

            SawalTextField(
                value = uiState.department,
                onValueChange = onDepartmentChange,
                label = stringResource(R.string.label_department_optional),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            )

            if (uiState.error != null) {
                InlineErrorCard(
                    message = uiState.error.asString(),
                    isNoInternet = uiState.isNoInternet,
                    onRetry = onSubmit,
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun FacultyRequestScreenPreview() {
    SawalTheme {
        FacultyRequestScreen(
            uiState = FacultyRequestUiState(name = "Dr. Rao", department = "CSE"),
            onNameChange = {},
            onDepartmentChange = {},
            onSubmit = {},
            onBack = {},
        )
    }
}
