package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.crypto.CredentialCrypto
import com.example.data.model.AppThemeMode
import com.example.data.model.BatterySyncMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "dl_ruang_settings")

data class WorkspaceSettings(
    val activeAccountId: String? = null,
    val displayScale: Float = 1.0f, // 0.65f .. 1.50f
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val dynamicColors: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val notificationSoundEnabled: Boolean = true,
    val autoApproveNotebookRead: Boolean = true,
    val autoApproveNotebookWrite: Boolean = false,
    val autoApproveA2aRelay: Boolean = true,
    val autoApproveProxyRotation: Boolean = true,
    val batterySyncMode: BatterySyncMode = BatterySyncMode.WIFI_ONLY,
    val chromeBridgeEnabled: Boolean = false,
    val chromeBridgePort: Int = 9222,
    val chromeBridgeToken: String = "dlrm-cdp-bridge",
    val webDavUrl: String = "",
    val webDavUser: String = "",
    val webDavPassword: String = "",
    val githubGistId: String = "",
    val githubToken: String = "",
    val workerUrl: String = "",
    val workerSecret: String = "",
    val lastSyncTimestamp: Long = 0L
)

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val ACTIVE_ACCOUNT_ID = stringPreferencesKey("active_account_id")
        val DISPLAY_SCALE = floatPreferencesKey("display_scale")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLORS = booleanPreferencesKey("dynamic_colors")
        val NOTIF_ENABLED = booleanPreferencesKey("notif_enabled")
        val NOTIF_SOUND = booleanPreferencesKey("notif_sound")
        val AUTO_NOTE_READ = booleanPreferencesKey("auto_note_read")
        val AUTO_NOTE_WRITE = booleanPreferencesKey("auto_note_write")
        val AUTO_A2A_RELAY = booleanPreferencesKey("auto_a2a_relay")
        val AUTO_PROXY_ROTATE = booleanPreferencesKey("auto_proxy_rotate")
        val BATTERY_SYNC_MODE = stringPreferencesKey("battery_sync_mode")
        val CHROME_BRIDGE_ENABLED = booleanPreferencesKey("chrome_bridge_enabled")
        val CHROME_BRIDGE_PORT = intPreferencesKey("chrome_bridge_port")
        val CHROME_BRIDGE_TOKEN = stringPreferencesKey("chrome_bridge_token")
        val WEBDAV_URL = stringPreferencesKey("webdav_url")
        val WEBDAV_USER = stringPreferencesKey("webdav_user")
        val WEBDAV_PASS = stringPreferencesKey("webdav_pass")
        val GIST_ID = stringPreferencesKey("gist_id")
        val GITHUB_TOKEN = stringPreferencesKey("github_token")
        val WORKER_URL = stringPreferencesKey("worker_url")
        val WORKER_SECRET = stringPreferencesKey("worker_secret")
        val LAST_SYNC = longPreferencesKey("last_sync")
    }

    val settingsFlow: Flow<WorkspaceSettings> = context.dataStore.data.map { prefs ->
        WorkspaceSettings(
            activeAccountId = prefs[Keys.ACTIVE_ACCOUNT_ID],
            displayScale = (prefs[Keys.DISPLAY_SCALE] ?: 1.0f).coerceIn(0.65f, 1.50f),
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { AppThemeMode.valueOf(it) }.getOrNull() }
                ?: AppThemeMode.DARK,
            dynamicColors = prefs[Keys.DYNAMIC_COLORS] ?: false,
            notificationsEnabled = prefs[Keys.NOTIF_ENABLED] ?: true,
            notificationSoundEnabled = prefs[Keys.NOTIF_SOUND] ?: true,
            autoApproveNotebookRead = prefs[Keys.AUTO_NOTE_READ] ?: true,
            autoApproveNotebookWrite = prefs[Keys.AUTO_NOTE_WRITE] ?: false,
            autoApproveA2aRelay = prefs[Keys.AUTO_A2A_RELAY] ?: true,
            autoApproveProxyRotation = prefs[Keys.AUTO_PROXY_ROTATE] ?: true,
            batterySyncMode = prefs[Keys.BATTERY_SYNC_MODE]?.let { runCatching { BatterySyncMode.valueOf(it) }.getOrNull() }
                ?: BatterySyncMode.WIFI_ONLY,
            chromeBridgeEnabled = prefs[Keys.CHROME_BRIDGE_ENABLED] ?: false,
            chromeBridgePort = prefs[Keys.CHROME_BRIDGE_PORT] ?: 9222,
            chromeBridgeToken = CredentialCrypto.decrypt(prefs[Keys.CHROME_BRIDGE_TOKEN] ?: "dlrm-cdp-bridge"),
            webDavUrl = prefs[Keys.WEBDAV_URL] ?: "",
            webDavUser = prefs[Keys.WEBDAV_USER] ?: "",
            webDavPassword = CredentialCrypto.decrypt(prefs[Keys.WEBDAV_PASS] ?: ""),
            githubGistId = prefs[Keys.GIST_ID] ?: "",
            githubToken = CredentialCrypto.decrypt(prefs[Keys.GITHUB_TOKEN] ?: ""),
            workerUrl = prefs[Keys.WORKER_URL] ?: "",
            workerSecret = CredentialCrypto.decrypt(prefs[Keys.WORKER_SECRET] ?: ""),
            lastSyncTimestamp = prefs[Keys.LAST_SYNC] ?: 0L
        )
    }

    suspend fun setActiveAccountId(accountId: String?) {
        context.dataStore.edit { prefs ->
            if (accountId == null) prefs.remove(Keys.ACTIVE_ACCOUNT_ID)
            else prefs[Keys.ACTIVE_ACCOUNT_ID] = accountId
        }
    }

    suspend fun updateSettings(transform: (WorkspaceSettings) -> WorkspaceSettings) {
        context.dataStore.edit { prefs ->
            val current = WorkspaceSettings(
                activeAccountId = prefs[Keys.ACTIVE_ACCOUNT_ID],
                displayScale = (prefs[Keys.DISPLAY_SCALE] ?: 1.0f).coerceIn(0.65f, 1.50f),
                themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { AppThemeMode.valueOf(it) }.getOrNull() }
                    ?: AppThemeMode.DARK,
                dynamicColors = prefs[Keys.DYNAMIC_COLORS] ?: false,
                notificationsEnabled = prefs[Keys.NOTIF_ENABLED] ?: true,
                notificationSoundEnabled = prefs[Keys.NOTIF_SOUND] ?: true,
                autoApproveNotebookRead = prefs[Keys.AUTO_NOTE_READ] ?: true,
                autoApproveNotebookWrite = prefs[Keys.AUTO_NOTE_WRITE] ?: false,
                autoApproveA2aRelay = prefs[Keys.AUTO_A2A_RELAY] ?: true,
                autoApproveProxyRotation = prefs[Keys.AUTO_PROXY_ROTATE] ?: true,
                batterySyncMode = prefs[Keys.BATTERY_SYNC_MODE]?.let { runCatching { BatterySyncMode.valueOf(it) }.getOrNull() }
                    ?: BatterySyncMode.WIFI_ONLY,
                chromeBridgeEnabled = prefs[Keys.CHROME_BRIDGE_ENABLED] ?: false,
                chromeBridgePort = prefs[Keys.CHROME_BRIDGE_PORT] ?: 9222,
                chromeBridgeToken = CredentialCrypto.decrypt(prefs[Keys.CHROME_BRIDGE_TOKEN] ?: "dlrm-cdp-bridge"),
                webDavUrl = prefs[Keys.WEBDAV_URL] ?: "",
                webDavUser = prefs[Keys.WEBDAV_USER] ?: "",
                webDavPassword = CredentialCrypto.decrypt(prefs[Keys.WEBDAV_PASS] ?: ""),
                githubGistId = prefs[Keys.GIST_ID] ?: "",
                githubToken = CredentialCrypto.decrypt(prefs[Keys.GITHUB_TOKEN] ?: ""),
                workerUrl = prefs[Keys.WORKER_URL] ?: "",
                workerSecret = CredentialCrypto.decrypt(prefs[Keys.WORKER_SECRET] ?: ""),
                lastSyncTimestamp = prefs[Keys.LAST_SYNC] ?: 0L
            )
            val next = transform(current)
            if (next.activeAccountId == null) prefs.remove(Keys.ACTIVE_ACCOUNT_ID)
            else prefs[Keys.ACTIVE_ACCOUNT_ID] = next.activeAccountId
            prefs[Keys.DISPLAY_SCALE] = next.displayScale.coerceIn(0.65f, 1.50f)
            prefs[Keys.THEME_MODE] = next.themeMode.name
            prefs[Keys.DYNAMIC_COLORS] = next.dynamicColors
            prefs[Keys.NOTIF_ENABLED] = next.notificationsEnabled
            prefs[Keys.NOTIF_SOUND] = next.notificationSoundEnabled
            prefs[Keys.AUTO_NOTE_READ] = next.autoApproveNotebookRead
            prefs[Keys.AUTO_NOTE_WRITE] = next.autoApproveNotebookWrite
            prefs[Keys.AUTO_A2A_RELAY] = next.autoApproveA2aRelay
            prefs[Keys.AUTO_PROXY_ROTATE] = next.autoApproveProxyRotation
            prefs[Keys.BATTERY_SYNC_MODE] = next.batterySyncMode.name
            prefs[Keys.CHROME_BRIDGE_ENABLED] = next.chromeBridgeEnabled
            prefs[Keys.CHROME_BRIDGE_PORT] = next.chromeBridgePort
            prefs[Keys.CHROME_BRIDGE_TOKEN] = CredentialCrypto.encrypt(next.chromeBridgeToken)
            prefs[Keys.WEBDAV_URL] = next.webDavUrl
            prefs[Keys.WEBDAV_USER] = next.webDavUser
            prefs[Keys.WEBDAV_PASS] = CredentialCrypto.encrypt(next.webDavPassword)
            prefs[Keys.GIST_ID] = next.githubGistId
            prefs[Keys.GITHUB_TOKEN] = CredentialCrypto.encrypt(next.githubToken)
            prefs[Keys.WORKER_URL] = next.workerUrl
            prefs[Keys.WORKER_SECRET] = CredentialCrypto.encrypt(next.workerSecret)
            prefs[Keys.LAST_SYNC] = next.lastSyncTimestamp
        }
    }
}
