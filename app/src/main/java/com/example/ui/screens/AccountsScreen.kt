package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.crypto.QrCodeGenerator
import com.example.data.local.AiAccountEntity
import com.example.data.local.ProxyNodeEntity
import com.example.data.model.AccountStatus
import com.example.data.model.AuthMethod
import com.example.data.model.ServiceProvider
import com.example.data.network.ChatAttachmentHelper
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
import java.io.File
import java.text.NumberFormat
import java.util.Locale

private fun formatTokenCount(tokens: Long): String =
    NumberFormat.getIntegerInstance(Locale("id", "ID")).format(tokens)

@Composable
fun AccountsScreen(
    accounts: List<AiAccountEntity>,
    activeAccount: AiAccountEntity?,
    proxies: List<ProxyNodeEntity>,
    onSelectAccount: (AiAccountEntity) -> Unit,
    onSaveAccount: (AiAccountEntity) -> Unit,
    onDeleteAccount: (String) -> Unit,
    onSyncUsage: (AiAccountEntity) -> Unit,
    onOpenBrowser: (AiAccountEntity) -> Unit,
    onResetSession: (AiAccountEntity) -> Unit,
    onLoadSampleWorkspace: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedProviderFilter by remember { mutableStateOf<ServiceProvider?>(null) }
    var editingAccount by remember { mutableStateOf<AiAccountEntity?>(null) }
    var showAccountDialog by remember { mutableStateOf(false) }

    val displayedAccounts = remember(accounts, selectedProviderFilter, activeAccount?.id) {
        val filtered = if (selectedProviderFilter == null) accounts
        else accounts.filter { it.provider == selectedProviderFilter }
        val activeId = activeAccount?.id
        if (activeId == null) filtered
        else filtered.sortedByDescending { it.id == activeId }
    }

    val proxyMap = remember(proxies) {
        buildMap {
            PresetProxyCatalog.dedicatedPresets.forEach { put(it.id, it.toEntity()) }
            proxies.forEach { put(it.id, it) }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingAccount = null
                    showAccountDialog = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_account_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Tambah Akun AI")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                WorkspaceHeroCard(
                    accountCount = accounts.size,
                    activeAccount = activeAccount,
                    activeProxyCount = proxies.count { it.isReachable },
                    onAddAccount = {
                        editingAccount = null
                        showAccountDialog = true
                    },
                    onOpenActiveBrowser = {
                        activeAccount?.let(onOpenBrowser)
                    }
                )
            }

            item {
                NoticeBanner(
                    text = "Isolasi sesi memisahkan cookie & profil per akun, namun setiap penyedia layanan AI tetap menerapkan kebijakan batas penggunaan masing-masing.",
                    icon = Icons.Filled.Lock
                )
            }

            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FilterChip(
                            selected = selectedProviderFilter == null,
                            onClick = { selectedProviderFilter = null },
                            label = { Text("Semua (${accounts.size})") }
                        )
                    }
                    items(ServiceProvider.entries) { provider ->
                        val count = accounts.count { it.provider == provider }
                        FilterChip(
                            selected = selectedProviderFilter == provider,
                            onClick = {
                                selectedProviderFilter = if (selectedProviderFilter == provider) null else provider
                            },
                            label = { Text("${provider.displayName}${if (count > 0) " ($count)" else ""}") }
                        )
                    }
                }
            }

            if (displayedAccounts.isEmpty()) {
                item {
                    EmptyWorkspaceCard(
                        icon = Icons.Filled.ManageAccounts,
                        title = "Belum Ada Akun AI",
                        subtitle = "Tambahkan akun Muse, Hark, Cue, Xiaodou, ChatGPT/Dot, OpenAI API, CLI Lokal, atau Situs Kustom (Claude/Gemini).",
                        action = {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = {
                                        editingAccount = null
                                        showAccountDialog = true
                                    },
                                    modifier = Modifier.testTag("empty_add_account_button")
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Tambah Akun")
                                }
                                OutlinedButton(
                                    onClick = onLoadSampleWorkspace,
                                    modifier = Modifier.testTag("load_sample_workspace_button")
                                ) {
                                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Muat Contoh")
                                }
                            }
                        }
                    )
                }
            } else {
                items(displayedAccounts, key = { it.id }) { account ->
                    AccountItemCard(
                        account = account,
                        isActive = activeAccount?.id == account.id,
                        boundProxy = account.proxyId?.let { proxyMap[it] },
                        onClick = {
                            if (account.provider.supportsWebView) {
                                onOpenBrowser(account)
                            } else {
                                onSelectAccount(account)
                            }
                        },
                        onSyncUsage = { onSyncUsage(account) },
                        onEdit = {
                            editingAccount = account
                            showAccountDialog = true
                        },
                        onDelete = { onDeleteAccount(account.id) }
                    )
                }
            }
        }
    }

    if (showAccountDialog) {
        AccountEditorDialog(
            initial = editingAccount,
            proxies = proxies,
            onDismiss = { showAccountDialog = false },
            onResetSession = { acc ->
                onResetSession(acc)
                showAccountDialog = false
            },
            onConfirm = { saved ->
                if (editingAccount == null) {
                    selectedProviderFilter = null
                }
                onSaveAccount(saved)
                showAccountDialog = false
            }
        )
    }
}

