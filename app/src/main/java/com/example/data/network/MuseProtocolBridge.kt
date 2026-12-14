package com.example.data.network

import android.content.Context
import android.webkit.CookieManager
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewFeature
import com.example.data.local.AiAccountEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.math.BigInteger
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Jembatan protokol Muse (port dari protocol_muse.rs DL Akun Manager).
 *
 * Berbeda dengan MuseWebBridge yang mengotomatisasi tampilan muse.ai,
 * jembatan ini bicara langsung ke gateway Muse: kredensial diambil dari
 * sesi login akun (cookie yang sudah tersimpan dari tab Browser), lalu
 * perintah dikirim lewat WebSocket terenkripsi Noise_XX_25519_AESGCM_SHA256
 * dan balasan diterima sebagai aliran event terstruktur (delta.text_append,
 * delta.message_done, agent.status). Hasilnya secepat chat personal dan
 * media tidak tertukar dengan media lama di halaman.
 *
 * Cookie/token tidak pernah ditampilkan atau dicatat ke log. Bila jalur
 * protokol gagal di tahap mana pun, pemanggil jatuh kembali ke
 * MuseWebBridge (WebView) yang sudah ada.
 */
data class BridgeResult(
    val success: Boolean,
    val text: String,
    val mediaPath: String? = null,
    val mediaMimeType: String = "image/png",
    val mediaType: String = "IMAGE",
    val mediaFileName: String = "gambar-hasil.png"
)

object MuseProtocolBridge {

    private const val ORIGIN = "https://muse.ai"
    private const val DEFAULT_WS = "wss://hatch.metaaivm.com/v1/noise"
    private const val MAX_CHUNK = 65489
    private const val SERVICE_DAEMON = 0L
    private const val TOTAL_TIMEOUT_MS = 360_000L
    private const val CREDS_TTL_MS = 240_000L

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .build()

    private data class Creds(
        val vmId: String,
        val gatewayUrl: String,
        val authToken: String,
        val notaryToken: String?
    )

    private val credsCache = mutableMapOf<String, Pair<Creds, Long>>()
    private val accountLocks = mutableMapOf<String, Mutex>()
    private fun lockFor(id: String): Mutex =
        synchronized(accountLocks) { accountLocks.getOrPut(id) { Mutex() } }

    /** True bila akun punya cookie sesi sehingga jalur protokol layak dicoba. */
    fun canTry(account: AiAccountEntity): Boolean = true // cookie segar dibaca dari profil Browser saat kirim

    suspend fun sendPrompt(
        context: Context,
        account: AiAccountEntity,
        prompt: String
    ): BridgeResult = lockFor(account.id).withLock {
        withContext(Dispatchers.IO) {
            runCatching { runProtocol(context.applicationContext, account, prompt) }
                .getOrElse { BridgeResult(false, "Jembatan protokol Muse gagal [${it.javaClass.simpleName}]: ${it.localizedMessage ?: it.cause?.localizedMessage ?: "tanpa pesan"}") }
        }
    }

    // ---------- kredensial gateway ----------

    private fun museRequest(url: String, cookie: String, json: JSONObject): Request =
        Request.Builder()
            .url(url)
            .header("Cookie", cookie)
            .header("Origin", ORIGIN)
            .header("Referer", "$ORIGIN/")
            .header("Accept", "application/json")
            .header("sec-ch-ua", "\"Chromium\";v=\"136\", \"Google Chrome\";v=\"136\", \"Not.A/Brand\";v=\"99\"")
            .header("sec-ch-ua-mobile", "?0")
            .header("sec-ch-ua-platform", "\"macOS\"")
            .header("sec-fetch-site", "same-origin")
            .header("sec-fetch-mode", "cors")
            .header("sec-fetch-dest", "empty")
            .post(json.toString().toRequestBody("application/json".toMediaType()))
            .build()

