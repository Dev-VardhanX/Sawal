package com.devvardhan.sawal.data.di

import com.devvardhan.sawal.data.auth.AndroidGoogleCredentialClient
import com.devvardhan.sawal.data.importer.AndroidImportSourceReader
import com.devvardhan.sawal.data.importer.FileImportDraftStore
import com.devvardhan.sawal.data.local.RoomCacheCleaner
import com.devvardhan.sawal.data.remote.SupabaseQuestionImageStorage
import com.devvardhan.sawal.data.repository.SupabaseAttemptRepository
import com.devvardhan.sawal.data.repository.SupabaseAuthRepository
import com.devvardhan.sawal.data.repository.SupabaseProfileRepository
import com.devvardhan.sawal.data.repository.SupabaseQuestionRepository
import com.devvardhan.sawal.data.repository.SupabaseQuizRepository
import com.devvardhan.sawal.data.repository.SupabaseSubjectRepository
import com.devvardhan.sawal.data.repository.SupabaseUnitRepository
import com.devvardhan.sawal.domain.auth.CredentialStateManager
import com.devvardhan.sawal.domain.importer.ImportDraftStore
import com.devvardhan.sawal.domain.importer.ImportSourceReader
import com.devvardhan.sawal.domain.importer.QuestionExtractor
import com.devvardhan.sawal.domain.importer.RuleBasedQuestionExtractor
import com.devvardhan.sawal.domain.repository.AttemptRepository
import com.devvardhan.sawal.domain.repository.AuthRepository
import com.devvardhan.sawal.domain.repository.LocalCacheCleaner
import com.devvardhan.sawal.domain.repository.ProfileRepository
import com.devvardhan.sawal.domain.repository.QuestionImageStorage
import com.devvardhan.sawal.domain.repository.QuestionRepository
import com.devvardhan.sawal.domain.repository.QuizRepository
import com.devvardhan.sawal.domain.repository.SubjectRepository
import com.devvardhan.sawal.domain.repository.UnitRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindAuthRepository(impl: SupabaseAuthRepository): AuthRepository

    @Binds
    @Singleton
    abstract fun bindProfileRepository(impl: SupabaseProfileRepository): ProfileRepository

    @Binds
    @Singleton
    abstract fun bindSubjectRepository(impl: SupabaseSubjectRepository): SubjectRepository

    @Binds
    @Singleton
    abstract fun bindUnitRepository(impl: SupabaseUnitRepository): UnitRepository

    @Binds
    @Singleton
    abstract fun bindLocalCacheCleaner(impl: RoomCacheCleaner): LocalCacheCleaner

    @Binds
    @Singleton
    abstract fun bindQuestionRepository(impl: SupabaseQuestionRepository): QuestionRepository

    @Binds
    @Singleton
    abstract fun bindQuestionImageStorage(impl: SupabaseQuestionImageStorage): QuestionImageStorage

    @Binds
    @Singleton
    abstract fun bindQuizRepository(impl: SupabaseQuizRepository): QuizRepository

    @Binds
    @Singleton
    abstract fun bindCredentialStateManager(impl: AndroidGoogleCredentialClient): CredentialStateManager

    @Binds
    @Singleton
    abstract fun bindImportSourceReader(impl: AndroidImportSourceReader): ImportSourceReader

    @Binds
    @Singleton
    abstract fun bindImportDraftStore(impl: FileImportDraftStore): ImportDraftStore

    @Binds
    @Singleton
    abstract fun bindQuestionExtractor(impl: RuleBasedQuestionExtractor): QuestionExtractor

    @Binds
    @Singleton
    abstract fun bindAttemptRepository(impl: SupabaseAttemptRepository): AttemptRepository
}
