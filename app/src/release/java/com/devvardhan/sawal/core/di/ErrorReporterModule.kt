package com.devvardhan.sawal.core.di

import com.devvardhan.sawal.core.error.CrashlyticsErrorReporter
import com.devvardhan.sawal.core.error.ErrorReporter
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class ErrorReporterModule {

    @Binds
    @Singleton
    abstract fun bindErrorReporter(impl: CrashlyticsErrorReporter): ErrorReporter
}
