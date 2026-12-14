package com.example.data.network

import com.example.data.local.AiAccountEntity
import org.json.JSONObject

data class MuseUsageSnapshot(
    val weeklyUsed: Int? = null,
    val weeklyLimit: Int? = null,
    val totalTokensUsed: Long? = null,
    val totalTokensLimit: Long? = null,
    val sourceLabel: String = "muse.ai",
    val planLabel: String = "",
    val isAuthenticated: Boolean = false,
    val hasLoginForm: Boolean = false
) {
    val hasAnyMetric: Boolean
        get() = weeklyUsed != null || weeklyLimit != null || totalTokensUsed != null || totalTokensLimit != null
}

object MuseUsageService {

    /**
     * JavaScript snippet injected into the logged-in WebView to detect genuine post-login state
     * (never matching login/email/password/OTP prompts) and read weekly quota & token totals.
     */
    const val WEBVIEW_USAGE_EXTRACTOR_JS = """
        (function() {
            try {
                var bodyText = (document.body && document.body.innerText) ? document.body.innerText : "";
                var inputs = Array.prototype.slice.call(document.querySelectorAll("input"));
                var hasVisibleLoginInput = inputs.some(function(el) {
                    var type = (el.type || "").toLowerCase();
                    if (type === "hidden" || type === "submit" || type === "button" || type === "checkbox") return false;
                    var rect = el.getBoundingClientRect ? el.getBoundingClientRect() : null;
                    var visible = (el.offsetParent !== null) || (rect && rect.height > 0 && rect.width > 0);
                    if (!visible) return false;
                    var meta = ((el.name || "") + " " + (el.id || "") + " " + (el.placeholder || "") + " " + (el.autocomplete || "")).toLowerCase();
                    return type === "password" || type === "email" || type === "tel" ||
                        /(email|e-mail|password|passcode|otp|verification|phone|mobile|username|kata sandi|kode)/i.test(meta);
                });

                var headSnippet = bodyText.slice(0, 1500);
                var hasLoginPromptText = /(log in or create|sign in to|log in to|create an account|create account|continue with (?:google|apple|microsoft|email|phone)|forgot password|enter (?:your )?(?:email|password|verification code|otp)|masuk ke akun|daftar akun)/i.test(headSnippet);
                var hasLoginForm = hasVisibleLoginInput || hasLoginPromptText;

                var hasAuthStorage = false;
                var ignoreKeyRe = /(csrf|xsrf|state|nonce|pkce|captcha|cf_|visitor|guest|anon|device|marketing|analytics|_ga|_gid|theme|lang|locale)/i;
                try {
                    for (var i = 0; i < localStorage.length; i++) {
                        var k = localStorage.key(i);
                        if (k && !ignoreKeyRe.test(k) && /(auth_token|access_token|refresh_token|id_token|session_token|muse_session|user_id|uid|jwt|logged_in)/i.test(k)) {
                            var v = localStorage.getItem(k);
                            if (v && v.length > 8 && v !== "null" && v !== "undefined" && v !== "false") hasAuthStorage = true;
                        }
                    }
                } catch(e) {}
                try {
                    for (var j = 0; j < sessionStorage.length; j++) {
                        var sk = sessionStorage.key(j);
                        if (sk && !ignoreKeyRe.test(sk) && /(auth_token|access_token|refresh_token|id_token|session_token|muse_session|user_id|uid|jwt|logged_in)/i.test(sk)) {
                            var sv = sessionStorage.getItem(sk);
                            if (sv && sv.length > 8 && sv !== "null" && sv !== "undefined" && sv !== "false") hasAuthStorage = true;
                        }
                    }
                } catch(e) {}

                var cookieStr = document.cookie || "";
                var hasSessionCookie = cookieStr.split(";").some(function(part) {
                    var idx = part.indexOf("=");
                    if (idx <= 0) return false;
                    var cname = part.slice(0, idx).trim();
                    var cval = part.slice(idx + 1).trim();
                    if (!cval || cval.length < 6 || /^(null|undefined|false|0)$/i.test(cval)) return false;
                    if (ignoreKeyRe.test(cname)) return false;
                    return /^(?:muse_session|__secure-next-auth\.session-token|__host-next-auth\.session-token|next-auth\.session-token|access_token|refresh_token|id_token|session_token|auth_token|jwt|sessionid|sid)$/i.test(cname) ||
                        /(session_token|access_token|refresh_token|auth_token|muse_session)/i.test(cname);
                });

                var showsSignOutOrProfile = /\b(sign out|log out|logout|keluar|my account|account settings|billing|subscription|upgrade plan|new chat)\b/i.test(headSnippet);
                var looksLoggedIn = !hasLoginForm && (showsSignOutOrProfile || hasAuthStorage || hasSessionCookie);

                return JSON.stringify({
                    url: window.location.href || "",
                    hasLoginForm: hasLoginForm,
                    authenticated: looksLoggedIn,
                    text: bodyText.slice(0, 12000),
                });
            } catch (err) {
                return JSON.stringify({ error: String(err) });
            }
        })();
    """

