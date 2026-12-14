package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.crypto.AesGcmCrypto
import com.example.data.crypto.BackupSerializer
import com.example.data.crypto.ClashProxyParser
import com.example.data.crypto.DlamBackupBundle
import com.example.data.local.AiAccountEntity
import com.example.data.local.NotebookEntryEntity
import com.example.data.model.AuthMethod
import com.example.data.model.NoteCategory
import com.example.data.model.ProxyProtocol
import com.example.data.model.ServiceProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("DL Ruang Manager", appName)
    }

    @Test
    fun `aes 256 gcm dlam backup round trip and wrong password rejection`() {
        val bundle = DlamBackupBundle(
            accounts = listOf(
                AiAccountEntity(
                    id = "acc-1",
                    name = "OpenAI Workspace",
                    provider = ServiceProvider.OPENAI_API,
                    authMethod = AuthMethod.API_KEY,
                    endpointOrUrl = "https://api.openai.com/v1",
                    modelName = "gpt-4o-mini",
                    customIconUri = "/data/user/0/com.example/files/account_avatars/custom.jpg"
                )
            ),
            notes = listOf(
                NotebookEntryEntity(
                    id = "note-1",
                    title = "Ringkasan",
                    category = NoteCategory.PROJECT_INFO,
                    contentMarkdown = "# Halo\n**Catatan**",
                    allowAiReadWrite = true
                )
            )
        )
        val json = BackupSerializer.toJson(bundle)
        val encrypted = AesGcmCrypto.encrypt(json, "rahasia-kuat-123")
        assertTrue(encrypted.contains("DLAM-AES256-GCM"))

        val decryptedJson = AesGcmCrypto.decrypt(encrypted, "rahasia-kuat-123")
        val restored = BackupSerializer.fromJson(decryptedJson)
        assertEquals(1, restored.accounts.size)
        assertEquals("OpenAI Workspace", restored.accounts.first().name)
        assertEquals("/data/user/0/com.example/files/account_avatars/custom.jpg", restored.accounts.first().customIconUri)
        assertEquals(1, restored.notes.size)

        assertThrows(Exception::class.java) {
            AesGcmCrypto.decrypt(encrypted, "kata-sandi-salah")
        }
    }

    @Test
    fun `clash yaml and uri proxy parser extracts protocols`() {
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
}
