package com.devvardhan.sawal.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.devvardhan.sawal.data.local.entity.QuizEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface QuizDao {

    @Query("SELECT * FROM quizzes WHERE subject_id = :subjectId ORDER BY updated_at DESC, title ASC")
    fun observeQuizzesForSubject(subjectId: String): Flow<List<QuizEntity>>

    @Query(
        "SELECT * FROM quizzes WHERE kind = 'live' AND status = 'published' ORDER BY starts_at ASC, title ASC",
    )
    fun observeAllPublishedLive(): Flow<List<QuizEntity>>

    @Query("SELECT * FROM quizzes ORDER BY updated_at DESC, title ASC")
    fun observeAllQuizzes(): Flow<List<QuizEntity>>

    @Query("SELECT * FROM quizzes WHERE id = :quizId LIMIT 1")
    fun observeQuizById(quizId: String): Flow<QuizEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(quizzes: List<QuizEntity>)

    @Query("DELETE FROM quizzes WHERE subject_id = :subjectId")
    suspend fun deleteBySubject(subjectId: String)

    @Query("DELETE FROM quizzes WHERE kind = 'live' AND status = 'published'")
    suspend fun deleteAllPublishedLive()

    @Query("DELETE FROM quizzes")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceForSubject(subjectId: String, quizzes: List<QuizEntity>) {
        deleteBySubject(subjectId)
        if (quizzes.isNotEmpty()) {
            insertAll(quizzes)
        }
    }

    @Transaction
    suspend fun replacePublishedLive(quizzes: List<QuizEntity>) {
        deleteAllPublishedLive()
        if (quizzes.isNotEmpty()) {
            insertAll(quizzes)
        }
    }

    @Transaction
    suspend fun replaceAll(quizzes: List<QuizEntity>) {
        deleteAll()
        if (quizzes.isNotEmpty()) {
            insertAll(quizzes)
        }
    }
}