    fun isAuthGateUrl(url: String): Boolean {
        val lower = url.lowercase()
        val host = runCatching { java.net.URI(lower).host.orEmpty() }.getOrDefault("")
        return lower.contains("/login") ||
            lower.contains("/signin") ||
            lower.contains("/sign-in") ||
            lower.contains("/signup") ||
            lower.contains("/sign-up") ||
            lower.contains("/register") ||
            lower.contains("/auth") ||
            lower.contains("/oauth") ||
            lower.contains("/sso") ||
            lower.contains("/verify") ||
            lower.contains("/otp") ||
            lower.contains("/challenge") ||
            host.startsWith("login.") ||
            host.startsWith("signin.") ||
            host.startsWith("auth.") ||
            lower.contains("accounts.google.com") ||
            lower.contains("appleid.apple.com") ||
            lower.contains("auth0.com") ||
            lower.contains("challenges.cloudflare.com")
    }

    fun isSameTargetSite(pageUrl: String, expectedUrl: String): Boolean {
        val pageHost = runCatching { java.net.URI(pageUrl.trim()).host.orEmpty().lowercase().removePrefix("www.") }
            .getOrDefault("")
        val expectedHost = runCatching {
            val normalized = if (expectedUrl.trim().startsWith("http", ignoreCase = true)) {
                expectedUrl.trim()
            } else {
                "https://${expectedUrl.trim()}"
            }
            java.net.URI(normalized).host.orEmpty().lowercase().removePrefix("www.")
        }.getOrDefault("")

        if (pageHost.isBlank() || expectedHost.isBlank()) return true
        return pageHost == expectedHost ||
            pageHost.endsWith(".$expectedHost") ||
            expectedHost.endsWith(".$pageHost")
    }

    fun hasStrongAuthCookie(cookieData: String): Boolean {
        if (cookieData.isBlank()) return false
        val ignoredCookieNames = Regex(
            """(csrf|xsrf|state|nonce|pkce|captcha|cf_|visitor|guest|anon|device|marketing|analytics|_ga|_gid|theme|lang|locale)""",
            RegexOption.IGNORE_CASE
        )
        val strongCookieNames = Regex(
            """(?:^(?:muse_session|__secure-next-auth\.session-token|__host-next-auth\.session-token|next-auth\.session-token|access_token|refresh_token|id_token|session_token|auth_token|jwt|sessionid|user_session)$|(?:session_token|access_token|refresh_token|auth_token|muse_session))""",
            RegexOption.IGNORE_CASE
        )
        return cookieData.split(";").any { entry ->
            val parts = entry.split("=", limit = 2)
            if (parts.size != 2) return@any false
            val name = parts[0].trim()
            val value = parts[1].trim()
            if (name.isBlank() || value.length < 6) return@any false
            if (value.equals("null", true) || value.equals("undefined", true) || value.equals("false", true)) {
                return@any false
            }
            if (ignoredCookieNames.containsMatchIn(name)) return@any false
            strongCookieNames.containsMatchIn(name)
        }
    }

    /**
     * Parses the JSON string returned by WebView.evaluateJavascript(WEBVIEW_USAGE_EXTRACTOR_JS).
     */
    fun parseWebViewEvalResult(rawEvalResult: String): MuseUsageSnapshot? {
        if (rawEvalResult.isBlank() || rawEvalResult == "null") return null
        val jsonText = runCatching {
            // evaluateJavascript returns a JSON-encoded string literal
            if (rawEvalResult.startsWith("\"")) org.json.JSONTokener(rawEvalResult).nextValue().toString()
            else rawEvalResult
        }.getOrNull() ?: return null

        val root = runCatching { JSONObject(jsonText) }.getOrNull() ?: return null
        if (root.has("error")) return null

        val hasLoginForm = root.optBoolean("hasLoginForm", false)
        val authenticated = !hasLoginForm && root.optBoolean("authenticated", false)
        val text = root.optString("text", "")
        // Only numbers visible on the page are read. Web storage values
        // (which can include session tokens) never leave the page.
        val textParsed = parseTextForUsage(text, "Browser muse.ai (DOM)")

        val weeklyUsed = textParsed?.weeklyUsed
        val weeklyLimit = textParsed?.weeklyLimit
        val tokensUsed = textParsed?.totalTokensUsed
        val tokensLimit = textParsed?.totalTokensLimit

        return MuseUsageSnapshot(
            weeklyUsed = weeklyUsed,
            weeklyLimit = weeklyLimit,
            totalTokensUsed = tokensUsed,
            totalTokensLimit = tokensLimit,
            sourceLabel = textParsed?.sourceLabel ?: "Sinkron Langsung muse.ai",
            planLabel = textParsed?.planLabel ?: "",
            isAuthenticated = authenticated,
            hasLoginForm = hasLoginForm
        )
    }

