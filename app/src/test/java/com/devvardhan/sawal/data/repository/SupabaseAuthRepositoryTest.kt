package com.devvardhan.sawal.data.repository

import com.devvardhan.sawal.core.di.BackendConfig
import com.devvardhan.sawal.core.di.DispatcherProvider
import com.devvardhan.sawal.domain.auth.CredentialStateManager
import com.devvardhan.sawal.domain.repository.LocalCacheCleaner
import dagger.Lazy
import io.github.jan.supabase.SupabaseClient
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SupabaseAuthRepositoryTest {

    private class FakeCredentialStateManager : CredentialStateManager {
        var clearCalls = 0
        var errorToThrow: Throwable? = null

        override suspend fun clearCredentialState() {
            clearCalls++
            errorToThrow?.let { throw it }
        }
    }

    private class FakeCacheCleaner : LocalCacheCleaner {
        var clearCalls = 0
        override suspend fun clearAll() {
            clearCalls++
        }
    }

    private val testDispatchers = object : DispatcherProvider {
        override val main: CoroutineDispatcher = Dispatchers.Unconfined
        override val io: CoroutineDispatcher = Dispatchers.Unconfined
        override val default: CoroutineDispatcher = Dispatchers.Unconfined
    }

    private val unconfiguredClient = Lazy<SupabaseClient> {
        error("SupabaseClient should not be initialized when unconfigured")
    }

    @Test
    fun `signOut clears credential state and local cache cleanly`() = runTest {
        val credentialManager = FakeCredentialStateManager()
        val cacheCleaner = FakeCacheCleaner()
        val repo = SupabaseAuthRepository(
            supabaseClient = unconfiguredClient,
            backendConfig = BackendConfig("", "", ""),
            dispatchers = testDispatchers,
            localCacheCleaner = cacheCleaner,
            credentialStateManager = credentialManager,
        )

        repo.signOut()

        assertEquals(1, cacheCleaner.clearCalls)
        assertEquals(1, credentialManager.clearCalls)
        assertNull(repo.suggestedDisplayName.value)
    }

    @Test
    fun `signOut ignores non-cancellation credential cleanup error`() = runTest {
        val credentialManager = FakeCredentialStateManager().apply {
            errorToThrow = IllegalStateException("Play Services unavailable")
        }
        val cacheCleaner = FakeCacheCleaner()
        val repo = SupabaseAuthRepository(
            supabaseClient = unconfiguredClient,
            backendConfig = BackendConfig("", "", ""),
            dispatchers = testDispatchers,
            localCacheCleaner = cacheCleaner,
            credentialStateManager = credentialManager,
        )

        repo.signOut()

        assertEquals(1, cacheCleaner.clearCalls)
        assertEquals(1, credentialManager.clearCalls)
    }

    @Test
    fun `extractDisplayName reads trimmed full_name or falls back to name`() {
        val fullNameJson = buildJsonObject {
            put("full_name", "  Priya Sharma  ")
            put("name", "Ignored Fallback")
        }
        val nameOnlyJson = buildJsonObject {
            put("name", "  Rohan Verma  ")
        }
        val blankJson = buildJsonObject {
            put("full_name", "   ")
        }

        assertEquals("Priya Sharma", SupabaseAuthRepository.extractDisplayName(fullNameJson))
        assertEquals("Rohan Verma", SupabaseAuthRepository.extractDisplayName(nameOnlyJson))
        assertNull(SupabaseAuthRepository.extractDisplayName(blankJson))
        assertNull(SupabaseAuthRepository.extractDisplayName(null))
    }
}
