package com.example.proxy

import com.example.model.ProxyProtocol
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.DataInputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

class Socks5ProxyServer(
    private val bindHost: String,
    private val port: Int,
    private val authEnabled: Boolean,
    private val authUsername: String,
    private val authPassword: String
) {
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var scope: CoroutineScope? = null
    private var acceptJob: Job? = null

    fun start() {
        if (!running.compareAndSet(false, true)) return
        val bindAddress = InetAddress.getByName(bindHost)
        val socket = ServerSocket()
        socket.reuseAddress = true
        socket.bind(InetSocketAddress(bindAddress, port), 128)
        serverSocket = socket

        val serverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = serverScope
        acceptJob = serverScope.launch {
            while (running.get()) {
                val client = try {
                    socket.accept()
                } catch (_: Exception) {
                    if (!running.get()) break
                    continue
                }
                serverScope.launch {
                    handleClient(client)
                }
            }
        }
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        runCatching { serverSocket?.close() }
        serverSocket = null
        acceptJob?.cancel()
        acceptJob = null
        scope?.cancel()
        scope = null
    }

    private fun handleClient(clientSocket: Socket) {
        val clientIp = clientSocket.inetAddress?.hostAddress ?: "unknown"
        val closeToken = TrafficTelemetry.onConnectionOpened(clientIp)
        try {
            clientSocket.soTimeout = 30_000
            clientSocket.tcpNoDelay = true
            val input = DataInputStream(clientSocket.getInputStream())
            val output = clientSocket.getOutputStream()

            // RFC 1928 Greeting
            val version = input.readUnsignedByte()
            if (version != 0x05) return
            val nMethods = input.readUnsignedByte()
            val methods = ByteArray(nMethods)
            input.readFully(methods)

            if (authEnabled) {
                if (!methods.contains(0x02.toByte())) {
                    output.write(byteArrayOf(0x05, 0xFF.toByte()))
                    output.flush()
                    return
                }
                output.write(byteArrayOf(0x05, 0x02))
                output.flush()

                // RFC 1929 Username/Password Auth
                val authVer = input.readUnsignedByte()
                if (authVer != 0x01) return
                val uLen = input.readUnsignedByte()
                val uBytes = ByteArray(uLen)
                input.readFully(uBytes)
                val pLen = input.readUnsignedByte()
                val pBytes = ByteArray(pLen)
                input.readFully(pBytes)

                val userOk = MessageDigest.isEqual(uBytes, authUsername.toByteArray(StandardCharsets.UTF_8))
                val passOk = MessageDigest.isEqual(pBytes, authPassword.toByteArray(StandardCharsets.UTF_8))
                if (!userOk || !passOk) {
                    output.write(byteArrayOf(0x01, 0x01))
                    output.flush()
                    TrafficTelemetry.addLog(ProxyProtocol.SOCKS5, clientIp, "AUTH", "DENIED", false)
                    return
                }
                output.write(byteArrayOf(0x01, 0x00))
                output.flush()
            } else {
                if (!methods.contains(0x00.toByte())) {
                    output.write(byteArrayOf(0x05, 0xFF.toByte()))
                    output.flush()
                    return
                }
                output.write(byteArrayOf(0x05, 0x00))
                output.flush()
            }

            // RFC 1928 Request
            val reqVer = input.readUnsignedByte()
            val cmd = input.readUnsignedByte()
            input.readUnsignedByte() // RSV
            val atyp = input.readUnsignedByte()

            if (reqVer != 0x05 || cmd != 0x01) {
                sendReply(output, 0x07) // Command not supported
                return
            }

            val targetHost = when (atyp) {
                0x01 -> {
                    val addr = ByteArray(4)
                    input.readFully(addr)
                    InetAddress.getByAddress(addr).hostAddress ?: return
                }
                0x03 -> {
                    val len = input.readUnsignedByte()
                    val domain = ByteArray(len)
                    input.readFully(domain)
                    String(domain, StandardCharsets.UTF_8)
                }
                0x04 -> {
                    val addr = ByteArray(16)
                    input.readFully(addr)
                    InetAddress.getByAddress(addr).hostAddress ?: return
                }
                else -> {
                    sendReply(output, 0x08) // Address type not supported
                    return
                }
            }

            val targetPort = input.readUnsignedShort()
            val label = "$targetHost:$targetPort"
            TrafficTelemetry.onRequestStarted(clientIp, label)

            val remote = Socket()
            try {
                remote.connect(InetSocketAddress(targetHost, targetPort), 15_000)
                remote.soTimeout = 60_000
                remote.tcpNoDelay = true
                clientSocket.soTimeout = 60_000

                sendReply(output, 0x00) // Succeeded

                val remoteIn = remote.getInputStream()
                val remoteOut = remote.getOutputStream()

                var upBytes = 0L
                var downBytes = 0L

                val downThread = Thread {
                    try {
                        downBytes = TrafficTelemetry.relay(remoteIn, output, clientIp, isUpload = false)
                    } catch (_: Exception) {
                    } finally {
                        runCatching { clientSocket.shutdownOutput() }
                    }
                }
                downThread.start()

                try {
                    upBytes = TrafficTelemetry.relay(input, remoteOut, clientIp, isUpload = true)
                } catch (_: Exception) {
                } finally {
                    runCatching { remote.shutdownOutput() }
                }

                runCatching { downThread.join(5_000) }
                TrafficTelemetry.addLog(
                    protocol = ProxyProtocol.SOCKS5,
                    clientIp = clientIp,
                    target = label,
                    status = "OK TUNNEL",
                    isSuccess = true,
                    bytesTransferred = upBytes + downBytes
                )
            } catch (e: Exception) {
                runCatching { sendReply(output, 0x05) } // Connection refused
                TrafficTelemetry.addLog(
                    protocol = ProxyProtocol.SOCKS5,
                    clientIp = clientIp,
                    target = label,
                    status = "ERR ${e.javaClass.simpleName}",
                    isSuccess = false
                )
            } finally {
                runCatching { remote.close() }
            }
        } catch (_: Exception) {
            // Normal disconnect
        } finally {
            runCatching { clientSocket.close() }
            closeToken()
        }
    }

    private fun sendReply(output: OutputStream, status: Int) {
        val reply = byteArrayOf(
            0x05,
            status.toByte(),
            0x00,
            0x01,
            0x00, 0x00, 0x00, 0x00,
            0x00, 0x00
        )
        output.write(reply)
        output.flush()
    }
}
