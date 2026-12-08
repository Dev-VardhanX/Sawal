package com.devvardhan.sawal.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.designsystem.EmptyState as DesignSystemEmptyState
import com.devvardhan.sawal.core.designsystem.ErrorState as DesignSystemErrorState
import com.devvardhan.sawal.core.designsystem.LoadingState as DesignSystemLoadingState
import com.devvardhan.sawal.core.designsystem.UiStateContent as DesignSystemUiStateContent

@Composable
fun LoadingState(
    modifier: Modifier = Modifier,
    message: String = stringResource(R.string.state_loading),
) {
    DesignSystemLoadingState(modifier = modifier, message = message)
}

@Composable
fun EmptyState(
    modifier: Modifier = Modifier,
    title: String = stringResource(R.string.state_empty_default_title),
    message: String = stringResource(R.string.state_empty_default_message),
) {
    DesignSystemEmptyState(
        modifier = modifier,
        title = title,
        message = message,
    )
}

@Composable
fun ErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
) {
    DesignSystemErrorState(
        message = message,
        onRetry = onRetry,
        modifier = modifier,
        title = title,
    )
}

@Composable
fun <T> UiStateContent(
    state: UiState<T>,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    emptyTitle: String = stringResource(R.string.state_empty_default_title),
    emptyMessage: String = stringResource(R.string.state_empty_default_message),
    content: @Composable (T) -> Unit,
) {
    DesignSystemUiStateContent(
        state = state,
        onRetry = onRetry,
        modifier = modifier,
        emptyTitle = emptyTitle,
        emptyMessage = emptyMessage,
        content = content,
    )
}
