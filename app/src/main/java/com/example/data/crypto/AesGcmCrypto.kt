package com.example.data.crypto

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Base64
import com.example.data.local.AgentGroupEntity
import com.example.data.local.AiAccountEntity
import com.example.data.local.GroupMemberEntity
import com.example.data.local.GroupMessageEntity
import com.example.data.local.NotebookEntryEntity
import com.example.data.local.PromptShortcutEntity
import com.example.data.local.ProxyNodeEntity
import com.example.data.model.AccountStatus
import com.example.data.model.AuthMethod
import com.example.data.model.GroupMode
import com.example.data.model.NoteCategory
import com.example.data.model.ProxyProtocol
import com.example.data.model.ServiceProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class DlamBackupBundle(
    val formatVersion: Int = 2,
    val exportedAt: Long = System.currentTimeMillis(),
    val accounts: List<AiAccountEntity> = emptyList(),
    val proxies: List<ProxyNodeEntity> = emptyList(),
    val groups: List<AgentGroupEntity> = emptyList(),
    val members: List<GroupMemberEntity> = emptyList(),
    val messages: List<GroupMessageEntity> = emptyList(),
    val notes: List<NotebookEntryEntity> = emptyList(),
    val shortcuts: List<PromptShortcutEntity> = emptyList()
)

object AesGcmCrypto {
    private const val ALGORITHM = "AES/GCM/NoPadding"
    private const val KEY_DERIVATION = "PBKDF2WithHmacSHA256"
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val ITERATIONS = 100_000

    fun encrypt(plainText: String, passphrase: String): String {
        require(passphrase.isNotBlank()) { "Kata sandi enkripsi tidak boleh kosong." }
        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val keySpec = deriveKey(passphrase, salt)

        val cipher = Cipher.getInstance(ALGORITHM)
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, GCMParameterSpec(TAG_BITS, iv))
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))

        val envelope = JSONObject().apply {
            put("magic", "DLAM-AES256-GCM")
            put("v", 2)
            put("iter", ITERATIONS)
            put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            put("ciphertext", Base64.encodeToString(cipherBytes, Base64.NO_WRAP))
        }
        return envelope.toString(2)
    }

    fun decrypt(dlamContent: String, passphrase: String): String {
        require(passphrase.isNotBlank()) { "Kata sandi dekripsi wajib diisi." }
        val envelope = JSONObject(dlamContent)
        require(envelope.optString("magic") == "DLAM-AES256-GCM") {
            "Format berkas .dlam tidak valid."
        }
        val salt = Base64.decode(envelope.getString("salt"), Base64.DEFAULT)
        val iv = Base64.decode(envelope.getString("iv"), Base64.DEFAULT)
        val cipherBytes = Base64.decode(envelope.getString("ciphertext"), Base64.DEFAULT)
        val keySpec = deriveKey(passphrase, salt)

        val cipher = Cipher.getInstance(ALGORITHM)
        cipher.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(TAG_BITS, iv))
        val plainBytes = cipher.doFinal(cipherBytes)
        return String(plainBytes, Charsets.UTF_8)
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance(KEY_DERIVATION)
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, ITERATIONS, 256)
        val secret = factory.generateSecret(spec).encoded
        return SecretKeySpec(secret, "AES")
    }
}

object BackupSerializer {
    fun toJson(bundle: DlamBackupBundle): String {
        val root = JSONObject()
        root.put("formatVersion", bundle.formatVersion)
        root.put("exportedAt", bundle.exportedAt)

        root.put("accounts", JSONArray().apply {
            bundle.accounts.forEach { acc ->
                put(JSONObject().apply {
                    put("id", acc.id)
                    put("name", acc.name)
                    put("provider", acc.provider.name)
                    put("authMethod", acc.authMethod.name)
                    put("status", acc.status.name)
                    put("endpointOrUrl", acc.endpointOrUrl)
                    put("modelName", acc.modelName)
                    put("imageModelName", acc.imageModelName)
                    put("planLabel", acc.planLabel)
                    put("apiKeyOrToken", acc.apiKeyOrToken)
                    put("cookieData", acc.cookieData)
                    put("phoneOrIdentifier", acc.phoneOrIdentifier)
                    put("cliCommand", acc.cliCommand)
                    put("rolesCsv", acc.rolesCsv)
                    put("quotaUsed", acc.quotaUsed)
                    put("quotaLimit", acc.quotaLimit)
                    put("weeklyUsageUsed", acc.weeklyUsageUsed)
                    put("weeklyUsageLimit", acc.weeklyUsageLimit)
                    put("totalTokensUsed", acc.totalTokensUsed)
                    put("totalTokensLimit", acc.totalTokensLimit)
                    put("usageSourceLabel", acc.usageSourceLabel)
                    put("creditsBalance", acc.creditsBalance)
                    put("proxyId", acc.proxyId ?: JSONObject.NULL)
                    put("shortcutIndex", acc.shortcutIndex)
                    put("sessionIsolatedProfile", acc.sessionIsolatedProfile)
                    put("customIconUri", acc.customIconUri)
                    put("lastSyncedAt", acc.lastSyncedAt)
                    put("createdAt", acc.createdAt)
                })
            }
        })

        root.put("proxies", JSONArray().apply {
            bundle.proxies.forEach { p ->
                put(JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("poolName", p.poolName)
                    put("protocol", p.protocol.name)
                    put("host", p.host)
                    put("port", p.port)
                    put("credentialsOrUri", p.credentialsOrUri)
                    put("isGlobalRelay", p.isGlobalRelay)
                    put("isTwoHopEntry", p.isTwoHopEntry)
                    put("twoHopExitProxyId", p.twoHopExitProxyId ?: JSONObject.NULL)
                    put("autoRotateEnabled", p.autoRotateEnabled)
                })
            }
        })

