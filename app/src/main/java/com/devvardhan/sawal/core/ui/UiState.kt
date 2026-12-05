package com.devvardhan.sawal.core.ui

import com.devvardhan.sawal.core.util.UiText

/** Standard screen state contract used across features. */
sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Content<T>(val data: T) : UiState<T>
    data object Empty : UiState<Nothing>
    data class Error(val message: UiText) : UiState<Nothing>
    data object NoInternet : UiState<Nothing>
}

