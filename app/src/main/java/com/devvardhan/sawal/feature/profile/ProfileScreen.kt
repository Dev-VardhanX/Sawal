package com.devvardhan.sawal.feature.profile

import android.content.Intent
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.designsystem.ConfirmDialog
import com.devvardhan.sawal.core.designsystem.DestructiveButton
import com.devvardhan.sawal.core.designsystem.ListRow
import com.devvardhan.sawal.core.designsystem.SawalCard
import com.devvardhan.sawal.core.designsystem.SawalScaffold
import com.devvardhan.sawal.core.designsystem.SawalSnackbarHost
import com.devvardhan.sawal.core.designsystem.SawalSpacing
import com.devvardhan.sawal.core.designsystem.SawalTheme
import com.devvardhan.sawal.core.designsystem.SawalTopBar
import com.devvardhan.sawal.core.designsystem.SawalSwitchRow
import com.devvardhan.sawal.core.designsystem.SectionHeader
import com.devvardhan.sawal.core.designsystem.StatusChip
import com.devvardhan.sawal.core.designsystem.StatusChipKind
import com.devvardhan.sawal.core.designsystem.motion.MotionPreferences
import com.devvardhan.sawal.domain.model.AccountStatus
import com.devvardhan.sawal.domain.model.UserProfile
import com.devvardhan.sawal.domain.model.UserRole
import com.devvardhan.sawal.feature.settings.FeedbackIntentBuilder
import com.devvardhan.sawal.feature.settings.SettingsAppInfo
import com.devvardhan.sawal.feature.settings.SettingsViewModel
import kotlinx.coroutines.launch

@Composable
fun ProfileRouteScreen(
    profile: UserProfile,
    onOpenPrivacy: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    ProfileScreen(
        profile = profile,
        appInfo = viewModel.appInfo,
        onOpenPrivacy = onOpenPrivacy,
        onSignOut = onSignOut,
        modifier = modifier,
    )
}