    private fun postJson(url: String, cookie: String, json: JSONObject): Pair<Int, JSONObject?> {
        http.newCall(museRequest(url, cookie, json)).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            val parsed = runCatching { JSONObject(body) }.getOrNull()
            return resp.code to parsed
        }
    }

    private fun freshCookie(account: AiAccountEntity): String {
        val stored = account.cookieData.trim()
        val fresh = runCatching {
            val manager = if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                ProfileStore.getInstance().getOrCreateProfile(
                    account.sessionIsolatedProfile.ifBlank { "profile_${account.id}" }
                ).cookieManager
            } else CookieManager.getInstance()
            listOf(manager.getCookie(ORIGIN).orEmpty(), manager.getCookie("https://www.muse.ai").orEmpty()).filter { it.isNotBlank() }.joinToString("; ")
        }.getOrDefault("")
        if (fresh.isBlank()) return stored
        val merged = linkedMapOf<String, String>()
        (stored.split(";") + fresh.split(";")).forEach { part ->
            val pair = part.trim()
            val eq = pair.indexOf('=')
            if (eq > 0) merged[pair.substring(0, eq).trim()] = pair.substring(eq + 1).trim()
        }
        return merged.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    private fun fetchCreds(account: AiAccountEntity, forceRefresh: Boolean): Creds {
        val candidates = listOf(account.cookieData.trim(), freshCookie(account))
            .filter { it.isNotBlank() }.distinct()
        require(candidates.isNotEmpty()) { "Cookie login Muse tidak ada" }
        var lastError: Exception? = null
        for (cookie in candidates) {
            try {
                return fetchCredsWithCookie(account, cookie, forceRefresh)
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("Kredensial Muse gagal")
    }

    private fun fetchCredsWithCookie(
        account: AiAccountEntity, cookie: String, forceRefresh: Boolean
    ): Creds {
        synchronized(credsCache) {
            if (forceRefresh) credsCache.remove(account.id)
            credsCache[account.id]?.let { (creds, exp) ->
                if (System.currentTimeMillis() < exp) return creds
                credsCache.remove(account.id)
            }
        }
        val (authCode, authJson) = postJson("$ORIGIN/api/auth/check", cookie, JSONObject())
        if (authCode == 401 || authCode == 403 || authJson?.optBoolean("ok") != true) {
            val names = cookie.split(";").map { it.substringBefore("=").trim() }.filter { it.isNotBlank() }
            error("Sesi Muse belum login menurut auth check (HTTP $authCode, ${names.size} cookie: ${names.joinToString(",")})")
        }
        runCatching {
            postJson("$ORIGIN/api/hatch/vm/wake", cookie, JSONObject().put("retry_count", 0))
        }
        var vmId = ""
        var vmName = ""
        var gateway = ""
        for (vmType in listOf("standard", "hatch_vm")) {
            val (code, json) = postJson(
                "$ORIGIN/api/hatch/lease-vm", cookie, JSONObject().put("vmType", vmType)
            )
            if (code == 401 || code == 403) {
                val names = cookie.split(";").map { it.substringBefore("=").trim() }.filter { it.isNotBlank() }
                error("Login Muse ditolak server (HTTP $code, ${names.size} cookie: ${names.joinToString(",")})")
            }
            if (code !in 200..299 || json == null) continue
            val status = json.optString("status")
            val gw = json.optString("gatewayUrl")
            val name = json.optString("vmName")
            val id = json.optString("vmId").ifBlank { name }
            if (status == "assigned" && gw.isNotBlank() && id.isNotBlank()) {
                vmId = id; vmName = name.ifBlank { id }; gateway = gw
                break
            }
        }
        check(gateway.isNotBlank()) { "VM Muse belum dialokasikan" }
        val (_, tokJson) = postJson(
            "$ORIGIN/api/hatch/token", cookie,
            JSONObject().put("vmAddress", gateway).put("vmName", vmName)
        )
        val auth = tokJson?.optString("token").orEmpty()
        check(auth.isNotBlank()) { "Muse tidak memberikan token gateway" }
        var notary = tokJson?.optString("notary_token")?.ifBlank { null }
        if (notary == null) {
            val (_, nJson) = runCatching {
                postJson(
                    "$ORIGIN/api/hatch/noise-notary-token", cookie,
                    JSONObject().put("vmName", vmName)
                )
            }.getOrDefault(0 to null)
            notary = nJson?.optString("notaryToken")?.ifBlank { null }
                ?: nJson?.optString("notary_token")?.ifBlank { null }
        }
        check(notary?.startsWith("delegation.") != true) {
            "VM rahasia Muse memerlukan pembuktian di web"
        }
        val creds = Creds(vmId, gateway, auth, notary)
        synchronized(credsCache) {
            if (credsCache.size > 64) credsCache.clear()
            credsCache[account.id] = creds to (System.currentTimeMillis() + CREDS_TTL_MS)
        }
        return creds
    }

    private fun resolveWsUrl(gatewayUrl: String): String {
        val t = gatewayUrl.trim()
        val normalized = when {
            t.startsWith("wss://") || t.startsWith("ws://") -> t
            t.startsWith("https://") -> "wss://" + t.removePrefix("https://")
            t.startsWith("http://") -> "ws://" + t.removePrefix("http://")
            t.contains('.') -> "wss://$t"
            else -> ""
        }
        if (normalized.isBlank()) return DEFAULT_WS
        val host = runCatching { java.net.URI(normalized).host.orEmpty().lowercase() }
            .getOrDefault("")
        val public = host == "hatch.metaaivm.com" || host.endsWith(".metaaivm.com") ||
            host.endsWith(".muse.ai") || host.endsWith(".meta.ai")
        if (!public) return DEFAULT_WS
        val base = normalized.substringBefore('?').trimEnd('/')
        return if (base.endsWith("/v1/noise")) base else "$base/v1/noise"
    }

    // ---------- X25519 murni (RFC 7748), tanpa dependensi tambahan ----------

    private object X25519 {
        private val P: BigInteger =
            BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19))
        private val A24 = BigInteger.valueOf(121665)

        fun keyPair(random: SecureRandom): Pair<ByteArray, ByteArray> {
            val priv = ByteArray(32).also { random.nextBytes(it) }
            return priv to scalarMult(priv, basePoint())
        }

        private fun basePoint(): ByteArray =
            ByteArray(32).also { it[0] = 9 }

        fun scalarMult(scalar: ByteArray, uBytes: ByteArray): ByteArray {
            val k = scalar.copyOf()
            k[0] = (k[0].toInt() and 248).toByte()
            k[31] = ((k[31].toInt() and 127) or 64).toByte()
            val x1 = decode(uBytes)
            var x2 = BigInteger.ONE
            var z2 = BigInteger.ZERO
            var x3 = x1
            var z3 = BigInteger.ONE
            var swap = 0
            for (t in 254 downTo 0) {
                val bit = (k[t / 8].toInt() shr (t % 8)) and 1
                swap = swap xor bit
                if (swap == 1) {
                    val tx = x2; x2 = x3; x3 = tx
                    val tz = z2; z2 = z3; z3 = tz
                }
                swap = bit
                val a = x2.add(z2).mod(P)
                val aa = a.multiply(a).mod(P)
                val b = x2.subtract(z2).mod(P)
                val bb = b.multiply(b).mod(P)
                val e = aa.subtract(bb).mod(P)
                val c = x3.add(z3).mod(P)
                val d = x3.subtract(z3).mod(P)
                val da = d.multiply(a).mod(P)
                val cb = c.multiply(b).mod(P)
                x3 = da.add(cb).mod(P).let { it.multiply(it).mod(P) }
                z3 = x1.multiply(da.subtract(cb).mod(P).let { it.multiply(it).mod(P) }).mod(P)
                x2 = aa.multiply(bb).mod(P)
                z2 = e.multiply(aa.add(A24.multiply(e)).mod(P)).mod(P)
            }
            if (swap == 1) {
                val tx = x2; x2 = x3; x3 = tx
                val tz = z2; z2 = z3; z3 = tz
            }
            val result = x2.multiply(z2.modPow(P.subtract(BigInteger.valueOf(2)), P)).mod(P)
            return encode(result)
        }

        private fun decode(bytes: ByteArray): BigInteger {
            val copy = bytes.copyOf(32)
            copy[31] = (copy[31].toInt() and 127).toByte()
            return BigInteger(1, copy.reversedArray())
        }

        private fun encode(value: BigInteger): ByteArray {
            val raw = value.toByteArray()
            val out = ByteArray(32)
            val src = raw.dropWhile { it == 0.toByte() }.toByteArray()
            val take = minOf(src.size, 32)
            System.arraycopy(src, src.size - take, out, 32 - take, take)
            return out.reversedArray()
        }
    }

    // ---------- Noise XX ----------

    /** Nonce AESGCM sesuai spesifikasi Noise: 4 byte nol + counter 64-bit BIG-endian. */
    internal fun noiseNonce(n: Long): ByteArray {
        val iv = ByteArray(12)
        for (i in 0 until 8) iv[4 + i] = (n ushr (8 * (7 - i))).toByte()
        return iv
    }

    private class CipherState(var key: ByteArray? = null, var nonce: Long = 0) {
        fun encrypt(ad: ByteArray, plaintext: ByteArray): ByteArray {
            val k = key ?: return plaintext
            val out = aesGcm(Cipher.ENCRYPT_MODE, k, nonce, ad, plaintext)
            nonce++
            return out
        }

        fun decrypt(ad: ByteArray, ciphertext: ByteArray): ByteArray {
            val k = key ?: return ciphertext
            val out = aesGcm(Cipher.DECRYPT_MODE, k, nonce, ad, ciphertext)
            nonce++
            return out
        }

        companion object {
            fun aesGcm(mode: Int, key: ByteArray, nonce: Long, ad: ByteArray, data: ByteArray): ByteArray {
                val iv = noiseNonce(nonce)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
                if (ad.isNotEmpty()) cipher.updateAAD(ad)
                return cipher.doFinal(data)
            }
        }
    }

    private class NoiseXX(random: SecureRandom) {
        private var h: ByteArray
        private var ck: ByteArray
        private val cipher = CipherState()
        private val ePriv: ByteArray
        private val ePub: ByteArray
        private val sPriv: ByteArray
        private val sPub: ByteArray
        private var rePub: ByteArray = ByteArray(0)
        var sendCipher: CipherState? = null
            private set
        var recvCipher: CipherState? = null
            private set

        init {
            val name = "Noise_XX_25519_AESGCM_SHA256".toByteArray(Charsets.UTF_8)
            h = if (name.size <= 32) name.copyOf(32)
            else MessageDigest.getInstance("SHA-256").digest(name)
            ck = h.copyOf()
            mixHash(ByteArray(0)) // prologue kosong
            val e = X25519.keyPair(random); ePriv = e.first; ePub = e.second
            val s = X25519.keyPair(random); sPriv = s.first; sPub = s.second
        }

        private fun mixHash(data: ByteArray) {
            h = MessageDigest.getInstance("SHA-256").digest(h + data)
        }

        private fun hmac(key: ByteArray, data: ByteArray): ByteArray {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(key, "HmacSHA256"))
            return mac.doFinal(data)
        }

        private fun hkdf(salt: ByteArray, ikm: ByteArray, outputs: Int): List<ByteArray> {
            val temp = hmac(salt, ikm)
            val out = mutableListOf<ByteArray>()
            var prev = ByteArray(0)
            for (i in 1..outputs) {
                prev = hmac(temp, prev + byteArrayOf(i.toByte()))
                out.add(prev)
            }
            return out
        }

        private fun mixKey(ikm: ByteArray) {
            val (newCk, tempK) = hkdf(ck, ikm, 2)
            ck = newCk
            cipher.key = tempK
            cipher.nonce = 0
        }

        private fun encryptAndHash(plaintext: ByteArray): ByteArray {
            val ct = cipher.encrypt(h, plaintext)
            mixHash(ct)
            return ct
        }

        private fun decryptAndHash(ciphertext: ByteArray): ByteArray {
            val pt = cipher.decrypt(h, ciphertext)
            mixHash(ciphertext)
            return pt
        }

        /** -> e */
        fun writeMsg1(): ByteArray {
            mixHash(ePub)
            return ePub + encryptAndHash(ByteArray(0))
        }

        /** <- e, ee, s, es */
        fun readMsg2(msg: ByteArray): ByteArray {
            require(msg.size >= 32 + 48 + 16) { "Msg2 Noise terlalu pendek" }
            rePub = msg.copyOfRange(0, 32)
            mixHash(rePub)
            mixKey(X25519.scalarMult(ePriv, rePub)) // ee
            val rs = decryptAndHash(msg.copyOfRange(32, 32 + 48))
            mixKey(X25519.scalarMult(ePriv, rs)) // es
            return decryptAndHash(msg.copyOfRange(80, msg.size))
        }

        /** -> s, se */
        fun writeMsg3(): ByteArray {
            val encryptedS = encryptAndHash(sPub)
            mixKey(X25519.scalarMult(sPriv, rePub)) // se
            val payload = encryptAndHash(ByteArray(0))
            val (k1, k2) = hkdf(ck, ByteArray(0), 2)
            sendCipher = CipherState(k1)
            recvCipher = CipherState(k2)
            return encryptedS + payload
        }
    }

    // ---------- protobuf framing ----------

    private class PbWriter {
        private val out = mutableListOf<Byte>()
        private fun varint(vIn: Long) {
            var v = vIn
            while (v and 0x7f.inv() != 0L) {
                out.add(((v and 0x7f) or 0x80).toByte()); v = v ushr 7
            }
            out.add(v.toByte())
        }
        fun uint(field: Int, v: Long) = apply { varint((field shl 3).toLong()); varint(v) }
        fun bool(field: Int, v: Boolean) = uint(field, if (v) 1 else 0)
        fun bytes(field: Int, v: ByteArray) = apply {
            varint(((field shl 3) or 2).toLong()); varint(v.size.toLong())
            v.forEach { out.add(it) }
        }
        fun string(field: Int, v: String) = bytes(field, v.toByteArray(Charsets.UTF_8))
        fun finish(): ByteArray = out.toByteArray()
    }

    private class PbField(val field: Int, val int: Long?, val bytes: ByteArray?)

    private fun pbDecode(buf: ByteArray): List<PbField> {
        val out = mutableListOf<PbField>()
        var pos = 0
        fun readVarint(): Long {
            var res = 0L; var shift = 0
            while (true) {
                check(pos < buf.size) { "pb truncated" }
                val b = buf[pos++].toInt() and 0xff
                res = res or ((b and 0x7f).toLong() shl shift)
                if (b and 0x80 == 0) return res
                shift += 7
                check(shift <= 63) { "pb overflow" }
            }
        }
        while (pos < buf.size) {
            val key = readVarint().toInt()
            val field = key shr 3
            check(field != 0) { "pb field 0" }
            when (key and 7) {
                0 -> out.add(PbField(field, readVarint(), null))
                2 -> {
                    val len = readVarint().toInt()
                    check(pos + len <= buf.size) { "pb truncated bytes" }
                    out.add(PbField(field, null, buf.copyOfRange(pos, pos + len)))
                    pos += len
                }
                1 -> pos = minOf(pos + 8, buf.size)
                5 -> pos = minOf(pos + 4, buf.size)
                else -> error("pb wire tidak dikenal")
            }
        }
        return out
    }

    private fun List<PbField>.get(field: Int): PbField? = firstOrNull { it.field == field }

    // ---------- koneksi Noise ----------

    private sealed class StreamEvent {
        data class Response(val streamId: Long, val status: Long, val body: ByteArray, val endBody: Boolean) : StreamEvent()
        data class BodyChunk(val streamId: Long, val data: ByteArray, val endBody: Boolean) : StreamEvent()
        data class Reset(val streamId: Long, val code: Long, val reason: String) : StreamEvent()
    }

    private class NoiseConn(
        private val ws: WebSocket,
        private val inbox: Channel<ByteArray>,
        private val sendCipher: CipherState,
        private val recvCipher: CipherState
    ) {
        private var sendNonce = 0L
        private var recvNonce = 0L
        private val assemblies = mutableMapOf<Long, MutableMap<Int, ByteArray>>()
        var nextStreamId = 2L
        val subLines = ArrayDeque<String>()
        private var subBuf = ByteArray(0)

        fun allocStreamId(): Long = nextStreamId++

        fun sendRequest(streamId: Long, service: Long, verb: String, path: String, body: ByteArray) {
            var app = PbWriter()
                .string(1, verb)
                .string(2, path)
                .bytes(3, PbWriter().string(1, "Accept-Encoding").string(2, "identity").finish())
            if (verb != "GET" || body.isNotEmpty()) {
                app = app.bytes(
                    3, PbWriter().string(1, "content-type")
                        .string(2, "application/json").finish()
                )
            }
            if (body.isNotEmpty()) app = app.bytes(4, body)
            val appBytes = app.bool(5, true).finish()
            val serviceFrame = PbWriter().uint(1, streamId).bytes(2, appBytes).finish()
            var sr = PbWriter()
            if (service != 0L) sr = sr.uint(1, service)
            val serviceReq = sr.bytes(2, serviceFrame).finish()

            val total = maxOf(1, (serviceReq.size + MAX_CHUNK - 1) / MAX_CHUNK)
            val chunkId = SecureRandom().nextLong()
            for (i in 0 until total) {
                val start = i * MAX_CHUNK
                val end = minOf((i + 1) * MAX_CHUNK, serviceReq.size)
                val plain = PbWriter()
                    .uint(1, chunkId)
                    .uint(2, i.toLong())
                    .uint(3, total.toLong())
                    .bytes(4, serviceReq.copyOfRange(start, end))
                    .finish()
                // Transport stateless: nonce urut dikelola manual, AD kosong.
                val frame = CipherState.aesGcm(
                    Cipher.ENCRYPT_MODE, sendCipher.key!!, sendNonce, ByteArray(0), plain
                )
                sendNonce++
                check(ws.send(frame.toByteString())) { "Gagal mengirim frame Noise" }
            }
        }

        suspend fun readEvent(timeoutMs: Long): StreamEvent? {
            val deadline = System.currentTimeMillis() + timeoutMs
            while (true) {
                val remain = deadline - System.currentTimeMillis()
                if (remain <= 0) return null
                val raw = withTimeoutOrNull(remain) { inbox.receive() } ?: return null
                val plain = CipherState.aesGcm(
                    Cipher.DECRYPT_MODE, recvCipher.key!!, recvNonce, ByteArray(0), raw
                )
                recvNonce++
                val nf = runCatching { pbDecode(plain) }.getOrNull() ?: continue
                val chunkId = nf.get(1)?.int ?: 0
                val idx = (nf.get(2)?.int ?: 0).toInt()
                val total = (nf.get(3)?.int ?: 1).toInt()
                val part = nf.get(4)?.bytes ?: ByteArray(0)
                val whole: ByteArray = if (total <= 1) part else {
                    val entry = assemblies.getOrPut(chunkId) { mutableMapOf() }
                    entry[idx] = part
                    if (entry.size < total) continue
                    assemblies.remove(chunkId)
                    (0 until total).fold(ByteArray(0)) { acc, i -> acc + (entry[i] ?: ByteArray(0)) }
                }
                val sr = runCatching { pbDecode(whole) }.getOrNull() ?: continue
                val sfBytes = sr.get(1)?.bytes ?: continue
                val sf = runCatching { pbDecode(sfBytes) }.getOrNull() ?: continue
                val streamId = sf.get(1)?.int ?: 0
                sf.get(3)?.bytes?.let { rBytes ->
                    val rf = runCatching { pbDecode(rBytes) }.getOrNull() ?: return@let
                    return StreamEvent.Response(
                        streamId,
                        rf.get(1)?.int ?: 200,
                        rf.get(3)?.bytes ?: ByteArray(0),
                        (rf.get(4)?.int ?: 0) != 0L
                    )
                }
                sf.get(4)?.bytes?.let { bcBytes ->
                    val bf = runCatching { pbDecode(bcBytes) }.getOrNull() ?: return@let
                    return StreamEvent.BodyChunk(
                        streamId,
                        bf.get(1)?.bytes ?: ByteArray(0),
                        (bf.get(2)?.int ?: 0) != 0L
                    )
                }
                sf.get(5)?.bytes?.let { rstBytes ->
                    val rst = runCatching { pbDecode(rstBytes) }.getOrNull() ?: return@let
                    return StreamEvent.Reset(
                        streamId,
                        rst.get(1)?.int ?: 0,
                        rst.get(2)?.bytes?.toString(Charsets.UTF_8).orEmpty()
                    )
                }
            }
        }

        fun pushSubBytes(bytes: ByteArray) {
            if (bytes.isEmpty()) return
            subBuf += bytes
            while (true) {
                val pos = subBuf.indexOf('\n'.code.toByte())
                if (pos < 0) break
                val line = subBuf.copyOfRange(0, pos).toString(Charsets.UTF_8).trim()
                subBuf = subBuf.copyOfRange(pos + 1, subBuf.size)
                if (line.isNotEmpty()) subLines.addLast(line)
            }
            val trimmed = subBuf.toString(Charsets.UTF_8).trim()
            if (trimmed.isNotEmpty() && trimmed.endsWith("}") &&
                runCatching { JSONObject(trimmed) }.isSuccess
            ) {
                subLines.addLast(trimmed)
                subBuf = ByteArray(0)
            }
        }

        suspend fun unaryRaw(
            service: Long, verb: String, path: String, body: ByteArray, timeoutMs: Long
        ): Pair<Long, ByteArray> {
            val target = allocStreamId()
            sendRequest(target, service, verb, path, body)
            var status = 200L
            var bytes = ByteArray(0)
            val deadline = System.currentTimeMillis() + timeoutMs
            while (true) {
                val remain = deadline - System.currentTimeMillis()
                check(remain > 0) { "Permintaan Noise $path habis waktu" }
                when (val ev = readEvent(remain) ?: error("Permintaan Noise $path habis waktu")) {
                    is StreamEvent.Response -> {
                        if (ev.streamId == target) {
                            status = ev.status; bytes += ev.body
                            if (ev.endBody) return status to bytes
                        } else pushSubBytes(ev.body)
                    }
                    is StreamEvent.BodyChunk -> {
                        if (ev.streamId == target) {
                            bytes += ev.data
                            if (ev.endBody) return status to bytes
                        } else pushSubBytes(ev.data)
                    }
                    is StreamEvent.Reset -> {
                        if (ev.streamId == target) error("Noise $path direset (${ev.code})")
                    }
                }
            }
        }

        fun close() {
            runCatching { ws.close(1000, null) }
        }
    }

    private suspend fun connect(account: AiAccountEntity): NoiseConn {
        var lastError: Exception? = null
        val failures = mutableListOf<String>()
        for (attempt in 0..1) {
            var socket: WebSocket? = null
            try {
                val creds = fetchCreds(account, forceRefresh = attempt > 0)
                val base = if (attempt == 0) resolveWsUrl(creds.gatewayUrl) else DEFAULT_WS
                val url = buildString {
                    append(base)
                    append("?vm_id=").append(URLEncoder.encode(creds.vmId, "UTF-8"))
                    append("&auth_token=").append(URLEncoder.encode(creds.authToken, "UTF-8"))
                    creds.notaryToken?.let {
                        append("&notary_token=").append(URLEncoder.encode(it, "UTF-8"))
                    }
                    append("&app_id=hatch-web")
                    append("&request_id=").append(UUID.randomUUID().toString())
                }
                val inbox = Channel<ByteArray>(Channel.UNLIMITED)
                val opened = Channel<Boolean>(1)
                var openFailure = "tidak ada respons dalam 12 detik"
                val ws = http.newWebSocket(
                    Request.Builder().url(url).build(),
                    object : WebSocketListener() {
                        override fun onOpen(webSocket: WebSocket, response: Response) {
                            opened.trySend(true)
                        }
                        override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                            inbox.trySend(bytes.toByteArray())
                        }
                        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                            openFailure = "HTTP ${response?.code ?: "-"}, " +
                                "${t.javaClass.simpleName}: ${redact(t.localizedMessage)}"
                            opened.trySend(false)
                            inbox.close(
                                IllegalStateException(
                                    "WS Noise ditutup server (HTTP ${response?.code ?: "-"}): ${t.javaClass.simpleName} ${redact(t.localizedMessage)}"
                                )
                            )
                        }
                        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                            inbox.close(
                                IllegalStateException("Server menutup WS (kode $code) ${redact(reason)}")
                            )
                            webSocket.close(1000, null)
                        }
                        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                            inbox.close()
                        }
                    }
                )
                socket = ws
                val ok = withTimeoutOrNull(12_000) { opened.receive() } ?: false
                check(ok) { "Koneksi WS Noise Muse gagal ke ${java.net.URI(base).host} ($openFailure)" }
                val noise = NoiseXX(SecureRandom())
                check(ws.send(noise.writeMsg1().toByteString())) { "Gagal mengirim Msg1 Noise" }
                val msg2 = withTimeoutOrNull(10_000) { runCatching { inbox.receive() }.getOrElse { error("Msg2 Noise tidak datang dari ${java.net.URI(base).host}: ${it.localizedMessage}") } }
                    ?: error("Gagal membaca Msg2 Noise")
                val payload2 = noise.readMsg2(msg2)
                check(!payload2.toString(Charsets.UTF_8).contains("confidential")) {
                    "Instans rahasia Muse harus melalui tampilan web"
                }
                check(ws.send(noise.writeMsg3().toByteString())) { "Gagal mengirim Msg3 Noise" }
                return NoiseConn(ws, inbox, noise.sendCipher!!, noise.recvCipher!!)
            } catch (e: CancellationException) {
                socket?.cancel()
                throw e
            } catch (e: Exception) {
                socket?.cancel()
                lastError = e
                failures.add("Percobaan ${attempt + 1}: ${redact(e.message)}")
                if (e.message?.contains("kedaluwarsa") == true) throw e
            }
        }
        throw IllegalStateException(failures.joinToString(" | "), lastError)
    }

    /** Buang query string agar token tidak ikut tampil di chat grup. */
    private fun redact(message: String?): String =
        message.orEmpty().replace(Regex("""\?\S+"""), "?…")

    // ---------- media ----------

    private fun collectMediaCandidates(json: Any?, out: MutableList<String>, depth: Int = 0) {
        if (depth > 8 || json == null) return
        when (json) {
            is JSONObject -> json.keys().forEach { collectMediaCandidates(json.opt(it), out, depth + 1) }
            is JSONArray -> for (i in 0 until json.length()) collectMediaCandidates(json.opt(i), out, depth + 1)
            is String -> {
                Regex("""https?://[^\s"'\)\]]+""").findAll(json).forEach { m ->
                    val u = m.value
                    if (Regex("""\.(png|jpe?g|webp|gif|mp4|mov|webm)(\?|$)""", RegexOption.IGNORE_CASE)
                            .containsMatchIn(u)
                    ) out.add(u)
                }
                Regex("""(?:workspace/)?[\w\-./]+\.(?:png|jpe?g|webp|gif|mp4|mov|webm)""",
                    RegexOption.IGNORE_CASE).findAll(json).forEach { m ->
                    if (!m.value.startsWith("http")) out.add(m.value)
                }
            }
        }
    }

    private suspend fun downloadMedia(
        context: Context, conn: NoiseConn, account: AiAccountEntity, candidate: String
    ): BridgeResult? {
        val isVideo = Regex("""\.(mp4|mov|webm)(\?|$)""", RegexOption.IGNORE_CASE)
            .containsMatchIn(candidate)
        val bytes: ByteArray? = if (candidate.startsWith("http")) {
            runCatching {
                http.newCall(
                    Request.Builder().url(candidate)
                        .header("Cookie", account.cookieData.trim())
                        .header("Referer", "$ORIGIN/")
                        .build()
                ).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.bytes() else null
                }
            }.getOrNull()
        } else {
            val rel = candidate.trim().trimStart('/')
            val paths = listOf(rel, if (rel.startsWith("workspace/")) rel.removePrefix("workspace/") else "workspace/$rel")
                .distinct()
            var found: ByteArray? = null
            for (p in paths) {
                val encoded = p.split('/').filter { it.isNotEmpty() }
                    .joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
                val raw = runCatching {
                    conn.unaryRaw(SERVICE_DAEMON, "GET", "/fs/raw/$encoded", ByteArray(0), 15_000)
                }.getOrNull()
                if (raw != null && raw.first in 200..299 && raw.second.isNotEmpty() &&
                    raw.second.first() != '{'.code.toByte()
                ) { found = raw.second; break }
                val read = runCatching {
                    conn.unaryRaw(
                        SERVICE_DAEMON, "POST", "/fs/read",
                        JSONObject().put("path", "/$p").toString().toByteArray(), 15_000
                    )
                }.getOrNull()
                if (read != null && read.first in 200..299 && read.second.isNotEmpty() &&
                    read.second.first() != '{'.code.toByte()
                ) { found = read.second; break }
            }
            found
        }
        if (bytes == null || bytes.isEmpty() || bytes.size > 25 * 1024 * 1024) return null
        val ext = candidate.substringBefore('?').substringAfterLast('.', if (isVideo) "mp4" else "png")
            .lowercase().take(5)
        val dir = File(context.filesDir, if (isVideo) "generated_videos" else "generated_images")
            .apply { mkdirs() }
        val name = (if (isVideo) "video-hasil-" else "gambar-hasil-") +
            UUID.randomUUID().toString().take(8) + "." + ext
        val file = File(dir, name)
        file.writeBytes(bytes)
        val mime = when (ext) {
            "mp4" -> "video/mp4"; "mov" -> "video/quicktime"; "webm" -> "video/webm"
            "jpg", "jpeg" -> "image/jpeg"; "webp" -> "image/webp"; "gif" -> "image/gif"
            else -> "image/png"
        }
        return BridgeResult(
            success = true, text = "", mediaPath = file.absolutePath,
            mediaMimeType = mime, mediaType = if (isVideo) "VIDEO" else "IMAGE",
            mediaFileName = name
        )
    }

    // ---------- alur utama ----------

    private suspend fun runProtocol(
        context: Context, account: AiAccountEntity, prompt: String
    ): BridgeResult {
        val conn = connect(account)
        try {
            conn.sendRequest(
                1, SERVICE_DAEMON, "POST", "/chat/subscribe",
                JSONObject().put("delta_stream", true).toString().toByteArray()
            )
            val items = JSONArray().put(
                JSONObject().put("type", "text").put("text", prompt)
            )
            val chatBody = JSONObject()
                .put("items", items)
                .put("node_id", UUID.randomUUID().toString())
                .put("capabilities", JSONArray().put("delta_stream"))
            val chatStreamId = conn.allocStreamId()
            conn.sendRequest(
                chatStreamId, SERVICE_DAEMON, "POST", "/chat/stream",
                chatBody.toString().toByteArray()
            )

            val reply = StringBuilder()
            val mediaCandidates = mutableListOf<String>()
            var sawDone = false
            var idleSettleAt = 0L
            var lastEventAt = System.currentTimeMillis()
            val hardDeadline = System.currentTimeMillis() + TOTAL_TIMEOUT_MS
            var idleDeadline = System.currentTimeMillis() + 90_000

            fun processLine(line: String) {
                val ev = runCatching { JSONObject(line) }.getOrNull() ?: return
                val name = ev.optString("event")
                val payload = ev.optJSONObject("payload") ?: JSONObject()
                val subagent = listOf(ev, payload).any {
                    it.optString("stream_lane").equals("subagent", true) ||
                        it.optString("transcript_surface").equals("subagent", true)
                }
                when (name) {
                    "delta.text_append" -> if (!subagent) {
                        val t = payload.optString("text")
                        if (t.isNotEmpty()) {
                            reply.append(t)
                            lastEventAt = System.currentTimeMillis()
                            idleDeadline = minOf(
                                System.currentTimeMillis() + 75_000, hardDeadline
                            )
                        }
                    }
                    "delta.message_done" -> {
                        sawDone = true
                        lastEventAt = System.currentTimeMillis()
                        collectMediaCandidates(ev, mediaCandidates)
                        if (reply.isBlank()) {
                            val display = payload.optString("display_text")
                                .ifBlank { ev.optString("display_text") }
                            if (display.isNotBlank()) reply.append(display)
                        }
                    }
                    "agent.status" -> {
                        val code = listOf("activity_code", "status", "state", "phase", "activity")
                            .firstNotNullOfOrNull { payload.optString(it).ifBlank { null } }
                            ?.lowercase().orEmpty()
                        val idle = code in setOf(
                            "", "idle", "ready", "done", "completed", "finished",
                            "stopped", "available", "standby", "online", "sleeping",
                            "waiting_for_user", "waiting_input"
                        )
                        if (idle && sawDone && (reply.isNotBlank() || mediaCandidates.isNotEmpty())) {
                            if (idleSettleAt == 0L) idleSettleAt = System.currentTimeMillis() + 2_500
                        } else if (!idle) {
                            idleSettleAt = 0L
                            lastEventAt = System.currentTimeMillis()
                        }
                    }
                }
            }

            while (System.currentTimeMillis() < minOf(idleDeadline, hardDeadline)) {
                while (conn.subLines.isNotEmpty()) processLine(conn.subLines.removeFirst())
                if (idleSettleAt in 1..System.currentTimeMillis()) break
                val quietReady = sawDone && (reply.isNotBlank() || mediaCandidates.isNotEmpty()) &&
                    System.currentTimeMillis() - lastEventAt >= 8_000
                if (quietReady) break
                val ev = conn.readEvent(2_500) ?: continue
                when (ev) {
                    is StreamEvent.Response -> {
                        check(ev.streamId != chatStreamId || ev.status < 300) {
                            "Muse menolak pesan (status ${ev.status}): " +
                                ev.body.toString(Charsets.UTF_8).take(200)
                        }
                        conn.pushSubBytes(ev.body)
                    }
                    is StreamEvent.BodyChunk -> conn.pushSubBytes(ev.data)
                    is StreamEvent.Reset -> check(ev.streamId != chatStreamId) {
                        "Stream chat direset server (kode ${ev.code}) ${ev.reason}"
                    }
                }
            }
            while (conn.subLines.isNotEmpty()) processLine(conn.subLines.removeFirst())

            check(reply.isNotBlank() || mediaCandidates.isNotEmpty()) {
                "Protokol Muse belum menerima balasan lengkap"
            }
            var media: BridgeResult? = null
            for (candidate in mediaCandidates.distinct().take(6)) {
                media = downloadMedia(context, conn, account, candidate)
                if (media != null) break
            }
            val text = reply.toString().trim()
                .ifBlank { if (media != null) "Berikut hasilnya." else "" }
            return BridgeResult(
                success = true,
                text = text,
                mediaPath = media?.mediaPath,
                mediaMimeType = media?.mediaMimeType ?: "image/png",
                mediaType = media?.mediaType ?: "IMAGE",
                mediaFileName = media?.mediaFileName ?: "gambar-hasil.png"
            )
        } finally {
            conn.close()
        }
    }
}