        root.put("groups", JSONArray().apply {
            bundle.groups.forEach { g ->
                put(JSONObject().apply {
                    put("id", g.id)
                    put("name", g.name)
                    put("description", g.description)
                    put("mode", g.mode.name)
                    put("channelsCsv", g.channelsCsv)
                    put("activeChannel", g.activeChannel)
                    put("sharedSkillsCsv", g.sharedSkillsCsv)
                    put("sharedNotebookIdsCsv", g.sharedNotebookIdsCsv)
                    put("createdAt", g.createdAt)
                })
            }
        })

        root.put("members", JSONArray().apply {
            bundle.members.forEach { m ->
                put(JSONObject().apply {
                    put("id", m.id)
                    put("groupId", m.groupId)
                    put("accountId", m.accountId)
                    put("roleTitle", m.roleTitle)
                    put("handle", m.handle)
                    put("systemPrompt", m.systemPrompt)
                    put("stepOrder", m.stepOrder)
                })
            }
        })

        root.put("notes", JSONArray().apply {
            bundle.notes.forEach { n ->
                put(JSONObject().apply {
                    put("id", n.id)
                    put("title", n.title)
                    put("category", n.category.name)
                    put("contentMarkdown", n.contentMarkdown)
                    put("allowAiReadWrite", n.allowAiReadWrite)
                    put("tagsCsv", n.tagsCsv)
                    put("updatedAt", n.updatedAt)
                })
            }
        })

        root.put("shortcuts", JSONArray().apply {
            bundle.shortcuts.forEach { s ->
                put(JSONObject().apply {
                    put("id", s.id)
                    put("title", s.title)
                    put("commandTrigger", s.commandTrigger)
                    put("promptBody", s.promptBody)
                    put("createdAt", s.createdAt)
                })
            }
        })

