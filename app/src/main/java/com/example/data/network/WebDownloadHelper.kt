package com.example.data.network

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.net.URLDecoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class ParsedDataUri(
    val mimeType: String,
    val bytes: ByteArray
)

object WebDownloadHelper {

    /**
     * Injected at document-start (and verified on page start/finish) so Blob objects passed to
     * URL.createObjectURL() remain readable even if the website immediately calls URL.revokeObjectURL().
     */
    const val BLOB_INTERCEPTOR_JS = """
        (function() {
            if (window.__dlRuangBlobHookInstalled) return;
            window.__dlRuangBlobHookInstalled = true;
            var origCreate = URL.createObjectURL;
            var origRevoke = URL.revokeObjectURL;
            var blobCache = window.__dlRuangBlobCache = window.__dlRuangBlobCache || {};

            URL.createObjectURL = function(obj) {
                var url = origCreate.apply(this, arguments);
                try {
                    if (url && typeof url === 'string' && url.indexOf('blob:') === 0 && obj && typeof obj.size === 'number') {
                        blobCache[url] = obj;
                        setTimeout(function() {
                            try { delete blobCache[url]; } catch(e) {}
                        }, 180000);
                    }
                } catch(e) {}
                return url;
            };

            URL.revokeObjectURL = function(url) {
                try {
                    if (url && blobCache[url]) {
                        setTimeout(function() {
                            try { origRevoke.call(URL, url); } catch(e) {}
                        }, 20000);
                        return;
                    }
                } catch(e) {}
                return origRevoke.apply(this, arguments);
            };

            try {
                document.addEventListener('click', function(ev) {
                    var el = ev.target;
                    while (el && el.tagName !== 'A') el = el.parentElement;
                    if (el && el.href && el.href.indexOf('blob:') === 0) {
                        window.__dlRuangLastDownloadName = el.getAttribute('download') || el.download || '';
                        window.__dlRuangLastBlobUrl = el.href;
                    }
                }, true);
            } catch(e) {}

            try {
                var origAnchorClick = HTMLAnchorElement.prototype.click;
                HTMLAnchorElement.prototype.click = function() {
                    try {
                        if (this.href && this.href.indexOf('blob:') === 0) {
                            window.__dlRuangLastDownloadName = this.getAttribute('download') || this.download || '';
                            window.__dlRuangLastBlobUrl = this.href;
                        }
                    } catch(e) {}
                    return origAnchorClick.apply(this, arguments);
                };
            } catch(e) {}
        })();
    """

    private val COMMON_MIME_EXTENSIONS = mapOf(
        "image/png" to "png",
        "image/jpeg" to "jpg",
        "image/jpg" to "jpg",
        "image/webp" to "webp",
        "image/gif" to "gif",
        "image/svg+xml" to "svg",
        "video/mp4" to "mp4",
        "video/webm" to "webm",
        "audio/mpeg" to "mp3",
        "audio/mp3" to "mp3",
        "audio/wav" to "wav",
        "audio/ogg" to "ogg",
        "application/pdf" to "pdf",
        "application/json" to "json",
        "application/zip" to "zip",
        "text/plain" to "txt",
        "text/csv" to "csv",
        "text/markdown" to "md",
        "text/html" to "html"
    )

    fun extensionForMimeType(mimeType: String?): String? {
        val cleanMime = mimeType
            ?.substringBefore(';')
            ?.trim()
            ?.lowercase()
            .orEmpty()
        if (cleanMime.isBlank() || cleanMime == "application/octet-stream") return null
        return COMMON_MIME_EXTENSIONS[cleanMime]
            ?: runCatching { MimeTypeMap.getSingleton().getExtensionFromMimeType(cleanMime) }.getOrNull()
                ?.takeIf { it.isNotBlank() && it != "bin" }
    }

