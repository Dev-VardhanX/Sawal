package com.devvardhan.sawal.core.di

import com.devvardhan.sawal.BuildConfig
import com.devvardhan.sawal.domain.auth.GoogleNonceGenerator
import com.devvardhan.sawal.domain.auth.NonceGenerator
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.storage.Storage
import io.ktor.client.engine.okhttp.OkHttp
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object SupabaseModule {

    @Provides
    @Singleton
    fun provideNonceGenerator(): NonceGenerator = GoogleNonceGenerator()

    @Provides
    @Singleton
    fun provideBackendConfig(): BackendConfig = BackendConfig(
        supabaseUrl = BuildConfig.SUPABASE_URL,
        supabaseAnonKey = BuildConfig.SUPABASE_ANON_KEY,
        googleWebClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID,
        supportEmail = BuildConfig.SUPPORT_EMAIL,
        appVersionName = BuildConfig.VERSION_NAME,
        appVersionCode = BuildConfig.VERSION_CODE,
    )

    @Provides
    @Singleton
    fun provideSupabaseClient(config: BackendConfig): SupabaseClient {
        check(config.isConfigured) {
            "SUPABASE_URL and SUPABASE_ANON_KEY must be configured in local.properties"
        }
        return createSupabaseClient(
            supabaseUrl = config.supabaseUrl,
            supabaseKey = config.supabaseAnonKey,
        ) {
            httpEngine = OkHttp.create()
            install(Auth)
            install(Postgrest)
            install(Storage)
        }
    }
}

