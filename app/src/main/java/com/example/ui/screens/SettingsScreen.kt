package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DisplaySettings
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.PromptShortcutEntity
import com.example.data.local.WorkspaceSettings
import com.example.data.model.AppThemeMode
import com.example.data.network.NetworkDiagnosticReport
import com.example.ui.theme.EmeraldHealthy
import com.example.ui.theme.RoseAlert
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: WorkspaceSettings,
    shortcuts: List<PromptShortcutEntity>,
    diagnosticReport: NetworkDiagnosticReport?,
    updateCheckStatus: String?,
    onBack: () -> Unit,
    onUpdateSettings: ((WorkspaceSettings) -> WorkspaceSettings) -> Unit,
    onSaveShortcut: (PromptShortcutEntity) -> Unit,
    onDeleteShortcut: (String) -> Unit,
    onRunDiagnostics: () -> Unit,
    onCheckUpdates: () -> Unit,
    onShowStatus: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var showAddShortcutDialog by remember { mutableStateOf(false) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onUpdateSettings { it.copy(notificationsEnabled = granted) }
        if (!granted) {
            onShowStatus("Izin notifikasi ditolak sistem. Anda dapat mengaktifkannya di Pengaturan Android.")
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text("Pengaturan & Diagnostik") },
                windowInsets = WindowInsets(0, 0, 0, 0),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // A. Notifikasi
            item {
                SettingsSectionCard(icon = Icons.Filled.Notifications, title = "Notifikasi") {
                    SettingSwitchRow(
                        title = "Notifikasi Balasan AI",
                        subtitle = "Beri tahu saat agen AI selesai memproses di grup.",
                        checked = settings.notificationsEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onUpdateSettings { it.copy(notificationsEnabled = enabled) }
                            }
                        }
                    )
                    SettingSwitchRow(
                        title = "Suara Notifikasi",
                        subtitle = "Putar nada notifikasi saat balasan grup tiba.",
                        checked = settings.notificationSoundEnabled,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(notificationSoundEnabled = v) } }
                    )
                }
            }

            // B. Persetujuan Otomatis
            item {
                SettingsSectionCard(icon = Icons.Filled.AutoFixHigh, title = "Persetujuan Otomatis") {
                    SettingSwitchRow(
                        title = "Baca Konteks Global Notebook",
                        subtitle = "Izinkan grup Multi-AI membaca catatan berizin secara otomatis.",
                        checked = settings.autoApproveNotebookRead,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(autoApproveNotebookRead = v) } }
                    )
                    SettingSwitchRow(
                        title = "Tulis Hasil ke Notebook",
                        subtitle = "Izinkan agen menyimpan ringkasan secara otomatis.",
                        checked = settings.autoApproveNotebookWrite,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(autoApproveNotebookWrite = v) } }
                    )
                    SettingSwitchRow(
                        title = "Relai A2A Tanpa Konfirmasi",
                        subtitle = "Teruskan hasil antar-agen secara otomatis di mode Relai A2A.",
                        checked = settings.autoApproveA2aRelay,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(autoApproveA2aRelay = v) } }
                    )
                    SettingSwitchRow(
                        title = "Rotasi Proxy Otomatis Saat Gagal",
                        subtitle = "Pindahkan koneksi ke node pool sehat berikutnya jika latensi gagal.",
                        checked = settings.autoApproveProxyRotation,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(autoApproveProxyRotation = v) } }
                    )
                }
            }

            // C. Pengaturan Tampilan (65% - 150%)
            item {
                SettingsSectionCard(icon = Icons.Filled.DisplaySettings, title = "Pengaturan Tampilan (65%–150%)") {
                    val percent = (settings.displayScale * 100).roundToInt()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Skala Tampilan Aplikasi", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "$percent%",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = settings.displayScale,
                        onValueChange = { scale ->
                            onUpdateSettings { it.copy(displayScale = scale.coerceIn(0.65f, 1.50f)) }
                        },
                        valueRange = 0.65f..1.50f,
                        modifier = Modifier.testTag("display_scale_slider")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("65%", style = MaterialTheme.typography.labelSmall)
                        TextButton(onClick = { onUpdateSettings { it.copy(displayScale = 1.0f) } }) {
                            Text("Reset 100%")
                        }
                        Text("150%", style = MaterialTheme.typography.labelSmall)
                    }

                    Text("Tema Warna", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { onUpdateSettings { it.copy(themeMode = mode) } },
                                label = { Text(mode.label) }
                            )
                        }
                    }
                    SettingSwitchRow(
                        title = "Warna Dinamis Android (Material You)",
                        subtitle = "Gunakan palet warna wallpaper perangkat (Android 12+).",
                        checked = settings.dynamicColors,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(dynamicColors = v) } }
                    )
                }
            }

            // D & E. Pintasan Keyboard & Pintasan Prompt
            item {
                SettingsSectionCard(icon = Icons.Filled.Keyboard, title = "Pintasan Keyboard & Prompt") {
                    Text(
                        text = "• Ctrl/⌘ + 1–9 : Pindah cepat antar-akun AI\n• Mode Tray Desktop : Tetap siaga di System Tray pada versi desktop",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Template Pintasan Prompt (${shortcuts.size})", style = MaterialTheme.typography.titleSmall)
                        FilledTonalButton(onClick = { showAddShortcutDialog = true }) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Tambah")
                        }
                    }
                    shortcuts.forEach { sc ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${sc.commandTrigger} — ${sc.title}", style = MaterialTheme.typography.labelLarge)
                                    Text(sc.promptBody, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                                }
                                IconButton(onClick = { onDeleteShortcut(sc.id) }) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Hapus template")
                                }
                            }
                        }
                    }
                }
            }

            // Chrome Companion Extension (browser-extension/)
            item {
                SettingsSectionCard(icon = Icons.Filled.Extension, title = "Ekstensi Pendamping Chrome (CDP Bridge)") {
                    Text(
                        text = "Menghubungkan DL Ruang Manager dengan ekstensi Chrome di folder browser-extension/ melalui jembatan komunikasi lokal & kontrol CDP.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SettingSwitchRow(
                        title = "Aktifkan Jembatan Komunikasi Lokal",
                        subtitle = "Port CDP lokal ${settings.chromeBridgePort}",
                        checked = settings.chromeBridgeEnabled,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(chromeBridgeEnabled = v) } }
                    )
                    OutlinedTextField(
                        value = settings.chromeBridgePort.toString(),
                        onValueChange = { v ->
                            val port = v.filter { it.isDigit() }.toIntOrNull()?.coerceIn(1024, 65535) ?: 9222
                            onUpdateSettings { it.copy(chromeBridgePort = port) }
                        },
                        label = { Text("Port CDP Lokal") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = {
                            val configJson = """
                                {
                                  "extensionFolder": "browser-extension/",
                                  "cdpPort": ${settings.chromeBridgePort},
                                  "bridgeToken": "${settings.chromeBridgeToken}",
                                  "bridgeEnabled": ${settings.chromeBridgeEnabled}
                                }
                            """.trimIndent()
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("DL Ruang CDP Config", configJson))
                            onShowStatus("Konfigurasi jembatan browser-extension/ disalin ke papan klip.")
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Salin Konfigurasi browser-extension/")
                    }
                }
            }

            // F. Jaringan & Diagnostik
            item {
                SettingsSectionCard(icon = Icons.Filled.NetworkCheck, title = "Jaringan & Diagnostik") {
                    Button(
                        onClick = onRunDiagnostics,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("run_diagnostics_btn")
                    ) {
                        Icon(Icons.Filled.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Jalankan Pemeriksaan Jaringan")
                    }
                    if (diagnosticReport != null) {
                        Surface(
                            color = (if (diagnosticReport.isConnected && diagnosticReport.tlsReachable) EmeraldHealthy else RoseAlert)
                                .copy(alpha = 0.14f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(diagnosticReport.summary, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "Transpor: ${diagnosticReport.transportType} • DNS: ${diagnosticReport.dnsLatencyMs}ms • IP Lokal: ${diagnosticReport.localIp}",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }
            }

            // H. Pemeriksaan Pembaruan & Keamanan
            item {
                SettingsSectionCard(icon = Icons.Filled.SystemUpdate, title = "Pembaruan & Keamanan") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_dl_ruang_logo),
                                contentDescription = "Logo DL Ruang Manager",
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                            Column {
                                Text("DL Ruang Manager v2.4.0", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Arsitektur Multi-Agent & WebView Internal • Komunitas AI dihapus",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        FilledTonalButton(
                            onClick = onCheckUpdates,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier.testTag("check_version_btn")
                        ) {
                            Text(
                                text = "Cek Versi",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Visible
                            )
                        }
                    }
                    if (!updateCheckStatus.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = EmeraldHealthy, modifier = Modifier.size(16.dp))
                            Text(updateCheckStatus, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            // Section 13: Keamanan dan Hal yang Perlu Diperhatikan
            item {
                SettingsSectionCard(icon = Icons.Filled.Security, title = "Keamanan & Catatan Penting") {
                    Text(
                        text = """
                        1. Keamanan Akun: Isolasi sesi tidak menjamin akun bebas pembatasan atau pemblokiran layanan AI.
                        2. Cookie & Sesi: Token, cookie, dan file cadangan .dlam bersifat rahasia—jangan dibagikan sembarangan.
                        3. Privasi Proxy: Penyedia proxy dapat melihat metadata koneksi Anda.
                        4. Perbedaan Integrasi: Web, API, CLI, dan protokol native memiliki kemampuan berbeda.
                        5. Sinkronisasi Data: Data tersimpan lokal dan baru disinkronkan setelah metode cloud/LAN dikonfigurasi.
                        """.trimIndent(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Section 14: Tentang Aplikasi & Pengembang
            item {
                SettingsSectionCard(icon = Icons.Filled.Info, title = "Tentang Aplikasi") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_dl_ruang_logo),
                            contentDescription = "Logo DL Ruang Manager",
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "DL Ruang Manager",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "Pengembang DLxml project",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = "DL Ruang Manager adalah ruang kerja terpadu untuk mengelola berbagai akun layanan AI dalam satu aplikasi dengan ID dan profil sesi WebView yang terisolasi otomatis per akun, pemantauan batas pemakaian mingguan & total token (seperti muse.ai), grup Multi-Agent (Paralel, Tinjauan, Relai A2A), Proxy Pool siap pakai, Global Notebook, serta cadangan terenkripsi AES-256-GCM (.dlam, LAN QR, WebDAV, GitHub Gist, dan Cloudflare Worker).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showAddShortcutDialog) {
        var title by remember { mutableStateOf("") }
        var trigger by remember { mutableStateOf("/") }
        var body by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddShortcutDialog = false },
            title = { Text("Tambah Pintasan Prompt") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Nama Template") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = trigger,
                        onValueChange = { trigger = it },
                        label = { Text("Pemicu (mis. /ringkas)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text("Isi Prompt") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val cleanTrigger = trigger.trim().let { if (it.startsWith("/")) it else "/$it" }
                    onSaveShortcut(
                        PromptShortcutEntity(
                            title = title.trim().ifBlank { "Template Baru" },
                            commandTrigger = cleanTrigger.ifBlank { "/prompt" },
                            promptBody = body.trim()
                        )
                    )
                    showAddShortcutDialog = false
                }) {
                    Text("Simpan")
                }
            },
            dismissButton = { TextButton(onClick = { showAddShortcutDialog = false }) { Text("Batal") } }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    icon: ImageVector,
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            content()
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
