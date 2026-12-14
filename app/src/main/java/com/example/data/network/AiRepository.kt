package com.example.data.network

import android.content.Context
import android.util.Base64

import com.example.data.local.AiAccountEntity
import com.example.data.local.GroupMemberEntity
import com.example.data.local.GroupMessageEntity
import com.example.data.local.NotebookEntryEntity
import com.example.data.model.isGroupApiConnected
import com.example.data.model.isMuseWebBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

data class AiReplyResult(
    val content: String,
    val isPlaceholder: Boolean = false,
    val isError: Boolean = false,
    val latencyMs: Long = 0L,
    /** Local file path (or remote URL) of a generated image, if any. */
    val imagePath: String? = null,
    val imageMimeType: String = "image/png",
    /** IMAGE or VIDEO, for the group bubble attachment. */
    val mediaType: String = "IMAGE",
    val mediaFileName: String = "gambar-hasil.png"
)

data class ApiConnectionTestResult(
    val success: Boolean,
    val message: String,
    val latencyMs: Long = 0L,
    val modelCount: Int = 0
)

interface AiRepository {
    /** Pings an OpenAI-compatible account: GET /models, with a tiny chat
     *  fallback when the provider does not expose a models list. */
    suspend fun testApiConnection(account: AiAccountEntity): ApiConnectionTestResult

    suspend fun generateAgentReply(
        member: GroupMemberEntity,
        account: AiAccountEntity?,
        userPrompt: String,
        recentMessages: List<GroupMessageEntity> = emptyList(),
        sharedContextNotes: List<NotebookEntryEntity> = emptyList(),
        sharedSkills: List<String> = emptyList(),
        priorStepContext: String? = null,
        attachment: ChatAttachmentDraft? = null,
        /** The user's own words, before mode wrappers (Komandan/Tinjauan/Relai)
         *  were added. Simulation echoes this, never the internal prompt. */
        originalPrompt: String? = null
    ): AiReplyResult
}

