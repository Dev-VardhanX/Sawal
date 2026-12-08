package com.devvardhan.sawal.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.designsystem.SawalCard
import com.devvardhan.sawal.core.designsystem.SawalScaffold
import com.devvardhan.sawal.core.designsystem.SawalSpacing
import com.devvardhan.sawal.core.designsystem.SawalTopBar

@Composable
fun PrivacyDataRouteScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    PrivacyDataScreen(
        supportEmail = viewModel.appInfo.supportEmail,
        onBack = onBack,
        modifier = modifier,
    )
}

@Composable
fun PrivacyDataScreen(
    supportEmail: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SawalScaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            SawalTopBar(
                title = stringResource(R.string.privacy_title),
                onBack = onBack,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = SawalSpacing.screenMargin, vertical = SawalSpacing.md),
            verticalArrangement = Arrangement.spacedBy(SawalSpacing.md),
        ) {
            PrivacySectionCard(
                title = stringResource(R.string.privacy_stored_heading),
                body = stringResource(R.string.privacy_stored_body),
            )
            PrivacySectionCard(
                title = stringResource(R.string.privacy_visibility_heading),
                body = stringResource(R.string.privacy_visibility_body),
            )
            PrivacySectionCard(
                title = stringResource(R.string.privacy_deletion_heading),
                body = if (supportEmail.isNotBlank()) {
                    stringResource(R.string.privacy_deletion_body_support, supportEmail)
                } else {
                    stringResource(R.string.privacy_deletion_body_default)
                },
            )
        }
    }
}

@Composable
private fun PrivacySectionCard(
    title: String,
    body: String,
) {
    SawalCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(SawalSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(SawalSpacing.sm),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
