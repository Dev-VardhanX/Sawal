package com.devvardhan.sawal.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import com.devvardhan.sawal.core.designsystem.SawalChoiceChips
import com.devvardhan.sawal.core.designsystem.SawalScaffold
import com.devvardhan.sawal.core.designsystem.SawalSpacing
import com.devvardhan.sawal.core.designsystem.SawalTextField
import com.devvardhan.sawal.core.designsystem.SawalTheme
import com.devvardhan.sawal.core.designsystem.SawalTopBar
import com.devvardhan.sawal.core.designsystem.SawalTopBarAction
import com.devvardhan.sawal.core.designsystem.SelectField
import com.devvardhan.sawal.core.designsystem.TertiaryButton

@Composable
fun StudentProfileRouteScreen(
    onFacultyClick: () -> Unit,
    onSignOut: () -> Unit,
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
        onFacultyClick = onFacultyClick,
        onSignOut = onSignOut,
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
    onFacultyClick: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val otherLabel = stringResource(R.string.onboarding_branch_other)
    var useCustomBranch by rememberSaveable { mutableStateOf(false) }

    SawalScaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            SawalTopBar(
                title = stringResource(R.string.onboarding_setup_title),
                actions = listOf(
                    SawalTopBarAction(
                        label = stringResource(R.string.action_sign_out),
                        onClick = onSignOut,
                    ),
                ),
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
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        PrimaryButton(
                            text = stringResource(R.string.onboarding_continue),
                            onClick = onSubmit,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(modifier = Modifier.height(SawalSpacing.xs))
                        TertiaryButton(
                            text = stringResource(R.string.onboarding_im_faculty),
                            onClick = onFacultyClick,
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
                text = stringResource(R.string.student_profile_subtitle),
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

            if (uiState.availableBranches.isNotEmpty()) {
                val options = uiState.availableBranches + otherLabel
                val selectedOption = when {
                    useCustomBranch -> otherLabel
                    uiState.branch in uiState.availableBranches -> uiState.branch
                    uiState.branch.isNotBlank() -> otherLabel
                    else -> ""
                }
                SelectField(
                    label = stringResource(R.string.label_branch),
                    selectedLabel = selectedOption,
                    options = options,
                    onSelectIndex = { index ->
                        val picked = options[index]
                        if (picked == otherLabel) {
                            useCustomBranch = true
                            if (uiState.branch in uiState.availableBranches) {
                                onBranchChange("")
                            }
                        } else {
                            useCustomBranch = false
                            onBranchChange(picked)
                        }
                    },
                )
                if (selectedOption == otherLabel) {
                    SawalTextField(
                        value = uiState.branch,
                        onValueChange = onBranchChange,
                        label = stringResource(R.string.onboarding_branch_custom_label),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    )
                }
            } else {
                SawalTextField(
                    value = uiState.branch,
                    onValueChange = onBranchChange,
                    label = stringResource(R.string.label_branch),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(SawalSpacing.xs)) {
                Text(
                    text = stringResource(R.string.label_year),
                    style = MaterialTheme.typography.labelLarge,
                )
                val yearOptions = listOf(1, 2, 3, 4)
                val yearLabels = yearOptions.map { yr -> stringResource(R.string.year_option_format, yr) }
                SawalChoiceChips(
                    options = yearLabels,
                    selectedIndex = yearOptions.indexOf(uiState.year),
                    onSelect = { idx -> onYearChange(yearOptions[idx]) },
                )
            }

            SawalTextField(
                value = uiState.section,
                onValueChange = onSectionChange,
                label = stringResource(R.string.label_section),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            )

            SawalTextField(
                value = uiState.collegeRoll,
                onValueChange = onCollegeRollChange,
                label = stringResource(R.string.label_college_roll),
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

            Spacer(modifier = Modifier.height(SawalSpacing.md))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun StudentProfileScreenPreview() {
    SawalTheme {
        StudentProfileScreen(
            uiState = StudentProfileUiState(
                name = "Aarav",
                branch = "CSE",
                availableBranches = listOf("CSE", "ECE", "ME"),
                year = 2,
                section = "A",
            ),
            onNameChange = {},
            onBranchChange = {},
            onYearChange = {},
            onSectionChange = {},
            onCollegeRollChange = {},
            onSubmit = {},
            onFacultyClick = {},
            onSignOut = {},
        )
    }
}