class WorkspaceAiRepository(private val appContext: Context? = null) : AiRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    override suspend fun testApiConnection(
        account: AiAccountEntity
    ): ApiConnectionTestResult = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        fun done(success: Boolean, message: String, modelCount: Int = 0) =
            ApiConnectionTestResult(success, message, System.currentTimeMillis() - started, modelCount)
        fun redact(text: String): String =
            if (account.apiKeyOrToken.isBlank()) text
            else text.replace(account.apiKeyOrToken, "***")

        if (!account.isGroupApiConnected()) {
            return@withContext done(
                false,
                "Akun ini bukan akun API (endpoint /v1 + API key), jadi tidak ada koneksi API yang bisa dites. " +
                    "Akun web hanya simulasi lokal di grup."
            )
        }
        val baseUrl = account.endpointOrUrl.trimEnd('/')
            .removeSuffix("/chat/completions")
            .removeSuffix("/images/generations")
            .removeSuffix("/models")

        val testClient = client.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()

        runCatching {
            val request = Request.Builder()
                .url("$baseUrl/models")
                .addHeader("Authorization", "Bearer ${account.apiKeyOrToken}")
                .get()
                .build()
            testClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                when {
                    response.isSuccessful -> {
                        val ids = parseModelIds(raw)
                        val checks = mutableListOf<String>()
                        if (account.modelName.isNotBlank()) {
                            checks += if (account.modelName in ids)
                                "model chat '${account.modelName}' tersedia"
                            else
                                "PERINGATAN: model chat '${account.modelName}' tidak ada di daftar model"
                        }
                        if (account.imageModelName.isNotBlank()) {
                            checks += if (account.imageModelName in ids)
                                "model gambar '${account.imageModelName}' tersedia"
                            else
                                "PERINGATAN: model gambar '${account.imageModelName}' tidak ada di daftar model"
                        }
                        val detail = if (checks.isEmpty()) "" else " — " + checks.joinToString("; ")
                        done(
                            true,
                            "Terhubung. Endpoint menerima API key, ${ids.size} model terdaftar$detail.",
                            ids.size
                        )
                    }
                    response.code == 401 || response.code == 403 -> done(
                        false,
                        "Endpoint terjangkau tapi API key ditolak (${response.code}). Periksa API key akun ini."
                    )
                    response.code == 404 || response.code == 405 -> {
                        // Provider has no /models: prove key+model with a 1-token chat ping.
                        val model = account.modelName.ifBlank { "gpt-4o-mini" }
                        val pingBody = JSONObject().apply {
                            put("model", model)
                            put("max_tokens", 1)
                            put("messages", JSONArray().put(
                                JSONObject().put("role", "user").put("content", "ping")
                            ))
                        }
                        val ping = Request.Builder()
                            .url("$baseUrl/chat/completions")
                            .addHeader("Authorization", "Bearer ${account.apiKeyOrToken}")
                            .addHeader("Content-Type", "application/json")
                            .post(pingBody.toString().toRequestBody("application/json".toMediaType()))
                            .build()
                        testClient.newCall(ping).execute().use { pingResp ->
                            val pingRaw = pingResp.body?.string().orEmpty()
                            if (pingResp.isSuccessful) {
                                done(
                                    true,
                                    "Terhubung. Penyedia tidak menyediakan daftar model, " +
                                        "tapi tes chat 1 token dengan model '$model' berhasil."
                                )
                            } else {
                                done(
                                    false,
                                    "Daftar model tidak tersedia dan tes chat gagal (${pingResp.code}): " +
                                        redact(pingRaw.take(200))
                                )
                            }
                        }
                    }
                    else -> done(
                        false,
                        "Endpoint menjawab ${response.code}: ${redact(raw.take(200))}"
                    )
                }
            }
        }.getOrElse { err ->
            done(
                false,
                "Tidak bisa menjangkau endpoint: ${redact(err.localizedMessage ?: "Unknown error")}. " +
                    "Periksa Base URL dan koneksi internet."
            )
        }
    }

    override suspend fun generateAgentReply(
        member: GroupMemberEntity,
        account: AiAccountEntity?,
        userPrompt: String,
        recentMessages: List<GroupMessageEntity>,
        sharedContextNotes: List<NotebookEntryEntity>,
        sharedSkills: List<String>,
        priorStepContext: String?,
        attachment: ChatAttachmentDraft?,
        originalPrompt: String?
    ): AiReplyResult = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        val systemInstruction = buildSystemInstruction(
            member = member,
            account = account,
            sharedContextNotes = sharedContextNotes,
            sharedSkills = sharedSkills
        )

        // Direct OpenAI-Compatible API when account provides an API key & REST endpoint
        if (account != null && account.isGroupApiConnected()) {
            // Image router: generation requests go to /images/generations.
            // A prompt with an image attachment is analysis, not generation,
            // so it stays on the chat/vision route.
            if (attachment?.kind != AttachmentKind.IMAGE && ImageIntent.isImageRequest(userPrompt)) {
                return@withContext executeImageGeneration(
                    account = account,
                    userPrompt = userPrompt,
                    priorStepContext = priorStepContext,
                    startedAt = started
                )
            }
            return@withContext executeOpenAiCompatible(
                account = account,
                systemInstruction = systemInstruction,
                userPrompt = userPrompt,
                recentMessages = recentMessages,
                priorStepContext = priorStepContext,
                attachment = attachment,
                startedAt = started
            )
        }

        // Muse web-session bridge: the invited Muse account answers through
        // its own logged-in muse.ai session in its isolated WebView profile.
        if (account.isMuseWebBridge() && appContext != null) {
            val bridgePrompt = buildString {
                append(systemInstruction)
                append("\n\n")
                if (!priorStepContext.isNullOrBlank()) {
                    append("Konteks tahap sebelumnya:\n")
                    append(priorStepContext.take(2000))
                    append("\n\n")
                }
                append("Perintah grup untukmu:\n")
                append(userPrompt)
            }
            // Protocol bridge only (ported from DL Akun Manager). The old
            // WebView automation bridge is removed at the owner's request,
            // so protocol failures surface honestly instead of falling back.
            val effectivePrompt = when {
                attachment == null -> bridgePrompt
                attachment.textPreview.isNotBlank() ->
                    bridgePrompt + "\n\nLampiran ${attachment.fileName}:\n```\n" +
                        attachment.textPreview.take(12000) + "\n```"
                else -> null
            }
            val result = if (effectivePrompt == null) {
                BridgeResult(
                    false,
                    "Lampiran ${attachment?.fileName} belum didukung jembatan protokol. " +
                        "Kirim sebagai file teks, atau tanpa lampiran."
                )
            } else if (!MuseProtocolBridge.canTry(account!!)) {
                BridgeResult(
                    false,
                    "Sesi login muse.ai untuk akun ${account.name} belum terbaca. " +
                        "Buka tab Browser dengan akun ini, login sampai chat terbuka, lalu coba lagi."
                )
            } else {
                MuseSessionManager.sendToAccount(appContext, account, effectivePrompt)
            }
            return@withContext AiReplyResult(
                content = result.text,
                isPlaceholder = false,
                isError = !result.success,
                latencyMs = System.currentTimeMillis() - started,
                imagePath = result.mediaPath,
                imageMimeType = result.mediaMimeType,
                mediaType = result.mediaType,
                mediaFileName = result.mediaFileName
            )
        }

        AiReplyResult(
            content = "Akun ini belum terhubung ke grup. Gunakan akun Muse (login di tab Browser) atau akun API OpenAI-kompatibel.",
            isPlaceholder = false,
            isError = true,
            latencyMs = System.currentTimeMillis() - started
        )
    }

    private fun buildSystemInstruction(
        member: GroupMemberEntity,
        account: AiAccountEntity?,
        sharedContextNotes: List<NotebookEntryEntity>,
        sharedSkills: List<String>
    ): String = buildString {
        append("Anda adalah anggota AI bernama ${member.roleTitle} (${member.handle}) di dalam grup obrolan Multi-AI DL Ruang Manager. ")
        if (account != null) {
            append("Anda mewakili akun \"${account.name}\" (penyedia: ${account.provider.displayName}")
            if (account.modelName.isNotBlank()) {
                append(", model: ${account.modelName}")
            }
            append("). ")
            if (account.rolesCsv.isNotBlank()) {
                append("Keahlian akun: ${account.rolesCsv}. ")
            }
        }
        if (member.systemPrompt.isNotBlank()) {
            append("Instruksi khusus peran Anda: ${member.systemPrompt.trim()} ")
        }
        if (sharedSkills.isNotEmpty()) {
            append("Skill grup yang aktif: ${sharedSkills.joinToString(", ")}. ")
        }
        append("Gunakan bahasa yang sama dengan pengguna (Bahasa Indonesia secara bawaan) dan berikan jawaban yang ringkas serta jelas.")
        if (sharedContextNotes.isNotEmpty()) {
            append("\n\nKonteks Global Notebook:\n")
            sharedContextNotes.forEach { note ->
                append("### ${note.title}\n${note.contentMarkdown.take(700)}\n")
            }
        }
    }

    private fun executeImageGeneration(
        account: AiAccountEntity,
        userPrompt: String,
        priorStepContext: String?,
        startedAt: Long
    ): AiReplyResult {
        return runCatching {
            val baseUrl = account.endpointOrUrl.trimEnd('/')
                .removeSuffix("/chat/completions")
                .removeSuffix("/images/generations")
            val url = "$baseUrl/images/generations"
            val model = account.imageModelName.ifBlank { "gpt-image-1" }
            val prompt = buildString {
                append(ImageIntent.cleanPrompt(userPrompt))
                if (!priorStepContext.isNullOrBlank()) {
                    append("\n\nKonteks tambahan dari tahap sebelumnya:\n")
                    append(priorStepContext.take(800))
                }
            }
            val bodyJson = JSONObject().apply {
                put("model", model)
                put("prompt", prompt)
                put("n", 1)
                put("size", ImageIntent.sizeFor(userPrompt))
            }
            val request = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer ${account.apiKeyOrToken}")
                .addHeader("Content-Type", "application/json")
                .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
                .build()
            // Image generation is slower than chat; give it more time.
            val imageClient = client.newBuilder()
                .readTimeout(180, TimeUnit.SECONDS)
                .build()
            imageClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return AiReplyResult(
                        content = "Gagal membuat gambar (${response.code}): ${raw.take(240)}\n" +
                            "Periksa Model Gambar di pengaturan akun API (sekarang: $model).",
                        isError = true,
                        latencyMs = System.currentTimeMillis() - startedAt
                    )
                }
                val first = JSONObject(raw).getJSONArray("data").getJSONObject(0)
                val b64 = first.optString("b64_json")
                val remoteUrl = first.optString("url")
                val savedPath = when {
                    b64.isNotBlank() -> saveGeneratedImage(Base64.decode(b64, Base64.DEFAULT))
                    remoteUrl.isNotBlank() -> downloadGeneratedImage(remoteUrl) ?: remoteUrl
                    else -> null
                }
                if (savedPath == null) {
                    AiReplyResult(
                        content = "API gambar menjawab tanpa data gambar yang bisa ditampilkan.",
                        isError = true,
                        latencyMs = System.currentTimeMillis() - startedAt
                    )
                } else {
                    AiReplyResult(
                        content = "Gambar selesai dibuat dengan model $model.",
                        latencyMs = System.currentTimeMillis() - startedAt,
                        imagePath = savedPath
                    )
                }
            }
        }.getOrElse { err ->
            AiReplyResult(
                content = "Kesalahan koneksi API gambar: ${err.localizedMessage ?: "Unknown error"}",
                isError = true,
                latencyMs = System.currentTimeMillis() - startedAt
            )
        }
    }

    private fun saveGeneratedImage(bytes: ByteArray): String? {
        val ctx = appContext ?: return null
        return runCatching {
            val dir = File(ctx.filesDir, "generated_images").apply { mkdirs() }
            val file = File(dir, "img_${UUID.randomUUID()}.png")
            file.writeBytes(bytes)
            file.absolutePath
        }.getOrNull()
    }

    private fun downloadGeneratedImage(url: String): String? = runCatching {
        val request = Request.Builder().url(url).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use null
            val bytes = response.body?.bytes() ?: return@use null
            saveGeneratedImage(bytes)
        }
    }.getOrNull()

    private fun executeOpenAiCompatible(
        account: AiAccountEntity,
        systemInstruction: String,
        userPrompt: String,
        recentMessages: List<GroupMessageEntity>,
        priorStepContext: String?,
        attachment: ChatAttachmentDraft?,
        startedAt: Long
    ): AiReplyResult {
        return runCatching {
            val baseUrl = account.endpointOrUrl.trimEnd('/')
            val url = if (baseUrl.endsWith("/chat/completions")) baseUrl else "$baseUrl/chat/completions"
            val model = account.modelName.ifBlank { "gpt-4o-mini" }

            val fullUserPrompt = buildString {
                append(userPrompt)
                if (attachment != null) {
                    append("\n\n--- Lampiran (${attachment.kind.label}) ---\n")
                    append("Nama: ${attachment.fileName}, Tipe: ${attachment.mimeType}, Ukuran: ${ChatAttachmentHelper.formatFileSize(attachment.sizeBytes)}")
                    if (attachment.textPreview.isNotBlank()) {
                        append("\nIsi File:\n${attachment.textPreview}")
                    }
                }
                if (!priorStepContext.isNullOrBlank()) {
                    append("\n\n--- Hasil Agen Sebelumnya ---\n")
                    append(priorStepContext)
                }
            }

            val imageDataUrl = if (attachment?.kind == AttachmentKind.IMAGE) {
                ChatAttachmentHelper.encodeSmallImageAsDataUrl(attachment.localFilePath, attachment.mimeType)
            } else null

            val userContent: Any = if (imageDataUrl != null) {
                JSONArray().apply {
                    put(JSONObject().put("type", "text").put("text", fullUserPrompt))
                    put(
                        JSONObject()
                            .put("type", "image_url")
                            .put("image_url", JSONObject().put("url", imageDataUrl))
                    )
                }
            } else {
                fullUserPrompt
            }

            val messagesArray = JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", systemInstruction))
                recentMessages
                    .filter { !it.isPlaceholderResponse && it.content.isNotBlank() }
                    .takeLast(8)
                    .forEach { msg ->
                        val role = if (msg.isUser) "user" else "assistant"
                        val text = if (msg.isUser) msg.content else "[${msg.senderName}]: ${msg.content}"
                        put(JSONObject().put("role", role).put("content", text.take(1200)))
                    }
                put(JSONObject().put("role", "user").put("content", userContent))
            }

            val bodyJson = JSONObject().apply {
                put("model", model)
                put("messages", messagesArray)
                put("temperature", 0.7)
            }

            val request = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer ${account.apiKeyOrToken}")
                .addHeader("Content-Type", "application/json")
                .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return AiReplyResult(
                        content = "Gagal memanggil API (${response.code}): ${raw.take(240)}",
                        isError = true,
                        latencyMs = System.currentTimeMillis() - startedAt
                    )
                }
                val parsed = JSONObject(raw)
                val text = parsed.getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")
                AiReplyResult(
                    content = text,
                    isError = false,
                    latencyMs = System.currentTimeMillis() - startedAt
                )
            }
        }.getOrElse { err ->
            AiReplyResult(
                content = "Kesalahan koneksi OpenAI-kompatibel: ${err.localizedMessage ?: "Unknown error"}",
                isError = true,
                latencyMs = System.currentTimeMillis() - startedAt
            )
        }
    }
}

/** Extracts model ids from an OpenAI-compatible GET /models response. */
internal fun parseModelIds(rawJson: String): List<String> = runCatching {
    val data = JSONObject(rawJson).getJSONArray("data")
    (0 until data.length()).mapNotNull { i ->
        data.optJSONObject(i)?.optString("id")?.takeIf { it.isNotBlank() }
    }
}.getOrDefault(emptyList())
