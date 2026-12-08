package com.devvardhan.sawal.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.designsystem.LoadingState
import com.devvardhan.sawal.core.designsystem.PrimaryButton
import com.devvardhan.sawal.core.designsystem.SawalCard
import com.devvardhan.sawal.core.designsystem.SawalScaffold
import com.devvardhan.sawal.core.designsystem.SawalSpacing
import com.devvardhan.sawal.core.designsystem.SawalTextField
import com.devvardhan.sawal.core.designsystem.SawalTheme
import com.devvardhan.sawal.core.designsystem.SawalWordmark
import com.devvardhan.sawal.core.designsystem.SecondaryButton
import com.devvardhan.sawal.core.designsystem.StatusChip
import com.devvardhan.sawal.core.designsystem.StatusChipKind
import com.devvardhan.sawal.core.designsystem.TertiaryButton
import com.devvardhan.sawal.core.designsystem.hardShadow
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.data.auth.AndroidGoogleCredentialClient

@Composable
fun SignInRouteScreen(
    modifier: Modifier = Modifier,
    viewModel: SignInViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    SignInScreen(
        uiState = uiState,
        onEmailChange = viewModel::onEmailChange,
        onPasswordChange = viewModel::onPasswordChange,
        onTogglePasswordVisibility = viewModel::togglePasswordVisibility,
        onToggleMode = viewModel::toggleMode,
        onSubmit = viewModel::submit,
        onGoogleSignIn = {
            viewModel.signInWithGoogle { webClientId, hashedNonce ->
                AndroidGoogleCredentialClient.requestGoogleId(
                    context = context,
                    webClientId = webClientId,
                    hashedNonce = hashedNonce,
                )
            }
        },
        modifier = modifier,
    )
}

