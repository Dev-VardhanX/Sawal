package com.devvardhan.sawal.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StorageUrlBuilderTest {

    @Test
    fun `builds public object URL from BuildConfig base and relative path`() {
        val url = StorageUrlBuilder.questionImageUrl(
            supabaseUrl = "https://dev-proj.supabase.co/",
            objectPath = "/user-1/img-1.jpg",
        )
        assertEquals(
            "https://dev-proj.supabase.co/storage/v1/object/public/question-images/user-1/img-1.jpg",
            url,
        )
    }

    @Test
    fun `returns null when path or base URL is blank`() {
        assertNull(StorageUrlBuilder.questionImageUrl("https://example.supabase.co", "   "))
        assertNull(StorageUrlBuilder.questionImageUrl("", "user-1/img.jpg"))
    }
}
