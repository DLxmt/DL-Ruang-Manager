package com.example.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.data.local.ProxyNodeEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

data class NetworkDiagnosticReport(
    val isConnected: Boolean,
    val transportType: String,
    val dnsLatencyMs: Int,
    val tlsReachable: Boolean,
    val localIp: String,
    val summary: String
)

object ProxyTester {
    suspend fun testTcpLatency(proxy: ProxyNodeEntity, timeoutMs: Int = 3500): ProxyNodeEntity =
        withContext(Dispatchers.IO) {
            val start = System.currentTimeMillis()
            val reachable = runCatching {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(proxy.host, proxy.port), timeoutMs)
                }
                true
            }.getOrDefault(false)
            val elapsed = (System.currentTimeMillis() - start).toInt().coerceAtLeast(1)
            proxy.copy(
                latencyMs = if (reachable) elapsed else -2,
                isReachable = reachable,
                lastCheckedAt = System.currentTimeMillis()
            )
        }

    suspend fun runDiagnostics(context: Context): NetworkDiagnosticReport =
        withContext(Dispatchers.IO) {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val network = cm.activeNetwork
            val caps = cm.getNetworkCapabilities(network)
            val connected = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            val transport = when {
                caps == null -> "Tidak Terhubung"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Seluler (4G/5G)"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                else -> "Jaringan Lain"
            }

            val dnsStart = System.currentTimeMillis()
            val resolved = runCatching { InetAddress.getByName("api.openai.com").hostAddress }.getOrNull()
            val dnsMs = if (resolved != null) (System.currentTimeMillis() - dnsStart).toInt().coerceAtLeast(1) else -1

            val tlsOk = if (resolved != null) {
                runCatching {
                    Socket().use { it.connect(InetSocketAddress("1.1.1.1", 443), 2500) }
                    true
                }.getOrDefault(false)
            } else false

            val localIp = runCatching {
                java.net.NetworkInterface.getNetworkInterfaces().toList()
                    .flatMap { it.inetAddresses.toList() }
                    .firstOrNull { !it.isLoopbackAddress && it is java.net.Inet4Address }
                    ?.hostAddress ?: "127.0.0.1"
            }.getOrDefault("127.0.0.1")

            val summary = when {
                !connected -> "Perangkat offline. Periksa Wi-Fi atau data seluler."
                dnsMs < 0 -> "Terhubung ($transport), namun resolusi DNS gagal."
                !tlsOk -> "DNS aktif (${dnsMs}ms), namun koneksi keluar port 443 terhambat."
                else -> "Jaringan sehat melalui $transport (DNS ${dnsMs}ms, TLS 443 siap)."
            }
            NetworkDiagnosticReport(
                isConnected = connected,
                transportType = transport,
                dnsLatencyMs = dnsMs,
                tlsReachable = tlsOk,
                localIp = localIp,
                summary = summary
            )
        }
}
