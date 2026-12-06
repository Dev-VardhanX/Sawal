package com.devvardhan.sawal.core.util

/**
 * Builds public Supabase Storage URLs from [BuildConfig.SUPABASE_URL] and the
 * relative object path stored in the database.
 */
object StorageUrlBuilder {
    const val QUESTION_IMAGES_BUCKET = "question-images"

    fun publicObjectUrl(
        supabaseUrl: String,
        bucket: String,
        objectPath: String?,
    ): String? {
        val cleanPath = objectPath?.trim()?.trimStart('/')?.takeIf { it.isNotEmpty() } ?: return null
        val base = supabaseUrl.trim().trimEnd('/')
        if (base.isEmpty()) return null
        return "$base/storage/v1/object/public/$bucket/$cleanPath"
    }

    fun questionImageUrl(supabaseUrl: String, objectPath: String?): String? =
        publicObjectUrl(supabaseUrl, QUESTION_IMAGES_BUCKET, objectPath)
}
