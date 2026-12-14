package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.local.AiAccountEntity
import com.example.data.local.ProxyNodeEntity
import com.example.data.local.WorkspaceSettings
import com.example.data.model.BatterySyncMode
import com.example.data.model.ProxyProtocol
import com.example.data.model.SyncMethod
import com.example.data.network.DedicatedProxyPreset
import com.example.data.network.PresetProxyCatalog
import com.example.ui.components.EmptyWorkspaceCard
import com.example.ui.components.InlineDropdownSelector
import com.example.ui.components.NoticeBanner
import com.example.ui.components.QrCodePreviewCard
import com.example.ui.components.SelectorOption
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.EmeraldHealthy
import com.example.ui.theme.RoseAlert
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
fun NetworkSyncScreen(
    proxies: List<ProxyNodeEntity>,
    activeAccount: AiAccountEntity?,
    testingProxyIds: Set<String>,
    settings: WorkspaceSettings,
    isSyncing: Boolean,
    lanQrBitmap: Bitmap?,
    lanPayloadPreview: String?,
    onSaveProxy: (ProxyNodeEntity) -> Unit,
    onDeleteProxy: (String) -> Unit,
    onImportClash: (String, String) -> Unit,
    onTestProxy: (ProxyNodeEntity) -> Unit,
    onTestAllProxies: () -> Unit,
    onToggleGlobalRelay: (ProxyNodeEntity) -> Unit,
    onUseDedicatedPreset: (DedicatedProxyPreset, Boolean) -> Unit,
    onAddAllDedicatedPresets: () -> Unit,
    onBindProxyToActiveAccount: (ProxyNodeEntity) -> Unit,
    onUpdateSettings: ((WorkspaceSettings) -> WorkspaceSettings) -> Unit,
    onBuildDlam: suspend (String) -> Result<String>,
    onImportDlamText: (String, String, Boolean, Boolean, Boolean, Boolean) -> Unit,
    onGenerateLanQr: (String) -> Unit,
    onSyncWebDav: (String, Boolean) -> Unit,
    onSyncGist: (String, Boolean) -> Unit,
    onSyncWorker: (String, Boolean) -> Unit,
    onShowStatus: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Proxy Pool, 1 = Encrypted Sync

    Column(modifier = modifier.fillMaxSize()) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                SegmentedButton(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    modifier = Modifier.testTag("tab_proxy_pool")
                ) {
                    Text(
                        text = "Proxy Pool",
                        maxLines = 1,
                        softWrap = false
                    )
                }
                SegmentedButton(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    modifier = Modifier.testTag("tab_encrypted_sync")
                ) {
                    Text(
                        text = "Sync AES-256",
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        if (selectedTab == 0) {
            ProxyPoolContent(
                proxies = proxies,
                activeAccount = activeAccount,
                testingProxyIds = testingProxyIds,
                onSaveProxy = onSaveProxy,
                onDeleteProxy = onDeleteProxy,
                onImportClash = onImportClash,
                onTestProxy = onTestProxy,
                onTestAllProxies = onTestAllProxies,
                onToggleGlobalRelay = onToggleGlobalRelay,
                onUseDedicatedPreset = onUseDedicatedPreset,
                onAddAllDedicatedPresets = onAddAllDedicatedPresets,
                onBindProxyToActiveAccount = onBindProxyToActiveAccount
            )
        } else {
            EncryptedSyncContent(
                settings = settings,
                isSyncing = isSyncing,
                lanQrBitmap = lanQrBitmap,
                lanPayloadPreview = lanPayloadPreview,
                onUpdateSettings = onUpdateSettings,
                onBuildDlam = onBuildDlam,
                onImportDlamText = onImportDlamText,
                onGenerateLanQr = onGenerateLanQr,
                onSyncWebDav = onSyncWebDav,
                onSyncGist = onSyncGist,
                onSyncWorker = onSyncWorker,
                onShowStatus = onShowStatus
            )
        }
    }
}

@Composable
private fun ProxyPoolContent(
    proxies: List<ProxyNodeEntity>,
    activeAccount: AiAccountEntity?,
    testingProxyIds: Set<String>,
    onSaveProxy: (ProxyNodeEntity) -> Unit,
    onDeleteProxy: (String) -> Unit,
    onImportClash: (String, String) -> Unit,
    onTestProxy: (ProxyNodeEntity) -> Unit,
    onTestAllProxies: () -> Unit,
    onToggleGlobalRelay: (ProxyNodeEntity) -> Unit,
    onUseDedicatedPreset: (DedicatedProxyPreset, Boolean) -> Unit,
    onAddAllDedicatedPresets: () -> Unit,
    onBindProxyToActiveAccount: (ProxyNodeEntity) -> Unit
) {
    var showAddProxyDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            NoticeBanner(
                text = "Penggunaan proxy tidak otomatis menjamin privasi penuh atau bebas pemblokiran layanan. Penyedia proxy dapat mengakses metadata koneksi.",
                icon = Icons.Filled.Security
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { showAddProxyDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("add_proxy_btn")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Tambah Node")
                }
                FilledTonalButton(
                    onClick = { showImportDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("import_clash_btn")
                ) {
                    Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Clash/Base64")
                }
                OutlinedButton(
                    onClick = onTestAllProxies,
                    enabled = proxies.isNotEmpty(),
                    modifier = Modifier.testTag("test_all_proxies_btn")
                ) {
                    Icon(Icons.Filled.NetworkCheck, contentDescription = "Uji semua", modifier = Modifier.size(18.dp))
                }
            }
        }

        // Supported Protocols Pill strip
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(ProxyProtocol.entries) { protocol ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = protocol.label,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // Daftar Proxy Khusus Siap Pilih & Pakai
        item {
            DedicatedProxyPresetsCard(
                existingProxies = proxies,
                activeAccount = activeAccount,
                testingProxyIds = testingProxyIds,
                onUsePreset = onUseDedicatedPreset,
                onAddAll = onAddAllDedicatedPresets
            )
        }

        if (proxies.isEmpty()) {
            item {
                EmptyWorkspaceCard(
                    icon = Icons.Filled.Hub,
                    title = "Proxy Pool Kosong",
                    subtitle = "Pilih salah satu proxy khusus di atas untuk langsung pakai, atau tambah node manual / impor Clash/Base64."
                )
            }
        } else {
            items(proxies, key = { it.id }) { proxy ->
                val isTesting = proxy.id in testingProxyIds
                val exitNode = proxies.firstOrNull { it.id == proxy.twoHopExitProxyId }
                val isBoundToActive = activeAccount?.proxyId == proxy.id
                ProxyNodeCard(
                    proxy = proxy,
                    exitNodeName = exitNode?.name,
                    activeAccountName = activeAccount?.name,
                    isBoundToActive = isBoundToActive,
                    isTesting = isTesting,
                    onTest = { onTestProxy(proxy) },
                    onToggleGlobalRelay = { onToggleGlobalRelay(proxy) },
                    onBindToActiveAccount = { onBindProxyToActiveAccount(proxy) },
                    onToggleAutoRotate = {
                        onSaveProxy(proxy.copy(autoRotateEnabled = !proxy.autoRotateEnabled))
                    },
                    onDelete = { onDeleteProxy(proxy.id) }
                )
            }
        }
    }

    if (showAddProxyDialog) {
        AddProxyDialog(
            existingProxies = proxies,
            onDismiss = { showAddProxyDialog = false },
            onConfirm = { node ->
                onSaveProxy(node)
                showAddProxyDialog = false
            }
        )
    }

    if (showImportDialog) {
        ImportClashDialog(
            onDismiss = { showImportDialog = false },
            onImport = { raw, poolName ->
                onImportClash(raw, poolName)
                showImportDialog = false
            }
        )
    }
}

@Composable
private fun DedicatedProxyPresetsCard(
    existingProxies: List<ProxyNodeEntity>,
    activeAccount: AiAccountEntity?,
    testingProxyIds: Set<String>,
    onUsePreset: (DedicatedProxyPreset, Boolean) -> Unit,
    onAddAll: () -> Unit
) {
    val savedMap = remember(existingProxies) { existingProxies.associateBy { it.id } }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Daftar Proxy Khusus Siap Pakai",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (activeAccount != null) {
                            "Pilih untuk langsung mengaktifkan & memasang ke ${activeAccount.name}."
                        } else {
                            "Pilih proxy siap pakai untuk langsung diuji & diaktifkan."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = onAddAll,
                    modifier = Modifier.testTag("add_all_preset_proxies_btn")
                ) {
                    Text("Tambah Semua")
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(PresetProxyCatalog.dedicatedPresets, key = { it.id }) { preset ->
                    val saved = savedMap[preset.id]
                    val isTesting = preset.id in testingProxyIds
                    val isInUse = saved?.isGlobalRelay == true || activeAccount?.proxyId == preset.id
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            width = if (isInUse) 1.5.dp else 1.dp,
                            color = if (isInUse) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                        ),
                        modifier = Modifier.width(226.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = preset.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = preset.protocol.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${preset.regionLabel} • ${preset.host}:${preset.port}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = preset.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = when {
                                        isTesting -> "Menguji..."
                                        saved != null && saved.latencyMs > 0 -> "${saved.latencyMs} ms"
                                        saved != null -> "Tersimpan"
                                        else -> "Siap dipilih"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (saved != null && saved.latencyMs in 1..250) EmeraldHealthy else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FilledTonalButton(
                                    onClick = { onUsePreset(preset, activeAccount != null) },
                                    enabled = !isTesting,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("use_preset_${preset.id}")
                                ) {
                                    Text(if (isInUse) "Dipakai" else "Pakai")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProxyNodeCard(
    proxy: ProxyNodeEntity,
    exitNodeName: String?,
    activeAccountName: String?,
    isBoundToActive: Boolean,
    isTesting: Boolean,
    onTest: () -> Unit,
    onToggleGlobalRelay: () -> Unit,
    onBindToActiveAccount: () -> Unit,
    onToggleAutoRotate: () -> Unit,
    onDelete: () -> Unit
) {
    val latencyText = when {
        isTesting -> "Menguji..."
        proxy.latencyMs > 0 -> "${proxy.latencyMs} ms"
        proxy.latencyMs == -2 -> "Gagal"
        else -> "Belum diuji"
    }
    val latencyColor = when {
        proxy.latencyMs in 1..250 -> EmeraldHealthy
        proxy.latencyMs > 250 -> AmberWarn
        proxy.latencyMs == -2 -> RoseAlert
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (proxy.isGlobalRelay) 1.5.dp else 1.dp,
            color = if (proxy.isGlobalRelay) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(proxy.name, style = MaterialTheme.typography.titleMedium)
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = proxy.protocol.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "${proxy.host}:${proxy.port} • ${proxy.poolName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    color = latencyColor.copy(alpha = 0.15f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = latencyText,
                        style = MaterialTheme.typography.labelSmall,
                        color = latencyColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (proxy.isTwoHopEntry && exitNodeName != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Filled.Route, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                    Text(
                        text = "Transit Dua Lompatan (Two-Hop) -> $exitNodeName",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item {
                        FilterChip(
                            selected = isBoundToActive,
                            onClick = onBindToActiveAccount,
                            label = {
                                Text(
                                    if (isBoundToActive) "Dipakai ${activeAccountName ?: "Akun"}"
                                    else "Pakai di Akun"
                                )
                            }
                        )
                    }
                    item {
                        FilterChip(
                            selected = proxy.isGlobalRelay,
                            onClick = onToggleGlobalRelay,
                            label = { Text("Relai Global") }
                        )
                    }
                    item {
                        FilterChip(
                            selected = proxy.autoRotateEnabled,
                            onClick = onToggleAutoRotate,
                            label = { Text("Rotasi Otomatis") }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onTest, enabled = !isTesting) {
                        if (isTesting) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.NetworkCheck, contentDescription = "Uji latensi proxy")
                        }
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Filled.DeleteOutline,
                            contentDescription = "Hapus proxy",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddProxyDialog(
    existingProxies: List<ProxyNodeEntity>,
    onDismiss: () -> Unit,
    onConfirm: (ProxyNodeEntity) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var poolName by remember { mutableStateOf("Pool Utama") }
    var protocol by remember { mutableStateOf(ProxyProtocol.VLESS) }
    var host by remember { mutableStateOf("") }
    var portText by remember { mutableStateOf("443") }
    var credentials by remember { mutableStateOf("") }
    var isTwoHop by remember { mutableStateOf(false) }
    var exitProxyId by remember { mutableStateOf<String?>(null) }
    var protoExpanded by remember { mutableStateOf(false) }
    var exitExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Node Proxy") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Node") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = poolName,
                    onValueChange = { poolName = it },
                    label = { Text("Nama Proxy Pool") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                InlineDropdownSelector(
                    label = "Protokol",
                    selectedText = "${protocol.label} (${protocol.scheme})",
                    expanded = protoExpanded,
                    onExpandedChange = { protoExpanded = it },
                    options = ProxyProtocol.entries.map { p ->
                        SelectorOption(value = p, title = p.label, subtitle = p.scheme)
                    },
                    selectedValue = protocol,
                    onSelect = { protocol = it }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = host,
                        onValueChange = { host = it },
                        label = { Text("Host / IP") },
                        singleLine = true,
                        modifier = Modifier.weight(2f)
                    )
                    OutlinedTextField(
                        value = portText,
                        onValueChange = { portText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Port") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = credentials,
                    onValueChange = { credentials = it },
                    label = { Text("URI / UUID / Kata Sandi") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (existingProxies.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Transit Dua Lompatan (Two-Hop)", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = isTwoHop, onCheckedChange = { isTwoHop = it })
                    }
                    if (isTwoHop) {
                        val exitLabel = existingProxies.firstOrNull { it.id == exitProxyId }?.name ?: "Pilih Node Keluar"
                        InlineDropdownSelector(
                            label = "Node Keluar (Hop ke-2)",
                            selectedText = exitLabel,
                            expanded = exitExpanded,
                            onExpandedChange = { exitExpanded = it },
                            options = existingProxies.map { node ->
                                SelectorOption(value = node.id, title = node.name, subtitle = "${node.protocol.label} • ${node.host}:${node.port}")
                            },
                            selectedValue = exitProxyId,
                            onSelect = { exitProxyId = it }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val h = host.trim().ifBlank { "127.0.0.1" }
                val p = portText.toIntOrNull()?.coerceIn(1, 65535) ?: 443
                onConfirm(
                    ProxyNodeEntity(
                        name = name.trim().ifBlank { "${protocol.label}-$h" },
                        poolName = poolName.trim().ifBlank { "Pool Utama" },
                        protocol = protocol,
                        host = h,
                        port = p,
                        credentialsOrUri = credentials.trim(),
                        isTwoHopEntry = isTwoHop,
                        twoHopExitProxyId = if (isTwoHop) exitProxyId else null
                    )
                )
            }) {
                Text("Simpan Node")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
private fun ImportClashDialog(
    onDismiss: () -> Unit,
    onImport: (String, String) -> Unit
) {
    var poolName by remember { mutableStateOf("Pool Clash Impor") }
    var rawText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Impor Clash / Base64 / URI") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = poolName,
                    onValueChange = { poolName = it },
                    label = { Text("Nama Pool Tujuan") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = rawText,
                    onValueChange = { rawText = it },
                    label = { Text("Tempel Clash YAML, Base64, atau URI (vmess://, vless://, ss://, trojan://, hy2://, tuic://)") },
                    minLines = 5,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onImport(rawText, poolName) },
                enabled = rawText.isNotBlank()
            ) {
                Text("Impor")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
private fun EncryptedSyncContent(
    settings: WorkspaceSettings,
    isSyncing: Boolean,
    lanQrBitmap: Bitmap?,
    lanPayloadPreview: String?,
    onUpdateSettings: ((WorkspaceSettings) -> WorkspaceSettings) -> Unit,
    onBuildDlam: suspend (String) -> Result<String>,
    onImportDlamText: (String, String, Boolean, Boolean, Boolean, Boolean) -> Unit,
    onGenerateLanQr: (String) -> Unit,
    onSyncWebDav: (String, Boolean) -> Unit,
    onSyncGist: (String, Boolean) -> Unit,
    onSyncWorker: (String, Boolean) -> Unit,
    onShowStatus: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedMethod by remember { mutableStateOf(SyncMethod.DLAM_FILE) }
    var passphrase by remember { mutableStateOf("") }
    var mergeAccounts by remember { mutableStateOf(true) }
    var mergeProxies by remember { mutableStateOf(true) }
    var mergeGroups by remember { mutableStateOf(true) }
    var mergeNotes by remember { mutableStateOf(true) }
    var showImportLanDialog by remember { mutableStateOf(false) }

    val exportDlamLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = onBuildDlam(passphrase)
                res.onSuccess { encrypted ->
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(encrypted.toByteArray(Charsets.UTF_8))
                        }
                    }.onSuccess {
                        onShowStatus("File cadangan .dlam terenkripsi AES-256-GCM berhasil disimpan.")
                    }.onFailure {
                        onShowStatus("Gagal menulis berkas: ${it.localizedMessage}")
                    }
                }.onFailure {
                    onShowStatus(it.localizedMessage ?: "Gagal mengenkripsi cadangan.")
                }
            }
        }
    }

    val importDlamLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.onSuccess { content ->
                if (!content.isNullOrBlank()) {
                    onImportDlamText(content, passphrase, mergeAccounts, mergeProxies, mergeGroups, mergeNotes)
                }
            }.onFailure {
                onShowStatus("Gagal membaca file .dlam: ${it.localizedMessage}")
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            NoticeBanner(
                text = "Cookie, token, dan file cadangan .dlam mengandung informasi sensitif (AES-256-GCM). Jaga kerahasiaan kata sandi dan kredensial sinkronisasi Anda.",
                icon = Icons.Filled.Security
            )
        }

        item {
            OutlinedTextField(
                value = passphrase,
                onValueChange = { passphrase = it },
                label = { Text("Kata Sandi Enkripsi AES-256-GCM") },
                placeholder = { Text("Wajib diisi untuk ekspor/impor & sinkronisasi") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sync_passphrase_input")
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(SyncMethod.entries) { method ->
                    FilterChip(
                        selected = selectedMethod == method,
                        onClick = { selectedMethod = method },
                        label = { Text(method.label) }
                    )
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(selectedMethod.label, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = selectedMethod.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    when (selectedMethod) {
                        SyncMethod.DLAM_FILE -> {
                            Text("Opsi Penggabungan Data Saat Impor:", style = MaterialTheme.typography.labelMedium)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = mergeAccounts, onCheckedChange = { mergeAccounts = it })
                                    Text("Akun & Sesi", style = MaterialTheme.typography.bodySmall)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = mergeProxies, onCheckedChange = { mergeProxies = it })
                                    Text("Proxy Pool", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = mergeGroups, onCheckedChange = { mergeGroups = it })
                                    Text("Grup Multi-AI", style = MaterialTheme.typography.bodySmall)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = mergeNotes, onCheckedChange = { mergeNotes = it })
                                    Text("Global Notebook", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        if (passphrase.isBlank()) onShowStatus("Isi kata sandi enkripsi terlebih dahulu.")
                                        else exportDlamLauncher.launch("dl_ruang_backup.dlam")
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Ekspor .dlam")
                                }
                                FilledTonalButton(
                                    onClick = {
                                        if (passphrase.isBlank()) onShowStatus("Isi kata sandi dekripsi terlebih dahulu.")
                                        else importDlamLauncher.launch(arrayOf("*/*"))
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Impor .dlam")
                                }
                            }
                        }

                        SyncMethod.LAN_QR -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        if (passphrase.isBlank()) onShowStatus("Isi kata sandi enkripsi AES-256-GCM terlebih dahulu.")
                                        else onGenerateLanQr(passphrase)
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Buat QR LAN")
                                }
                                OutlinedButton(
                                    onClick = { showImportLanDialog = true },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Impor Payload LAN")
                                }
                            }
                            if (lanQrBitmap != null) {
                                QrCodePreviewCard(
                                    bitmap = lanQrBitmap,
                                    title = "QR Transfer LAN AES-256-GCM",
                                    caption = "Pindai dari perangkat tujuan pada jaringan LAN yang sama."
                                )
                            }
                        }

                        SyncMethod.WEBDAV -> {
                            OutlinedTextField(
                                value = settings.webDavUrl,
                                onValueChange = { v -> onUpdateSettings { it.copy(webDavUrl = v) } },
                                label = { Text("URL WebDAV") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = settings.webDavUser,
                                onValueChange = { v -> onUpdateSettings { it.copy(webDavUser = v) } },
                                label = { Text("Nama Pengguna") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = settings.webDavPassword,
                                onValueChange = { v -> onUpdateSettings { it.copy(webDavPassword = v) } },
                                label = { Text("Kata Sandi WebDAV") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            SyncActionRow(
                                isSyncing = isSyncing,
                                onUpload = { onSyncWebDav(passphrase, true) },
                                onDownload = { onSyncWebDav(passphrase, false) }
                            )
                        }

                        SyncMethod.GITHUB_GIST -> {
                            OutlinedTextField(
                                value = settings.githubGistId,
                                onValueChange = { v -> onUpdateSettings { it.copy(githubGistId = v) } },
                                label = { Text("GitHub Gist ID (opsional saat unggah baru)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = settings.githubToken,
                                onValueChange = { v -> onUpdateSettings { it.copy(githubToken = v) } },
                                label = { Text("GitHub Personal Access Token (scope gist)") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            SyncActionRow(
                                isSyncing = isSyncing,
                                onUpload = { onSyncGist(passphrase, true) },
                                onDownload = { onSyncGist(passphrase, false) }
                            )
                        }

                        SyncMethod.CLOUDFLARE_WORKER -> {
                            OutlinedTextField(
                                value = settings.workerUrl,
                                onValueChange = { v -> onUpdateSettings { it.copy(workerUrl = v) } },
                                label = { Text("URL Cloudflare Worker") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = settings.workerSecret,
                                onValueChange = { v -> onUpdateSettings { it.copy(workerSecret = v) } },
                                label = { Text("Header Rahasia (X-DL-Secret)") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            SyncActionRow(
                                isSyncing = isSyncing,
                                onUpload = { onSyncWorker(passphrase, true) },
                                onDownload = { onSyncWorker(passphrase, false) }
                            )
                        }
                    }
                }
            }
        }

        // Battery Saver Sync Policy (Perubahan Khusus #8)
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Sync, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Penghematan Baterai Sinkronisasi Latar", style = MaterialTheme.typography.titleSmall)
                    }
                    BatterySyncMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.batterySyncMode == mode,
                            onClick = { onUpdateSettings { it.copy(batterySyncMode = mode) } },
                            label = {
                                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                    Text(mode.label, style = MaterialTheme.typography.labelLarge)
                                    Text(mode.description, style = MaterialTheme.typography.bodySmall)
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }

    if (showImportLanDialog) {
        var rawLan by remember { mutableStateOf(lanPayloadPreview.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showImportLanDialog = false },
            title = { Text("Impor Paket LAN Terenkripsi") },
            text = {
                OutlinedTextField(
                    value = rawLan,
                    onValueChange = { rawLan = it },
                    label = { Text("Tempel JSON/Teks QR LAN (.dlam)") },
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val extracted = runCatching {
                        val obj = JSONObject(rawLan)
                        if (obj.has("payload")) obj.getString("payload") else rawLan
                    }.getOrDefault(rawLan)
                    onImportDlamText(extracted, passphrase, mergeAccounts, mergeProxies, mergeGroups, mergeNotes)
                    showImportLanDialog = false
                }) {
                    Text("Dekripsi & Gabung")
                }
            },
            dismissButton = { TextButton(onClick = { showImportLanDialog = false }) { Text("Batal") } }
        )
    }
}

@Composable
private fun SyncActionRow(
    isSyncing: Boolean,
    onUpload: () -> Unit,
    onDownload: () -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = onUpload,
            enabled = !isSyncing,
            modifier = Modifier.weight(1f)
        ) {
            if (isSyncing) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            } else {
                Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Unggah")
            }
        }
        FilledTonalButton(
            onClick = onDownload,
            enabled = !isSyncing,
            modifier = Modifier.weight(1f)
        ) {
            Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Pulihkan")
        }
    }
}