@Composable
fun SignInScreen(
    uiState: SignInUiState,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onTogglePasswordVisibility: () -> Unit,
    onToggleMode: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    onGoogleSignIn: () -> Unit = {},
) {
    SawalScaffold(modifier = modifier.fillMaxSize()) { innerPadding ->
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
                .padding(horizontal = SawalSpacing.xl, vertical = SawalSpacing.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            val neo = SawalTheme.neo
            val badgeShape = RoundedCornerShape(20.dp)
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .hardShadow(offset = neo.shadowOffset, color = neo.hardShadow, shape = badgeShape)
                    .clip(badgeShape)
                    .background(neo.lime, badgeShape)
                    .border(neo.borderWidth, neo.border, badgeShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.School,
                    contentDescription = null,
                    tint = neo.onLime,
                    modifier = Modifier.size(38.dp),
                )
            }

            Spacer(modifier = Modifier.height(SawalSpacing.lg))

            SawalWordmark(fontSizeScale = 1.6f)
            Spacer(modifier = Modifier.height(SawalSpacing.xs))
            Text(
                text = stringResource(R.string.sign_in_tagline),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            if (!uiState.isBackendConfigured) {
                Spacer(modifier = Modifier.height(SawalSpacing.md))
                StatusChip(
                    kind = StatusChipKind.ERROR,
                    label = stringResource(R.string.backend_not_configured),
                )
            }

            Spacer(modifier = Modifier.height(SawalSpacing.xxl))

            if (uiState.isGoogleSignInEnabled) {
                PrimaryButton(
                    text = stringResource(R.string.action_continue_with_google),
                    onClick = onGoogleSignIn,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = uiState.isBackendConfigured,
                )

                Spacer(modifier = Modifier.height(SawalSpacing.lg))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SawalSpacing.md),
                ) {
                    HorizontalDivider(modifier = Modifier.weight(1f))
                    Text(
                        text = stringResource(R.string.auth_or_divider),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    HorizontalDivider(modifier = Modifier.weight(1f))
                }

                Spacer(modifier = Modifier.height(SawalSpacing.lg))
            }

            SawalCard(
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SawalSpacing.md),
                ) {
                    Text(
                        text = stringResource(
                            if (uiState.mode == AuthMode.SIGN_IN) {
                                R.string.sign_in_title
                            } else {
                                R.string.sign_up_title
                            },
                        ),
                        style = MaterialTheme.typography.titleMedium,
                    )

                    SawalTextField(
                        value = uiState.email,
                        onValueChange = onEmailChange,
                        label = stringResource(R.string.label_email),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Next,
                        ),
                    )

                    SawalTextField(
                        value = uiState.password,
                        onValueChange = onPasswordChange,
                        label = stringResource(R.string.label_password),
                        supportingText = stringResource(R.string.password_supporting_min_length),
                        singleLine = true,
                        isPassword = true,
                        passwordVisible = uiState.passwordVisible,
                        onTogglePasswordVisibility = onTogglePasswordVisibility,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { onSubmit() }),
                    )

                    if (uiState.checkEmailMessage) {
                        SawalCard(
                            modifier = Modifier.fillMaxWidth(),
                            containerColor = SawalTheme.semanticColors.successContainer,
                            border = null,
                        ) {
                            Text(
                                text = stringResource(R.string.sign_up_check_email),
                                style = MaterialTheme.typography.bodyMedium,
                                color = SawalTheme.semanticColors.onSuccessContainer,
                                modifier = Modifier.padding(SawalSpacing.md),
                            )
                        }
                    }

                    if (uiState.error != null) {
                        InlineErrorCard(
                            message = uiState.error.asString(),
                            isNoInternet = uiState.isNoInternet,
                            onRetry = if (uiState.lastAttemptedGoogle) onGoogleSignIn else onSubmit,
                        )
                    }

                    if (uiState.isGoogleSignInEnabled) {
                        SecondaryButton(
                            text = stringResource(
                                if (uiState.mode == AuthMode.SIGN_IN) {
                                    R.string.action_sign_in
                                } else {
                                    R.string.action_sign_up
                                },
                            ),
                            onClick = onSubmit,
                            modifier = Modifier.fillMaxWidth(),
                            enabled = uiState.isBackendConfigured,
                        )
                    } else {
                        PrimaryButton(
                            text = stringResource(
                                if (uiState.mode == AuthMode.SIGN_IN) {
                                    R.string.action_sign_in
                                } else {
                                    R.string.action_sign_up
                                },
                            ),
                            onClick = onSubmit,
                            modifier = Modifier.fillMaxWidth(),
                            enabled = uiState.isBackendConfigured,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(SawalSpacing.sm))

            TertiaryButton(
                text = stringResource(
                    if (uiState.mode == AuthMode.SIGN_IN) {
                        R.string.switch_to_sign_up
                    } else {
                        R.string.switch_to_sign_in
                    },
                ),
                onClick = onToggleMode,
            )
        }
    }
}

@Composable
internal fun InlineErrorCard(
    message: String,
    isNoInternet: Boolean,
    onRetry: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    SawalCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = SawalTheme.semanticColors.errorContainer,
        border = null,
    ) {
        Column(modifier = Modifier.padding(SawalSpacing.lg)) {
            if (isNoInternet) {
                Text(
                    text = stringResource(R.string.error_no_internet_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = SawalTheme.semanticColors.onErrorContainer,
                )
                Spacer(modifier = Modifier.height(SawalSpacing.xs))
            }
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = SawalTheme.semanticColors.onErrorContainer,
            )
            if (isNoInternet && onRetry != null) {
                Spacer(modifier = Modifier.height(SawalSpacing.sm))
                SecondaryButton(
                    text = stringResource(R.string.action_retry),
                    onClick = onRetry,
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SignInScreenPreview() {
    SawalTheme {
        SignInScreen(
            uiState = SignInUiState(
                isBackendConfigured = true,
                isGoogleSignInEnabled = true,
                error = UiText.Resource(R.string.error_invalid_credentials),
            ),
            onEmailChange = {},
            onPasswordChange = {},
            onTogglePasswordVisibility = {},
            onToggleMode = {},
            onSubmit = {},
            onGoogleSignIn = {},
        )
    }
}
