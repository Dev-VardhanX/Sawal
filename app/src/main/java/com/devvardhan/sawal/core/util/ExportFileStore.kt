package com.devvardhan.sawal.core.util

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/**
 * Stores ephemeral exported PDFs and PNG share cards under cacheDir/exports/
 * served via FileProvider, pruning older temporary files on write.
 */
object ExportFileStore {
    private const val EXPORTS_DIR = "exports"
    private const val STALE_AGE_MS = 60 * 60_000L

    fun prepareExportFile(
        context: Context,
        fileName: String,
    ): File {
        val dir = File(context.cacheDir, EXPORTS_DIR).apply { mkdirs() }
        pruneOldFiles(dir)
        val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return File(dir, safeName).apply {
            if (exists()) delete()
        }
    }

    fun getShareUri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    fun cleanupExports(context: Context) {
        val dir = File(context.cacheDir, EXPORTS_DIR)
        if (!dir.exists()) return
        dir.listFiles()?.forEach { it.delete() }
    }

    private fun pruneOldFiles(dir: File) {
        val cutoff = System.currentTimeMillis() - STALE_AGE_MS
        dir.listFiles()?.forEach { file ->
            if (file.lastModified() < cutoff) {
                file.delete()
            }
        }
    }
}
