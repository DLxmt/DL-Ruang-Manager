package com.example.data.model

import com.example.data.local.AiAccountEntity

/**
 * True only when this account can really answer inside a group: it carries an
 * API key and points at an OpenAI-compatible endpoint. Web-session accounts
 * (Muse, Hark, Cue, Xiaodou, ChatGPT web, custom sites) return false; the
 * group engine can only show a clearly labelled local simulation for them.
 */
/** True when this Muse account answers through its logged-in web session
 *  (MuseWebBridge) instead of an API key. Requires login in the Browser tab. */
fun AiAccountEntity?.isMuseWebBridge(): Boolean =
    this != null && provider == ServiceProvider.MUSE && !isGroupApiConnected()

fun AiAccountEntity?.isGroupApiConnected(): Boolean =
    this != null &&
        apiKeyOrToken.isNotBlank() &&
        endpointOrUrl.startsWith("http", ignoreCase = true) &&
        (provider == ServiceProvider.OPENAI_API || endpointOrUrl.contains("/v1"))