    fun sanitizeFileName(rawName: String?, mimeType: String?): String {
        val cleaned = File(rawName.orEmpty().trim()).name
            .replace(Regex("""[^a-zA-Z0-9._\- ]"""), "_")
            .trim()
            .trimStart('.')
        val ext = extensionForMimeType(mimeType)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

        val baseCandidate = when {
            cleaned.isBlank() || cleaned.equals("downloadfile.bin", ignoreCase = true) ||
                cleaned.equals("downloadfile", ignoreCase = true) ||
                cleaned.equals("download.bin", ignoreCase = true) -> "dl_ruang_$stamp"
            else -> cleaned
        }

        if (ext.isNullOrBlank()) {
            return if (baseCandidate.contains('.')) baseCandidate else "${baseCandidate}.bin"
        }

        return when {
            baseCandidate.endsWith(".bin", ignoreCase = true) ->
                baseCandidate.dropLast(4) + ".$ext"
            !baseCandidate.contains('.') ->
                "$baseCandidate.$ext"
            else -> baseCandidate
        }
    }

    fun resolveSafeFileName(
        url: String,
        contentDisposition: String?,
        mimeType: String?
    ): String {
        val guessed = runCatching {
            if (url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)) {
                URLUtil.guessFileName(url, contentDisposition, mimeType)
            } else {
                extractFileNameFromDisposition(contentDisposition)
            }
        }.getOrNull()
        return sanitizeFileName(guessed, mimeType)
    }

    internal fun extractFileNameFromDisposition(contentDisposition: String?): String? {
        if (contentDisposition.isNullOrBlank()) return null
        val match = Regex("""filename\*?=(?:UTF-8'')?["']?([^;"'\r\n]+)["']?""", RegexOption.IGNORE_CASE)
            .find(contentDisposition)
        return match?.groupValues?.getOrNull(1)?.trim()
    }

    fun parseDataUri(dataUri: String): ParsedDataUri? {
        if (!dataUri.startsWith("data:", ignoreCase = true)) return null
        val commaIndex = dataUri.indexOf(',')
        if (commaIndex <= 5) return null
        val header = dataUri.substring(5, commaIndex)
        val payload = dataUri.substring(commaIndex + 1)

        val parts = header.split(';')
        val isBase64 = parts.any { it.trim().equals("base64", ignoreCase = true) }
        val mimeType = parts.firstOrNull { !it.trim().equals("base64", ignoreCase = true) && !it.contains('=') }
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: "application/octet-stream"

        val bytes = if (isBase64) {
            runCatching { Base64.decode(payload.replace("\\s".toRegex(), ""), Base64.DEFAULT) }.getOrNull()
        } else {
            runCatching { URLDecoder.decode(payload, "UTF-8").toByteArray(Charsets.UTF_8) }.getOrNull()
        } ?: return null

        return ParsedDataUri(mimeType = mimeType, bytes = bytes)
    }

    private fun quoteJsString(value: String): String {
        val escaped = buildString(value.length + 8) {
            for (ch in value) {
                when (ch) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    '<' -> append("\\u003C")
                    '>' -> append("\\u003E")
                    else -> append(ch)
                }
            }
        }
        return "\"$escaped\""
    }

    fun buildBlobFetchScript(blobUrl: String, suggestedFileName: String, mimeType: String): String {
        val quotedUrl = quoteJsString(blobUrl)
        val quotedName = quoteJsString(suggestedFileName)
        val quotedMime = quoteJsString(mimeType)
        return """
            (function() {
                var targetUrl = $quotedUrl;
                var resolvedName = (window.__dlRuangLastBlobUrl === targetUrl && window.__dlRuangLastDownloadName)
                    ? window.__dlRuangLastDownloadName
                    : $quotedName;
                var fallbackMime = $quotedMime || 'application/octet-stream';

                function sendDataUrl(dataUrl, mime) {
                    if (typeof dataUrl !== 'string' || dataUrl.indexOf('data:') !== 0) {
                        DlRuangDownloader.onDownloadError('Data unduhan kosong.');
                        return;
                    }
                    var chunkSize = 300000;
                    if (dataUrl.length <= chunkSize) {
                        DlRuangDownloader.saveDownloadedFile(dataUrl, resolvedName, mime);
                        return;
                    }
                    var transferId = 'dl_' + Date.now() + '_' + Math.floor(Math.random() * 100000);
                    DlRuangDownloader.beginChunkedDownload(transferId);
                    for (var offset = 0; offset < dataUrl.length; offset += chunkSize) {
                        DlRuangDownloader.appendDownloadChunk(transferId, dataUrl.slice(offset, offset + chunkSize));
                    }
                    DlRuangDownloader.finishChunkedDownload(transferId, resolvedName, mime);
                }

                function readBlob(blob, mimeHint) {
                    var reader = new FileReader();
                    reader.onloadend = function() {
                        if (typeof reader.result === 'string') {
                            sendDataUrl(reader.result, (blob && blob.type) || mimeHint || fallbackMime);
                        } else {
                            DlRuangDownloader.onDownloadError('Gagal membaca data blob.');
                        }
                    };
                    reader.onerror = function() {
                        DlRuangDownloader.onDownloadError('Gagal mengonversi file unduhan.');
                    };
                    reader.readAsDataURL(blob);
                }

                function tryDomCanvasFallback() {
                    try {
                        var imgs = Array.prototype.slice.call(document.querySelectorAll('img'));
                        var targetImg = null;
                        for (var i = 0; i < imgs.length; i++) {
                            if (imgs[i].src === targetUrl || imgs[i].currentSrc === targetUrl) {
                                targetImg = imgs[i];
                                break;
                            }
                        }
                        if (!targetImg) {
                            var mediaImgs = imgs.filter(function(el) {
                                var r = el.getBoundingClientRect ? el.getBoundingClientRect() : null;
                                return el.complete && el.naturalWidth > 64 && el.naturalHeight > 64 && r && r.width > 64;
                            });
                            if (mediaImgs.length === 1) targetImg = mediaImgs[0];
                        }
                        if (targetImg && targetImg.naturalWidth > 0 && targetImg.naturalHeight > 0) {
                            var canvas = document.createElement('canvas');
                            canvas.width = targetImg.naturalWidth;
                            canvas.height = targetImg.naturalHeight;
                            var ctx = canvas.getContext('2d');
                            ctx.drawImage(targetImg, 0, 0);
                            var pngUrl = canvas.toDataURL('image/png');
                            sendDataUrl(pngUrl, 'image/png');
                            return true;
                        }
                    } catch(e) {}
                    return false;
                }

                function tryXhrFallback() {
                    try {
                        var xhr = new XMLHttpRequest();
                        xhr.open('GET', targetUrl, true);
                        xhr.responseType = 'blob';
                        xhr.onload = function() {
                            if (xhr.response) {
                                readBlob(xhr.response, xhr.response.type || fallbackMime);
                            } else if (!tryDomCanvasFallback()) {
                                DlRuangDownloader.onDownloadError('Blob sudah kedaluwarsa.');
                            }
                        };
                        xhr.onerror = function() {
                            if (!tryDomCanvasFallback()) {
                                DlRuangDownloader.onDownloadError('Tidak dapat membaca file blob.');
                            }
                        };
                        xhr.send();
                    } catch(err) {
                        if (!tryDomCanvasFallback()) {
                            DlRuangDownloader.onDownloadError(String(err));
                        }
                    }
                }

                try {
                    var cached = window.__dlRuangBlobCache && window.__dlRuangBlobCache[targetUrl];
                    if (cached) {
                        readBlob(cached, cached.type || fallbackMime);
                        return;
                    }
                    fetch(targetUrl)
                        .then(function(res) {
                            if (!res.ok) throw new Error('HTTP ' + res.status);
                            var headerMime = (res.headers && res.headers.get('Content-Type')) ? res.headers.get('Content-Type') : '';
                            return res.blob().then(function(blob) {
                                return { blob: blob, mime: blob.type || headerMime || fallbackMime };
                            });
                        })
                        .then(function(item) {
                            readBlob(item.blob, item.mime);
                        })
                        .catch(function() {
                            tryXhrFallback();
                        });
                } catch (e) {
                    tryXhrFallback();
                }
            })();
        """.trimIndent()
    }

    fun enqueueHttpDownload(
        context: Context,
        url: String,
        userAgent: String,
        contentDisposition: String?,
        mimeType: String?,
        cookies: String?
    ): Result<String> = runCatching {
        val fileName = resolveSafeFileName(url, contentDisposition, mimeType)
        val resolvedMime = mimeType?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
        val request = DownloadManager.Request(Uri.parse(url)).apply {
            if (!resolvedMime.isNullOrBlank()) {
                setMimeType(resolvedMime)
            }
            if (userAgent.isNotBlank()) {
                addRequestHeader("User-Agent", userAgent)
            }
            if (!cookies.isNullOrBlank()) {
                addRequestHeader("Cookie", cookies)
            }
            setTitle(fileName)
            setDescription("Menyimpan ke folder Download")
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            try {
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            } catch (_: SecurityException) {
                setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, fileName)
            }
        }
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        dm.enqueue(request)
        fileName
    }

    fun saveDataUriToDownloads(
        context: Context,
        dataUri: String,
        suggestedFileName: String?,
        fallbackMimeType: String?
    ): Result<String> = runCatching {
        val parsed = parseDataUri(dataUri)
            ?: throw IllegalArgumentException("Format data unduhan tidak valid.")
        val effectiveMime = parsed.mimeType.takeIf { it != "application/octet-stream" }
            ?: fallbackMimeType?.takeIf { it.isNotBlank() }
            ?: "application/octet-stream"
        val finalName = sanitizeFileName(suggestedFileName, effectiveMime)
        saveBytesToDownloads(context, parsed.bytes, finalName, effectiveMime)
        finalName
    }

    private fun saveBytesToDownloads(
        context: Context,
        bytes: ByteArray,
        fileName: String,
        mimeType: String
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Gagal membuat file di folder Download.")
            try {
                resolver.openOutputStream(itemUri)?.use { out ->
                    out.write(bytes)
                    out.flush()
                } ?: throw IllegalStateException("Gagal membuka stream folder Download.")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(itemUri, values, null, null)
            } catch (err: Throwable) {
                resolver.delete(itemUri, null, null)
                throw err
            }
        } else {
            @Suppress("DEPRECATION")
            val publicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val targetDir = if (publicDir != null && (publicDir.exists() || publicDir.mkdirs()) && publicDir.canWrite()) {
                publicDir
            } else {
                context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                    ?: File(context.filesDir, "Download").apply { mkdirs() }
            }
            val outFile = createUniqueFile(targetDir, fileName)
            FileOutputStream(outFile).use { out ->
                out.write(bytes)
                out.flush()
            }
            MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), arrayOf(mimeType), null)
        }
    }

    private fun createUniqueFile(dir: File, fileName: String): File {
        var candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val dotIdx = fileName.lastIndexOf('.')
        val stem = if (dotIdx > 0) fileName.substring(0, dotIdx) else fileName
        val ext = if (dotIdx > 0) fileName.substring(dotIdx) else ""
        var counter = 1
        while (candidate.exists()) {
            candidate = File(dir, "${stem}_$counter$ext")
            counter++
        }
        return candidate
    }
}

