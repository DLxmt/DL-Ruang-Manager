package com.example.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewFeature
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.ui.components.QuickSwitcherBar
import com.example.ui.screens.AccountsScreen
import com.example.ui.screens.BrowserScreen
import com.example.ui.screens.MultiAgentScreen
import com.example.ui.screens.NetworkSyncScreen
import com.example.ui.screens.NotebookScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.DlRuangTheme
import com.example.ui.viewmodel.WorkspaceViewModel

object Routes {
    const val ACCOUNTS = "accounts"
    const val GROUPS = "groups"
    const val NETWORK = "network"
    const val NOTEBOOK = "notebook"
    const val BROWSER = "browser"
    const val SETTINGS = "settings"
}

private data class NavDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val PRIMARY_DESTINATIONS = listOf(
    NavDestination(Routes.ACCOUNTS, "Akun AI", Icons.Filled.ManageAccounts, Icons.Outlined.ManageAccounts),
    NavDestination(Routes.GROUPS, "Grup AI", Icons.Filled.Groups, Icons.Outlined.Groups),
    NavDestination(Routes.NETWORK, "Proxy & Sync", Icons.Filled.Hub, Icons.Outlined.Hub),
    NavDestination(Routes.NOTEBOOK, "Notebook", Icons.Filled.Book, Icons.Outlined.Book),
    NavDestination(Routes.BROWSER, "Browser", Icons.Filled.Language, Icons.Outlined.Language)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DlRuangApp(viewModel: WorkspaceViewModel) {
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val activeAccount by viewModel.activeAccount.collectAsStateWithLifecycle()
    val groups by viewModel.groups.collectAsStateWithLifecycle()
    val selectedGroup by viewModel.selectedGroup.collectAsStateWithLifecycle()
    val allMembers by viewModel.allMembers.collectAsStateWithLifecycle()
    val selectedGroupMessages by viewModel.selectedGroupMessages.collectAsStateWithLifecycle()
    val proxies by viewModel.proxies.collectAsStateWithLifecycle()
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val shortcuts by viewModel.shortcuts.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val quickFilter by viewModel.quickSwitcherFilter.collectAsStateWithLifecycle()
    val quickQuery by viewModel.quickSwitcherQuery.collectAsStateWithLifecycle()
    val browserUrl by viewModel.browserTargetUrl.collectAsStateWithLifecycle()
    val pendingLoginAccountId by viewModel.pendingLoginAccountId.collectAsStateWithLifecycle()
    val openBrowserEvent by viewModel.openBrowserEvent.collectAsStateWithLifecycle()
    val returnDashboardEvent by viewModel.returnDashboardEvent.collectAsStateWithLifecycle()
    val evictedSessionKeys by viewModel.evictedSessionKeys.collectAsStateWithLifecycle()
    val runningGroupIds by viewModel.runningAgentGroupIds.collectAsStateWithLifecycle()
    val testingProxyIds by viewModel.testingProxyIds.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val lanQrBitmap by viewModel.lanQrBitmap.collectAsStateWithLifecycle()
    val lanPayloadPreview by viewModel.lanPayloadPreview.collectAsStateWithLifecycle()
    val diagnosticReport by viewModel.diagnosticReport.collectAsStateWithLifecycle()
    val updateCheckStatus by viewModel.updateCheckStatus.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: Routes.ACCOUNTS
    var showQuickSwitcher by remember { mutableStateOf(true) }
    val webViewCache = remember { mutableStateMapOf<String, WebView>() }
    var activeFallbackSessionKey by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(openBrowserEvent) {
        if (openBrowserEvent > 0) {
            navController.navigate(Routes.BROWSER) {
                popUpTo(Routes.ACCOUNTS) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    LaunchedEffect(returnDashboardEvent) {
        if (returnDashboardEvent > 0) {
            navController.navigate(Routes.ACCOUNTS) {
                popUpTo(Routes.ACCOUNTS) { inclusive = false }
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(evictedSessionKeys) {
        if (evictedSessionKeys.isEmpty()) return@LaunchedEffect
        evictedSessionKeys.forEach { key ->
            webViewCache.remove(key)?.let { wv ->
                wv.stopLoading()
                (wv.parent as? ViewGroup)?.removeView(wv)
                wv.destroy()
            }
            val profileName = key.substringAfter(":", "")
            if (profileName.isNotBlank() && WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                runCatching { ProfileStore.getInstance().deleteProfile(profileName) }
            } else if (activeFallbackSessionKey == key) {
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().flush()
                WebStorage.getInstance().deleteAllData()
                activeFallbackSessionKey = null
            }
        }
        viewModel.consumeEvictedSessionKeys()
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewCache.values.forEach { wv ->
                wv.stopLoading()
                (wv.parent as? ViewGroup)?.removeView(wv)
                wv.destroy()
            }
            webViewCache.clear()
        }
    }

    val baseDensity = LocalDensity.current
    val scaledDensity = remember(baseDensity, settings.displayScale) {
        Density(
            density = baseDensity.density * settings.displayScale,
            fontScale = baseDensity.fontScale
        )
    }

    DlRuangTheme(
        themeMode = settings.themeMode,
        dynamicColor = settings.dynamicColors
    ) {
        CompositionLocalProvider(LocalDensity provides scaledDensity) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown && (event.isCtrlPressed || event.isMetaPressed)) {
                            val digit = when (event.key) {
                                Key.One -> 1
                                Key.Two -> 2
                                Key.Three -> 3
                                Key.Four -> 4
                                Key.Five -> 5
                                Key.Six -> 6
                                Key.Seven -> 7
                                Key.Eight -> 8
                                Key.Nine -> 9
                                else -> 0
                            }
                            if (digit in 1..9) {
                                viewModel.selectAccountByShortcut(digit)
                                return@onPreviewKeyEvent true
                            }
                            if (event.key == Key.K) {
                                showQuickSwitcher = !showQuickSwitcher
                                return@onPreviewKeyEvent true
                            }
                        }
                        false
                    }
            ) {
                val useNavigationRail = maxWidth >= 640.dp
                val isSettingsScreen = currentRoute == Routes.SETTINGS
                val isBrowserScreen = currentRoute == Routes.BROWSER
                val isBrowserActivePage = isBrowserScreen && browserUrl.isNotBlank()

                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    topBar = {
                        if (!isSettingsScreen && !isBrowserScreen) {
                            Column {
                                TopAppBar(
                                    title = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Image(
                                                painter = painterResource(id = R.drawable.ic_dl_ruang_logo),
                                                contentDescription = "Logo DL Ruang Manager",
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(RoundedCornerShape(9.dp))
                                            )
                                            Column {
                                                Text(
                                                    text = "DL Ruang Manager",
                                                    style = MaterialTheme.typography.titleLarge,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                activeAccount?.let { acc ->
                                                    Text(
                                                        text = "${acc.name} • ${acc.provider.shortCode}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    actions = {
                                        IconButton(
                                            onClick = { navController.navigate(Routes.SETTINGS) },
                                            modifier = Modifier.testTag("open_settings_btn")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Settings,
                                                contentDescription = "Pengaturan"
                                            )
                                        }
                                    },
                                    colors = TopAppBarDefaults.topAppBarColors(
                                        containerColor = MaterialTheme.colorScheme.surface
                                    )
                                )
                                if (showQuickSwitcher && currentRoute != Routes.GROUPS) {
                                    QuickSwitcherBar(
                                        accounts = accounts,
                                        activeAccount = activeAccount,
                                        selectedFilter = quickFilter,
                                        searchQuery = quickQuery,
                                        onSelectAccount = { acc -> viewModel.selectAccount(acc) },
                                        onFilterChange = { viewModel.setQuickSwitcherFilter(it) },
                                        onQueryChange = { viewModel.setQuickSwitcherQuery(it) }
                                    )
                                }
                            }
                        }
                    },
                    bottomBar = {
                        if (!useNavigationRail && !isSettingsScreen && !isBrowserActivePage) {
                            NavigationBar {
                                PRIMARY_DESTINATIONS.forEach { dest ->
                                    val selected = currentRoute == dest.route
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {
                                            navController.navigate(dest.route) {
                                                popUpTo(Routes.ACCOUNTS) { saveState = true }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.label
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = dest.label,
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontSize = 10.sp,
                                                    lineHeight = 12.sp,
                                                    letterSpacing = (-0.25).sp
                                                ),
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Visible,
                                                textAlign = TextAlign.Center
                                            )
                                        },
                                        modifier = Modifier.testTag("nav_${dest.route}")
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .consumeWindowInsets(innerPadding)
                    ) {
                        if (useNavigationRail && !isSettingsScreen && !isBrowserActivePage) {
                            NavigationRail(modifier = Modifier.fillMaxHeight()) {
                                PRIMARY_DESTINATIONS.forEach { dest ->
                                    val selected = currentRoute == dest.route
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = {
                                            navController.navigate(dest.route) {
                                                popUpTo(Routes.ACCOUNTS) { saveState = true }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.label
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = dest.label,
                                                maxLines = 1,
                                                softWrap = false,
                                                textAlign = TextAlign.Center
                                            )
                                        },
                                        modifier = Modifier.testTag("rail_${dest.route}")
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .imePadding()
                        ) {
                            NavHost(
                                navController = navController,
                                startDestination = Routes.ACCOUNTS
                            ) {
                                composable(Routes.ACCOUNTS) {
                                    AccountsScreen(
                                        accounts = accounts,
                                        activeAccount = activeAccount,
                                        proxies = proxies,
                                        onSelectAccount = { viewModel.selectAccount(it) },
                                        onSaveAccount = { viewModel.saveAccount(it) },
                                        onDeleteAccount = { viewModel.deleteAccount(it) },
                                        onSyncUsage = { viewModel.syncAccountUsage(it) },
                                        onOpenBrowser = { acc ->
                                            viewModel.openAccountInBrowser(acc)
                                            navController.navigate(Routes.BROWSER) {
                                                popUpTo(Routes.ACCOUNTS) { saveState = true }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        onResetSession = { viewModel.resetAccountSession(it) },
                                        onLoadSampleWorkspace = { viewModel.loadSampleWorkspace() }
                                    )
                                }

                                composable(Routes.GROUPS) {
                                    MultiAgentScreen(
                                        groups = groups,
                                        selectedGroup = selectedGroup,
                                        allMembers = allMembers,
                                        messages = selectedGroupMessages,
                                        accounts = accounts,
                                        notes = notes,
                                        shortcuts = shortcuts,
                                        runningGroupIds = runningGroupIds,
                                        onSelectGroup = { viewModel.selectGroup(it) },
                                        onSaveGroup = { viewModel.saveGroup(it) },
                                        onDeleteGroup = { viewModel.deleteGroup(it) },
                                        onSaveMember = { viewModel.saveMember(it) },
                                        onDeleteMember = { viewModel.deleteMember(it) },
                                        onSendPrompt = { grp, text, attachment ->
                                            viewModel.sendGroupPrompt(grp, text, attachment)
                                        },
                                        onCancelExecution = { viewModel.cancelGroupExecution(it) },
                                        onClearMessages = { viewModel.clearGroupMessages(it) },
                                        onSaveMessageToNotebook = { sender, content ->
                                            viewModel.saveAiMessageToNotebook(sender, content)
                                        },
                                        onLoadSampleWorkspace = { viewModel.loadSampleWorkspace() }
                                    )
                                }

                                composable(Routes.NETWORK) {
                                    NetworkSyncScreen(
                                        proxies = proxies,
                                        activeAccount = activeAccount,
                                        testingProxyIds = testingProxyIds,
                                        settings = settings,
                                        isSyncing = isSyncing,
                                        lanQrBitmap = lanQrBitmap,
                                        lanPayloadPreview = lanPayloadPreview,
                                        onSaveProxy = { viewModel.saveProxy(it) },
                                        onDeleteProxy = { viewModel.deleteProxy(it) },
                                        onImportClash = { raw, pool -> viewModel.importClashOrBase64(raw, pool) },
                                        onTestProxy = { viewModel.testProxy(it) },
                                        onTestAllProxies = { viewModel.testAllProxies() },
                                        onToggleGlobalRelay = { viewModel.toggleGlobalRelay(it) },
                                        onUseDedicatedPreset = { preset, bindToAccount ->
                                            viewModel.useDedicatedProxyPreset(preset, bindToAccount)
                                        },
                                        onAddAllDedicatedPresets = { viewModel.addAllDedicatedPresets() },
                                        onBindProxyToActiveAccount = { viewModel.bindProxyToActiveAccount(it) },
                                        onUpdateSettings = { viewModel.updateSettings(it) },
                                        onBuildDlam = { pass -> viewModel.buildEncryptedDlam(pass) },
                                        onImportDlamText = { txt, pass, a, p, g, n ->
                                            viewModel.importEncryptedDlamText(txt, pass, a, p, g, n)
                                        },
                                        onGenerateLanQr = { pass -> viewModel.generateLanQrTransfer(pass) },
                                        onSyncWebDav = { pass, up -> viewModel.syncWebDav(pass, up) },
                                        onSyncGist = { pass, up -> viewModel.syncGitHubGist(pass, up) },
                                        onSyncWorker = { pass, up -> viewModel.syncCloudflareWorker(pass, up) },
                                        onShowStatus = { viewModel.showStatus(it) }
                                    )
                                }

                                composable(Routes.NOTEBOOK) {
                                    NotebookScreen(
                                        notes = notes,
                                        onSaveNote = { viewModel.saveNote(it) },
                                        onDeleteNote = { viewModel.deleteNote(it) }
                                    )
                                }

                                composable(Routes.BROWSER) {
                                    BrowserScreen(
                                        targetUrl = browserUrl,
                                        activeAccount = activeAccount,
                                        pendingLoginAccountId = pendingLoginAccountId,
                                        cachedWebViews = webViewCache,
                                        activeFallbackSessionKey = activeFallbackSessionKey,
                                        onFallbackSessionKeyChange = { activeFallbackSessionKey = it },
                                        onCacheWebView = { sessionKey, webView ->
                                            if (webView == null) {
                                                webViewCache.remove(sessionKey)
                                            } else {
                                                if (webViewCache.size >= 4 && sessionKey !in webViewCache) {
                                                    val oldestKey = webViewCache.keys.firstOrNull { it != sessionKey }
                                                    if (oldestKey != null) {
                                                        webViewCache.remove(oldestKey)?.let { oldWv ->
                                                            oldWv.stopLoading()
                                                            (oldWv.parent as? ViewGroup)?.removeView(oldWv)
                                                            oldWv.destroy()
                                                        }
                                                    }
                                                }
                                                webViewCache[sessionKey] = webView
                                            }
                                        },
                                        onSaveAccountCookies = { accountId, cookies ->
                                            viewModel.updateAccountCookies(accountId, cookies)
                                        },
                                        onResetAccountSession = { acc ->
                                            viewModel.resetAccountSession(acc)
                                        },
                                        onSyncMuseUsage = { accountId, rawEvalResult, silentIfEmpty ->
                                            viewModel.applyMuseUsageFromWebView(accountId, rawEvalResult, silentIfEmpty)
                                        },
                                        onPageFinishedCheck = { accountId, pageUrl, cookies, rawEval ->
                                            viewModel.handleBrowserPageFinished(accountId, pageUrl, cookies, rawEval)
                                        },
                                        onFinishLoginToDashboard = { accountId, cookies, rawEval ->
                                            viewModel.completeWebLoginAndReturnToDashboard(accountId, cookies, rawEval)
                                        },
                                        onUrlChange = { viewModel.setBrowserUrl(it) },
                                        onCloseBrowser = {
                                            navController.navigate(Routes.ACCOUNTS) {
                                                popUpTo(Routes.ACCOUNTS) { inclusive = true }
                                            }
                                        },
                                        onShowStatus = { viewModel.showStatus(it) }
                                    )
                                }

                                composable(Routes.SETTINGS) {
                                    SettingsScreen(
                                        settings = settings,
                                        shortcuts = shortcuts,
                                        diagnosticReport = diagnosticReport,
                                        updateCheckStatus = updateCheckStatus,
                                        onBack = { navController.popBackStack() },
                                        onUpdateSettings = { viewModel.updateSettings(it) },
                                        onSaveShortcut = { viewModel.savePromptShortcut(it) },
                                        onDeleteShortcut = { viewModel.deletePromptShortcut(it) },
                                        onRunDiagnostics = { viewModel.runNetworkDiagnostics() },
                                        onCheckUpdates = { viewModel.checkForUpdates() },
                                        onShowStatus = { viewModel.showStatus(it) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