@Composable
private fun WorkspaceHeroCard(
    accountCount: Int,
    activeAccount: AiAccountEntity?,
    activeProxyCount: Int,
    onAddAccount: () -> Unit,
    onOpenActiveBrowser: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_workspace_hero_1796987147205),
                contentDescription = "Latar ruang kerja DL Ruang Manager",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(172.dp)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(172.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0xCC090E1A),
                                Color(0xE80F172A)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_dl_ruang_logo),
                            contentDescription = "Logo DL Ruang Manager",
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(11.dp))
                        )
                        Column {
                            Text(
                                text = "DL Ruang Manager",
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Personal AI Agent Workspace",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF94A3B8)
                            )
                        }
                    }
                    Surface(
                        color = Color(0x3322D3EE),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color(0x6622D3EE))
                    ) {
                        Text(
                            text = "$accountCount Akun • $activeProxyCount Proxy Aktif",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF67E8F9),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                if (activeAccount != null) {
                    Text(
                        text = "Sesi aktif: ${activeAccount.name} (${activeAccount.provider.displayName})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFE2E8F0),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Text(
                        text = "Kelola 8 layanan AI dengan sesi terisolasi dalam satu ruang kerja.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFCBD5E1)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onAddAccount,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("hero_add_account_btn")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Tambah Akun", style = MaterialTheme.typography.labelLarge)
                    }
                    if (activeAccount?.provider?.supportsWebView == true) {
                        FilledTonalButton(
                            onClick = onOpenActiveBrowser,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("hero_open_browser_btn")
                        ) {
                            Icon(Icons.Filled.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Buka di Browser", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountItemCard(
    account: AiAccountEntity,
    isActive: Boolean,
    boundProxy: ProxyNodeEntity?,
    onClick: () -> Unit,
    onSyncUsage: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isWaitingLogin = account.status == AccountStatus.OFFLINE &&
        account.provider.supportsWebView &&
        account.cookieData.isBlank() &&
        account.apiKeyOrToken.isBlank()
    val statusColor = when {
        isWaitingLogin -> AmberWarn
        account.status == AccountStatus.ACTIVE -> EmeraldHealthy
        account.status == AccountStatus.RATE_LIMITED -> AmberWarn
        else -> RoseAlert
    }
    val statusLabel = if (isWaitingLogin) "Menunggu Login" else account.status.label
    val showMuseMetrics = account.provider == ServiceProvider.MUSE ||
        account.weeklyUsageUsed > 0 ||
        account.totalTokensUsed > 0L

    val metaSummary = remember(
        boundProxy?.name,
        account.creditsBalance,
        account.rolesCsv,
        account.sessionIsolatedProfile,
        account.endpointOrUrl,
        account.provider
    ) {
        buildList {
            if (boundProxy != null) add("Proxy: ${boundProxy.name}")
            if (account.creditsBalance.isNotBlank()) add(account.creditsBalance)
            if (account.rolesCsv.isNotBlank()) add(account.rolesCsv)
            if (isEmpty()) {
                val targetUrl = account.endpointOrUrl.ifBlank { account.provider.defaultUrl }
                add(targetUrl.removePrefix("https://").removePrefix("http://").trimEnd('/'))
            }
        }.joinToString(" • ")
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("account_card_${account.id}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isActive) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.24f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AccountAvatarBox(
                    customIconUri = account.customIconUri,
                    provider = account.provider,
                    contentDescription = "Ikon ${account.name}",
                    size = 38.dp,
                    cornerRadius = 10.dp
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = account.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${account.provider.displayName} • ${account.authMethod.label} • ID ${account.id.take(6)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = statusColor.copy(alpha = 0.16f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    if (showMuseMetrics) {
                        val weeklyProgress = if (account.weeklyUsageLimit > 0) {
                            (account.weeklyUsageUsed.toFloat() / account.weeklyUsageLimit.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                        val weeklyColor = when {
                            weeklyProgress >= 0.95f -> RoseAlert
                            weeklyProgress >= 0.75f -> AmberWarn
                            else -> EmeraldHealthy
                        }
                        val tokenText = if (account.totalTokensLimit > 0L) {
                            "${formatTokenCount(account.totalTokensUsed)}/${formatTokenCount(account.totalTokensLimit)}"
                        } else {
                            "${formatTokenCount(account.totalTokensUsed)} tok"
                        }
                        Text(
                            text = "Paket ${account.planLabel.ifBlank { "Gratis" }} • Token $tokenText • Mingguan ${account.weeklyUsageUsed}/${account.weeklyUsageLimit}",
                            style = MaterialTheme.typography.labelSmall,
                            color = weeklyColor,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        LinearProgressIndicator(
                            progress = { weeklyProgress },
                            color = weeklyColor,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                        )
                    }
                    if (account.usageSourceLabel.startsWith("Paket")) {
                        Text(
                            text = account.usageSourceLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = metaSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onSyncUsage) {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = "Sinkronkan batas penggunaan",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onEdit) {
                        Icon(
                            Icons.Filled.Edit,
                            contentDescription = "Ubah akun",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Filled.DeleteOutline,
                            contentDescription = "Hapus akun",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountAvatarBox(
    customIconUri: String,
    provider: ServiceProvider,
    contentDescription: String?,
    size: Dp,
    cornerRadius: Dp,
    modifier: Modifier = Modifier
) {
    val imageModel: Any? = remember(customIconUri) {
        if (customIconUri.isBlank()) null
        else {
            val file = File(customIconUri)
            if (file.exists()) file else Uri.parse(customIconUri)
        }
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                shape = RoundedCornerShape(cornerRadius)
            ),
        contentAlignment = Alignment.Center
    ) {
        if (imageModel != null) {
            AsyncImage(
                model = imageModel,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = when {
                    provider == ServiceProvider.LOCAL_CLI -> Icons.Filled.Terminal
                    provider == ServiceProvider.OPENAI_API -> Icons.Filled.VpnKey
                    else -> Icons.Filled.Public
                },
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(size * 0.52f)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountEditorDialog(
    initial: AiAccountEntity?,
    proxies: List<ProxyNodeEntity>,
    onDismiss: () -> Unit,
    onResetSession: (AiAccountEntity) -> Unit,
    onConfirm: (AiAccountEntity) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val draftId = remember(initial?.id) { initial?.id ?: java.util.UUID.randomUUID().toString() }
    val draftProfile = remember(initial?.id, initial?.sessionIsolatedProfile) {
        initial?.sessionIsolatedProfile?.ifBlank { null }
            ?: com.example.data.local.newIsolatedProfileName()
    }
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var provider by remember { mutableStateOf(initial?.provider ?: ServiceProvider.OPENAI_API) }
    var authMethod by remember { mutableStateOf(initial?.authMethod ?: AuthMethod.API_KEY) }
    var endpointOrUrl by remember { mutableStateOf(initial?.endpointOrUrl ?: provider.defaultUrl) }
    var modelName by remember { mutableStateOf(initial?.modelName ?: "") }
    var imageModelName by remember { mutableStateOf(initial?.imageModelName ?: "") }
    var planLabel by remember { mutableStateOf(initial?.planLabel ?: "") }
    var apiKeyOrToken by remember { mutableStateOf(initial?.apiKeyOrToken ?: "") }
    var cookieData by remember { mutableStateOf(initial?.cookieData ?: "") }
    var phoneOrIdentifier by remember { mutableStateOf(initial?.phoneOrIdentifier ?: "") }
    var cliCommand by remember { mutableStateOf(initial?.cliCommand ?: "") }
    var rolesCsv by remember { mutableStateOf(initial?.rolesCsv ?: "") }
    var creditsBalance by remember { mutableStateOf(initial?.creditsBalance ?: "") }
    var selectedProxyId by remember { mutableStateOf(initial?.proxyId) }
    var customIconUri by remember(initial?.id) { mutableStateOf(initial?.customIconUri ?: "") }
    var isStagingAvatar by remember { mutableStateOf(false) }
    var providerExpanded by remember { mutableStateOf(false) }
    var isTestingApi by remember { mutableStateOf(false) }
    var apiTestResult by remember { mutableStateOf<String?>(null) }
    var apiTestOk by remember { mutableStateOf(false) }
    var proxyExpanded by remember { mutableStateOf(false) }

    val avatarPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isStagingAvatar = true
                val stagedPath = ChatAttachmentHelper.stageAccountAvatarFromUri(context, uri)
                isStagingAvatar = false
                if (stagedPath != null) {
                    customIconUri = stagedPath
                } else {
                    Toast.makeText(
                        context,
                        "Gagal memuat gambar yang dipilih.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    val qrSessionPreview = remember(provider, authMethod, name, draftId) {
        if (provider == ServiceProvider.XIAODOU && authMethod == AuthMethod.QR_CODE) {
            QrCodeGenerator.generateBitmap("doubao://qr-login?id=${draftId.take(8)}&session=${name.ifBlank { "dlrm" }}", 420)
        } else null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (initial == null) "Tambah Akun AI Baru" else "Ubah Akun AI")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "ID: ${draftId.take(8)} • Profil: $draftProfile",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = if (initial == null) {
                                "Sesi, cookie, dan penyimpanan akun baru otomatis terpisah dari akun yang sudah login."
                            } else {
                                "Profil sesi ini terisolasi dari akun lain di browser internal."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            AccountAvatarBox(
                                customIconUri = customIconUri,
                                provider = provider,
                                contentDescription = "Pratinjau gambar akun",
                                size = 54.dp,
                                cornerRadius = 14.dp
                            )
                            if (isStagingAvatar) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.dp
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Gambar Akun (Opsional)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (customIconUri.isNotBlank()) {
                                    "Gambar kustom aktif untuk kartu & grup."
                                } else {
                                    "Gunakan gambar kustom dari galeri."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        avatarPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    enabled = !isStagingAvatar,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("pick_account_image_btn")
                                ) {
                                    Icon(
                                        Icons.Filled.Image,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (customIconUri.isNotBlank()) "Ganti Gambar" else "Pilih Gambar")
                                }
                                if (customIconUri.isNotBlank()) {
                                    IconButton(
                                        onClick = { customIconUri = "" },
                                        modifier = Modifier.testTag("clear_account_image_btn")
                                    ) {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = "Hapus gambar akun",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Akun") },
                    placeholder = { Text("Mis. ChatGPT Utama / Claude Studio") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_name_input")
                )
                OutlinedTextField(
                    value = planLabel,
                    onValueChange = { planLabel = it },
                    label = { Text("Paket (mis. Gratis, kosong = Gratis untuk muse.ai)") },
                    placeholder = { Text("Gratis") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                InlineDropdownSelector(
                    label = "Layanan AI",
                    selectedText = provider.displayName,
                    expanded = providerExpanded,
                    onExpandedChange = { providerExpanded = it },
                    options = ServiceProvider.entries.map { item ->
                        SelectorOption(
                            value = item,
                            title = item.displayName,
                            subtitle = item.integrationLabel
                        )
                    },
                    selectedValue = provider,
                    onSelect = { item ->
                        provider = item
                        if (initial == null) {
                            endpointOrUrl = item.defaultUrl
                            authMethod = when (item) {
                                ServiceProvider.OPENAI_API -> AuthMethod.API_KEY
                                ServiceProvider.CHATGPT_DOT -> AuthMethod.OAUTH
                                ServiceProvider.XIAODOU -> AuthMethod.SMS
                                ServiceProvider.LOCAL_CLI -> AuthMethod.CLI_BRIDGE
                                ServiceProvider.CUSTOM_SITE -> AuthMethod.WEB_ISOLATED
                                else -> AuthMethod.SESSION_TOKEN
                            }
                        }
                    }
                )

                // Auth method selector (tailored per provider, especially Xiaodou SMS/QR/Cookie)
                Text("Metode Autentikasi", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val methods = when (provider) {
                        ServiceProvider.XIAODOU -> listOf(AuthMethod.SMS, AuthMethod.QR_CODE, AuthMethod.COOKIE)
                        ServiceProvider.CHATGPT_DOT -> listOf(AuthMethod.OAUTH, AuthMethod.COOKIE, AuthMethod.SESSION_TOKEN)
                        ServiceProvider.OPENAI_API -> listOf(AuthMethod.API_KEY)
                        ServiceProvider.LOCAL_CLI -> listOf(AuthMethod.CLI_BRIDGE)
                        ServiceProvider.CUSTOM_SITE -> listOf(AuthMethod.WEB_ISOLATED, AuthMethod.COOKIE)
                        else -> listOf(AuthMethod.SESSION_TOKEN, AuthMethod.COOKIE, AuthMethod.OAUTH)
                    }
                    items(methods) { method ->
                        FilterChip(
                            selected = authMethod == method,
                            onClick = { authMethod = method },
                            label = { Text(method.label) }
                        )
                    }
                }

                if (qrSessionPreview != null) {
                    QrCodePreviewCard(
                        bitmap = qrSessionPreview,
                        title = "QR Login Xiaodou (Doubao)",
                        caption = "Pindai QR ini melalui aplikasi Doubao untuk menautkan sesi terisolasi."
                    )
                }

                OutlinedTextField(
                    value = endpointOrUrl,
                    onValueChange = { endpointOrUrl = it },
                    label = {
                        Text(if (provider == ServiceProvider.OPENAI_API) "Base URL API" else "URL Situs / Endpoint")
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (provider == ServiceProvider.OPENAI_API) {
                    OutlinedTextField(
                        value = modelName,
                        onValueChange = { modelName = it },
                        label = { Text("Model Chat (mis. gpt-4o-mini)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = imageModelName,
                        onValueChange = { imageModelName = it },
                        label = { Text("Model Gambar (mis. gpt-image-1, kosong = gpt-image-1)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = {
                            isTestingApi = true
                            apiTestResult = null
                            val draft = AiAccountEntity(
                                id = draftId,
                                name = name.ifBlank { "Akun API" },
                                provider = provider,
                                authMethod = authMethod,
                                endpointOrUrl = endpointOrUrl.trim(),
                                modelName = modelName.trim(),
                                imageModelName = imageModelName.trim(),
                                planLabel = planLabel.trim(),
                                apiKeyOrToken = apiKeyOrToken.trim()
                            )
                            scope.launch {
                                val result = com.example.data.network.WorkspaceAiRepository(context)
                                    .testApiConnection(draft)
                                isTestingApi = false
                                apiTestOk = result.success
                                apiTestResult = (if (result.success) "✓ " else "✗ ") +
                                    result.message + " (${result.latencyMs} ms)"
                            }
                        },
                        enabled = !isTestingApi,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("test_api_connection_button")
                    ) {
                        Text(if (isTestingApi) "Mengetes koneksi…" else "Tes Koneksi API")
                    }
                    apiTestResult?.let { resultText ->
                        Text(
                            text = resultText,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (apiTestOk) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.error
                        )
                    }
                }

                if (authMethod == AuthMethod.SMS) {
                    OutlinedTextField(
                        value = phoneOrIdentifier,
                        onValueChange = { phoneOrIdentifier = it },
                        label = { Text("Nomor HP / ID SMS") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (authMethod == AuthMethod.COOKIE) {
                    OutlinedTextField(
                        value = cookieData,
                        onValueChange = { cookieData = it },
                        label = { Text("Cookie Sesi (Sensitif)") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else if (authMethod != AuthMethod.QR_CODE) {
                    OutlinedTextField(
                        value = apiKeyOrToken,
                        onValueChange = { apiKeyOrToken = it },
                        label = {
                            Text(
                                when (authMethod) {
                                    AuthMethod.API_KEY -> "API Key"
                                    AuthMethod.OAUTH -> "Token OAuth"
                                    else -> "Token Sesi"
                                }
                            )
                        },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (provider == ServiceProvider.LOCAL_CLI) {
                    OutlinedTextField(
                        value = cliCommand,
                        onValueChange = { cliCommand = it },
                        label = { Text("Perintah CLI (mis. ollama run llama3)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (provider == ServiceProvider.CUE) {
                    OutlinedTextField(
                        value = rolesCsv,
                        onValueChange = { rolesCsv = it },
                        label = { Text("Daftar Peran Cue (pisahkan koma)") },
                        placeholder = { Text("Analis,Editor,Kritikus") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (provider == ServiceProvider.CHATGPT_DOT) {
                    OutlinedTextField(
                        value = creditsBalance,
                        onValueChange = { creditsBalance = it },
                        label = { Text("Info Credits / Saldo") },
                        placeholder = { Text("Mis. $20.00 Credits") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Proxy Binding Inline Selector (combines saved proxies + dedicated ready-to-use presets)
                val savedProxyIds = remember(proxies) { proxies.map { it.id }.toSet() }
                val selectedProxyName = proxies.firstOrNull { it.id == selectedProxyId }?.name
                    ?: PresetProxyCatalog.dedicatedPresets.firstOrNull { it.id == selectedProxyId }?.name
                    ?: "Koneksi Langsung (Tanpa Proxy)"
                val proxyOptions = buildList<SelectorOption<String?>> {
                    add(SelectorOption(null, "Koneksi Langsung (Tanpa Proxy)", "Tanpa perantara proxy"))
                    proxies.forEach { proxy ->
                        add(
                            SelectorOption(
                                value = proxy.id,
                                title = proxy.name,
                                subtitle = "${proxy.protocol.label} • ${proxy.host}:${proxy.port}"
                            )
                        )
                    }
                    PresetProxyCatalog.dedicatedPresets
                        .filter { it.id !in savedProxyIds }
                        .forEach { preset ->
                            add(
                                SelectorOption(
                                    value = preset.id,
                                    title = "${preset.name} (Proxy Khusus)",
                                    subtitle = "${preset.regionLabel} • ${preset.protocol.label} • ${preset.host}:${preset.port}"
                                )
                            )
                        }
                }
                InlineDropdownSelector<String?>(
                    label = "Proxy Khusus Akun",
                    selectedText = selectedProxyName,
                    expanded = proxyExpanded,
                    onExpandedChange = { proxyExpanded = it },
                    options = proxyOptions,
                    selectedValue = selectedProxyId,
                    onSelect = { selectedProxyId = it }
                )
                if (initial != null) {
                    OutlinedButton(
                        onClick = { onResetSession(initial) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reset_account_session_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Reset Sesi & ID Profil Baru")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalName = name.trim().ifBlank { "${provider.shortCode} Akun" }
                    val entity = (initial ?: AiAccountEntity(
                        id = draftId,
                        name = finalName,
                        provider = provider,
                        authMethod = authMethod,
                        sessionIsolatedProfile = draftProfile
                    )).copy(
                        id = draftId,
                        name = finalName,
                        provider = provider,
                        authMethod = authMethod,
                        endpointOrUrl = endpointOrUrl.trim(),
                        modelName = modelName.trim(),
                        imageModelName = imageModelName.trim(),
                        planLabel = planLabel.trim(),
                        apiKeyOrToken = apiKeyOrToken.trim(),
                        cookieData = cookieData.trim(),
                        phoneOrIdentifier = phoneOrIdentifier.trim(),
                        cliCommand = cliCommand.trim(),
                        rolesCsv = rolesCsv.trim(),
                        creditsBalance = creditsBalance.trim(),
                        quotaLimit = initial?.quotaLimit ?: 100,
                        weeklyUsageUsed = initial?.weeklyUsageUsed ?: 0,
                        weeklyUsageLimit = initial?.weeklyUsageLimit ?: 100,
                        totalTokensUsed = initial?.totalTokensUsed ?: 0L,
                        totalTokensLimit = initial?.totalTokensLimit ?: 0L,
                        proxyId = selectedProxyId,
                        shortcutIndex = initial?.shortcutIndex ?: 0,
                        sessionIsolatedProfile = draftProfile,
                        customIconUri = customIconUri
                    )
                    onConfirm(entity)
                },
                modifier = Modifier.testTag("save_account_button")
            ) {
                Text(
                    text = if (initial == null) "Buat & Masuk" else "Simpan Akun",
                    maxLines = 1,
                    softWrap = false
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}
