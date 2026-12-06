package com.devvardhan.sawal.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.devvardhan.sawal.data.local.entity.SubjectEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SubjectDao {

    @Query(
        """
        SELECT * FROM subjects
        WHERE (:includeArchived = 1 OR archived = 0)
        ORDER BY semester ASC, branch ASC, name ASC
        """,
    )
    fun observeSubjects(includeArchived: Boolean): Flow<List<SubjectEntity>>

    @Query("SELECT * FROM subjects WHERE id = :subjectId LIMIT 1")
    fun observeSubjectById(subjectId: String): Flow<SubjectEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(subjects: List<SubjectEntity>)

    @Query("DELETE FROM subjects")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceAll(subjects: List<SubjectEntity>) {
        deleteAll()
        if (subjects.isNotEmpty()) {
            insertAll(subjects)
        }
    }
}
