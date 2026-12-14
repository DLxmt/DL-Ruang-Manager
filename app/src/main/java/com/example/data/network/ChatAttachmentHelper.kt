package com.example.data.network

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

enum class AttachmentKind(val label: String) {
    IMAGE("Foto"),
    VIDEO("Video"),
    FILE("File")
}

data class ChatAttachmentDraft(
    val localFilePath: String,
    val fileName: String,
    val mimeType: String,
    val kind: AttachmentKind,
    val sizeBytes: Long,
    val textPreview: String = ""
)

object ChatAttachmentHelper {

    private const val MAX_COPY_BYTES = 40L * 1024L * 1024L // 40 MB safety cap
    private const val MAX_TEXT_PREVIEW_CHARS = 3500

    private val TEXT_EXTENSIONS = setOf(
        "txt", "md", "markdown", "json", "csv", "xml", "yaml", "yml",
        "kt", "java", "py", "js", "ts", "html", "css", "log", "ini", "conf"
    )

    suspend fun stageAttachmentFromUri(
        context: Context,
        uri: Uri,
        hintKind: AttachmentKind? = null
    ): ChatAttachmentDraft? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val detectedMime = resolver.getType(uri).orEmpty()
            var displayName = ""
            var reportedSize = 0L

            resolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx).orEmpty()
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        reportedSize = cursor.getLong(sizeIdx)
                    }
                }
            }

            val safeName = File(displayName.ifBlank { "lampiran_${System.currentTimeMillis()}" }).name
                .replace(Regex("""[^a-zA-Z0-9._\- ]"""), "_")
                .ifBlank { "lampiran_${System.currentTimeMillis()}" }

            val kind = resolveKind(detectedMime, safeName, hintKind)
            val resolvedMime = detectedMime.ifBlank {
                when (kind) {
                    AttachmentKind.IMAGE -> "image/*"
                    AttachmentKind.VIDEO -> "video/*"
                    AttachmentKind.FILE -> "application/octet-stream"
                }
            }

            val dir = File(context.filesDir, "chat_attachments").apply { mkdirs() }
            val destFile = File(dir, "${UUID.randomUUID().toString().take(8)}_$safeName")

            var copiedBytes = 0L
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        if (copiedBytes + read > MAX_COPY_BYTES) break
                        output.write(buffer, 0, read)
                        copiedBytes += read
                    }
                    output.flush()
                }
            } ?: return@runCatching null

            val finalSize = if (copiedBytes > 0L) copiedBytes else reportedSize
            val textPreview = extractTextPreviewIfApplicable(destFile, resolvedMime, safeName)

            ChatAttachmentDraft(
                localFilePath = destFile.absolutePath,
                fileName = safeName,
                mimeType = resolvedMime,
                kind = kind,
                sizeBytes = finalSize,
                textPreview = textPreview
            )
        }.getOrNull()
    }

    suspend fun stageAccountAvatarFromUri(
        context: Context,
        uri: Uri
    ): String? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val mime = resolver.getType(uri).orEmpty().lowercase(Locale.US)
            val ext = when {
                mime.contains("png") -> "png"
                mime.contains("webp") -> "webp"
                mime.contains("gif") -> "gif"
                else -> "jpg"
            }
            val dir = File(context.filesDir, "account_avatars").apply { mkdirs() }
            val destFile = File(dir, "avatar_${UUID.randomUUID().toString().take(10)}.$ext")
            var copiedBytes = 0L
            val maxAvatarBytes = 10L * 1024L * 1024L
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        if (copiedBytes + read > maxAvatarBytes) break
                        output.write(buffer, 0, read)
                        copiedBytes += read
                    }
                    output.flush()
                }
            } ?: return@runCatching null
            if (copiedBytes <= 0L) {
                destFile.delete()
                return@runCatching null
            }
            destFile.absolutePath
        }.getOrNull()
    }

    fun resolveKind(mimeType: String, fileName: String, hintKind: AttachmentKind? = null): AttachmentKind {
        val lowerMime = mimeType.lowercase(Locale.US)
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        return when {
            lowerMime.startsWith("image/") || ext in setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "heic") ->
                AttachmentKind.IMAGE
            lowerMime.startsWith("video/") || ext in setOf("mp4", "mkv", "webm", "mov", "avi", "3gp") ->
                AttachmentKind.VIDEO
            hintKind != null -> hintKind
            else -> AttachmentKind.FILE
        }
    }

    private fun extractTextPreviewIfApplicable(file: File, mimeType: String, fileName: String): String {
        val lowerMime = mimeType.lowercase(Locale.US)
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        val isText = lowerMime.startsWith("text/") ||
            lowerMime.contains("json") ||
            lowerMime.contains("xml") ||
            lowerMime.contains("csv") ||
            ext in TEXT_EXTENSIONS
        if (!isText || file.length() > 512 * 1024) return ""
        return runCatching {
            file.readText(Charsets.UTF_8).take(MAX_TEXT_PREVIEW_CHARS)
        }.getOrDefault("")
    }

    fun encodeSmallImageAsDataUrl(localFilePath: String, mimeType: String): String? {
        if (localFilePath.isBlank()) return null
        val file = File(localFilePath)
        if (!file.exists() || file.length() <= 0L || file.length() > 2L * 1024L * 1024L) return null
        return runCatching {
            val bytes = file.readBytes()
            val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
            val safeMime = mimeType.ifBlank { "image/jpeg" }
            "data:$safeMime;base64,$encoded"
        }.getOrNull()
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        }
    }

    fun openAttachmentWithSystemViewer(context: Context, pathOrUri: String, mimeType: String): Boolean {
        if (pathOrUri.isBlank()) return false
        return runCatching {
            val file = File(pathOrUri)
            val viewUri = if (file.exists()) {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            } else {
                Uri.parse(pathOrUri)
            }
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(viewUri, mimeType.ifBlank { "*/*" })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
