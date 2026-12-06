package com.devvardhan.sawal.data.local

import androidx.room.withTransaction
import com.devvardhan.sawal.core.di.DispatcherProvider
import com.devvardhan.sawal.domain.repository.LocalCacheCleaner
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RoomCacheCleaner @Inject constructor(
    private val database: SawalDatabase,
    private val dispatchers: DispatcherProvider,
) : LocalCacheCleaner {

    override suspend fun clearAll() {
        withContext(dispatchers.io) {
            database.withTransaction {
                database.attemptHistoryDao().deleteAll()
                database.quizDao().deleteAll()
                database.unitDao().deleteAll()
                database.subjectDao().deleteAll()
            }
        }
    }
}