    /**
     * Kept for call-site compatibility. Earlier versions guessed usage
     * endpoints and sent the account cookie/token to them; that is removed.
     * Usage now comes only from numbers visible in the logged-in WebView
     * page (see [parseWebViewEvalResult]), never from invented endpoints.
     */
    @Suppress("UNUSED_PARAMETER")
    suspend fun fetchFromLoggedInSession(account: AiAccountEntity): MuseUsageSnapshot? = null

    fun parseJsonTreeForUsage(rawJson: String, sourceLabel: String): MuseUsageSnapshot? {
        val trimmed = rawJson.trim()
        if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) return null

        val weeklyUsed = extractFirstLong(
            trimmed,
            listOf("weekly_used", "weeklyUsed", "weekly_usage", "weeklyUsage", "week_used", "weekUsed", "used_this_week")
        )?.toInt()
        val weeklyLimit = extractFirstLong(
            trimmed,
            listOf("weekly_limit", "weeklyLimit", "week_limit", "weekLimit", "weekly_quota", "weeklyQuota", "max_weekly")
        )?.toInt()
        val totalTokensUsed = extractFirstLong(
            trimmed,
            listOf("total_tokens", "totalTokens", "tokens_used", "tokensUsed", "total_token_used", "token_usage")
        )
        val totalTokensLimit = extractFirstLong(
            trimmed,
            listOf("total_tokens_limit", "totalTokensLimit", "token_limit", "tokenLimit", "tokens_limit", "max_tokens_total")
        )

