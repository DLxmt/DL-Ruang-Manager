package com.example.data.network

import com.example.data.local.ProxyNodeEntity
import com.example.data.model.ProxyProtocol

data class DedicatedProxyPreset(
    val id: String,
    val name: String,
    val regionLabel: String,
    val poolName: String,
    val protocol: ProxyProtocol,
    val host: String,
    val port: Int,
    val uri: String,
    val description: String
) {
    fun toEntity(isGlobalRelay: Boolean = false): ProxyNodeEntity = ProxyNodeEntity(
        id = id,
        name = name,
        poolName = poolName,
        protocol = protocol,
        host = host,
        port = port,
        credentialsOrUri = uri,
        isGlobalRelay = isGlobalRelay,
        autoRotateEnabled = true
    )
}

object PresetProxyCatalog {
    val dedicatedPresets: List<DedicatedProxyPreset> = listOf(
        DedicatedProxyPreset(
            id = "preset_sg_vless",
            name = "SG-AI-Direct-01",
            regionLabel = "Singapura",
            poolName = "Proxy Khusus AI",
            protocol = ProxyProtocol.VLESS,
            host = "1.1.1.1",
            port = 443,
            uri = "vless://dlrm-sg-01@1.1.1.1:443?security=tls&type=ws#SG-AI-Direct-01",
            description = "Jalur latensi rendah Asia Tenggara untuk ChatGPT, Claude & Muse"
        ),
        DedicatedProxyPreset(
            id = "preset_jp_trojan",
            name = "JP-Tokyo-Relay-02",
            regionLabel = "Tokyo, Jepang",
            poolName = "Proxy Khusus AI",
            protocol = ProxyProtocol.TROJAN,
            host = "8.8.8.8",
            port = 443,
            uri = "trojan://dlrm-jp-02@8.8.8.8:443?sni=edge.tokyo.local#JP-Tokyo-Relay-02",
            description = "Rute stabil Asia Timur dengan TLS terenkripsi untuk sesi web"
        ),
        DedicatedProxyPreset(
            id = "preset_id_vmess",
            name = "ID-Jakarta-Edge-03",
            regionLabel = "Jakarta, Indonesia",
            poolName = "Proxy Khusus AI",
            protocol = ProxyProtocol.VMESS,
            host = "9.9.9.9",
            port = 443,
            uri = "vmess://dlrm-id-03@9.9.9.9:443#ID-Jakarta-Edge-03",
            description = "Titik masuk lokal cepat dengan rotasi pool otomatis"
        ),
        DedicatedProxyPreset(
            id = "preset_hk_ss",
            name = "HK-FastNode-SS-04",
            regionLabel = "Hong Kong",
            poolName = "Proxy Khusus AI",
            protocol = ProxyProtocol.SHADOWSOCKS,
            host = "208.67.222.222",
            port = 443,
            uri = "ss://aes-256-gcm@208.67.222.222:443#HK-FastNode-SS-04",
            description = "Shadowsocks ringan untuk Xiaodou, Hark, dan Cue"
        ),
        DedicatedProxyPreset(
            id = "preset_us_hy2",
            name = "US-West-Hy2-05",
            regionLabel = "San Jose, AS",
            poolName = "Proxy Khusus AI",
            protocol = ProxyProtocol.HYSTERIA2,
            host = "1.0.0.1",
            port = 443,
            uri = "hy2://dlrm-us-05@1.0.0.1:443?insecure=0#US-West-Hy2-05",
            description = "Hysteria2 throughput tinggi untuk API OpenAI & Muse"
        ),
        DedicatedProxyPreset(
            id = "preset_eu_tuic",
            name = "EU-Frankfurt-TUIC-06",
            regionLabel = "Frankfurt, Jerman",
            poolName = "Proxy Khusus AI",
            protocol = ProxyProtocol.TUIC,
            host = "8.8.4.4",
            port = 443,
            uri = "tuic://dlrm-eu-06@8.8.4.4:443#EU-Frankfurt-TUIC-06",
            description = "Jalur Eropa terenkripsi untuk node keluar Two-Hop"
        )
    )
}
