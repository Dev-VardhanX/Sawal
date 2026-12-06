package com.devvardhan.sawal.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.devvardhan.sawal.data.local.dao.SubjectDao
import com.devvardhan.sawal.data.local.dao.UnitDao
import com.devvardhan.sawal.data.local.entity.SubjectEntity
import com.devvardhan.sawal.data.local.entity.UnitEntity

@Database(
    entities = [SubjectEntity::class, UnitEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class SawalDatabase : RoomDatabase() {
    abstract fun subjectDao(): SubjectDao
    abstract fun unitDao(): UnitDao
}
