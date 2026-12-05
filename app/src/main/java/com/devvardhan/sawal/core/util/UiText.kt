package com.devvardhan.sawal.core.util

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

/**
 * Abstracts UI strings so ViewModels and mappers remain free of [Context]
 * and can be asserted directly in JVM unit tests.
 */
sealed interface UiText {
    data class Resource(@param:StringRes val resId: Int) : UiText
    data class Plain(val value: String) : UiText

    @Composable
    fun asString(): String = when (this) {
        is Resource -> stringResource(resId)
        is Plain -> value
    }

    fun asString(context: Context): String = when (this) {
        is Resource -> context.getString(resId)
        is Plain -> value
    }
}