@Composable
fun ProfileScreen(
    profile: UserProfile,
    appInfo: SettingsAppInfo,
    onOpenPrivacy: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    var showSignOutDialog by rememberSaveable { mutableStateOf(false) }

    val roleLabel = when (profile.role) {
        UserRole.STUDENT -> stringResource(R.string.role_label_student)
        UserRole.FACULTY -> stringResource(R.string.role_label_faculty)
        UserRole.ADMIN -> stringResource(R.string.role_label_admin)
    }
    val notSpecified = stringResource(R.string.settings_value_not_specified)
    val displayName = profile.name.orEmpty().ifBlank { roleLabel }
    val initials = displayName
        .split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }
        .ifBlank { roleLabel.first().uppercaseChar().toString() }

    if (showSignOutDialog) {
        ConfirmDialog(
            title = stringResource(R.string.profile_sign_out_confirm_title),
            message = stringResource(R.string.profile_sign_out_confirm_message),
            confirmLabel = stringResource(R.string.action_sign_out),
            onConfirm = {
                showSignOutDialog = false
                onSignOut()
            },
            onDismiss = { showSignOutDialog = false },
            isDestructive = true,
        )
    }

    SawalScaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SawalSnackbarHost(hostState = snackbarHostState) },
        topBar = {
            SawalTopBar(title = stringResource(R.string.profile_title))
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = SawalSpacing.screenMargin, vertical = SawalSpacing.md),
            verticalArrangement = Arrangement.spacedBy(SawalSpacing.lg),
        ) {
            SawalCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SawalSpacing.lg),
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .border(2.dp, SawalTheme.neo.border, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = initials,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(SawalSpacing.xs),
                    ) {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleLarge,
                        )
                        if (!profile.email.isNullOrBlank()) {
                            Text(
                                text = profile.email,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        StatusChip(
                            label = roleLabel,
                            kind = when (profile.role) {
                                UserRole.ADMIN -> StatusChipKind.WARNING
                                UserRole.FACULTY -> StatusChipKind.INFO
                                UserRole.STUDENT -> StatusChipKind.INFO
                            },
                        )
                    }
                }
            }

            SectionHeader(title = stringResource(R.string.settings_account_section))

            SawalCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SawalSpacing.md),
                ) {
                    when (profile.role) {
                        UserRole.STUDENT -> {
                            ProfileInfoRow(
                                label = stringResource(R.string.settings_label_branch),
                                value = profile.branch.orEmpty().ifBlank { notSpecified },
                            )
                            HorizontalDivider()
                            ProfileInfoRow(
                                label = stringResource(R.string.settings_label_year),
                                value = profile.year?.let {
                                    stringResource(R.string.year_option_format, it)
                                } ?: notSpecified,
                            )
                            HorizontalDivider()
                            ProfileInfoRow(
                                label = stringResource(R.string.settings_label_section),
                                value = profile.section.orEmpty().ifBlank { notSpecified },
                            )
                            HorizontalDivider()
                            ProfileInfoRow(
                                label = stringResource(R.string.settings_label_college_roll),
                                value = profile.collegeRoll.orEmpty().ifBlank { notSpecified },
                            )
                        }
                        UserRole.FACULTY -> {
                            ProfileInfoRow(
                                label = stringResource(R.string.settings_label_department),
                                value = profile.department.orEmpty().ifBlank { notSpecified },
                            )
                        }
                        UserRole.ADMIN -> {
                            ProfileInfoRow(
                                label = stringResource(R.string.settings_label_role),
                                value = roleLabel,
                            )
                            if (!profile.department.isNullOrBlank()) {
                                HorizontalDivider()
                                ProfileInfoRow(
                                    label = stringResource(R.string.settings_label_department),
                                    value = profile.department,
                                )
                            }
                        }
                    }
                }
            }

            SectionHeader(title = stringResource(R.string.settings_about_section))

            SawalCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    ListRow(
                        title = stringResource(R.string.settings_privacy_data),
                        subtitle = stringResource(R.string.settings_privacy_data_subtitle),
                        onClick = onOpenPrivacy,
                        leadingIcon = Icons.Outlined.PrivacyTip,
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    )

                    if (appInfo.isFeedbackEnabled) {
                        HorizontalDivider()
                        ListRow(
                            title = stringResource(R.string.settings_send_feedback),
                            subtitle = stringResource(R.string.settings_send_feedback_subtitle),
                            onClick = {
                                val mailtoUri = FeedbackIntentBuilder
                                    .buildMailtoUriString(
                                        supportEmail = appInfo.supportEmail,
                                        appVersionName = appInfo.versionName,
                                        appVersionCode = appInfo.versionCode,
                                    )
                                    .toUri()
                                val intent = Intent(Intent.ACTION_SENDTO, mailtoUri)
                                runCatching { context.startActivity(intent) }
                                    .onFailure {
                                        coroutineScope.launch {
                                            snackbarHostState.showSnackbar(
                                                resources.getString(R.string.settings_no_email_app),
                                            )
                                        }
                                    }
                            },
                            leadingIcon = Icons.Outlined.Email,
                            trailing = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                        )
                    }

                    HorizontalDivider()
                    var animationsHapticsEnabled by remember {
                        mutableStateOf(MotionPreferences.isEnabled(context))
                    }
                    SawalSwitchRow(
                        title = stringResource(R.string.settings_animations_haptics_title),
                        subtitle = stringResource(R.string.settings_animations_haptics_subtitle),
                        checked = animationsHapticsEnabled,
                        onCheckedChange = { enabled ->
                            animationsHapticsEnabled = enabled
                            MotionPreferences.setEnabled(context, enabled)
                        },
                        modifier = Modifier.padding(horizontal = SawalSpacing.lg, vertical = SawalSpacing.xs),
                    )
                    HorizontalDivider()
                    ListRow(
                        title = stringResource(R.string.settings_app_version),
                        leadingIcon = Icons.Outlined.Info,
                        trailing = {
                            Text(
                                text = stringResource(
                                    R.string.settings_app_version_format,
                                    appInfo.versionName,
                                    appInfo.versionCode,
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    )
                }
            }

            Spacer(modifier = Modifier.height(SawalSpacing.xs))

            DestructiveButton(
                text = stringResource(R.string.action_sign_out),
                onClick = { showSignOutDialog = true },
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(SawalSpacing.lg))
        }
    }
}

@Composable
private fun ProfileInfoRow(
    label: String,
    value: String,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ProfileScreenPreview() {
    SawalTheme {
        ProfileScreen(
            profile = UserProfile(
                id = "1",
                role = UserRole.STUDENT,
                status = AccountStatus.ACTIVE,
                name = "Aarav Sharma",
                email = "aarav@college.edu",
                branch = "CSE",
                year = 3,
                section = "A",
                collegeRoll = "21CS045",
            ),
            appInfo = SettingsAppInfo(
                versionName = "1.0.0",
                versionCode = 1,
                supportEmail = "support@college.edu",
            ),
            onOpenPrivacy = {},
            onSignOut = {},
        )
    }
}
