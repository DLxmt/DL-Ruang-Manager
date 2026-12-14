package com.example.data.network

import android.content.Context
import com.example.data.local.AiAccountEntity

/**
 * Padanan session_manager.rs DL Akun Manager untuk DL Ruang Manager.
 *
 * Arsitektur grup Multi-AI yang diterapkan dari proyek DL Akun:
 * - Group Orchestrator  -> mode Paralel/Tinjauan/Relai/Komandan di ViewModel
 * - SessionManager      -> file ini: satu sesi protokol per akun Muse,
 *                          antre per akun, cookie dipilih yang lolos auth check
 * - Storage             -> Room (anggota, konteks, konfigurasi grup)
 * - Providers           -> AiRepository: routing API / protokol Muse / simulasi
 * - browser_bridge.rs   -> tab Browser hanya untuk login, bukan mesin grup
 */
object MuseSessionManager {

    suspend fun sendToAccount(
        context: Context,
        account: AiAccountEntity,
        prompt: String
    ): BridgeResult = MuseProtocolBridge.sendPrompt(context, account, prompt)
}
