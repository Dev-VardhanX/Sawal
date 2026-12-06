package com.devvardhan.sawal.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.devvardhan.sawal.data.local.entity.AttemptHistoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AttemptHistoryDao {

    @Query("SELECT * FROM attempt_history ORDER BY COALESCE(submitted_at, started_at) DESC, started_at DESC")
    fun observeAll(): Flow<List<AttemptHistoryEntity>>

    @Query("SELECT * FROM attempt_history WHERE quiz_id = :quizId ORDER BY COALESCE(submitted_at, started_at) DESC, started_at DESC")
    fun observeForQuiz(quizId: String): Flow<List<AttemptHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<AttemptHistoryEntity>)

    @Query("DELETE FROM attempt_history WHERE quiz_id = :quizId")
    suspend fun deleteForQuiz(quizId: String)

    @Query("DELETE FROM attempt_history")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceAll(items: List<AttemptHistoryEntity>) {
        deleteAll()
        if (items.isNotEmpty()) {
            insertAll(items)
        }
    }

    @Transaction
    suspend fun replaceForQuiz(quizId: String, items: List<AttemptHistoryEntity>) {
        deleteForQuiz(quizId)
        if (items.isNotEmpty()) {
            insertAll(items)
        }
    }
}
