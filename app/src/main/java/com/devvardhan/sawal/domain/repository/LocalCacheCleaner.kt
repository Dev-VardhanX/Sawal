package com.devvardhan.sawal.domain.repository

interface LocalCacheCleaner {
    suspend fun clearAll()
}
