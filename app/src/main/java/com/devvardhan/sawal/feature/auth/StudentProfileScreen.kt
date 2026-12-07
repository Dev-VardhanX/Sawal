package com.devvardhan.sawal.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import com.devvardhan.sawal.core.designsystem.SawalTheme
import com.devvardhan.sawal.core.ui.LoadingState

@Composable
fun StudentProfileRouteScreen(
    modifier: Modifier = Modifier,
    viewModel: StudentProfileViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    StudentProfileScreen(
        uiState = uiState,
        onNameChange = viewModel::onNameChange,
        onBranchChange = viewModel::onBranchChange,
        onYearChange = viewModel::onYearChange,
        onSectionChange = viewModel::onSectionChange,
        onCollegeRollChange = viewModel::onCollegeRollChange,
        onSubmit = viewModel::submit,
        modifier = modifier,
    )
}

@Composable
fun StudentProfileScreen(
    uiState: StudentProfileUiState,
    onNameChange: (String) -> Unit,
    onBranchChange: (String) -> Unit,
    onYearChange: (Int) -> Unit,
    onSectionChange: (String) -> Unit,
    onCollegeRollChange: (String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(modifier = modifier.fillMaxSize()) { innerPadding ->
        if (uiState.isSubmitting) {
            LoadingState(modifier = Modifier.padding(innerPadding))
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
        ) {
            Text(
                text = stringResource(R.string.student_profile_title),
                style = MaterialTheme.typography.headlineMedium,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.student_profile_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(20.dp))

            OutlinedTextField(
                value = uiState.name,
                onValueChange = onNameChange,
                label = { Text(stringResource(R.string.label_full_name)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = uiState.branch,
                onValueChange = onBranchChange,
                label = { Text(stringResource(R.string.label_branch)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = stringResource(R.string.label_year),
                style = MaterialTheme.typography.labelLarge,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                (1..4).forEach { yearOption ->
                    FilterChip(
                        selected = uiState.year == yearOption,
                        onClick = { onYearChange(yearOption) },
                        label = { Text(stringResource(R.string.year_option_format, yearOption)) },
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = uiState.section,
                onValueChange = onSectionChange,
                label = { Text(stringResource(R.string.label_section)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = uiState.collegeRoll,
                onValueChange = onCollegeRollChange,
                label = { Text(stringResource(R.string.label_college_roll)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )

            if (uiState.error != null) {
                Spacer(modifier = Modifier.height(16.dp))
                InlineErrorCard(
                    message = uiState.error.asString(),
                    isNoInternet = uiState.isNoInternet,
                    onRetry = onSubmit,
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = onSubmit,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = stringResource(R.string.action_complete_profile))
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun StudentProfileScreenPreview() {
    SawalTheme {
        StudentProfileScreen(
            uiState = StudentProfileUiState(name = "Aarav", branch = "CSE", year = 2, section = "A"),
            onNameChange = {},
            onBranchChange = {},
            onYearChange = {},
            onSectionChange = {},
            onCollegeRollChange = {},
            onSubmit = {},
        )
    }
}
