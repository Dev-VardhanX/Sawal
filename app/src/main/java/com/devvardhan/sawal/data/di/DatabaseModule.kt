package com.devvardhan.sawal.data.di

import android.content.Context
import androidx.room.Room
import com.devvardhan.sawal.data.local.SawalDatabase
import com.devvardhan.sawal.data.local.dao.AttemptHistoryDao
import com.devvardhan.sawal.data.local.dao.QuizDao
import com.devvardhan.sawal.data.local.dao.SubjectDao
import com.devvardhan.sawal.data.local.dao.UnitDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideSawalDatabase(@ApplicationContext context: Context): SawalDatabase =
        Room.databaseBuilder(
            context,
            SawalDatabase::class.java,
            "sawal_cache.db",
        )
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()

    @Provides
    fun provideSubjectDao(database: SawalDatabase): SubjectDao = database.subjectDao()

    @Provides
    fun provideUnitDao(database: SawalDatabase): UnitDao = database.unitDao()

    @Provides
    fun provideQuizDao(database: SawalDatabase): QuizDao = database.quizDao()

    @Provides
    fun provideAttemptHistoryDao(database: SawalDatabase): AttemptHistoryDao =
        database.attemptHistoryDao()
}
