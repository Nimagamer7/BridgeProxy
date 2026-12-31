package com.example.proxy

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Resolves upstream targets with IPv4-first preference and multi-address failover,
 * consulting the active Android VPN Network when available to avoid poisoned/stale DNS
 * on hotspot or shared Wi-Fi interfaces.
 */
object UpstreamConnector {

    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun findVpnNetwork(context: Context? = appContext): Network? {
        val cm = context?.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return null
        return try {
            cm.allNetworks.firstOrNull { network ->
                cm.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
            }
        } catch (_: Exception) {
            null
        }
    }

    fun resolveAddresses(host: String, context: Context? = appContext): List<InetAddress> {
        val cleanHost = host.trim().removePrefix("[").removeSuffix("]")
        val vpnNetwork = findVpnNetwork(context)

        val rawAddresses: Array<InetAddress> = try {
            if (isIpLiteral(cleanHost)) {
                arrayOf(InetAddress.getByName(cleanHost))
            } else if (vpnNetwork != null) {
                try {
                    vpnNetwork.getAllByName(cleanHost)
                } catch (_: Exception) {
                    InetAddress.getAllByName(cleanHost)
                }
            } else {
                InetAddress.getAllByName(cleanHost)
            }
        } catch (e: Exception) {
            // One more fallback using system default resolver if VPN resolver threw
            if (vpnNetwork != null && !isIpLiteral(cleanHost)) {
                InetAddress.getAllByName(cleanHost)
            } else {
                throw e
            }
        }

        // Prefer IPv4 first because mobile hotspots & many VPN tunnels silently drop IPv6
        val v4 = rawAddresses.filterIsInstance<Inet4Address>()
        val v6 = rawAddresses.filter { it !is Inet4Address }
        return (v4 + v6).ifEmpty { throw IOException("No addresses resolved for $cleanHost") }
    }

    fun connect(
        host: String,
        port: Int,
        timeoutMs: Int = 12_000,
        soTimeoutMs: Int = 120_000,
        context: Context? = appContext
    ): Socket {
        val addresses = resolveAddresses(host, context)
        val perAttemptTimeout = if (addresses.size > 1) minOf(timeoutMs, 6_000) else timeoutMs
        val vpnNetwork = findVpnNetwork(context)
        var lastError: Exception? = null

        // First pass: standard process sockets (Android automatically routes via active VPN tun)
        for (addr in addresses) {
            val socket = Socket()
            try {
                socket.tcpNoDelay = true
                socket.connect(InetSocketAddress(addr, port), perAttemptTimeout)
                socket.soTimeout = soTimeoutMs
                return socket
            } catch (e: Exception) {
                lastError = e
                runCatching { socket.close() }
            }
        }

        // Second pass: explicitly bind via VPN Network socket factory if available
        if (vpnNetwork != null) {
            for (addr in addresses) {
                val socket = try {
                    vpnNetwork.socketFactory.createSocket()
                } catch (_: Exception) {
                    break
                }
                try {
                    socket.tcpNoDelay = true
                    socket.connect(InetSocketAddress(addr, port), perAttemptTimeout)
                    socket.soTimeout = soTimeoutMs
                    return socket
                } catch (e: Exception) {
                    lastError = e
                    runCatching { socket.close() }
                }
            }
        }

        throw lastError ?: IOException("Failed to connect to $host:$port")
    }

    private fun isIpLiteral(host: String): Boolean {
        if (host.contains(':')) return true // IPv6 literal
        val parts = host.split('.')
        if (parts.size != 4) return false
        return parts.all { part ->
            val n = part.toIntOrNull()
            n != null && n in 0..255
        }
    }
}