class WebViewDownloadBridge(
    private val context: Context,
    private val onStatus: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val chunkBuffers = ConcurrentHashMap<String, StringBuilder>()

    @JavascriptInterface
    fun beginChunkedDownload(transferId: String) {
        if (transferId.isNotBlank()) {
            chunkBuffers[transferId] = StringBuilder()
        }
    }

    @JavascriptInterface
    fun appendDownloadChunk(transferId: String, chunk: String?) {
        if (!chunk.isNullOrEmpty()) {
            chunkBuffers[transferId]?.append(chunk)
        }
    }

    @JavascriptInterface
    fun finishChunkedDownload(transferId: String, suggestedName: String?, mimeType: String?) {
        val fullDataUrl = chunkBuffers.remove(transferId)?.toString().orEmpty()
        if (fullDataUrl.isBlank()) {
            onDownloadError("Data unduhan terpotong.")
            return
        }
        saveDownloadedFile(fullDataUrl, suggestedName, mimeType)
    }

    @JavascriptInterface
    fun saveDownloadedFile(dataUrl: String, suggestedName: String?, mimeType: String?) {
        ioScope.launch {
            val result = WebDownloadHelper.saveDataUriToDownloads(
                context = appContext,
                dataUri = dataUrl,
                suggestedFileName = suggestedName,
                fallbackMimeType = mimeType
            )
            mainHandler.post {
                result.onSuccess { savedName ->
                    onStatus("Tersimpan di Download/$savedName")
                }.onFailure { err ->
                    onStatus("Unduhan gagal: ${err.localizedMessage ?: "Gagal menyimpan ke folder Download."}")
                }
            }
        }
    }

    @JavascriptInterface
    fun onDownloadError(message: String?) {
        mainHandler.post {
            onStatus("Unduhan gagal: ${message?.takeIf { it.isNotBlank() } ?: "Tidak dapat membaca file blob."}")
        }
    }
}
