package com.example

import com.example.data.crypto.ClashProxyParser
import com.example.data.local.AiAccountEntity
import com.example.data.model.AuthMethod
import com.example.data.model.isGroupApiConnected
import com.example.data.network.ImageIntent
import com.example.data.network.parseModelIds
import com.example.data.model.GroupMode
import com.example.data.model.ProxyProtocol
import com.example.data.model.ServiceProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun `supported providers and group modes match specification`() {
        assertEquals(8, ServiceProvider.entries.size)
        assertEquals(4, GroupMode.entries.size)
        assertEquals(6, ProxyProtocol.entries.size)
    }

    @Test
    fun `only api accounts count as connected in group`() {
        val museWeb = AiAccountEntity(
            name = "Muse DRG",
            provider = ServiceProvider.MUSE,
            authMethod = AuthMethod.SESSION_TOKEN,
            endpointOrUrl = "https://muse.ai",
            cookieData = "session=abc"
        )
        assertFalse(museWeb.isGroupApiConnected())

        val api = AiAccountEntity(
            name = "API Saya",
            provider = ServiceProvider.OPENAI_API,
            authMethod = AuthMethod.API_KEY,
            endpointOrUrl = "https://api.openai.com/v1",
            apiKeyOrToken = "sk-test"
        )
        assertTrue(api.isGroupApiConnected())
        assertFalse(api.copy(apiKeyOrToken = "").isGroupApiConnected())
        assertFalse(null.isGroupApiConnected())
    }

    @Test
    fun `image router detects generation but not prompt or analysis requests`() {
        assertTrue(ImageIntent.isImageRequest("@semua buatkan gambar monkey"))
        assertTrue(ImageIntent.isImageRequest("/gambar kucing oranye vertikal 9:16"))
        assertTrue(ImageIntent.isImageRequest("generate an image of a temple"))
        assertFalse(ImageIntent.isImageRequest("buatkan prompt gambar kucing"))
        assertFalse(ImageIntent.isImageRequest("jelaskan gambar ini"))
        assertFalse(ImageIntent.isImageRequest("halo, apa kabar"))
        assertEquals("1024x1536", ImageIntent.sizeFor("poster vertikal 9:16"))
        assertEquals("1536x1024", ImageIntent.sizeFor("banner horizontal"))
        assertEquals("kucing oranye", ImageIntent.cleanPrompt("/gambar kucing oranye"))
    }

    @Test
    fun `models list parser extracts ids`() {
        val ids = parseModelIds(
            "{\"data\":[{\"id\":\"gpt-4o-mini\"},{\"id\":\"gpt-image-1\"},{\"id\":\"\"}]}"
        )
        assertEquals(listOf("gpt-4o-mini", "gpt-image-1"), ids)
        assertEquals(emptyList<String>(), parseModelIds("bukan json"))
    }

    @Test
    fun `clash yaml and uri proxy parser extracts supported protocols`() {
        val sampleUriInput = """
            vless://uuid-1@1.1.1.1:443#Node-VLESS
            trojan://pass@8.8.8.8:443#Node-Trojan
            hy2://secret@9.9.9.9:8443#Node-Hy2
            tuic://token@4.4.4.4:443#Node-TUIC
        """.trimIndent()
        val parsed = ClashProxyParser.parseInput(sampleUriInput, "Pool Test")
        assertEquals(4, parsed.size)
        assertEquals(ProxyProtocol.VLESS, parsed[0].protocol)
        assertEquals(ProxyProtocol.TROJAN, parsed[1].protocol)
        assertEquals(ProxyProtocol.HYSTERIA2, parsed[2].protocol)
        assertEquals(ProxyProtocol.TUIC, parsed[3].protocol)

        val clashYaml = """
            proxies:
              - {name: "SG-SS", type: ss, server: 10.0.0.1, port: 8388}
        """.trimIndent()
        val yamlParsed = ClashProxyParser.parseInput(clashYaml, "Pool Clash")
        assertEquals(1, yamlParsed.size)
        assertEquals(ProxyProtocol.SHADOWSOCKS, yamlParsed.first().protocol)
        assertEquals(8388, yamlParsed.first().port)
    }

    @Test
    fun `newly created accounts always get distinct ids and isolated session profiles`() {
        val acc1 = com.example.data.local.AiAccountEntity(
            name = "Akun 1",
            provider = ServiceProvider.CHATGPT_DOT,
            authMethod = com.example.data.model.AuthMethod.OAUTH
        )
        val acc2 = com.example.data.local.AiAccountEntity(
            name = "Akun 2",
            provider = ServiceProvider.CHATGPT_DOT,
            authMethod = com.example.data.model.AuthMethod.OAUTH
        )
        org.junit.Assert.assertNotEquals(acc1.id, acc2.id)
        org.junit.Assert.assertNotEquals(acc1.sessionIsolatedProfile, acc2.sessionIsolatedProfile)
    }

    @Test
    fun `dedicated proxy catalog covers all supported protocols`() {
        val presets = com.example.data.network.PresetProxyCatalog.dedicatedPresets
        assertEquals(6, presets.size)
        val coveredProtocols = presets.map { it.protocol }.toSet()
        assertEquals(ProxyProtocol.entries.toSet(), coveredProtocols)
        presets.forEach { preset ->
            val entity = preset.toEntity()
            assertEquals(preset.id, entity.id)
            assertEquals(preset.host, entity.host)
            assertEquals(preset.port, entity.port)
        }
    }

    @Test
    fun `muse usage service parses json and text weekly quota and total tokens`() {
        val jsonSnap = com.example.data.network.MuseUsageService.parseJsonTreeForUsage(
            """{"weekly_used": 42, "weekly_limit": 100, "total_tokens": "12.5k", "total_tokens_limit": 500000}""",
            "API"
        )
        org.junit.Assert.assertNotNull(jsonSnap)
        assertEquals(42, jsonSnap?.weeklyUsed)
        assertEquals(100, jsonSnap?.weeklyLimit)
        assertEquals(12_500L, jsonSnap?.totalTokensUsed)
        assertEquals(500_000L, jsonSnap?.totalTokensLimit)

        val textSnap = com.example.data.network.MuseUsageService.parseTextForUsage(
            "Weekly usage 18/100 • Total tokens 45,200 / 200,000 tokens",
            "DOM"
        )
        org.junit.Assert.assertNotNull(textSnap)
        assertEquals(18, textSnap?.weeklyUsed)
        assertEquals(100, textSnap?.weeklyLimit)
        assertEquals(45_200L, textSnap?.totalTokensUsed)
        assertEquals(200_000L, textSnap?.totalTokensLimit)
    }

    @Test
    fun `auth gate url and session cookie detection identify logged in state`() {
        org.junit.Assert.assertTrue(com.example.data.network.MuseUsageService.isAuthGateUrl("https://muse.ai/login"))
        org.junit.Assert.assertTrue(com.example.data.network.MuseUsageService.isAuthGateUrl("https://auth.openai.com/u/login"))
        org.junit.Assert.assertTrue(com.example.data.network.MuseUsageService.isAuthGateUrl("https://accounts.google.com/o/oauth2/auth"))
        org.junit.Assert.assertFalse(com.example.data.network.MuseUsageService.isAuthGateUrl("https://muse.ai/dashboard"))

        org.junit.Assert.assertTrue(com.example.data.network.MuseUsageService.hasStrongAuthCookie("muse_session=abc12345; theme=dark"))
        org.junit.Assert.assertFalse(com.example.data.network.MuseUsageService.hasStrongAuthCookie("_ga=GA1.2.12345; __Secure-next-auth.csrf-token=xyz987654; theme=dark"))

        org.junit.Assert.assertTrue(com.example.data.network.MuseUsageService.isSameTargetSite("https://muse.ai/workspace", "https://muse.ai"))
        org.junit.Assert.assertFalse(com.example.data.network.MuseUsageService.isSameTargetSite("https://accounts.google.com/signin", "https://muse.ai"))
    }

    @Test
    fun `web download helper resolves clean filenames and blob fetch script`() {
        val pngName = com.example.data.network.WebDownloadHelper.sanitizeFileName("downloadfile.bin", "image/png")
        org.junit.Assert.assertTrue(pngName.endsWith(".png"))

        val dispositionName = com.example.data.network.WebDownloadHelper.resolveSafeFileName(
            url = "blob:https://muse.ai/70c25f0f-13f4-4f01-9450-a5c750b8fcdd",
            contentDisposition = """attachment; filename="muse-art.png"""",
            mimeType = "image/png"
        )
        assertEquals("muse-art.png", dispositionName)

        val script = com.example.data.network.WebDownloadHelper.buildBlobFetchScript(
            blobUrl = "blob:https://muse.ai/70c25f0f-13f4-4f01-9450-a5c750b8fcdd",
            suggestedFileName = dispositionName,
            mimeType = "image/png"
        )
        org.junit.Assert.assertTrue(script.contains("DlRuangDownloader.saveDownloadedFile"))
        org.junit.Assert.assertTrue(script.contains("muse-art.png"))
    }

    @Test
    fun `chat attachment helper resolves photo video and file kinds accurately`() {
        assertEquals(
            com.example.data.network.AttachmentKind.IMAGE,
            com.example.data.network.ChatAttachmentHelper.resolveKind("image/jpeg", "foto.jpg")
        )
        assertEquals(
            com.example.data.network.AttachmentKind.VIDEO,
            com.example.data.network.ChatAttachmentHelper.resolveKind("", "klip_demo.mp4")
        )
        assertEquals(
            com.example.data.network.AttachmentKind.FILE,
            com.example.data.network.ChatAttachmentHelper.resolveKind("application/pdf", "laporan.pdf")
        )
        assertEquals("512 B", com.example.data.network.ChatAttachmentHelper.formatFileSize(512L))
        assertEquals("2.0 KB", com.example.data.network.ChatAttachmentHelper.formatFileSize(2048L))
    }

    @Test
    fun `noise AESGCM nonce is big endian`() {
        val iv = com.example.data.network.MuseProtocolBridge.noiseNonce(1L)
        assertEquals(12, iv.size)
        assertEquals(1, iv[11].toInt())
        assertEquals(0, iv[4].toInt())
    }
}