        val snap = MuseUsageSnapshot(
            weeklyUsed = weeklyUsed,
            weeklyLimit = weeklyLimit,
            totalTokensUsed = totalTokensUsed,
            totalTokensLimit = totalTokensLimit,
            sourceLabel = sourceLabel,
            isAuthenticated = true
        )
        return snap.takeIf { it.hasAnyMetric }
    }

    fun parseTextForUsage(rawText: String, sourceLabel: String): MuseUsageSnapshot? {
        if (rawText.isBlank()) return null
        val cleaned = rawText.replace(Regex("<[^>]+>"), " ")

        var weeklyUsed: Int? = null
        var weeklyLimit: Int? = null
        val weeklyRatioRegex = Regex(
            """(?:weekly|mingguan|this week|minggu ini)[^0-9]{0,28}(\d[\d.,]*)\s*/\s*(\d[\d.,]*)""",
            RegexOption.IGNORE_CASE
        )
        weeklyRatioRegex.find(cleaned)?.let { match ->
            weeklyUsed = parseHumanNumber(match.groupValues[1])?.toInt()
            weeklyLimit = parseHumanNumber(match.groupValues[2])?.toInt()
        }

        if (weeklyUsed == null) {
            val reverseWeeklyRegex = Regex(
                """(\d[\d.,]*)\s*/\s*(\d[\d.,]*)\s*(?:weekly|per week|mingguan|/minggu)""",
                RegexOption.IGNORE_CASE
            )
            reverseWeeklyRegex.find(cleaned)?.let { match ->
                weeklyUsed = parseHumanNumber(match.groupValues[1])?.toInt()
                weeklyLimit = parseHumanNumber(match.groupValues[2])?.toInt()
            }
        }

        var tokensUsed: Long? = null
        var tokensLimit: Long? = null
        val tokenRatioRegex = Regex(
            """(?:total\s*tokens?|tokens?\s*used|pemakaian\s*token)[^0-9]{0,24}(\d[\d.,]*[kKmM]?)\s*(?:/\s*(\d[\d.,]*[kKmM]?))?""",
            RegexOption.IGNORE_CASE
        )
        tokenRatioRegex.find(cleaned)?.let { match ->
            tokensUsed = parseHumanNumber(match.groupValues[1])
            tokensLimit = match.groupValues.getOrNull(2)?.takeIf { it.isNotBlank() }?.let { parseHumanNumber(it) }
        }

        if (tokensUsed == null) {
            val suffixTokenRegex = Regex(
                """(\d[\d.,]*[kKmM]?)\s*(?:/\s*(\d[\d.,]*[kKmM]?))?\s*tokens?\b""",
                RegexOption.IGNORE_CASE
            )
            suffixTokenRegex.find(cleaned)?.let { match ->
                tokensUsed = parseHumanNumber(match.groupValues[1])
                tokensLimit = match.groupValues.getOrNull(2)?.takeIf { it.isNotBlank() }?.let { parseHumanNumber(it) }
            }
        }

        // muse.ai Settings > Umum usage card, e.g.:
        // "Paket gratis 9% digunakan / Batas mingguan diatur ulang pada 20 Des /
        //  Token tambahan 1% digunakan (sisa 7,9 M token)"
        var planLabel = ""
        var summary = sourceLabel
        val planMatch = Regex(
            """(paket\s+gratis|free\s+plan|paket\s+\w+)[^%]{0,40}?(\d{1,3})\s*%\s*(?:digunakan|used)""",
            RegexOption.IGNORE_CASE
        ).find(cleaned)
        if (planMatch != null) {
            val rawPlan = planMatch.groupValues[1].trim()
            planLabel = if (rawPlan.contains("gratis", true) || rawPlan.contains("free", true)) {
                "Gratis"
            } else {
                rawPlan.removePrefix("Paket ").removePrefix("paket ").trim()
                    .replaceFirstChar { it.uppercase() }
            }
            val pct = planMatch.groupValues[2].toIntOrNull()
            if (pct != null && weeklyUsed == null) {
                weeklyUsed = pct
                weeklyLimit = 100
            }
            val reset = Regex(
                """(?:diatur ulang pada|reset(?:s)?(?: on)?)\s+([0-9]{1,2}\s+\w+)""",
                RegexOption.IGNORE_CASE
            ).find(cleaned)?.groupValues?.get(1)?.trim()
            val tokenExtra = Regex(
                """token\s+tambahan[^%]{0,30}?(\d{1,3})\s*%\s*digunakan\s*\(sisa\s+([\d.,]+\s*[kKmM]?)\s*token\)""",
                RegexOption.IGNORE_CASE
            ).find(cleaned)
            var tokenPart = ""
            if (tokenExtra != null) {
                val tpct = tokenExtra.groupValues[1].toIntOrNull() ?: 0
                val remaining = parseHumanNumber(tokenExtra.groupValues[2].replace(" ", ""))
                if (remaining != null && tpct in 0..99) {
                    val total = (remaining * 100L) / (100L - tpct).coerceAtLeast(1L)
                    tokensLimit = total
                    tokensUsed = (total - remaining).coerceAtLeast(0L)
                    tokenPart = " • Token tambahan sisa ${tokenExtra.groupValues[2].trim()} ($tpct% digunakan)"
                }
            }
            summary = "Paket $planLabel ${pct ?: weeklyUsed ?: 0}% digunakan" +
                (reset?.let { " • reset $it" } ?: "") + tokenPart
        }

        val snap = MuseUsageSnapshot(
            weeklyUsed = weeklyUsed,
            weeklyLimit = weeklyLimit,
            totalTokensUsed = tokensUsed,
            totalTokensLimit = tokensLimit,
            sourceLabel = summary,
            planLabel = planLabel,
            isAuthenticated = false
        )
        return snap.takeIf { it.hasAnyMetric }
    }

    private fun extractFirstLong(jsonText: String, keys: List<String>): Long? {
        for (key in keys) {
            val regex = Regex("\"${Regex.escape(key)}\"\\s*:\\s*\"?(\\d[\\d.,]*[kKmM]?)\"?")
            val m = regex.find(jsonText) ?: continue
            val parsed = parseHumanNumber(m.groupValues[1])
            if (parsed != null) return parsed
        }
        return null
    }

    fun parseHumanNumber(raw: String): Long? {
        val s = raw.trim().lowercase()
        if (s.isBlank()) return null
        val multiplier = when {
            s.endsWith("m") -> 1_000_000.0
            s.endsWith("k") -> 1_000.0
            else -> 1.0
        }
        val numPart = s.trimEnd('k', 'm')
        // Handle both "12,450" (thousands) and "12.5k" (decimal with suffix)
        val normalized = if (multiplier > 1.0) {
            numPart.replace(",", ".")
        } else {
            numPart.replace(",", "").replace(".", "")
        }
        val d = normalized.toDoubleOrNull() ?: return null
        return (d * multiplier).toLong()
    }
}
