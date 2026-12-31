package com.example.model

enum class ShareMode {
    HOTSPOT,
    WIFI_LAN,
    LOCAL_AP
}

enum class AppThemeMode {
    DARK,
    LIGHT,
    SYSTEM
}

enum class AppLanguage {
    FA,
    EN
}

enum class ProxyProtocol {
    HTTP,
    HTTPS,
    SOCKS5,
    PAC
}

data class ProxySettings(
    val httpEnabled: Boolean = true,
    val httpPort: Int = 8080,
    val socksEnabled: Boolean = true,
    val socksPort: Int = 1080,
    val shareMode: ShareMode = ShareMode.HOTSPOT,
    val bindAllInterfaces: Boolean = true,
    val authEnabled: Boolean = false,
    val authUsername: String = "tunnel",
    val authPassword: String = "123456",
    val keepCpuAwake: Boolean = true,
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val language: AppLanguage = AppLanguage.FA
)

data class NetworkInterfaceInfo(
    val name: String,
    val address: String,
    val displayLabel: String,
    val modeHint: ShareMode
)

data class NetworkSnapshot(
    val isVpnActive: Boolean = false,
    val vpnInterfaceName: String? = null,
    val isWifiConnected: Boolean = false,
    val isHotspotLikelyActive: Boolean = false,
    val interfaces: List<NetworkInterfaceInfo> = emptyList(),
    val primaryHotspotIp: String? = null,
    val primaryWifiIp: String? = null,
    val primaryLocalApIp: String? = null
) {
    fun bestIpFor(
        mode: ShareMode,
        localApIpOverride: String? = null,
        preferredIpOverride: String? = null
    ): String {
        if (!preferredIpOverride.isNullOrBlank() &&
            interfaces.any { it.address == preferredIpOverride }
        ) {
            return preferredIpOverride
        }
        return when (mode) {
            ShareMode.HOTSPOT -> primaryHotspotIp ?: primaryLocalApIp ?: primaryWifiIp ?: "192.168.43.1"
            ShareMode.WIFI_LAN -> primaryWifiIp ?: primaryHotspotIp ?: primaryLocalApIp ?: "192.168.1.1"
            ShareMode.LOCAL_AP -> localApIpOverride ?: primaryLocalApIp ?: primaryHotspotIp ?: "192.168.49.1"
        }
    }

    fun hasRealIpFor(mode: ShareMode, localApIpOverride: String? = null): Boolean {
        return when (mode) {
            ShareMode.HOTSPOT -> primaryHotspotIp != null || primaryLocalApIp != null
            ShareMode.WIFI_LAN -> primaryWifiIp != null
            ShareMode.LOCAL_AP -> localApIpOverride != null || primaryLocalApIp != null
        }
    }
}

data class LocalApState(
    val isRunning: Boolean = false,
    val isStarting: Boolean = false,
    val ssid: String? = null,
    val password: String? = null,
    val ipAddress: String? = null,
    val errorMessage: String? = null
)

data class ConnectedClient(
    val ipAddress: String,
    val activeConnections: Int,
    val totalRequests: Long,
    val bytesIn: Long,
    val bytesOut: Long,
    val lastHost: String,
    val lastSeenMs: Long
)

data class ConnectionLogEntry(
    val id: Long,
    val timestampMs: Long,
    val protocol: ProxyProtocol,
    val clientIp: String,
    val target: String,
    val status: String,
    val isSuccess: Boolean,
    val bytesTransferred: Long
)

data class ProxyEngineState(
    val isRunning: Boolean = false,
    val isStarting: Boolean = false,
    val httpListeningPort: Int? = null,
    val socksListeningPort: Int? = null,
    val boundAddress: String = "0.0.0.0",
    val activeConnections: Int = 0,
    val totalRequests: Long = 0L,
    val totalBytesUp: Long = 0L,
    val totalBytesDown: Long = 0L,
    val uploadSpeedBps: Long = 0L,
    val downloadSpeedBps: Long = 0L,
    val startedAtMs: Long = 0L,
    val speedHistoryDown: List<Float> = emptyList(),
    val speedHistoryUp: List<Float> = emptyList(),
    val clients: List<ConnectedClient> = emptyList(),
    val logs: List<ConnectionLogEntry> = emptyList(),
    val lastError: String? = null
)
