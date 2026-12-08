package com.devvardhan.sawal.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.designsystem.LoadingState
import com.devvardhan.sawal.core.designsystem.PrimaryButton
import com.devvardhan.sawal.core.designsystem.SawalScaffold
import com.devvardhan.sawal.core.designsystem.SawalSpacing
import com.devvardhan.sawal.core.designsystem.SawalTheme
import com.devvardhan.sawal.core.designsystem.SecondaryButton
import com.devvardhan.sawal.core.util.UiText

@Composable
fun PendingScreen(
    isRefreshing: Boolean,
    error: UiText?,
    isNoInternet: Boolean,
    onRefresh: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SawalScaffold(modifier = modifier.fillMaxSize()) { innerPadding ->
        if (isRefreshing) {
            LoadingState(modifier = Modifier.padding(innerPadding))
            return@SawalScaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = SawalSpacing.xl, vertical = SawalSpacing.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(SawalTheme.semanticColors.warningContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.HourglassTop,
                    contentDescription = null,
                    tint = SawalTheme.semanticColors.onWarningContainer,
                    modifier = Modifier.size(44.dp),
                )
            }

            Spacer(modifier = Modifier.height(SawalSpacing.xl))

            Text(
                text = stringResource(R.string.pending_title),
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(SawalSpacing.sm))
            Text(
                text = stringResource(R.string.pending_message),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            if (error != null) {
                Spacer(modifier = Modifier.height(SawalSpacing.lg))
                InlineErrorCard(
                    message = error.asString(),
                    isNoInternet = isNoInternet,
                    onRetry = onRefresh,
                )
            }

            Spacer(modifier = Modifier.height(SawalSpacing.xl))
            PrimaryButton(
                text = stringResource(R.string.pending_check_status),
                onClick = onRefresh,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(SawalSpacing.md))
            SecondaryButton(
                text = stringResource(R.string.action_sign_out),
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun PendingScreenPreview() {
    SawalTheme {
        PendingScreen(
            isRefreshing = false,
            error = null,
            isNoInternet = false,
            onRefresh = {},
            onSignOut = {},
        )
    }
}
