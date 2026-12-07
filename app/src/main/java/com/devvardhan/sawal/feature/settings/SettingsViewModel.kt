package com.devvardhan.sawal.feature.settings

import androidx.lifecycle.ViewModel
import com.devvardhan.sawal.core.di.BackendConfig
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

data class SettingsAppInfo(
    val versionName: String,
    val versionCode: Int,
    val supportEmail: String,
) {
    val isFeedbackEnabled: Boolean
        get() = supportEmail.isNotBlank()
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    backendConfig: BackendConfig,
) : ViewModel() {
    val appInfo: SettingsAppInfo = SettingsAppInfo(
        versionName = backendConfig.appVersionName,
        versionCode = backendConfig.appVersionCode,
        supportEmail = backendConfig.supportEmail.trim(),
    )
}
