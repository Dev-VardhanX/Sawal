package com.devvardhan.sawal.core.di

import com.devvardhan.sawal.core.error.ErrorReporter
import com.devvardhan.sawal.core.error.NoOpErrorReporter
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object ErrorReporterModule {

    @Provides
    @Singleton
    fun provideErrorReporter(): ErrorReporter = NoOpErrorReporter
}
