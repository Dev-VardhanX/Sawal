package com.devvardhan.sawal.data.remote

import com.devvardhan.sawal.core.di.BackendConfig
import com.devvardhan.sawal.core.di.DispatcherProvider
import com.devvardhan.sawal.core.util.StorageUrlBuilder
import com.devvardhan.sawal.domain.image.CompressedImage
import com.devvardhan.sawal.domain.repository.QuestionImageStorage
import dagger.Lazy
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SupabaseQuestionImageStorage @Inject constructor(
    private val supabaseClient: Lazy<SupabaseClient>,
    private val backendConfig: BackendConfig,
    private val dispatchers: DispatcherProvider,
) : QuestionImageStorage {

    override suspend fun uploadQuestionImage(image: CompressedImage): String {
        check(backendConfig.isConfigured) { "Backend is not configured" }
        return withContext(dispatchers.io) {
            val client = supabaseClient.get()
            val userId = client.auth.currentUserOrNull()?.id
                ?: client.auth.currentSessionOrNull()?.user?.id
                ?: throw IllegalStateException("Authentication required")

            val objectPath = "$userId/${UUID.randomUUID()}.${image.fileExtension}"
            val parsedContentType = runCatching { ContentType.parse(image.mimeType) }
                .getOrDefault(ContentType.Image.JPEG)

            client.storage
                .from(StorageUrlBuilder.QUESTION_IMAGES_BUCKET)
                .upload(path = objectPath, data = image.bytes) {
                    upsert = false
                    contentType = parsedContentType
                }

            objectPath
        }
    }

    override suspend fun deleteImages(paths: List<String>) {
        if (paths.isEmpty()) return
        check(backendConfig.isConfigured) { "Backend is not configured" }
        withContext(dispatchers.io) {
            supabaseClient.get().storage
                .from(StorageUrlBuilder.QUESTION_IMAGES_BUCKET)
                .delete(paths)
        }
    }
}
