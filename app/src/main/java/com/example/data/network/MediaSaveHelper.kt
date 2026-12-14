package com.example.data.network

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URL

/**
 * Saves a group image/video straight into the public Download folder,
 * like the "Simpan" button under media in other chat apps.
 * Android 10+ goes through MediaStore (no permission needed);
 * older versions copy into the public Downloads directory.
 */
object MediaSaveHelper {

    suspend fun saveToDownloads(
        context: Context,
        uriString: String,
        fileName: String,
        mimeType: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = File(fileName.ifBlank { "media-${System.currentTimeMillis()}" }).name
            val bytes = readBytes(context, uriString)
                ?: error("File media tidak ditemukan")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                saveViaMediaStore(context, safeName, mimeType, bytes)
            } else {
                @Suppress("DEPRECATION")
                val dir = Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS
                ).apply { mkdirs() }
                val target = uniqueFile(dir, safeName)
                target.writeBytes(bytes)
                target.name
            }
        }
    }

    private fun readBytes(context: Context, uriString: String): ByteArray? {
        val file = File(uriString)
        if (file.exists()) return file.readBytes()
        val uri = Uri.parse(uriString)
        return when (uri.scheme?.lowercase()) {
            "content" -> context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            "http", "https" -> URL(uriString).openStream().use { it.readBytes() }
            else -> null
        }
    }

    private fun saveViaMediaStore(
        context: Context,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ): String {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(
                MediaStore.Downloads.MIME_TYPE,
                mimeType.ifBlank { "application/octet-stream" }
            )
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("MediaStore menolak file")
        resolver.openOutputStream(uri)?.use { it.write(bytes) }
            ?: error("Tidak bisa menulis ke Download")
        values.clear()
        values.put(MediaStore.Downloads.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        return fileName
    }

    private fun uniqueFile(dir: File, name: String): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val base = name.substringBeforeLast('.', name)
        val ext = name.substringAfterLast('.', "")
        var i = 1
        while (candidate.exists()) {
            candidate = File(dir, if (ext.isBlank()) "$base ($i)" else "$base ($i).$ext")
            i++
        }
        return candidate
    }
}
