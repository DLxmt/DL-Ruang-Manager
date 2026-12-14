package com.example.data.model

enum class ServiceProvider(
    val displayName: String,
    val shortCode: String,
    val defaultUrl: String,
    val supportsWebView: Boolean,
    val supportsApi: Boolean,
    val integrationLabel: String
) {
    MUSE(
        displayName = "Muse (muse.ai)",
        shortCode = "MUSE",
        defaultUrl = "https://muse.ai",
        supportsWebView = true,
        supportsApi = false,
        integrationLabel = "Sesi, Kuota Mingguan & Token"
    ),
    HARK(
        displayName = "Hark",
        shortCode = "HARK",
        defaultUrl = "https://hark.ai",
        supportsWebView = true,
        supportsApi = false,
        integrationLabel = "Sesi & Sinkron Batas"
    ),
    CUE(
        displayName = "Cue",
        shortCode = "CUE",
        defaultUrl = "https://cue.ai",
        supportsWebView = true,
        supportsApi = false,
        integrationLabel = "Multi-Peran Native"
    ),
    XIAODOU(
        displayName = "Xiaodou (Doubao)",
        shortCode = "DOUBAO",
        defaultUrl = "https://www.doubao.com",
        supportsWebView = true,
        supportsApi = false,
        integrationLabel = "SMS / QR / Cookie"
    ),
    CHATGPT_DOT(
        displayName = "ChatGPT / Dot",
        shortCode = "GPT",
        defaultUrl = "https://chatgpt.com",
        supportsWebView = true,
        supportsApi = false,
        integrationLabel = "OAuth & Credits"
    ),
    OPENAI_API(
        displayName = "API Kompatibel OpenAI",
        shortCode = "API",
        defaultUrl = "https://api.openai.com/v1",
        supportsWebView = false,
        supportsApi = true,
        integrationLabel = "REST API Langsung"
    ),
    LOCAL_CLI(
        displayName = "CLI Lokal",
        shortCode = "CLI",
        defaultUrl = "http://127.0.0.1:8787",
        supportsWebView = false,
        supportsApi = false,
        integrationLabel = "Jembatan CLI Lokal"
    ),
    CUSTOM_SITE(
        displayName = "Situs Kustom",
        shortCode = "WEB",
        defaultUrl = "https://claude.ai",
        supportsWebView = true,
        supportsApi = false,
        integrationLabel = "WebView Terisolasi"
    )
}

enum class AuthMethod(val label: String) {
    SESSION_TOKEN("Token Sesi"),
    OAUTH("OAuth"),
    SMS("Login SMS"),
    QR_CODE("Scan QR Code"),
    COOKIE("Cookie Browser"),
    API_KEY("API Key"),
    CLI_BRIDGE("CLI Bridge"),
    WEB_ISOLATED("Profil WebView")
}

enum class AccountStatus(val label: String) {
    ACTIVE("Aktif"),
    RATE_LIMITED("Batas Kuota"),
    EXPIRED("Sesi Kedaluwarsa"),
    OFFLINE("Terputus")
}

enum class GroupMode(val label: String, val description: String) {
    PARALLEL(
        label = "Mode Paralel",
        description = "Semua AI menerima pertanyaan yang sama dan menjawab bersamaan."
    ),
    REVIEW(
        label = "Mode Tinjauan",
        description = "AI meninjau, mengkritik, dan menyempurnakan hasil pekerjaan secara berurutan."
    ),
    A2A_RELAY(
        label = "Mode Relai A2A",
        description = "AI saling meneruskan konteks dan hasil kerja dalam alur agen berantai."
    ),
    COMMANDER(
        label = "Mode Komandan",
        description = "Anggota urutan pertama menjadi Komandan: membagi tugas, anggota lain bekerja paralel, lalu Komandan merangkum dan memeriksa hasil akhir."
    )
}

enum class ProxyProtocol(val label: String, val scheme: String) {
    VMESS("VMess", "vmess://"),
    VLESS("VLESS", "vless://"),
    SHADOWSOCKS("Shadowsocks", "ss://"),
    TROJAN("Trojan", "trojan://"),
    HYSTERIA2("Hysteria2", "hy2://"),
    TUIC("TUIC", "tuic://")
}

enum class SyncMethod(val label: String, val description: String) {
    LAN_QR("Transfer LAN (QR Code)", "Transfer langsung terenkripsi AES-256-GCM melalui QR Code LAN."),
    WEBDAV("WebDAV", "Sinkronisasi cadangan terenkripsi ke server WebDAV pribadi."),
    GITHUB_GIST("GitHub Gist", "Simpan paket cadangan terenkripsi pada Gist rahasia."),
    CLOUDFLARE_WORKER("Cloudflare Worker", "Relai sinkronisasi terenkripsi via Worker pribadi."),
    DLAM_FILE("File Cadangan .dlam", "Ekspor & impor file cadangan .dlam terenkripsi AES-256-GCM.")
}

enum class BatterySyncMode(val label: String, val description: String) {
    MANUAL("Manual (Paling Hemat)", "Sinkronisasi hanya berjalan saat diminta pengguna."),
    WIFI_ONLY("Hanya Wi-Fi", "Sinkronisasi latar otomatis hanya saat terhubung Wi-Fi."),
    SCHEDULED("Terjadwal (Setiap 6 Jam)", "Menjaga pembaruan antarperangkat dengan jeda hemat daya.")
}

enum class NoteCategory(val label: String) {
    CONTENT_IDEA("Ide Konten"),
    PROMPT_TEMPLATE("Template Prompt"),
    CHARACTER_SPEC("Instruksi Karakter"),
    PROJECT_INFO("Informasi Proyek"),
    REFERENCE("Referensi Kerja"),
    AI_OUTPUT("Hasil AI")
}

enum class AppThemeMode(val label: String) {
    DARK("Gelap"),
    LIGHT("Terang"),
    SYSTEM("Ikuti Sistem")
}