        return root.toString()
    }

    fun fromJson(json: String): DlamBackupBundle {
        val root = JSONObject(json)
        val accounts = mutableListOf<AiAccountEntity>()
        root.optJSONArray("accounts")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                accounts += AiAccountEntity(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    provider = ServiceProvider.valueOf(o.getString("provider")),
                    authMethod = AuthMethod.valueOf(o.getString("authMethod")),
                    status = AccountStatus.valueOf(o.optString("status", AccountStatus.ACTIVE.name)),
                    endpointOrUrl = o.optString("endpointOrUrl", ""),
                    modelName = o.optString("modelName", ""),
                    imageModelName = o.optString("imageModelName", ""),
                    planLabel = o.optString("planLabel", ""),
                    apiKeyOrToken = o.optString("apiKeyOrToken", ""),
                    cookieData = o.optString("cookieData", ""),
                    phoneOrIdentifier = o.optString("phoneOrIdentifier", ""),
                    cliCommand = o.optString("cliCommand", ""),
                    rolesCsv = o.optString("rolesCsv", ""),
                    quotaUsed = o.optInt("quotaUsed", 0),
                    quotaLimit = o.optInt("quotaLimit", 100),
                    weeklyUsageUsed = o.optInt("weeklyUsageUsed", 0),
                    weeklyUsageLimit = o.optInt("weeklyUsageLimit", 100),
                    totalTokensUsed = o.optLong("totalTokensUsed", 0L),
                    totalTokensLimit = o.optLong("totalTokensLimit", 0L),
                    usageSourceLabel = o.optString("usageSourceLabel", ""),
                    creditsBalance = o.optString("creditsBalance", ""),
                    proxyId = if (o.isNull("proxyId")) null else o.optString("proxyId"),
                    shortcutIndex = o.optInt("shortcutIndex", 0),
                    sessionIsolatedProfile = o.optString("sessionIsolatedProfile", "")
                        .ifBlank { com.example.data.local.newIsolatedProfileName() },
                    customIconUri = o.optString("customIconUri", ""),
                    lastSyncedAt = o.optLong("lastSyncedAt", System.currentTimeMillis()),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis())
                )
            }
        }

        val proxies = mutableListOf<ProxyNodeEntity>()
        root.optJSONArray("proxies")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                proxies += ProxyNodeEntity(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    poolName = o.optString("poolName", "Pool Impor"),
                    protocol = ProxyProtocol.valueOf(o.getString("protocol")),
                    host = o.getString("host"),
                    port = o.getInt("port"),
                    credentialsOrUri = o.optString("credentialsOrUri", ""),
                    isGlobalRelay = o.optBoolean("isGlobalRelay", false),
                    isTwoHopEntry = o.optBoolean("isTwoHopEntry", false),
                    twoHopExitProxyId = if (o.isNull("twoHopExitProxyId")) null else o.optString("twoHopExitProxyId"),
                    autoRotateEnabled = o.optBoolean("autoRotateEnabled", true)
                )
            }
        }

        val groups = mutableListOf<AgentGroupEntity>()
        root.optJSONArray("groups")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                groups += AgentGroupEntity(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    description = o.optString("description", ""),
                    mode = GroupMode.valueOf(o.optString("mode", GroupMode.PARALLEL.name)),
                    channelsCsv = o.optString("channelsCsv", "umum"),
                    activeChannel = o.optString("activeChannel", "umum"),
                    sharedSkillsCsv = o.optString("sharedSkillsCsv", ""),
                    sharedNotebookIdsCsv = o.optString("sharedNotebookIdsCsv", ""),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis())
                )
            }
        }

        val members = mutableListOf<GroupMemberEntity>()
        root.optJSONArray("members")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                members += GroupMemberEntity(
                    id = o.getString("id"),
                    groupId = o.getString("groupId"),
                    accountId = o.getString("accountId"),
                    roleTitle = o.getString("roleTitle"),
                    handle = o.getString("handle"),
                    systemPrompt = o.optString("systemPrompt", ""),
                    stepOrder = o.optInt("stepOrder", i)
                )
            }
        }

        val notes = mutableListOf<NotebookEntryEntity>()
        root.optJSONArray("notes")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                notes += NotebookEntryEntity(
                    id = o.getString("id"),
                    title = o.getString("title"),
                    category = NoteCategory.valueOf(o.optString("category", NoteCategory.PROJECT_INFO.name)),
                    contentMarkdown = o.optString("contentMarkdown", ""),
                    allowAiReadWrite = o.optBoolean("allowAiReadWrite", true),
                    tagsCsv = o.optString("tagsCsv", ""),
                    updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                )
            }
        }

        val shortcuts = mutableListOf<PromptShortcutEntity>()
        root.optJSONArray("shortcuts")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                shortcuts += PromptShortcutEntity(
                    id = o.getString("id"),
                    title = o.getString("title"),
                    commandTrigger = o.getString("commandTrigger"),
                    promptBody = o.getString("promptBody"),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis())
                )
            }
        }

        return DlamBackupBundle(
            formatVersion = root.optInt("formatVersion", 2),
            exportedAt = root.optLong("exportedAt", System.currentTimeMillis()),
            accounts = accounts,
            proxies = proxies,
            groups = groups,
            members = members,
            notes = notes,
            shortcuts = shortcuts
        )
    }
}

