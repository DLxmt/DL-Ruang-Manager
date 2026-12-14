package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.example.data.local.AiAccountEntity
import com.example.data.model.ServiceProvider
import com.example.data.network.MuseUsageService
import com.example.data.network.WebDownloadHelper
import com.example.data.network.WebViewDownloadBridge

private data class AiBookmark(val label: String, val url: String, val subtitle: String)

private val BUILT_IN_BOOKMARKS = listOf(
    AiBookmark("Muse AI", "https://muse.ai", "Muse AI Web & Kuota"),
    AiBookmark("Claude", "https://claude.ai", "Anthropic Claude Web"),
    AiBookmark("Gemini", "https://gemini.google.com", "Google Gemini Web"),
    AiBookmark("ChatGPT", "https://chatgpt.com", "OpenAI ChatGPT Web"),
    AiBookmark("Doubao", "https://www.doubao.com", "Xiaodou / Doubao Web"),
    AiBookmark("Meta AI", "https://www.meta.ai", "Meta AI Web"),
    AiBookmark("DeepSeek", "https://chat.deepseek.com", "DeepSeek Chat")
)

private fun resolveCookieManager(webView: WebView): CookieManager {
    return if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
        runCatching { WebViewCompat.getProfile(webView).cookieManager }
            .getOrElse { CookieManager.getInstance() }
    } else {
        CookieManager.getInstance()
    }
}

