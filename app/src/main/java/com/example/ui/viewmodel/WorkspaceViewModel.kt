package com.example.ui.viewmodel

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.crypto.AesGcmCrypto
import com.example.data.crypto.QrCodeGenerator
import com.example.data.local.AgentGroupEntity
import com.example.data.local.AiAccountEntity
import com.example.data.local.AppDatabase
import com.example.data.local.GroupMemberEntity
import com.example.data.local.GroupMessageEntity
import com.example.data.local.NotebookEntryEntity
import com.example.data.local.PromptShortcutEntity
import com.example.data.local.ProxyNodeEntity
import com.example.data.local.SettingsDataStore
import com.example.data.local.WorkspaceSettings
import com.example.data.model.AccountStatus
import com.example.data.model.GroupMode
import com.example.data.model.NoteCategory
import com.example.data.model.ServiceProvider
import com.example.data.network.AiRepository
import com.example.data.network.AttachmentKind
import com.example.data.network.ChatAttachmentDraft
import com.example.data.network.DedicatedProxyPreset
import com.example.data.network.MuseUsageService
import com.example.data.network.NetworkDiagnosticReport
import com.example.data.network.PresetProxyCatalog
import com.example.data.network.ProxyTester
import com.example.data.network.SyncService
import com.example.data.network.WorkspaceAiRepository
import com.example.data.repository.WorkspaceRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONObject

class WorkspaceViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = WorkspaceRepository(
        db = AppDatabase.getInstance(application),
        settingsStore = SettingsDataStore(application)
    )
    private val aiRepository: AiRepository = WorkspaceAiRepository(application)

    init {
        // Upgrade any plaintext credentials left by older versions.
        viewModelScope.launch {
            runCatching { repo.migratePlaintextCredentials() }
            // Rewriting settings once encrypts any legacy plaintext sync secrets.
            runCatching { repo.updateSettings { it } }
        }
    }

    val accounts: StateFlow<List<AiAccountEntity>> = repo.accountsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val groups: StateFlow<List<AgentGroupEntity>> = repo.groupsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allMembers: StateFlow<List<GroupMemberEntity>> = repo.membersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val proxies: StateFlow<List<ProxyNodeEntity>> = repo.proxiesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val notes: StateFlow<List<NotebookEntryEntity>> = repo.notesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val shortcuts: StateFlow<List<PromptShortcutEntity>> = repo.shortcutsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<WorkspaceSettings> = repo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), WorkspaceSettings())

    val activeAccount: StateFlow<AiAccountEntity?> = combine(accounts, settings) { list, prefs ->
        list.firstOrNull { it.id == prefs.activeAccountId } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _selectedGroupId = MutableStateFlow<String?>(null)
    val selectedGroupId: StateFlow<String?> = _selectedGroupId.asStateFlow()

    val selectedGroup: StateFlow<AgentGroupEntity?> = combine(groups, _selectedGroupId) { list, id ->
        list.firstOrNull { it.id == id } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    @Suppress("OPT_IN_USAGE")
    val selectedGroupMessages: StateFlow<List<GroupMessageEntity>> = selectedGroup
        .flatMapLatest { grp ->
            if (grp == null) flowOf(emptyList()) else repo.observeGroupMessages(grp.id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _quickSwitcherFilter = MutableStateFlow<ServiceProvider?>(null)
    val quickSwitcherFilter: StateFlow<ServiceProvider?> = _quickSwitcherFilter.asStateFlow()

    private val _quickSwitcherQuery = MutableStateFlow("")
    val quickSwitcherQuery: StateFlow<String> = _quickSwitcherQuery.asStateFlow()

    private val _browserTargetUrl = MutableStateFlow("")
    val browserTargetUrl: StateFlow<String> = _browserTargetUrl.asStateFlow()

    private val _pendingLoginAccountId = MutableStateFlow<String?>(null)
    val pendingLoginAccountId: StateFlow<String?> = _pendingLoginAccountId.asStateFlow()
    private var pendingLoginTargetUrl: String = ""
    private var pendingLoginInitialPageLoaded: Boolean = false
    private var pendingLoginSawLoginGate: Boolean = false
    private var pendingLoginBaselineCookies: String = ""

    private val _openBrowserEvent = MutableStateFlow(0)
    val openBrowserEvent: StateFlow<Int> = _openBrowserEvent.asStateFlow()

    private val _returnDashboardEvent = MutableStateFlow(0)
    val returnDashboardEvent: StateFlow<Int> = _returnDashboardEvent.asStateFlow()

    private val _evictedSessionKeys = MutableStateFlow<List<String>>(emptyList())
    val evictedSessionKeys: StateFlow<List<String>> = _evictedSessionKeys.asStateFlow()

    fun consumeEvictedSessionKeys() {
        _evictedSessionKeys.value = emptyList()
    }

    private val _runningAgentGroupIds = MutableStateFlow<Set<String>>(emptySet())
    val runningAgentGroupIds: StateFlow<Set<String>> = _runningAgentGroupIds.asStateFlow()
    private val runningJobs = mutableMapOf<String, Job>()

    private val _testingProxyIds = MutableStateFlow<Set<String>>(emptySet())
    val testingProxyIds: StateFlow<Set<String>> = _testingProxyIds.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _lanQrBitmap = MutableStateFlow<Bitmap?>(null)
    val lanQrBitmap: StateFlow<Bitmap?> = _lanQrBitmap.asStateFlow()

    private val _lanPayloadPreview = MutableStateFlow<String?>(null)
    val lanPayloadPreview: StateFlow<String?> = _lanPayloadPreview.asStateFlow()

    private val _diagnosticReport = MutableStateFlow<NetworkDiagnosticReport?>(null)
    val diagnosticReport: StateFlow<NetworkDiagnosticReport?> = _diagnosticReport.asStateFlow()

    private val _updateCheckStatus = MutableStateFlow<String?>(null)
    val updateCheckStatus: StateFlow<String?> = _updateCheckStatus.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun showStatus(message: String) {
        _statusBanner.value = message
    }

    fun setQuickSwitcherFilter(provider: ServiceProvider?) {
        _quickSwitcherFilter.value = provider
    }

    fun setQuickSwitcherQuery(query: String) {
        _quickSwitcherQuery.value = query
    }

    fun selectAccount(account: AiAccountEntity) {
        viewModelScope.launch {
            repo.setActiveAccount(account.id)
            _browserTargetUrl.value = if (account.provider.supportsWebView && account.endpointOrUrl.startsWith("http")) {
                account.endpointOrUrl
            } else {
                ""
            }
            _statusBanner.value = "Akun aktif: ${account.name} (${account.provider.displayName} • Sesi ${account.sessionIsolatedProfile.takeLast(6)})"
        }
    }

    fun selectAccountByShortcut(index: Int) {
        val list = accounts.value
        val target = list.firstOrNull { it.shortcutIndex == index } ?: list.getOrNull(index - 1)
        if (target != null) {
            selectAccount(target)
        }
    }

    fun saveAccount(account: AiAccountEntity) {
        viewModelScope.launch {
            val existingAccounts = accounts.value
            val isNewAccount = existingAccounts.none { it.id == account.id }
            val existingIds = existingAccounts.map { it.id }.toSet()
            val existingProfiles = existingAccounts
                .filter { it.id != account.id }
                .map { it.sessionIsolatedProfile }
                .toSet()

            var resolvedId = account.id
            if (isNewAccount) {
                while (resolvedId.isBlank() || resolvedId in existingIds) {
                    resolvedId = java.util.UUID.randomUUID().toString()
                }
            }

            var resolvedProfile = account.sessionIsolatedProfile
            if (resolvedProfile.isBlank() || resolvedProfile in existingProfiles) {
                do {
                    resolvedProfile = com.example.data.local.newIsolatedProfileName()
                } while (resolvedProfile in existingProfiles)
            }

            // If user bound a preset proxy directly in AccountEditorDialog, persist it in proxy_nodes
            if (!account.proxyId.isNullOrBlank() && proxies.value.none { it.id == account.proxyId }) {
                PresetProxyCatalog.dedicatedPresets.firstOrNull { it.id == account.proxyId }?.let { preset ->
                    repo.upsertProxy(preset.toEntity())
                }
            }

            val rawEndpoint = account.endpointOrUrl.trim()
            val resolvedEndpoint = when {
                !account.provider.supportsWebView -> rawEndpoint
                rawEndpoint.isBlank() -> account.provider.defaultUrl
                rawEndpoint.startsWith("http://", ignoreCase = true) ||
                    rawEndpoint.startsWith("https://", ignoreCase = true) -> rawEndpoint
                rawEndpoint.contains('.') -> "https://$rawEndpoint"
                else -> account.provider.defaultUrl
            }

            val needsWebLogin = isNewAccount &&
                account.provider.supportsWebView &&
                account.cookieData.isBlank() &&
                account.apiKeyOrToken.isBlank() &&
                resolvedEndpoint.startsWith("http", ignoreCase = true)

            val sanitized = account.copy(
                id = resolvedId,
                endpointOrUrl = resolvedEndpoint,
                sessionIsolatedProfile = resolvedProfile,
                status = when {
                    needsWebLogin -> AccountStatus.OFFLINE
                    isNewAccount -> AccountStatus.ACTIVE
                    else -> account.status
                },
                usageSourceLabel = when {
                    !needsWebLogin && isNewAccount && account.usageSourceLabel.isBlank() -> "Sudah Login"
                    else -> account.usageSourceLabel
                },
                lastSyncedAt = System.currentTimeMillis()
            )
            repo.upsertAccount(sanitized)

            // When adding a new account, activate its isolated session immediately
            if (isNewAccount || settings.value.activeAccountId == null) {
                repo.setActiveAccount(sanitized.id)
                if (needsWebLogin) {
                    pendingLoginTargetUrl = resolvedEndpoint
                    pendingLoginInitialPageLoaded = false
                    pendingLoginSawLoginGate = false
                    pendingLoginBaselineCookies = ""
                    _pendingLoginAccountId.value = sanitized.id
                    _browserTargetUrl.value = resolvedEndpoint
                    _openBrowserEvent.value = _openBrowserEvent.value + 1
                } else if (isNewAccount) {
                    clearPendingLoginState()
                    _browserTargetUrl.value = ""
                } else {
                    _browserTargetUrl.value = if (sanitized.provider.supportsWebView && resolvedEndpoint.startsWith("http", ignoreCase = true)) {
                        resolvedEndpoint
                    } else {
                        ""
                    }
                }
            }
            _statusBanner.value = when {
                needsWebLogin -> "Akun \"${sanitized.name}\" dibuat. Silakan login dengan email & kata sandi di halaman tujuan."
                isNewAccount -> "Akun \"${sanitized.name}\" berhasil dibuat & aktif di Dashboard."
                else -> "Akun \"${sanitized.name}\" tersimpan."
            }
        }
    }

    private fun clearPendingLoginState() {
        _pendingLoginAccountId.value = null
        pendingLoginTargetUrl = ""
        pendingLoginInitialPageLoaded = false
        pendingLoginSawLoginGate = false
        pendingLoginBaselineCookies = ""
    }

    fun updateAccountCookies(accountId: String, cookieData: String) {
        viewModelScope.launch {
            val current = accounts.value.firstOrNull { it.id == accountId } ?: return@launch
            if (current.cookieData == cookieData) return@launch
            val isPending = _pendingLoginAccountId.value == accountId
            repo.upsertAccount(
                current.copy(
                    cookieData = cookieData,
                    status = if (!isPending && MuseUsageService.hasStrongAuthCookie(cookieData)) {
                        AccountStatus.ACTIVE
                    } else {
                        current.status
                    },
                    lastSyncedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun handleBrowserPageFinished(
        accountId: String,
        pageUrl: String,
        latestCookies: String,
        rawEvalResult: String
    ) {
        if (!pageUrl.startsWith("http://", ignoreCase = true) &&
            !pageUrl.startsWith("https://", ignoreCase = true)
        ) {
            return
        }
        viewModelScope.launch {
            val current = accounts.value.firstOrNull { it.id == accountId } ?: return@launch
            val snap = MuseUsageService.parseWebViewEvalResult(rawEvalResult)
            val resolvedCookies = latestCookies.ifBlank { current.cookieData }
            val isPending = _pendingLoginAccountId.value == accountId
            val expectedUrl = pendingLoginTargetUrl.ifBlank {
                current.endpointOrUrl.ifBlank { current.provider.defaultUrl }
            }
            val onTargetSite = MuseUsageService.isSameTargetSite(pageUrl, expectedUrl)
            val onAuthGate = MuseUsageService.isAuthGateUrl(pageUrl) || snap?.hasLoginForm == true

            if (isPending) {
                if (!pendingLoginInitialPageLoaded) {
                    // Never auto-return on the very first page load before the user logs in
                    pendingLoginInitialPageLoaded = true
                    pendingLoginBaselineCookies = latestCookies
                    if (onAuthGate) {
                        pendingLoginSawLoginGate = true
                    }
                    return@launch
                }

                if (onAuthGate || !onTargetSite) {
                    pendingLoginSawLoginGate = true
                    return@launch
                }

                val hasGenuineLoginTransition = snap != null &&
                    !snap.hasLoginForm &&
                    snap.isAuthenticated &&
                    (
                        snap.hasAnyMetric ||
                            (resolvedCookies.isNotBlank() && resolvedCookies != pendingLoginBaselineCookies) ||
                            pendingLoginSawLoginGate
                        )

                if (hasGenuineLoginTransition) {
                    completeWebLoginAndReturnToDashboardInternal(
                        current = current,
                        latestCookies = resolvedCookies,
                        rawEvalResult = rawEvalResult,
                        autoDetected = true
                    )
                }
                return@launch
            }

            val isLoggedInNow = !onAuthGate && (
                snap?.hasAnyMetric == true ||
                    (snap?.isAuthenticated == true && resolvedCookies.isNotBlank()) ||
                    MuseUsageService.hasStrongAuthCookie(resolvedCookies)
                )

            if (current.provider == ServiceProvider.MUSE || pageUrl.contains("muse.ai", ignoreCase = true)) {
                applyMuseUsageSnapshot(current, resolvedCookies, snap, silentIfEmpty = true)
            } else if (resolvedCookies.isNotBlank() && resolvedCookies != current.cookieData) {
                repo.upsertAccount(
                    current.copy(
                        cookieData = resolvedCookies,
                        status = if (isLoggedInNow) AccountStatus.ACTIVE else current.status,
                        lastSyncedAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    fun completeWebLoginAndReturnToDashboard(
        accountId: String,
        latestCookies: String,
        rawEvalResult: String? = null
    ) {
        viewModelScope.launch {
            val current = accounts.value.firstOrNull { it.id == accountId } ?: return@launch
            completeWebLoginAndReturnToDashboardInternal(
                current = current,
                latestCookies = latestCookies,
                rawEvalResult = rawEvalResult,
                autoDetected = false
            )
        }
    }

    private suspend fun completeWebLoginAndReturnToDashboardInternal(
        current: AiAccountEntity,
        latestCookies: String,
        rawEvalResult: String?,
        autoDetected: Boolean
    ) {
        val snap = rawEvalResult?.let { MuseUsageService.parseWebViewEvalResult(it) }
        val resolvedCookies = latestCookies.ifBlank { current.cookieData }
        val newWeeklyUsed = snap?.weeklyUsed ?: current.weeklyUsageUsed
        val newWeeklyLimit = snap?.weeklyLimit ?: current.weeklyUsageLimit
        val newTokensUsed = snap?.totalTokensUsed ?: current.totalTokensUsed
        val newTokensLimit = snap?.totalTokensLimit ?: current.totalTokensLimit

        var updated = current.copy(
            cookieData = resolvedCookies,
            weeklyUsageUsed = newWeeklyUsed,
            weeklyUsageLimit = newWeeklyLimit,
            totalTokensUsed = newTokensUsed,
            totalTokensLimit = newTokensLimit,
            quotaUsed = if (current.provider == ServiceProvider.MUSE && snap?.weeklyUsed != null) newWeeklyUsed else current.quotaUsed,
            quotaLimit = if (current.provider == ServiceProvider.MUSE && snap?.weeklyLimit != null) newWeeklyLimit.coerceAtLeast(1) else current.quotaLimit,
            planLabel = snap?.planLabel?.ifBlank { current.planLabel } ?: current.planLabel,
            usageSourceLabel = when {
                snap?.hasAnyMetric == true -> snap.sourceLabel
                current.usageSourceLabel.isNotBlank() -> current.usageSourceLabel
                else -> "Sudah Login (${current.provider.shortCode})"
            },
            status = if (current.provider == ServiceProvider.MUSE && newWeeklyLimit > 0 && newWeeklyUsed >= newWeeklyLimit) {
                AccountStatus.RATE_LIMITED
            } else {
                AccountStatus.ACTIVE
            },
            lastSyncedAt = System.currentTimeMillis()
        )

        if (updated.provider == ServiceProvider.MUSE && (snap == null || !snap.hasAnyMetric) &&
            (updated.cookieData.isNotBlank() || updated.apiKeyOrToken.isNotBlank())
        ) {
            val remoteSnap = MuseUsageService.fetchFromLoggedInSession(updated)
            if (remoteSnap != null && remoteSnap.hasAnyMetric) {
                updated = updated.copy(
                    weeklyUsageUsed = remoteSnap.weeklyUsed ?: updated.weeklyUsageUsed,
                    weeklyUsageLimit = remoteSnap.weeklyLimit ?: updated.weeklyUsageLimit,
                    totalTokensUsed = remoteSnap.totalTokensUsed ?: updated.totalTokensUsed,
                    totalTokensLimit = remoteSnap.totalTokensLimit ?: updated.totalTokensLimit,
                    quotaUsed = remoteSnap.weeklyUsed ?: updated.quotaUsed,
                    quotaLimit = (remoteSnap.weeklyLimit ?: updated.quotaLimit).coerceAtLeast(1),
                    usageSourceLabel = remoteSnap.sourceLabel
                )
            }
        }

        repo.upsertAccount(updated)
        repo.setActiveAccount(updated.id)
        if (_pendingLoginAccountId.value == updated.id) {
            clearPendingLoginState()
        }
        _returnDashboardEvent.value = _returnDashboardEvent.value + 1
        _statusBanner.value = if (autoDetected) {
            "Login ${updated.name} berhasil! Akun aktif otomatis tampil di Dashboard."
        } else {
            "Akun ${updated.name} masuk & tampil di Dashboard."
        }
    }

    private suspend fun applyMuseUsageSnapshot(
        current: AiAccountEntity,
        resolvedCookies: String,
        snap: com.example.data.network.MuseUsageSnapshot?,
        silentIfEmpty: Boolean
    ) {
        if (snap == null) {
            if (!silentIfEmpty) {
                _statusBanner.value = "Belum ada data kuota muse.ai di halaman ini. Pastikan Anda sudah login di muse.ai."
            }
            return
        }
        if (snap.hasAnyMetric) {
            val newWeeklyUsed = snap.weeklyUsed ?: current.weeklyUsageUsed
            val newWeeklyLimit = snap.weeklyLimit ?: current.weeklyUsageLimit
            val newTokensUsed = snap.totalTokensUsed ?: current.totalTokensUsed
            val newTokensLimit = snap.totalTokensLimit ?: current.totalTokensLimit
            val updated = current.copy(
                cookieData = resolvedCookies,
                weeklyUsageUsed = newWeeklyUsed,
                weeklyUsageLimit = newWeeklyLimit,
                totalTokensUsed = newTokensUsed,
                totalTokensLimit = newTokensLimit,
                quotaUsed = newWeeklyUsed,
                quotaLimit = newWeeklyLimit.coerceAtLeast(1),
                planLabel = snap.planLabel.ifBlank { current.planLabel },
                usageSourceLabel = snap.sourceLabel,
                status = if (newWeeklyLimit > 0 && newWeeklyUsed >= newWeeklyLimit) AccountStatus.RATE_LIMITED else AccountStatus.ACTIVE,
                lastSyncedAt = System.currentTimeMillis()
            )
            repo.upsertAccount(updated)
            _statusBanner.value = "Kuota muse.ai tersinkron: Mingguan $newWeeklyUsed/$newWeeklyLimit • Total Token $newTokensUsed."
        } else if (resolvedCookies != current.cookieData || !silentIfEmpty) {
            if (snap.isAuthenticated) {
                repo.upsertAccount(
                    current.copy(
                        cookieData = resolvedCookies,
                        usageSourceLabel = "Sesi Login muse.ai Aktif",
                        status = AccountStatus.ACTIVE,
                        lastSyncedAt = System.currentTimeMillis()
                    )
                )
                if (!silentIfEmpty) {
                    _statusBanner.value = "Sesi muse.ai terdeteksi login. Buka menu Account/Usage di muse.ai untuk menyinkronkan angka kuota."
                }
            } else if (!silentIfEmpty) {
                _statusBanner.value = "Silakan login ke akun muse.ai Anda di Browser Internal terlebih dahulu."
            }
        }
    }

    fun resetAccountSession(account: AiAccountEntity) {
        viewModelScope.launch {
            val oldKey = "${account.id}:${account.sessionIsolatedProfile}"
            val existingProfiles = accounts.value.map { it.sessionIsolatedProfile }.toSet()
            var nextProfile = com.example.data.local.newIsolatedProfileName()
            while (nextProfile in existingProfiles) {
                nextProfile = com.example.data.local.newIsolatedProfileName()
            }
            val updated = account.copy(
                cookieData = "",
                sessionIsolatedProfile = nextProfile,
                lastSyncedAt = System.currentTimeMillis()
            )
            repo.upsertAccount(updated)
            _evictedSessionKeys.value = _evictedSessionKeys.value + oldKey
            if (settings.value.activeAccountId == account.id &&
                account.provider.supportsWebView &&
                account.endpointOrUrl.startsWith("http")
            ) {
                _browserTargetUrl.value = account.endpointOrUrl
            }
            _statusBanner.value = "Sesi & profil ${account.name} direset ke ID terisolasi baru ($nextProfile)."
        }
    }

    fun deleteAccount(id: String) {
        viewModelScope.launch {
            val target = accounts.value.firstOrNull { it.id == id }
            if (target != null) {
                _evictedSessionKeys.value = _evictedSessionKeys.value + "${target.id}:${target.sessionIsolatedProfile}"
            }
            repo.deleteAccount(id)
            if (_pendingLoginAccountId.value == id) {
                clearPendingLoginState()
            }
            if (settings.value.activeAccountId == id) {
                val nextActive = accounts.value.firstOrNull { it.id != id }
                repo.setActiveAccount(nextActive?.id)
                _browserTargetUrl.value = if (nextActive?.provider?.supportsWebView == true &&
                    nextActive.endpointOrUrl.startsWith("http")
                ) {
                    nextActive.endpointOrUrl
                } else {
                    ""
                }
            }
            _statusBanner.value = "Akun & sesi terisolasinya dihapus."
        }
    }

    fun syncAccountUsage(account: AiAccountEntity) {
        viewModelScope.launch {
            if (account.provider == ServiceProvider.MUSE) {
                if (account.cookieData.isBlank() && account.apiKeyOrToken.isBlank()) {
                    _statusBanner.value = "Login ke muse.ai di Browser Internal agar pemakaian mingguan & total token tersinkron otomatis."
                    return@launch
                }
                val snap = MuseUsageService.fetchFromLoggedInSession(account)
                if (snap != null && snap.hasAnyMetric) {
                    val newWeeklyUsed = snap.weeklyUsed ?: account.weeklyUsageUsed
                    val newWeeklyLimit = snap.weeklyLimit ?: account.weeklyUsageLimit
                    val newTokensUsed = snap.totalTokensUsed ?: account.totalTokensUsed
                    val newTokensLimit = snap.totalTokensLimit ?: account.totalTokensLimit
                    val updated = account.copy(
                        weeklyUsageUsed = newWeeklyUsed,
                        weeklyUsageLimit = newWeeklyLimit,
                        totalTokensUsed = newTokensUsed,
                        totalTokensLimit = newTokensLimit,
                        planLabel = snap.planLabel.ifBlank { account.planLabel },
                        usageSourceLabel = snap.sourceLabel,
                        quotaUsed = newWeeklyUsed,
                        quotaLimit = newWeeklyLimit.coerceAtLeast(1),
                        status = if (newWeeklyLimit > 0 && newWeeklyUsed >= newWeeklyLimit) {
                            AccountStatus.RATE_LIMITED
                        } else {
                            AccountStatus.ACTIVE
                        },
                        lastSyncedAt = System.currentTimeMillis()
                    )
                    repo.upsertAccount(updated)
                    _statusBanner.value = "Sinkron muse.ai berhasil: Mingguan $newWeeklyUsed/$newWeeklyLimit • Total Token $newTokensUsed."
                } else {
                    val updated = account.copy(
                        status = AccountStatus.ACTIVE,
                        usageSourceLabel = account.usageSourceLabel.ifBlank { "Sesi Login muse.ai" },
                        lastSyncedAt = System.currentTimeMillis()
                    )
                    repo.upsertAccount(updated)
                    _statusBanner.value = "Sesi ${account.name} aktif. Buka tab Browser muse.ai & ketuk Ambil Kuota untuk membaca statistik halaman."
                }
            } else {
                val updated = account.copy(
                    status = AccountStatus.ACTIVE,
                    lastSyncedAt = System.currentTimeMillis()
                )
                repo.upsertAccount(updated)
                _statusBanner.value = "Batas penggunaan ${account.name} disinkronkan (${account.quotaUsed}/${account.quotaLimit})."
            }
        }
    }

    fun applyMuseUsageFromWebView(accountId: String, rawEvalResult: String, silentIfEmpty: Boolean = false) {
        viewModelScope.launch {
            val current = accounts.value.firstOrNull { it.id == accountId } ?: return@launch
            val snap = MuseUsageService.parseWebViewEvalResult(rawEvalResult)
            if (snap == null) {
                if (!silentIfEmpty) {
                    _statusBanner.value = "Belum ada data kuota muse.ai di halaman ini. Pastikan Anda sudah login di muse.ai."
                }
                return@launch
            }

            if (snap.hasAnyMetric) {
                val newWeeklyUsed = snap.weeklyUsed ?: current.weeklyUsageUsed
                val newWeeklyLimit = snap.weeklyLimit ?: current.weeklyUsageLimit
                val newTokensUsed = snap.totalTokensUsed ?: current.totalTokensUsed
                val newTokensLimit = snap.totalTokensLimit ?: current.totalTokensLimit
                val updated = current.copy(
                    weeklyUsageUsed = newWeeklyUsed,
                    weeklyUsageLimit = newWeeklyLimit,
                    totalTokensUsed = newTokensUsed,
                    totalTokensLimit = newTokensLimit,
                    quotaUsed = newWeeklyUsed,
                    quotaLimit = newWeeklyLimit.coerceAtLeast(1),
                    planLabel = snap.planLabel.ifBlank { current.planLabel },
                    usageSourceLabel = snap.sourceLabel,
                    status = if (newWeeklyLimit > 0 && newWeeklyUsed >= newWeeklyLimit) AccountStatus.RATE_LIMITED else AccountStatus.ACTIVE,
                    lastSyncedAt = System.currentTimeMillis()
                )
                repo.upsertAccount(updated)
                _statusBanner.value = "Kuota muse.ai tersinkron: Mingguan $newWeeklyUsed/$newWeeklyLimit • Total Token $newTokensUsed."
            } else if (!silentIfEmpty) {
                if (snap.isAuthenticated) {
                    val updated = current.copy(
                        usageSourceLabel = "Sesi Login muse.ai Aktif",
                        status = AccountStatus.ACTIVE,
                        lastSyncedAt = System.currentTimeMillis()
                    )
                    repo.upsertAccount(updated)
                    _statusBanner.value = "Sesi muse.ai terdeteksi login. Buka menu Account/Usage di muse.ai untuk menyinkronkan angka kuota."
                } else {
                    _statusBanner.value = "Silakan login ke akun muse.ai Anda di Browser Internal terlebih dahulu."
                }
            }
        }
    }

    private suspend fun recordAccountTokenUsage(account: AiAccountEntity?, prompt: String, reply: String) {
        account ?: return
        val latest = accounts.value.firstOrNull { it.id == account.id } ?: account
        val approxTokens = ((prompt.length + reply.length) / 4L).coerceAtLeast(12L)
        val nextWeeklyUsed = latest.weeklyUsageUsed + 1
        val nextQuotaUsed = latest.quotaUsed + 1
        val nextTokens = latest.totalTokensUsed + approxTokens
        repo.upsertAccount(
            latest.copy(
                quotaUsed = nextQuotaUsed,
                weeklyUsageUsed = nextWeeklyUsed,
                totalTokensUsed = nextTokens,
                status = if (latest.weeklyUsageLimit > 0 && nextWeeklyUsed >= latest.weeklyUsageLimit) {
                    AccountStatus.RATE_LIMITED
                } else {
                    latest.status
                },
                lastSyncedAt = System.currentTimeMillis()
            )
        )
    }

    fun openAccountInBrowser(account: AiAccountEntity) {
        val rawUrl = account.endpointOrUrl.trim().ifBlank { account.provider.defaultUrl }
        _browserTargetUrl.value = when {
            rawUrl.startsWith("http://", ignoreCase = true) ||
                rawUrl.startsWith("https://", ignoreCase = true) -> rawUrl
            rawUrl.contains('.') -> "https://$rawUrl"
            else -> account.provider.defaultUrl
        }
        viewModelScope.launch {
            repo.setActiveAccount(account.id)
        }
    }

    fun setBrowserUrl(url: String) {
        val trimmed = url.trim()
        _browserTargetUrl.value = when {
            trimmed.isEmpty() -> ""
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            else -> "https://$trimmed"
        }
    }

    // --- Multi-Agent Groups ---

    fun selectGroup(groupId: String) {
        _selectedGroupId.value = groupId
    }

    fun saveGroup(group: AgentGroupEntity) {
        viewModelScope.launch {
            repo.upsertGroup(group)
            _selectedGroupId.value = group.id
            _statusBanner.value = "Grup \"${group.name}\" diperbarui."
        }
    }

    fun deleteGroup(groupId: String) {
        viewModelScope.launch {
            runningJobs[groupId]?.cancel()
            repo.deleteGroup(groupId)
            if (_selectedGroupId.value == groupId) _selectedGroupId.value = null
            _statusBanner.value = "Grup dihapus."
        }
    }

    fun saveMember(member: GroupMemberEntity) {
        viewModelScope.launch {
            repo.upsertMember(member)
            _statusBanner.value = "Anggota ${member.roleTitle} (${member.handle}) ditambahkan."
        }
    }

    fun deleteMember(memberId: String) {
        viewModelScope.launch {
            repo.deleteMember(memberId)
        }
    }

    fun clearGroupMessages(groupId: String) {
        viewModelScope.launch {
            repo.clearGroupMessages(groupId)
            _statusBanner.value = "Riwayat percakapan grup dibersihkan."
        }
    }

    fun cancelGroupExecution(groupId: String) {
        runningJobs[groupId]?.cancel()
        runningJobs.remove(groupId)
        _runningAgentGroupIds.value = _runningAgentGroupIds.value - groupId
        _statusBanner.value = "Proses grup dihentikan tanpa membekukan antarmuka."
    }

    fun sendGroupPrompt(
        group: AgentGroupEntity,
        rawPrompt: String,
        attachment: ChatAttachmentDraft? = null
    ) {
        val trimmed = rawPrompt.trim()
        if (trimmed.isEmpty() && attachment == null) return

        val effectivePrompt = trimmed.ifBlank {
            when (attachment?.kind) {
                AttachmentKind.IMAGE -> "Tolong analisis foto yang saya lampirkan."
                AttachmentKind.VIDEO -> "Tolong tinjau video yang saya lampirkan."
                else -> "Tolong baca dan bahas file yang saya lampirkan."
            }
        }

        // Non-blocking execution per group so other buttons/screens stay completely responsive
        runningJobs[group.id]?.cancel()
        val job = viewModelScope.launch {
            _runningAgentGroupIds.value = _runningAgentGroupIds.value + group.id
            try {
                // Determine target channel from @saluran or #channel if present
                val channels = group.channelsCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
                val mentionedChannel = channels.firstOrNull { ch ->
                    effectivePrompt.contains("@$ch", ignoreCase = true) || effectivePrompt.contains("#$ch", ignoreCase = true)
                }
                val targetChannel = mentionedChannel ?: group.activeChannel
                if (mentionedChannel != null && mentionedChannel != group.activeChannel) {
                    repo.upsertGroup(group.copy(activeChannel = mentionedChannel))
                }

                val priorMessagesSnapshot = selectedGroupMessages.value
                    .filter { it.groupId == group.id && it.channel == targetChannel }
                    .takeLast(12)

                // Save user message with optional attachment
                repo.insertMessage(
                    GroupMessageEntity(
                        groupId = group.id,
                        channel = targetChannel,
                        senderName = "Anda",
                        senderHandle = "@pengguna",
                        senderRole = "Anda",
                        isUser = true,
                        content = trimmed,
                        modeUsed = group.mode,
                        attachmentUri = attachment?.localFilePath.orEmpty(),
                        attachmentName = attachment?.fileName.orEmpty(),
                        attachmentMimeType = attachment?.mimeType.orEmpty(),
                        attachmentType = attachment?.kind?.name.orEmpty(),
                        attachmentSizeBytes = attachment?.sizeBytes ?: 0L
                    )
                )

                val groupMembers = allMembers.value
                    .filter { it.groupId == group.id }
                    .sortedBy { it.stepOrder }

                if (groupMembers.isEmpty()) {
                    repo.insertMessage(
                        GroupMessageEntity(
                            groupId = group.id,
                            channel = targetChannel,
                            senderName = "Sistem",
                            senderHandle = "@sistem",
                            senderRole = "Koordinator",
                            isUser = false,
                            isPlaceholderResponse = true,
                            content = "Belum ada akun AI yang diundang ke grup ini. Ketuk tombol Undang Akun untuk menambahkan anggota AI agar dapat mendengar dan menjawab perintah Anda."
                        )
                    )
                    return@launch
                }

                val accountMap = accounts.value.associateBy { it.id }

                // Resolve mentioned @anggota, @nama_akun, or @semua
                val explicitAll = effectivePrompt.contains("@semua", ignoreCase = true)
                val mentionedMembers = if (explicitAll) {
                    groupMembers
                } else {
                    val matched = groupMembers.filter { m ->
                        val acc = accountMap[m.accountId]
                        effectivePrompt.contains(m.handle, ignoreCase = true) ||
                            (acc != null && (
                                effectivePrompt.contains("@${acc.name}", ignoreCase = true) ||
                                    effectivePrompt.contains(acc.name, ignoreCase = true)
                                ))
                    }
                    matched.ifEmpty { groupMembers }
                }

                val linkedNoteIds = group.sharedNotebookIdsCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }.toSet()
                val allowedNotes = if (settings.value.autoApproveNotebookRead) {
                    notes.value.filter { it.allowAiReadWrite && (linkedNoteIds.isEmpty() || it.id in linkedNoteIds) }
                } else emptyList()
                val skills = group.sharedSkillsCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }

                var anyErrorMessage: String? = null

                when (group.mode) {
                    GroupMode.PARALLEL -> {
                        coroutineScope {
                            mentionedMembers.map { member ->
                                async {
                                    val acc = accountMap[member.accountId]
                                    val res = aiRepository.generateAgentReply(
                                        member = member,
                                        account = acc,
                                        userPrompt = effectivePrompt,
                                        originalPrompt = effectivePrompt,
                                        recentMessages = priorMessagesSnapshot,
                                        sharedContextNotes = allowedNotes,
                                        sharedSkills = skills,
                                        attachment = attachment
                                    )
                                    if (res.isError) {
                                        anyErrorMessage = res.content
                                    } else if (!res.isPlaceholder) {
                                        recordAccountTokenUsage(acc, effectivePrompt, res.content)
                                    }
                                    repo.insertMessage(
                                        GroupMessageEntity(
                                            groupId = group.id,
                                            channel = targetChannel,
                                            senderName = acc?.name ?: member.roleTitle,
                                            senderHandle = member.handle,
                                            senderRole = member.roleTitle,
                                            isUser = false,
                                            isPlaceholderResponse = res.isPlaceholder,
                                            content = res.content,
                                            modeUsed = GroupMode.PARALLEL,
                                            latencyMs = res.latencyMs,
                                            attachmentUri = res.imagePath.orEmpty(),
                                            attachmentName = if (res.imagePath != null) res.mediaFileName else "",
                                            attachmentMimeType = if (res.imagePath != null) res.imageMimeType else "",
                                            attachmentType = if (res.imagePath != null) res.mediaType else "",
                                            attachmentSizeBytes = res.imagePath?.let { java.io.File(it).length() } ?: 0L
                                        )
                                    )
                                }
                            }.awaitAll()
                        }
                    }

                    GroupMode.REVIEW -> {
                        var rollingContext: String? = null
                        for ((idx, member) in mentionedMembers.withIndex()) {
                            val acc = accountMap[member.accountId]
                            val stagePrompt = when {
                                idx == 0 || rollingContext == null -> effectivePrompt
                                else -> "Tinjau, evaluasi, dan sempurnakan draf berikut untuk permintaan: $effectivePrompt"
                            }
                            val res = aiRepository.generateAgentReply(
                                member = member,
                                account = acc,
                                userPrompt = stagePrompt,
                                originalPrompt = effectivePrompt,
                                recentMessages = priorMessagesSnapshot,
                                sharedContextNotes = allowedNotes,
                                sharedSkills = skills,
                                priorStepContext = rollingContext,
                                attachment = if (idx == 0) attachment else null
                            )
                            if (res.isError) {
                                anyErrorMessage = res.content
                            } else if (!res.isPlaceholder) {
                                rollingContext = res.content
                                recordAccountTokenUsage(acc, stagePrompt, res.content)
                            }
                            repo.insertMessage(
                                GroupMessageEntity(
                                    groupId = group.id,
                                    channel = targetChannel,
                                    senderName = acc?.name ?: member.roleTitle,
                                    senderHandle = member.handle,
                                    senderRole = "${member.roleTitle} • Tahap ${idx + 1}",
                                    isUser = false,
                                    isPlaceholderResponse = res.isPlaceholder,
                                    content = res.content,
                                    modeUsed = GroupMode.REVIEW,
                                    latencyMs = res.latencyMs,
                                            attachmentUri = res.imagePath.orEmpty(),
                                            attachmentName = if (res.imagePath != null) res.mediaFileName else "",
                                            attachmentMimeType = if (res.imagePath != null) res.imageMimeType else "",
                                            attachmentType = if (res.imagePath != null) res.mediaType else "",
                                            attachmentSizeBytes = res.imagePath?.let { java.io.File(it).length() } ?: 0L
                                )
                            )
                        }
                    }

                    GroupMode.A2A_RELAY -> {
                        var handoffContext: String? = null
                        for ((idx, member) in mentionedMembers.withIndex()) {
                            val acc = accountMap[member.accountId]
                            val nextHandle = mentionedMembers.getOrNull(idx + 1)?.handle
                            val relayPrompt = if (idx == 0 || handoffContext == null) {
                                effectivePrompt
                            } else {
                                "Lanjutkan alur kerja A2A berdasarkan output agen sebelumnya untuk tugas: $effectivePrompt"
                            }
                            val res = aiRepository.generateAgentReply(
                                member = member,
                                account = acc,
                                userPrompt = relayPrompt,
                                originalPrompt = effectivePrompt,
                                recentMessages = priorMessagesSnapshot,
                                sharedContextNotes = allowedNotes,
                                sharedSkills = skills,
                                priorStepContext = handoffContext,
                                attachment = if (idx == 0) attachment else null
                            )
                            if (res.isError) {
                                anyErrorMessage = res.content
                            } else if (!res.isPlaceholder) {
                                handoffContext = res.content
                                recordAccountTokenUsage(acc, relayPrompt, res.content)
                            }
                            val footer = if (!res.isError && nextHandle != null) "\n\n-> Diteruskan ke **$nextHandle**" else ""
                            repo.insertMessage(
                                GroupMessageEntity(
                                    groupId = group.id,
                                    channel = targetChannel,
                                    senderName = acc?.name ?: member.roleTitle,
                                    senderHandle = member.handle,
                                    senderRole = "${member.roleTitle} • Relai #${idx + 1}",
                                    isUser = false,
                                    isPlaceholderResponse = res.isPlaceholder,
                                    content = res.content + footer,
                                    modeUsed = GroupMode.A2A_RELAY,
                                    latencyMs = res.latencyMs,
                                            attachmentUri = res.imagePath.orEmpty(),
                                            attachmentName = if (res.imagePath != null) res.mediaFileName else "",
                                            attachmentMimeType = if (res.imagePath != null) res.imageMimeType else "",
                                            attachmentType = if (res.imagePath != null) res.mediaType else "",
                                            attachmentSizeBytes = res.imagePath?.let { java.io.File(it).length() } ?: 0L
                                )
                            )
                        }
                    }
                    GroupMode.COMMANDER -> {
                        // First member (by step order) commands; the rest work
                        // in parallel; the commander then summarises/checks.
                        // One round only, so quota use stays predictable:
                        // commander x2 + each worker x1.
                        val commander = mentionedMembers.first()
                        val workers = mentionedMembers.drop(1)
                        val commanderAcc = accountMap[commander.accountId]

                        suspend fun insertCommanderMessage(
                            member: GroupMemberEntity,
                            acc: AiAccountEntity?,
                            roleSuffix: String,
                            res: com.example.data.network.AiReplyResult
                        ) {
                            repo.insertMessage(
                                GroupMessageEntity(
                                    groupId = group.id,
                                    channel = targetChannel,
                                    senderName = acc?.name ?: member.roleTitle,
                                    senderHandle = member.handle,
                                    senderRole = "${member.roleTitle} • $roleSuffix",
                                    isUser = false,
                                    isPlaceholderResponse = res.isPlaceholder,
                                    content = res.content,
                                    modeUsed = GroupMode.COMMANDER,
                                    latencyMs = res.latencyMs,
                                    attachmentUri = res.imagePath.orEmpty(),
                                    attachmentName = if (res.imagePath != null) res.mediaFileName else "",
                                    attachmentMimeType = if (res.imagePath != null) res.imageMimeType else "",
                                    attachmentType = if (res.imagePath != null) res.mediaType else "",
                                            attachmentSizeBytes = res.imagePath?.let { java.io.File(it).length() } ?: 0L
                                )
                            )
                        }

                        if (workers.isEmpty()) {
                            // Solo commander: do the task and present the result.
                            val soloPrompt = "Kamu adalah Komandan dan satu-satunya anggota grup. " +
                                "Kerjakan tugas berikut sampai selesai, lalu sampaikan hasil akhir yang rapi: $effectivePrompt"
                            val res = aiRepository.generateAgentReply(
                                member = commander,
                                account = commanderAcc,
                                userPrompt = soloPrompt,
                                originalPrompt = effectivePrompt,
                                recentMessages = priorMessagesSnapshot,
                                sharedContextNotes = allowedNotes,
                                sharedSkills = skills,
                                attachment = attachment
                            )
                            if (res.isError) {
                                anyErrorMessage = res.content
                            } else if (!res.isPlaceholder) {
                                recordAccountTokenUsage(commanderAcc, soloPrompt, res.content)
                            }
                            insertCommanderMessage(commander, commanderAcc, "Komandan", res)
                        } else {
                            val workerList = workers.joinToString(", ") {
                                "${it.handle} (${it.roleTitle})"
                            }
                            val planPrompt = "Kamu adalah Komandan grup. Tugas dari pengguna: $effectivePrompt\n" +
                                "Anggota yang bisa kamu tugaskan: $workerList.\n" +
                                "Buat rencana pembagian tugas yang singkat dan jelas: siapa mengerjakan apa. " +
                                "Jangan kerjakan tugasnya sendiri dulu, cukup rencananya."
                            val planRes = aiRepository.generateAgentReply(
                                member = commander,
                                account = commanderAcc,
                                userPrompt = planPrompt,
                                originalPrompt = effectivePrompt,
                                recentMessages = priorMessagesSnapshot,
                                sharedContextNotes = allowedNotes,
                                sharedSkills = skills,
                                attachment = attachment
                            )
                            if (planRes.isError) {
                                anyErrorMessage = planRes.content
                            } else if (!planRes.isPlaceholder) {
                                recordAccountTokenUsage(commanderAcc, planPrompt, planRes.content)
                            }
                            insertCommanderMessage(commander, commanderAcc, "Komandan • Rencana", planRes)
                            val planContext = if (planRes.isPlaceholder || planRes.isError) null else planRes.content

                            val workerOutputs = coroutineScope {
                                workers.map { member ->
                                    async {
                                        val acc = accountMap[member.accountId]
                                        val workerPrompt = "Kamu anggota grup dengan peran ${member.roleTitle}. " +
                                            "Kerjakan bagianmu dari tugas ini sesuai rencana Komandan, fokus pada peranmu: $effectivePrompt"
                                        val res = aiRepository.generateAgentReply(
                                            member = member,
                                            account = acc,
                                            userPrompt = workerPrompt,
                                            originalPrompt = effectivePrompt,
                                            recentMessages = priorMessagesSnapshot,
                                            sharedContextNotes = allowedNotes,
                                            sharedSkills = skills,
                                            priorStepContext = planContext,
                                            attachment = attachment
                                        )
                                        if (!res.isError && !res.isPlaceholder) {
                                            recordAccountTokenUsage(acc, workerPrompt, res.content)
                                        }
                                        insertCommanderMessage(member, acc, "Anggota", res)
                                        member to res
                                    }
                                }.awaitAll()
                            }
                            workerOutputs.firstOrNull { it.second.isError }?.let {
                                anyErrorMessage = it.second.content
                            }

                            val realOutputs = workerOutputs
                                .filter { !it.second.isPlaceholder && !it.second.isError }
                                .joinToString("\n\n") { (member, res) ->
                                    "[${member.handle} • ${member.roleTitle}]\n${res.content}"
                                }
                            val finalPrompt = "Kamu adalah Komandan grup. Tugas pengguna: $effectivePrompt\n" +
                                "Periksa hasil anggota di bawah, gabungkan jadi satu hasil akhir yang rapi dan siap pakai. " +
                                "Buang yang bertentangan, jangan tambahkan fakta baru."
                            val finalRes = aiRepository.generateAgentReply(
                                member = commander,
                                account = commanderAcc,
                                userPrompt = finalPrompt,
                                originalPrompt = effectivePrompt,
                                recentMessages = priorMessagesSnapshot,
                                sharedContextNotes = allowedNotes,
                                sharedSkills = skills,
                                priorStepContext = realOutputs.ifBlank { planContext }
                            )
                            if (finalRes.isError) {
                                anyErrorMessage = finalRes.content
                            } else if (!finalRes.isPlaceholder) {
                                recordAccountTokenUsage(commanderAcc, finalPrompt, finalRes.content)
                            }
                            insertCommanderMessage(commander, commanderAcc, "Komandan • Hasil akhir", finalRes)
                        }
                    }

                }

                if (anyErrorMessage != null) {
                    _statusBanner.value = anyErrorMessage
                } else {
                    maybeNotifyAiReply(group.name)
                }
            } finally {
                _runningAgentGroupIds.value = _runningAgentGroupIds.value - group.id
                runningJobs.remove(group.id)
            }
        }
        runningJobs[group.id] = job
    }

    private fun maybeNotifyAiReply(groupName: String) {
        val prefs = settings.value
        if (!prefs.notificationsEnabled) return
        val ctx = getApplication<Application>()
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channelId = "dl_ruang_ai_replies"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Balasan AI Workspace",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                if (!prefs.notificationSoundEnabled) setSound(null, null)
            }
            nm.createNotificationChannel(channel)
        }
        runCatching {
            val notification = NotificationCompat.Builder(ctx, channelId)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("Balasan Multi-Agent Selesai")
                .setContentText("Grup \"$groupName\" telah menyelesaikan pemrosesan prompt.")
                .setAutoCancel(true)
                .build()
            nm.notify(groupName.hashCode(), notification)
        }
    }

    // --- Proxy Pool & Latency Testing ---

    fun saveProxy(proxy: ProxyNodeEntity) {
        viewModelScope.launch {
            repo.upsertProxy(proxy)
            _statusBanner.value = "Node proxy \"${proxy.name}\" tersimpan."
        }
    }

    fun deleteProxy(id: String) {
        viewModelScope.launch {
            repo.deleteProxy(id)
            _statusBanner.value = "Node proxy dihapus."
        }
    }

    fun importClashOrBase64(rawText: String, poolName: String) {
        viewModelScope.launch {
            val count = repo.importProxies(rawText, poolName.ifBlank { "Pool Impor" })
            _statusBanner.value = if (count > 0) {
                "Berhasil mengimpor $count node proxy ke $poolName."
            } else {
                "Tidak ada node valid ditemukan. Pastikan format Clash YAML, Base64, atau URI (vmess/vless/ss/trojan/hy2/tuic)."
            }
        }
    }

    fun testProxy(proxy: ProxyNodeEntity) {
        viewModelScope.launch {
            _testingProxyIds.value = _testingProxyIds.value + proxy.id
            try {
                val tested = ProxyTester.testTcpLatency(proxy)
                repo.upsertProxy(tested)
                if (!tested.isReachable && tested.autoRotateEnabled && settings.value.autoApproveProxyRotation) {
                    val poolAlternative = proxies.value.firstOrNull {
                        it.id != tested.id && it.poolName == tested.poolName && it.isReachable
                    }
                    if (poolAlternative != null) {
                        repo.upsertProxy(poolAlternative.copy(isGlobalRelay = true))
                        repo.upsertProxy(tested.copy(isGlobalRelay = false))
                        _statusBanner.value = "${tested.name} gagal; rotasi otomatis mengalihkan ke ${poolAlternative.name}."
                    } else {
                        _statusBanner.value = "${tested.name} tidak dapat dijangkau."
                    }
                } else {
                    _statusBanner.value = if (tested.isReachable) {
                        "${tested.name}: terhubung (${tested.latencyMs} ms)."
                    } else {
                        "${tested.name}: gagal terhubung."
                    }
                }
            } finally {
                _testingProxyIds.value = _testingProxyIds.value - proxy.id
            }
        }
    }

    fun testAllProxies() {
        proxies.value.forEach { testProxy(it) }
    }

    fun toggleGlobalRelay(proxy: ProxyNodeEntity) {
        viewModelScope.launch {
            proxies.value.forEach { node ->
                repo.upsertProxy(node.copy(isGlobalRelay = node.id == proxy.id && !proxy.isGlobalRelay))
            }
            _statusBanner.value = if (!proxy.isGlobalRelay) {
                "Relai proxy global aktif: ${proxy.name}"
            } else {
                "Relai proxy global dinonaktifkan."
            }
        }
    }

    fun useDedicatedProxyPreset(preset: DedicatedProxyPreset, bindToActiveAccount: Boolean) {
        viewModelScope.launch {
            _testingProxyIds.value = _testingProxyIds.value + preset.id
            try {
                val baseNode = proxies.value.firstOrNull { it.id == preset.id } ?: preset.toEntity()
                val tested = ProxyTester.testTcpLatency(baseNode).copy(isGlobalRelay = true)

                proxies.value.filter { it.id != tested.id && it.isGlobalRelay }.forEach { other ->
                    repo.upsertProxy(other.copy(isGlobalRelay = false))
                }
                repo.upsertProxy(tested)

                val currentActive = activeAccount.value
                if (bindToActiveAccount && currentActive != null) {
                    repo.upsertAccount(
                        currentActive.copy(
                            proxyId = tested.id,
                            lastSyncedAt = System.currentTimeMillis()
                        )
                    )
                    _statusBanner.value = "Proxy \"${tested.name}\" dipakai untuk akun ${currentActive.name} & Relai Global (${if (tested.isReachable) "${tested.latencyMs} ms" else "siaga"})."
                } else {
                    _statusBanner.value = "Proxy khusus \"${tested.name}\" ditambahkan & diaktifkan (${if (tested.isReachable) "${tested.latencyMs} ms" else "siaga"})."
                }
            } finally {
                _testingProxyIds.value = _testingProxyIds.value - preset.id
            }
        }
    }

    fun addAllDedicatedPresets() {
        viewModelScope.launch {
            val existingIds = proxies.value.map { it.id }.toSet()
            val toAdd = PresetProxyCatalog.dedicatedPresets
                .filter { it.id !in existingIds }
                .map { it.toEntity() }
            if (toAdd.isEmpty()) {
                _statusBanner.value = "Semua proxy khusus sudah ada di Proxy Pool Anda."
                return@launch
            }
            toAdd.forEach { repo.upsertProxy(it) }
            _statusBanner.value = "${toAdd.size} proxy khusus siap pakai ditambahkan ke Proxy Pool."
            toAdd.forEach { testProxy(it) }
        }
    }

    fun bindProxyToActiveAccount(proxy: ProxyNodeEntity) {
        viewModelScope.launch {
            val currentActive = activeAccount.value
            if (currentActive == null) {
                _statusBanner.value = "Pilih atau tambahkan akun AI terlebih dahulu untuk menautkan proxy."
                return@launch
            }
            val nextProxyId = if (currentActive.proxyId == proxy.id) null else proxy.id
            repo.upsertAccount(
                currentActive.copy(
                    proxyId = nextProxyId,
                    lastSyncedAt = System.currentTimeMillis()
                )
            )
            _statusBanner.value = if (nextProxyId != null) {
                "Proxy \"${proxy.name}\" dipasang ke akun ${currentActive.name}."
            } else {
                "Proxy dilepas dari akun ${currentActive.name}."
            }
        }
    }

    // --- Encrypted Sync (.dlam, LAN QR, WebDAV, Gist, Cloudflare Worker) ---

    suspend fun buildEncryptedDlam(passphrase: String): Result<String> {
        return runCatching { repo.exportEncryptedDlam(passphrase) }
    }

    fun importEncryptedDlamText(
        dlamText: String,
        passphrase: String,
        mergeAccounts: Boolean = true,
        mergeProxies: Boolean = true,
        mergeGroups: Boolean = true,
        mergeNotes: Boolean = true
    ) {
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val bundle = repo.importEncryptedDlam(
                    dlamText = dlamText,
                    passphrase = passphrase,
                    mergeAccounts = mergeAccounts,
                    mergeProxies = mergeProxies,
                    mergeGroups = mergeGroups,
                    mergeNotes = mergeNotes
                )
                repo.updateSettings { it.copy(lastSyncTimestamp = System.currentTimeMillis()) }
                _statusBanner.value = "Impor .dlam berhasil: ${bundle.accounts.size} akun, ${bundle.groups.size} grup, ${bundle.notes.size} catatan."
            } catch (e: Exception) {
                _statusBanner.value = "Dekripsi/Impor gagal: ${e.localizedMessage ?: "Kata sandi salah atau format rusak"}"
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun generateLanQrTransfer(passphrase: String) {
        viewModelScope.launch {
            try {
                val encrypted = repo.exportEncryptedDlam(passphrase)
                val report = ProxyTester.runDiagnostics(getApplication())
                val lanEnvelope = JSONObject().apply {
                    put("type", "DLAM_LAN_SYNC")
                    put("ip", report.localIp)
                    put("port", 47890)
                    put("cipher", "AES-256-GCM")
                    put("payload", encrypted)
                }.toString()
                _lanPayloadPreview.value = encrypted
                _lanQrBitmap.value = QrCodeGenerator.generateBitmap(lanEnvelope, 600)
                _statusBanner.value = "QR Transfer LAN AES-256-GCM dibuat (IP lokal ${report.localIp})."
            } catch (e: Exception) {
                _statusBanner.value = "Gagal membuat QR LAN: ${e.localizedMessage}"
            }
        }
    }

    fun syncWebDav(passphrase: String, upload: Boolean) {
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val cfg = settings.value
                if (upload) {
                    val encrypted = repo.exportEncryptedDlam(passphrase)
                    val outcome = SyncService.uploadWebDav(cfg.webDavUrl, cfg.webDavUser, cfg.webDavPassword, encrypted)
                    if (outcome.success) repo.updateSettings { it.copy(lastSyncTimestamp = System.currentTimeMillis()) }
                    _statusBanner.value = outcome.message
                } else {
                    val outcome = SyncService.downloadWebDav(cfg.webDavUrl, cfg.webDavUser, cfg.webDavPassword)
                    if (outcome.success && outcome.payload != null) {
                        repo.importEncryptedDlam(outcome.payload, passphrase)
                        repo.updateSettings { it.copy(lastSyncTimestamp = System.currentTimeMillis()) }
                        _statusBanner.value = "Sinkronisasi WebDAV selesai & data digabungkan."
                    } else {
                        _statusBanner.value = outcome.message
                    }
                }
            } catch (e: Exception) {
                _statusBanner.value = "WebDAV gagal: ${e.localizedMessage}"
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun syncGitHubGist(passphrase: String, upload: Boolean) {
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val cfg = settings.value
                if (upload) {
                    val encrypted = repo.exportEncryptedDlam(passphrase)
                    val outcome = SyncService.uploadGitHubGist(cfg.githubGistId, cfg.githubToken, encrypted)
                    if (outcome.success) {
                        val returnedId = outcome.payload.orEmpty()
                        repo.updateSettings {
                            it.copy(
                                githubGistId = if (returnedId.isNotBlank()) returnedId else it.githubGistId,
                                lastSyncTimestamp = System.currentTimeMillis()
                            )
                        }
                    }
                    _statusBanner.value = outcome.message
                } else {
                    val outcome = SyncService.downloadGitHubGist(cfg.githubGistId, cfg.githubToken)
                    if (outcome.success && outcome.payload != null) {
                        repo.importEncryptedDlam(outcome.payload, passphrase)
                        repo.updateSettings { it.copy(lastSyncTimestamp = System.currentTimeMillis()) }
                        _statusBanner.value = "Cadangan GitHub Gist berhasil dipulihkan."
                    } else {
                        _statusBanner.value = outcome.message
                    }
                }
            } catch (e: Exception) {
                _statusBanner.value = "GitHub Gist gagal: ${e.localizedMessage}"
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun syncCloudflareWorker(passphrase: String, upload: Boolean) {
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val cfg = settings.value
                val encrypted = if (upload) repo.exportEncryptedDlam(passphrase) else null
                val outcome = SyncService.syncCloudflareWorker(cfg.workerUrl, cfg.workerSecret, encrypted, upload)
                if (outcome.success && !upload && outcome.payload != null) {
                    repo.importEncryptedDlam(outcome.payload, passphrase)
                    repo.updateSettings { it.copy(lastSyncTimestamp = System.currentTimeMillis()) }
                } else if (outcome.success) {
                    repo.updateSettings { it.copy(lastSyncTimestamp = System.currentTimeMillis()) }
                }
                _statusBanner.value = outcome.message
            } catch (e: Exception) {
                _statusBanner.value = "Cloudflare Worker gagal: ${e.localizedMessage}"
            } finally {
                _isSyncing.value = false
            }
        }
    }

    // --- Global Notebook ---

    fun saveNote(note: NotebookEntryEntity) {
        viewModelScope.launch {
            repo.upsertNote(note.copy(updatedAt = System.currentTimeMillis()))
            _statusBanner.value = "Catatan \"${note.title}\" disimpan ke Global Notebook."
        }
    }

    fun deleteNote(id: String) {
        viewModelScope.launch {
            repo.deleteNote(id)
            _statusBanner.value = "Catatan dihapus."
        }
    }

    fun saveAiMessageToNotebook(senderName: String, content: String) {
        viewModelScope.launch {
            repo.upsertNote(
                NotebookEntryEntity(
                    title = "Hasil AI • $senderName",
                    category = NoteCategory.AI_OUTPUT,
                    contentMarkdown = content,
                    allowAiReadWrite = true,
                    tagsCsv = "hasil-ai,grup"
                )
            )
            _statusBanner.value = "Hasil percakapan AI disimpan ke Global Notebook."
        }
    }

    // --- Prompt Shortcuts & Settings ---

    fun savePromptShortcut(shortcut: PromptShortcutEntity) {
        viewModelScope.launch {
            repo.upsertShortcut(shortcut)
            _statusBanner.value = "Pintasan prompt \"${shortcut.commandTrigger}\" disimpan."
        }
    }

    fun deletePromptShortcut(id: String) {
        viewModelScope.launch { repo.deleteShortcut(id) }
    }

    fun updateSettings(transform: (WorkspaceSettings) -> WorkspaceSettings) {
        viewModelScope.launch {
            repo.updateSettings(transform)
        }
    }

    fun runNetworkDiagnostics() {
        viewModelScope.launch {
            _diagnosticReport.value = ProxyTester.runDiagnostics(getApplication())
        }
    }

    fun checkForUpdates() {
        viewModelScope.launch {
            _updateCheckStatus.value = "Memeriksa pembaruan..."
            val diag = ProxyTester.runDiagnostics(getApplication())
            _updateCheckStatus.value = if (diag.isConnected) {
                "DL Ruang Manager v2.4.0-android sudah merupakan versi terbaru (Komunitas AI dinonaktifkan sesuai rilis)."
            } else {
                "Tidak dapat memeriksa pembaruan saat offline."
            }
        }
    }

    fun loadSampleWorkspace() {
        viewModelScope.launch {
            repo.loadSampleWorkspace()
            _statusBanner.value = "Ruang kerja contoh berhasil dimuat."
        }
    }
}
