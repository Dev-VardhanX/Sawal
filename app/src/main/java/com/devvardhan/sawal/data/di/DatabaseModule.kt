package com.devvardhan.sawal.data.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.devvardhan.sawal.data.local.SawalDatabase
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

    private val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `quizzes` (
                    `id` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `subject_id` TEXT NOT NULL,
                    `unit_id` TEXT,
                    `kind` TEXT NOT NULL,
                    `shuffle_questions` INTEGER NOT NULL,
                    `shuffle_options` INTEGER NOT NULL,
                    `max_attempts` INTEGER,
                    `status` TEXT NOT NULL,
                    `created_by` TEXT NOT NULL,
                    `question_count` INTEGER NOT NULL,
                    `updated_at` TEXT NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_quizzes_subject_id` ON `quizzes` (`subject_id`)")
        }
    }

    @Provides
    @Singleton
    fun provideSawalDatabase(@ApplicationContext context: Context): SawalDatabase =
        Room.databaseBuilder(
            context,
            SawalDatabase::class.java,
            "sawal_cache.db",
        )
            .addMigrations(MIGRATION_1_2)
            .build()

    @Provides
    fun provideSubjectDao(database: SawalDatabase): SubjectDao = database.subjectDao()

    @Provides
    fun provideUnitDao(database: SawalDatabase): UnitDao = database.unitDao()

    @Provides
    fun provideQuizDao(database: SawalDatabase): QuizDao = database.quizDao()
}
