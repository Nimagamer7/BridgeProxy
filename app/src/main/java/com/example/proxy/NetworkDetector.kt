package com.example.proxy

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import com.example.model.NetworkInterfaceInfo
import com.example.model.NetworkSnapshot
import com.example.model.ShareMode
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Collections

object NetworkDetector {

    private val IGNORED_PREFIXES = listOf(
        "rmnet", "v4-rmnet", "r_rmnet", "ccmni", "v4-ccmni", "pdp",
        "clat", "v4-clat", "dummy", "epdg", "ipsec", "sit", "gre",
        "ip6tnl", "ip_vti", "ip6_vti", "ifb", "lo", "tun", "tap",
        "ppp", "wg", "tailscale", "vpn", "bond", "rev_rmnet"
    )

    fun inspect(context: Context): NetworkSnapshot {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

        var vpnActive = false
        var wifiConnected = false
        var vpnIfaceName: String? = null
        var cmWifiIfaceName: String? = null
        var cmWifiIpv4: String? = null

        if (cm != null) {
            val activeNetworks = runCatching { cm.allNetworks }.getOrDefault(emptyArray())
            for (network in activeNetworks) {
                val caps = runCatching { cm.getNetworkCapabilities(network) }.getOrNull() ?: continue
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                    vpnActive = true
                    val lp = runCatching { cm.getLinkProperties(network) }.getOrNull()
                    if (vpnIfaceName == null && !lp?.interfaceName.isNullOrBlank()) {
                        vpnIfaceName = lp?.interfaceName
                    }
                }
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                    !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                ) {
                    wifiConnected = true
                    val lp = runCatching { cm.getLinkProperties(network) }.getOrNull()
                    if (cmWifiIfaceName == null && !lp?.interfaceName.isNullOrBlank()) {
                        cmWifiIfaceName = lp?.interfaceName
                    }
                    if (cmWifiIpv4 == null && lp != null) {
                        cmWifiIpv4 = lp.linkAddresses
                            .mapNotNull { it.address as? Inet4Address }
                            .firstOrNull { !it.isLoopbackAddress && !it.isLinkLocalAddress }
                            ?.hostAddress
                    }
                }
            }
        }

        val wifiApFlag = isWifiApEnabledReflect(wm)

        val interfaces = mutableListOf<NetworkInterfaceInfo>()
        var primaryHotspot: String? = null
        var primaryWifi: String? = cmWifiIpv4
        var primaryLocalAp: String? = null

        // If ConnectivityManager already told us the exact Wi-Fi IP & interface, add it first
        if (cmWifiIpv4 != null && cmWifiIfaceName != null) {
            interfaces.add(
                NetworkInterfaceInfo(
                    name = cmWifiIfaceName,
                    address = cmWifiIpv4,
                    displayLabel = "Wi-Fi ($cmWifiIpv4)",
                    modeHint = ShareMode.WIFI_LAN
                )
            )
        }

        try {
            val allIfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
            for (iface in allIfaces) {
                if (!iface.isUp || iface.isLoopback) continue
                val lowerName = iface.name.lowercase()
                if (lowerName.startsWith("tun") || lowerName.startsWith("ppp") ||
                    lowerName.startsWith("wg") || lowerName.startsWith("tap")
                ) {
                    vpnActive = true
                    if (vpnIfaceName == null) vpnIfaceName = iface.name
                    continue
                }

                // Skip cellular, CLAT (e.g. Samsung v4-rmnet0), dummy, and virtual tunnel interfaces
                if (IGNORED_PREFIXES.any { lowerName.startsWith(it) }) continue

                val ipv4s = Collections.list(iface.inetAddresses)
                    .filterIsInstance<Inet4Address>()
                    .filter { !it.isLoopbackAddress && !it.isLinkLocalAddress }

                for (addr in ipv4s) {
                    val ip = addr.hostAddress ?: continue
                    // Skip RFC 7335 CLAT IPv4 range (192.0.0.0/29) used by carrier IPv6-only data
                    if (ip.startsWith("192.0.0.")) continue
                    // Avoid duplicate entry if CM already added exact wifi interface/ip
                    if (interfaces.any { it.address == ip }) continue

                    val isExactCmWifi = cmWifiIfaceName != null &&
                        iface.name.equals(cmWifiIfaceName, ignoreCase = true)

                    val modeHint = when {
                        isExactCmWifi -> ShareMode.WIFI_LAN
                        lowerName.startsWith("p2p") || ip.startsWith("192.168.49.") -> ShareMode.LOCAL_AP
                        isHotspotInterface(lowerName, ip, cmWifiIfaceName, wifiApFlag) -> ShareMode.HOTSPOT
                        lowerName.startsWith("wlan") || lowerName.startsWith("eth") -> ShareMode.WIFI_LAN
                        else -> continue // Ignore unknown virtual interfaces so they never hijack Wi-Fi IP
                    }

                    val label = when (modeHint) {
                        ShareMode.LOCAL_AP -> "Wi-Fi Direct ($ip)"
                        ShareMode.HOTSPOT -> "Hotspot / Tether ($ip)"
                        ShareMode.WIFI_LAN -> "Wi-Fi ($ip)"
                    }

                    interfaces.add(
                        NetworkInterfaceInfo(
                            name = iface.name,
                            address = ip,
                            displayLabel = label,
                            modeHint = modeHint
                        )
                    )

                    when (modeHint) {
                        ShareMode.LOCAL_AP -> if (primaryLocalAp == null) primaryLocalAp = ip
                        ShareMode.HOTSPOT -> if (primaryHotspot == null) primaryHotspot = ip
                        ShareMode.WIFI_LAN -> if (primaryWifi == null) primaryWifi = ip
                    }
                }
            }
        } catch (_: Exception) {
            // Gracefully return partial state
        }

        val sorted = interfaces.sortedWith(
            compareBy<NetworkInterfaceInfo> {
                when (it.modeHint) {
                    ShareMode.HOTSPOT -> 0
                    ShareMode.LOCAL_AP -> 1
                    ShareMode.WIFI_LAN -> 2
                }
            }.thenBy { it.name }
        )

        return NetworkSnapshot(
            isVpnActive = vpnActive,
            vpnInterfaceName = vpnIfaceName,
            isWifiConnected = wifiConnected || primaryWifi != null,
            isHotspotLikelyActive = wifiApFlag || primaryHotspot != null || primaryLocalAp != null,
            interfaces = sorted,
            primaryHotspotIp = primaryHotspot,
            primaryWifiIp = primaryWifi,
            primaryLocalApIp = primaryLocalAp
        )
    }

    private fun isHotspotInterface(
        lowerName: String,
        ip: String,
        cmWifiIfaceName: String?,
        wifiApEnabled: Boolean
    ): Boolean {
        if (lowerName.startsWith("ap") ||
            lowerName.startsWith("swlan") ||
            lowerName.startsWith("softap") ||
            lowerName.startsWith("sap") ||
            lowerName.startsWith("tether") ||
            lowerName.startsWith("wlan1") ||
            lowerName.startsWith("wlan2") ||
            lowerName.startsWith("rndis") ||
            lowerName.startsWith("bt-pan") ||
            lowerName.startsWith("usb") ||
            lowerName.startsWith("br") ||
            ip.startsWith("192.168.43.") ||
            ip.startsWith("192.168.137.") ||
            ip.startsWith("192.168.42.")
        ) {
            return true
        }
        // Any secondary wlan* interface distinct from ConnectivityManager's Wi-Fi station iface
        // handles Android 11-16 randomized hotspot subnets (e.g. 192.168.187.1, 192.168.225.1)
        if (lowerName.startsWith("wlan") && cmWifiIfaceName != null &&
            !lowerName.equals(cmWifiIfaceName, ignoreCase = true)
        ) {
            return true
        }
        // If hotspot is reported active and no Wi-Fi station is connected, wlan0 is acting as AP
        if (lowerName.startsWith("wlan") && wifiApEnabled && cmWifiIfaceName == null) {
            return true
        }
        return false
    }

    private fun isWifiApEnabledReflect(wm: WifiManager?): Boolean {
        if (wm == null) return false
        return try {
            val method = wm.javaClass.getDeclaredMethod("isWifiApEnabled")
            method.isAccessible = true
            (method.invoke(wm) as? Boolean) == true
        } catch (_: Throwable) {
            false
        }
    }
}
