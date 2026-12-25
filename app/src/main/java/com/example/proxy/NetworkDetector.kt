package com.example.proxy

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.model.NetworkInterfaceInfo
import com.example.model.NetworkSnapshot
import com.example.model.ShareMode
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Collections

object NetworkDetector {

    fun inspect(context: Context): NetworkSnapshot {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        var vpnActive = false
        var wifiConnected = false
        var vpnIfaceName: String? = null

        if (cm != null) {
            val activeNetworks = cm.allNetworks
            for (network in activeNetworks) {
                val caps = cm.getNetworkCapabilities(network) ?: continue
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                    vpnActive = true
                    val lp = cm.getLinkProperties(network)
                    if (vpnIfaceName == null && !lp?.interfaceName.isNullOrBlank()) {
                        vpnIfaceName = lp?.interfaceName
                    }
                }
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                    !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                ) {
                    wifiConnected = true
                }
            }
        }

        val interfaces = mutableListOf<NetworkInterfaceInfo>()
        var primaryHotspot: String? = null
        var primaryWifi: String? = null
        var primaryLocalAp: String? = null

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

                val ipv4s = Collections.list(iface.inetAddresses).filterIsInstance<Inet4Address>()
                    .filter { !it.isLoopbackAddress && !it.isLinkLocalAddress }

                for (addr in ipv4s) {
                    val ip = addr.hostAddress ?: continue
                    val modeHint = classifyInterface(lowerName, ip)
                    val label = when {
                        lowerName.startsWith("p2p") || ip.startsWith("192.168.49.") -> "Wi-Fi Direct ($ip)"
                        modeHint == ShareMode.HOTSPOT -> "Hotspot / Tether ($ip)"
                        lowerName.startsWith("wlan") -> "Wi-Fi ($ip)"
                        else -> "${iface.name} ($ip)"
                    }
                    // Skip cellular public/CGNAT interfaces as server targets
                    if (lowerName.startsWith("rmnet") || lowerName.startsWith("ccmni") ||
                        lowerName.startsWith("pdp")
                    ) continue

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
            isHotspotLikelyActive = primaryHotspot != null || primaryLocalAp != null,
            interfaces = sorted,
            primaryHotspotIp = primaryHotspot,
            primaryWifiIp = primaryWifi,
            primaryLocalApIp = primaryLocalAp
        )
    }

    private fun classifyInterface(lowerName: String, ip: String): ShareMode {
        return when {
            lowerName.startsWith("p2p") || ip.startsWith("192.168.49.") -> ShareMode.LOCAL_AP
            lowerName.startsWith("ap") ||
                lowerName.startsWith("swlan") ||
                lowerName.startsWith("softap") ||
                lowerName.startsWith("wlan1") ||
                lowerName.startsWith("wlan2") ||
                lowerName.startsWith("rndis") ||
                lowerName.startsWith("bt-pan") ||
                lowerName.startsWith("usb") ||
                ip.startsWith("192.168.43.") ||
                ip.startsWith("192.168.137.") ||
                ip.startsWith("192.168.42.") -> ShareMode.HOTSPOT
            else -> ShareMode.WIFI_LAN
        }
    }
}
