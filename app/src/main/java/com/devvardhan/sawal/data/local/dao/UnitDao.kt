package com.devvardhan.sawal.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.devvardhan.sawal.data.local.entity.UnitEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface UnitDao {

    @Query("SELECT * FROM units WHERE subject_id = :subjectId ORDER BY position ASC, name ASC")
    fun observeUnitsForSubject(subjectId: String): Flow<List<UnitEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(units: List<UnitEntity>)

    @Query("DELETE FROM units WHERE subject_id = :subjectId")
    suspend fun deleteBySubject(subjectId: String)

    @Query("DELETE FROM units")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceForSubject(subjectId: String, units: List<UnitEntity>) {
        deleteBySubject(subjectId)
        if (units.isNotEmpty()) {
            insertAll(units)
        }
    }
}