object ClashProxyParser {
    fun parseInput(rawText: String, poolName: String = "Pool Impor"): List<ProxyNodeEntity> {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return emptyList()

        // Try Base64 decoding if no scheme or YAML markers detected
        val decoded = if (!trimmed.contains("://") && !trimmed.contains("server:")) {
            runCatching {
                String(Base64.decode(trimmed, Base64.DEFAULT), Charsets.UTF_8)
            }.getOrDefault(trimmed)
        } else trimmed

        val results = mutableListOf<ProxyNodeEntity>()
        val lines = decoded.lines().map { it.trim() }.filter { it.isNotBlank() }

        // Parse URI lines (vmess://, vless://, ss://, trojan://, hy2://, tuic://)
        for (line in lines) {
            when {
                line.startsWith("vmess://") -> parseVmess(line, poolName)?.let(results::add)
                line.startsWith("vless://") -> parseGenericUri(line, ProxyProtocol.VLESS, poolName)?.let(results::add)
                line.startsWith("ss://") -> parseGenericUri(line, ProxyProtocol.SHADOWSOCKS, poolName)?.let(results::add)
                line.startsWith("trojan://") -> parseGenericUri(line, ProxyProtocol.TROJAN, poolName)?.let(results::add)
                line.startsWith("hy2://") || line.startsWith("hysteria2://") ->
                    parseGenericUri(line, ProxyProtocol.HYSTERIA2, poolName)?.let(results::add)
                line.startsWith("tuic://") -> parseGenericUri(line, ProxyProtocol.TUIC, poolName)?.let(results::add)
            }
        }

        // Parse simple Clash YAML blocks if URI list was empty
        if (results.isEmpty() && decoded.contains("server:")) {
            results += parseClashYaml(decoded, poolName)
        }
        return results
    }

    private fun parseVmess(uri: String, poolName: String): ProxyNodeEntity? {
        val b64 = uri.removePrefix("vmess://").trim()
        val jsonStr = runCatching {
            String(Base64.decode(b64, Base64.DEFAULT), Charsets.UTF_8)
        }.getOrNull() ?: return null
        return runCatching {
            val obj = JSONObject(jsonStr)
            val host = obj.getString("add")
            val port = obj.optInt("port", 443)
            val ps = obj.optString("ps", "VMess-$host")
            ProxyNodeEntity(
                name = ps.ifBlank { "VMess-$host" },
                poolName = poolName,
                protocol = ProxyProtocol.VMESS,
                host = host,
                port = port,
                credentialsOrUri = uri
            )
        }.getOrNull()
    }

    private fun parseGenericUri(uriStr: String, protocol: ProxyProtocol, poolName: String): ProxyNodeEntity? {
        return runCatching {
            val uri = URI(uriStr)
            val host = uri.host ?: return null
            val port = if (uri.port > 0) uri.port else 443
            val label = uri.fragment?.takeIf { it.isNotBlank() } ?: "${protocol.label}-$host"
            ProxyNodeEntity(
                name = label,
                poolName = poolName,
                protocol = protocol,
                host = host,
                port = port,
                credentialsOrUri = uriStr
            )
        }.getOrNull()
    }

    private fun parseClashYaml(yaml: String, poolName: String): List<ProxyNodeEntity> {
        val list = mutableListOf<ProxyNodeEntity>()
        val chunks = yaml.split(Regex("(?m)^\\s*-\\s+"))
        for (chunk in chunks) {
            val name = Regex("name:\\s*[\"']?([^\\n\"']+)[\"']?").find(chunk)?.groupValues?.get(1)?.trim()
            val type = Regex("type:\\s*(\\w+)").find(chunk)?.groupValues?.get(1)?.trim()?.lowercase()
            val server = Regex("server:\\s*([^\\s\\n]+)").find(chunk)?.groupValues?.get(1)?.trim()
            val port = Regex("port:\\s*(\\d+)").find(chunk)?.groupValues?.get(1)?.toIntOrNull()
            if (server != null && port != null) {
                val protocol = when (type) {
                    "vmess" -> ProxyProtocol.VMESS
                    "vless" -> ProxyProtocol.VLESS
                    "ss", "shadowsocks" -> ProxyProtocol.SHADOWSOCKS
                    "trojan" -> ProxyProtocol.TROJAN
                    "hysteria2", "hy2" -> ProxyProtocol.HYSTERIA2
                    "tuic" -> ProxyProtocol.TUIC
                    else -> ProxyProtocol.VLESS
                }
                list += ProxyNodeEntity(
                    name = name ?: "${protocol.label}-$server",
                    poolName = poolName,
                    protocol = protocol,
                    host = server,
                    port = port,
                    credentialsOrUri = chunk.trim()
                )
            }
        }
        return list
    }
}

object QrCodeGenerator {
    fun generateBitmap(content: String, sizePx: Int = 512): Bitmap? {
        if (content.isBlank()) return null
        return runCatching {
            val hints = mapOf(EncodeHintType.MARGIN to 1)
            val bitMatrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val width = bitMatrix.width
            val height = bitMatrix.height
            val pixels = IntArray(width * height)
            for (y in 0 until height) {
                val offset = y * width
                for (x in 0 until width) {
                    pixels[offset + x] = if (bitMatrix[x, y]) Color.BLACK else Color.WHITE
                }
            }
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, width, 0, 0, width, height)
            }
        }.getOrNull()
    }
}
