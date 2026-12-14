package com.example.data.network

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class SyncOutcome(
    val success: Boolean,
    val message: String,
    val payload: String? = null
)

object SyncService {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    suspend fun uploadWebDav(url: String, user: String, pass: String, encryptedDlam: String): SyncOutcome =
        withContext(Dispatchers.IO) {
            if (url.isBlank()) return@withContext SyncOutcome(false, "URL WebDAV belum diisi.")
            runCatching {
                val target = if (url.endsWith(".dlam")) url else "${url.trimEnd('/')}/dl_ruang_backup.dlam"
                val creds = Base64.encodeToString("$user:$pass".toByteArray(), Base64.NO_WRAP)
                val req = Request.Builder()
                    .url(target)
                    .addHeader("Authorization", "Basic $creds")
                    .put(encryptedDlam.toRequestBody("application/octet-stream".toMediaType()))
                    .build()
                client.newCall(req).execute().use { res ->
                    if (res.isSuccessful) SyncOutcome(true, "Cadangan terenkripsi berhasil diunggah ke WebDAV (${res.code}).")
                    else SyncOutcome(false, "WebDAV menolak unggahan (${res.code} ${res.message}).")
                }
            }.getOrElse { SyncOutcome(false, "Gagal terhubung ke WebDAV: ${it.localizedMessage}") }
        }

    suspend fun downloadWebDav(url: String, user: String, pass: String): SyncOutcome =
        withContext(Dispatchers.IO) {
            if (url.isBlank()) return@withContext SyncOutcome(false, "URL WebDAV belum diisi.")
            runCatching {
                val target = if (url.endsWith(".dlam")) url else "${url.trimEnd('/')}/dl_ruang_backup.dlam"
                val creds = Base64.encodeToString("$user:$pass".toByteArray(), Base64.NO_WRAP)
                val req = Request.Builder()
                    .url(target)
                    .addHeader("Authorization", "Basic $creds")
                    .get()
                    .build()
                client.newCall(req).execute().use { res ->
                    val body = res.body?.string()
                    if (res.isSuccessful && !body.isNullOrBlank()) {
                        SyncOutcome(true, "Cadangan WebDAV berhasil diunduh.", body)
                    } else {
                        SyncOutcome(false, "Gagal mengunduh dari WebDAV (${res.code}).")
                    }
                }
            }.getOrElse { SyncOutcome(false, "Gagal terhubung ke WebDAV: ${it.localizedMessage}") }
        }

    suspend fun uploadGitHubGist(gistId: String, token: String, encryptedDlam: String): SyncOutcome =
        withContext(Dispatchers.IO) {
            if (token.isBlank()) return@withContext SyncOutcome(false, "Token GitHub PAT belum diisi.")
            runCatching {
                val payload = JSONObject().apply {
                    put("description", "DL Ruang Manager Encrypted Backup (.dlam)")
                    put("public", false)
                    put("files", JSONObject().put(
                        "dl_ruang_backup.dlam",
                        JSONObject().put("content", encryptedDlam)
                    ))
                }.toString()

                val isUpdate = gistId.isNotBlank()
                val req = Request.Builder()
                    .url(if (isUpdate) "https://api.github.com/gists/$gistId" else "https://api.github.com/gists")
                    .addHeader("Authorization", "Bearer $token")
                    .addHeader("Accept", "application/vnd.github+json")
                    .method(if (isUpdate) "PATCH" else "POST", payload.toRequestBody("application/json".toMediaType()))
                    .build()

                client.newCall(req).execute().use { res ->
                    val raw = res.body?.string().orEmpty()
                    if (res.isSuccessful) {
                        val newId = runCatching { JSONObject(raw).optString("id") }.getOrDefault(gistId)
                        SyncOutcome(true, "Berhasil disinkronkan ke GitHub Gist (ID: $newId).", newId)
                    } else {
                        SyncOutcome(false, "GitHub Gist gagal (${res.code}): ${raw.take(120)}")
                    }
                }
            }.getOrElse { SyncOutcome(false, "Kesalahan Gist: ${it.localizedMessage}") }
        }

    suspend fun downloadGitHubGist(gistId: String, token: String): SyncOutcome =
        withContext(Dispatchers.IO) {
            if (gistId.isBlank() || token.isBlank()) return@withContext SyncOutcome(false, "Gist ID & Token GitHub wajib diisi.")
            runCatching {
                val req = Request.Builder()
                    .url("https://api.github.com/gists/$gistId")
                    .addHeader("Authorization", "Bearer $token")
                    .addHeader("Accept", "application/vnd.github+json")
                    .get()
                    .build()
                client.newCall(req).execute().use { res ->
                    val raw = res.body?.string().orEmpty()
                    if (res.isSuccessful) {
                        val content = JSONObject(raw)
                            .getJSONObject("files")
                            .getJSONObject("dl_ruang_backup.dlam")
                            .getString("content")
                        SyncOutcome(true, "Cadangan Gist berhasil diunduh.", content)
                    } else {
                        SyncOutcome(false, "Gagal mengambil Gist (${res.code}).")
                    }
                }
            }.getOrElse { SyncOutcome(false, "Kesalahan Gist: ${it.localizedMessage}") }
        }

    suspend fun syncCloudflareWorker(workerUrl: String, secret: String, encryptedDlam: String?, upload: Boolean): SyncOutcome =
        withContext(Dispatchers.IO) {
            if (workerUrl.isBlank()) return@withContext SyncOutcome(false, "URL Cloudflare Worker belum diisi.")
            runCatching {
                val builder = Request.Builder()
                    .url(workerUrl)
                    .addHeader("X-DL-Secret", secret)
                val req = if (upload && encryptedDlam != null) {
                    builder.put(encryptedDlam.toRequestBody("application/json".toMediaType())).build()
                } else {
                    builder.get().build()
                }
                client.newCall(req).execute().use { res ->
                    val raw = res.body?.string()
                    if (res.isSuccessful) {
                        val msg = if (upload) "Data terenkripsi tersimpan di Cloudflare Worker."
                        else "Data terenkripsi berhasil diambil dari Cloudflare Worker."
                        SyncOutcome(true, msg, raw)
                    } else {
                        SyncOutcome(false, "Worker merespons ${res.code} ${res.message}.")
                    }
                }
            }.getOrElse { SyncOutcome(false, "Kesalahan Worker: ${it.localizedMessage}") }
        }
}