private fun applyAccountCookies(cookieManager: CookieManager, url: String, cookieData: String) {
    if (cookieData.isBlank() || !url.startsWith("http")) return
    cookieData.split(";").forEach { cookiePair ->
        val trimmed = cookiePair.trim()
        if (trimmed.isNotBlank()) {
            cookieManager.setCookie(url, trimmed)
        }
    }
    cookieManager.flush()
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(
    targetUrl: String,
    activeAccount: AiAccountEntity?,
    pendingLoginAccountId: String?,
    cachedWebViews: Map<String, WebView>,
    activeFallbackSessionKey: String?,
    onFallbackSessionKeyChange: (String) -> Unit,
    onCacheWebView: (String, WebView?) -> Unit,
    onSaveAccountCookies: (String, String) -> Unit,
    onResetAccountSession: (AiAccountEntity) -> Unit,
    onSyncMuseUsage: (accountId: String, rawEvalResult: String, silentIfEmpty: Boolean) -> Unit,
    onPageFinishedCheck: (accountId: String, pageUrl: String, cookies: String, rawEvalResult: String) -> Unit,
    onFinishLoginToDashboard: (accountId: String, cookies: String, rawEvalResult: String?) -> Unit,
    onUrlChange: (String) -> Unit,
    onCloseBrowser: () -> Unit,
    onShowStatus: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val sessionKey = activeAccount?.let { "${it.id}:${it.sessionIsolatedProfile}" } ?: "guest"
    val profileName = activeAccount?.sessionIsolatedProfile?.ifBlank { "profile_${activeAccount.id}" } ?: "profile_guest"
    val currentWebView = cachedWebViews[sessionKey]
    val supportsMultiProfile = remember { WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE) }
    val latestAccountState by rememberUpdatedState(activeAccount)
    val latestOnSaveCookies by rememberUpdatedState(onSaveAccountCookies)
    val latestOnPageFinishedCheck by rememberUpdatedState(onPageFinishedCheck)
    val latestOnShowStatus by rememberUpdatedState(onShowStatus)

    var addressText by remember(sessionKey, targetUrl) { mutableStateOf(targetUrl) }
    var canGoBack by remember(sessionKey) { mutableStateOf(currentWebView?.canGoBack() == true) }
    var canGoForward by remember(sessionKey) { mutableStateOf(currentWebView?.canGoForward() == true) }
    var loadProgress by remember(sessionKey) { mutableIntStateOf(0) }
    var isLoading by remember(sessionKey) { mutableStateOf(false) }
    var rendererCrashed by remember(sessionKey) { mutableStateOf(false) }
    var webViewSessionKey by remember(sessionKey) { mutableIntStateOf(0) }
    var lastLoadedUrl by remember(sessionKey, webViewSessionKey) {
        mutableStateOf(currentWebView?.url.orEmpty())
    }

    fun openInExternalBrowser(url: String) {
        if (url.isBlank()) return
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            context.startActivity(intent)
        }.onFailure {
            onShowStatus("Tidak ada browser eksternal tersedia untuk membuka URL ini.")
        }
    }

    LaunchedEffect(sessionKey, targetUrl, currentWebView) {
        val view = currentWebView ?: return@LaunchedEffect
        if (targetUrl.isBlank() || rendererCrashed) return@LaunchedEffect
        view.onResume()

        val cookieManager = resolveCookieManager(view)
        if (!supportsMultiProfile && activeFallbackSessionKey != sessionKey) {
            // Isolate shared WebView storage/cookies on older WebView implementations
            cookieManager.removeAllCookies(null)
            cookieManager.flush()
            WebStorage.getInstance().deleteAllData()
            view.clearCache(true)
            view.clearFormData()
            view.clearHistory()
            onFallbackSessionKeyChange(sessionKey)
        }

        if (activeAccount != null && activeAccount.cookieData.isNotBlank() && targetUrl.startsWith("http")) {
            applyAccountCookies(cookieManager, targetUrl, activeAccount.cookieData)
        }

        if (lastLoadedUrl != targetUrl && view.url != targetUrl) {
            lastLoadedUrl = targetUrl
            view.loadUrl(targetUrl)
        }
    }

    BackHandler(enabled = canGoBack || targetUrl.isNotBlank()) {
        val view = currentWebView
        if (view != null && view.canGoBack()) {
            view.goBack()
        } else if (targetUrl.isNotBlank()) {
            onUrlChange("")
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = { currentWebView?.let { if (it.canGoBack()) it.goBack() } },
                        enabled = canGoBack && !rendererCrashed && targetUrl.isNotBlank(),
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("browser_back_btn")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Kembali",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = { currentWebView?.let { if (it.canGoForward()) it.goForward() } },
                        enabled = canGoForward && !rendererCrashed && targetUrl.isNotBlank(),
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("browser_forward_btn")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Maju",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            if (rendererCrashed) {
                                rendererCrashed = false
                                lastLoadedUrl = ""
                                webViewSessionKey++
                            } else {
                                currentWebView?.reload()
                            }
                        },
                        enabled = targetUrl.isNotBlank(),
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("browser_reload_btn")
                    ) {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = "Muat Ulang Halaman",
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .testTag("browser_address_input")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 10.dp)
                        ) {
                            Icon(
                                Icons.Filled.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(14.dp)
                            )
                            Box(
                                contentAlignment = Alignment.CenterStart,
                                modifier = Modifier.weight(1f)
                            ) {
                                if (addressText.isEmpty()) {
                                    Text(
                                        text = "Masukkan URL (https://...)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = addressText,
                                    onValueChange = { addressText = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodySmall.copy(
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                    keyboardActions = KeyboardActions(
                                        onGo = {
                                            val trimmed = addressText.trim()
                                            if (trimmed.isNotEmpty()) {
                                                val normalized = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                                                    trimmed
                                                } else {
                                                    "https://$trimmed"
                                                }
                                                rendererCrashed = false
                                                onUrlChange(normalized)
                                            }
                                        }
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    if (targetUrl.isNotBlank()) {
                        IconButton(
                            onClick = { openInExternalBrowser(targetUrl) },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = "Buka di Browser Eksternal",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            currentWebView?.apply {
                                stopLoading()
                                onPause()
                            }
                            rendererCrashed = false
                            lastLoadedUrl = ""
                            onUrlChange("")
                            onCloseBrowser()
                        },
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("browser_close_btn")
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Tutup Browser",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(end = 4.dp)
                ) {
                    if (activeAccount != null) {
                        item(key = "session_pill") {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 3.dp, bottom = 3.dp)
                                ) {
                                    Text(
                                        text = "Sesi: ${activeAccount.name} (${activeAccount.id.take(4)})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    IconButton(
                                        onClick = { onResetAccountSession(activeAccount) },
                                        modifier = Modifier
                                            .size(24.dp)
                                            .testTag("browser_reset_session_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteSweep,
                                            contentDescription = "Reset sesi akun aktif",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }

                        item(key = "finish_login_pill") {
                            val isPendingLogin = pendingLoginAccountId == activeAccount.id
                            Surface(
                                color = if (isPendingLogin) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.secondaryContainer
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .clickable {
                                        val wv = currentWebView
                                        val latestCookies = wv?.let { view ->
                                            val urlForCookie = view.url ?: targetUrl
                                            if (urlForCookie.startsWith("http")) {
                                                resolveCookieManager(view).getCookie(urlForCookie).orEmpty()
                                            } else ""
                                        }.orEmpty()
                                        if (wv != null) {
                                            wv.evaluateJavascript(MuseUsageService.WEBVIEW_USAGE_EXTRACTOR_JS) { raw ->
                                                onFinishLoginToDashboard(activeAccount.id, latestCookies, raw)
                                            }
                                        } else {
                                            onFinishLoginToDashboard(activeAccount.id, latestCookies, null)
                                        }
                                    }
                                    .testTag("browser_finish_login_btn")
                            ) {
                                Text(
                                    text = if (isPendingLogin) "Selesai Masuk" else "Ke Dashboard",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isPendingLogin) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    },
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                )
                            }
                        }

                        if (activeAccount.provider == ServiceProvider.MUSE || targetUrl.contains("muse.ai", ignoreCase = true)) {
                            item(key = "muse_quota_pill") {
                                Surface(
                                    color = MaterialTheme.colorScheme.tertiaryContainer,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .clickable {
                                            val wv = currentWebView
                                            if (wv == null) {
                                                onShowStatus("Buka halaman muse.ai terlebih dahulu untuk mengambil kuota.")
                                            } else {
                                                wv.evaluateJavascript(MuseUsageService.WEBVIEW_USAGE_EXTRACTOR_JS) { raw ->
                                                    onSyncMuseUsage(activeAccount.id, raw, false)
                                                }
                                            }
                                        }
                                        .testTag("browser_sync_muse_usage_btn")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Refresh,
                                            contentDescription = "Ambil kuota muse.ai",
                                            tint = MaterialTheme.colorScheme.tertiary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = "Mingguan ${activeAccount.weeklyUsageUsed}/${activeAccount.weeklyUsageLimit} • ${activeAccount.totalTokensUsed} tok",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }

                    items(BUILT_IN_BOOKMARKS) { bm ->
                        AssistChip(
                            onClick = {
                                addressText = bm.url
                                rendererCrashed = false
                                onUrlChange(bm.url)
                            },
                            label = { Text(bm.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        }

        if (isLoading && loadProgress in 1..99 && targetUrl.isNotBlank()) {
            LinearProgressIndicator(
                progress = { loadProgress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
            )
        }

        Box(modifier = Modifier.weight(1f)) {
            when {
                targetUrl.isBlank() -> {
                    BrowserHomeGrid(
                        activeAccount = activeAccount,
                        onOpenUrl = { url ->
                            addressText = url
                            rendererCrashed = false
                            onUrlChange(url)
                        }
                    )
                }

                rendererCrashed -> {
                    BrowserCrashRecoveryCard(
                        url = targetUrl,
                        onReload = {
                            rendererCrashed = false
                            lastLoadedUrl = ""
                            webViewSessionKey++
                        },
                        onOpenExternal = { openInExternalBrowser(targetUrl) },
                        onResetHome = {
                            rendererCrashed = false
                            lastLoadedUrl = ""
                            onUrlChange("")
                        }
                    )
                }

                else -> {
                    key(sessionKey, webViewSessionKey) {
                        AndroidView(
                            factory = { ctx ->
                                val existing = cachedWebViews[sessionKey]
                                if (existing != null) {
                                    (existing.parent as? ViewGroup)?.removeView(existing)
                                    existing.onResume()
                                    existing
                                } else {
                                    WebView(ctx).apply {
                                        layoutParams = ViewGroup.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT
                                        )
                                        if (supportsMultiProfile) {
                                            runCatching { WebViewCompat.setProfile(this, profileName) }
                                        } else if (activeFallbackSessionKey != sessionKey) {
                                            CookieManager.getInstance().removeAllCookies(null)
                                            CookieManager.getInstance().flush()
                                            WebStorage.getInstance().deleteAllData()
                                            clearCache(true)
                                            onFallbackSessionKeyChange(sessionKey)
                                        }

                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                            setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                                            settings.safeBrowsingEnabled = true
                                        }
                                        settings.javaScriptEnabled = true
                                        settings.javaScriptCanOpenWindowsAutomatically = false
                                        settings.domStorageEnabled = true
                                        settings.databaseEnabled = false
                                        settings.allowFileAccess = false
                                        settings.allowContentAccess = false
                                        settings.cacheMode = WebSettings.LOAD_DEFAULT
                                        settings.mediaPlaybackRequiresUserGesture = true
                                        settings.useWideViewPort = true
                                        settings.loadWithOverviewMode = true
                                        settings.setSupportZoom(true)
                                        settings.builtInZoomControls = true
                                        settings.displayZoomControls = false

                                        val cookieManager = resolveCookieManager(this)
                                        cookieManager.setAcceptCookie(true)
                                        cookieManager.setAcceptThirdPartyCookies(this, true)

                                        if (activeAccount != null && activeAccount.cookieData.isNotBlank()) {
                                            applyAccountCookies(cookieManager, targetUrl, activeAccount.cookieData)
                                        }

                                        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                                            runCatching {
                                                WebViewCompat.addDocumentStartJavaScript(
                                                    this,
                                                    WebDownloadHelper.BLOB_INTERCEPTOR_JS,
                                                    setOf("*")
                                                )
                                            }
                                        }

                                        webViewClient = object : WebViewClient() {
                                            private fun inspectPageState(wv: WebView, pageUrl: String) {
                                                val acc = latestAccountState ?: return
                                                if (!pageUrl.startsWith("http", ignoreCase = true)) return
                                                val cm = resolveCookieManager(wv)
                                                cm.flush()
                                                val latestCookies = cm.getCookie(pageUrl).orEmpty()
                                                if (latestCookies.isNotBlank() && latestCookies != acc.cookieData) {
                                                    latestOnSaveCookies(acc.id, latestCookies)
                                                }
                                                wv.evaluateJavascript(MuseUsageService.WEBVIEW_USAGE_EXTRACTOR_JS) { raw ->
                                                    latestOnPageFinishedCheck(acc.id, pageUrl, latestCookies, raw)
                                                }
                                            }

                                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                                isLoading = true
                                                if (!url.isNullOrBlank() && url != "about:blank") {
                                                    addressText = url
                                                }
                                                canGoBack = view?.canGoBack() == true
                                                canGoForward = view?.canGoForward() == true
                                                view?.evaluateJavascript(WebDownloadHelper.BLOB_INTERCEPTOR_JS, null)
                                            }

                                            override fun onPageFinished(view: WebView?, url: String?) {
                                                isLoading = false
                                                canGoBack = view?.canGoBack() == true
                                                canGoForward = view?.canGoForward() == true
                                                val wv = view ?: return
                                                wv.evaluateJavascript(WebDownloadHelper.BLOB_INTERCEPTOR_JS, null)
                                                val pageUrl = url ?: return
                                                inspectPageState(wv, pageUrl)
                                            }

                                            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                                super.doUpdateVisitedHistory(view, url, isReload)
                                                val wv = view ?: return
                                                val pageUrl = url ?: return
                                                if (!pageUrl.startsWith("http", ignoreCase = true)) return
                                                addressText = pageUrl
                                                canGoBack = wv.canGoBack()
                                                canGoForward = wv.canGoForward()
                                                wv.postDelayed({
                                                    if (wv.url == pageUrl) {
                                                        inspectPageState(wv, pageUrl)
                                                    }
                                                }, 900L)
                                            }

                                            override fun shouldOverrideUrlLoading(
                                                view: WebView?,
                                                request: WebResourceRequest?
                                            ): Boolean = false

                                            override fun onRenderProcessGone(
                                                view: WebView?,
                                                detail: RenderProcessGoneDetail?
                                            ): Boolean {
                                                isLoading = false
                                                if (view != null) {
                                                    view.stopLoading()
                                                    (view.parent as? ViewGroup)?.removeView(view)
                                                    view.destroy()
                                                }
                                                onCacheWebView(sessionKey, null)
                                                rendererCrashed = true
                                                onShowStatus("Renderer WebView terhenti. Gunakan Muat Ulang atau Browser Eksternal.")
                                                return true
                                            }
                                        }

                                        webChromeClient = object : WebChromeClient() {
                                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                                loadProgress = newProgress
                                            }
                                        }

                                        val downloadBridge = WebViewDownloadBridge(ctx) { msg ->
                                            latestOnShowStatus(msg)
                                        }
                                        addJavascriptInterface(downloadBridge, "DlRuangDownloader")

                                        setDownloadListener { url, userAgent, contentDisposition, mimetype, _ ->
                                            val rawUrl = url.orEmpty().trim()
                                            val suggestedName = WebDownloadHelper.resolveSafeFileName(
                                                url = rawUrl,
                                                contentDisposition = contentDisposition,
                                                mimeType = mimetype
                                            )
                                            when {
                                                rawUrl.startsWith("blob:", ignoreCase = true) -> {
                                                    val script = WebDownloadHelper.buildBlobFetchScript(
                                                        blobUrl = rawUrl,
                                                        suggestedFileName = suggestedName,
                                                        mimeType = mimetype.orEmpty()
                                                    )
                                                    evaluateJavascript(script, null)
                                                }
                                                rawUrl.startsWith("data:", ignoreCase = true) -> {
                                                    downloadBridge.saveDownloadedFile(
                                                        dataUrl = rawUrl,
                                                        suggestedName = suggestedName,
                                                        mimeType = mimetype
                                                    )
                                                }
                                                rawUrl.startsWith("http://", ignoreCase = true) ||
                                                    rawUrl.startsWith("https://", ignoreCase = true) -> {
                                                    val cm = resolveCookieManager(this)
                                                    val cookies = cm.getCookie(rawUrl)
                                                    WebDownloadHelper.enqueueHttpDownload(
                                                        context = ctx,
                                                        url = rawUrl,
                                                        userAgent = userAgent.orEmpty(),
                                                        contentDisposition = contentDisposition,
                                                        mimeType = mimetype,
                                                        cookies = cookies
                                                    ).onSuccess { fileName ->
                                                        latestOnShowStatus("Mengunduh \"$fileName\" ke folder Download.")
                                                    }.onFailure { err ->
                                                        latestOnShowStatus("Unduhan gagal: ${err.localizedMessage}")
                                                    }
                                                }
                                                else -> {
                                                    latestOnShowStatus("Unduhan gagal: Skema URL tidak didukung.")
                                                }
                                            }
                                        }

                                        onCacheWebView(sessionKey, this)
                                    }
                                }
                            },
                            onRelease = { view ->
                                // Keep this account's WebView cached separately across tab/account switches
                                view.onPause()
                                (view.parent as? ViewGroup)?.removeView(view)
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowserHomeGrid(
    activeAccount: AiAccountEntity?,
    onOpenUrl: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Browser Internal DL Ruang", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        text = "Setiap akun menggunakan profil sesi & cookie terisolasi sehingga login akun baru tidak bercampur dengan akun lain.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (activeAccount != null && activeAccount.provider.supportsWebView) {
                        Button(
                            onClick = {
                                onOpenUrl(activeAccount.endpointOrUrl.ifBlank { activeAccount.provider.defaultUrl })
                            }
                        ) {
                            Icon(Icons.Filled.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Buka Sesi ${activeAccount.name}")
                        }
                    }
                }
            }
        }

        item {
            Text("Pintasan Situs AI Populer", style = MaterialTheme.typography.titleSmall)
        }

        items(BUILT_IN_BOOKMARKS) { bm ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenUrl(bm.url) },
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(bm.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text("${bm.subtitle} • ${bm.url}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Filled.OpenInBrowser, contentDescription = "Buka ${bm.label}", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun BrowserCrashRecoveryCard(
    url: String,
    onReload: () -> Unit,
    onOpenExternal: () -> Unit,
    onResetHome: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(36.dp)
                )
                Text(
                    text = "Proses Renderer WebView Terhenti",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Halaman \"$url\" melebihi batas memori atau akselerasi grafis emulator tidak tersedia. Aplikasi tetap aktif dan dapat memuat ulang atau membuka di browser sistem.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onReload) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Muat Ulang")
                    }
                    OutlinedButton(onClick = onOpenExternal) {
                        Text("Browser Sistem")
                    }
                }
                OutlinedButton(onClick = onResetHome) {
                    Text("Beranda Browser")
                }
            }
        }
    }
}
