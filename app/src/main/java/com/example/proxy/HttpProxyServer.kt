package com.example.proxy

import com.example.model.ProxyProtocol
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.atomic.AtomicBoolean

class HttpProxyServer(
    private val bindHost: String,
    private val port: Int,
    private val authEnabled: Boolean,
    private val authUsername: String,
    private val authPassword: String,
    private val advertisedIpProvider: () -> String
) {
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var scope: CoroutineScope? = null
    private var acceptJob: Job? = null

    private val expectedBasicToken: String? = if (authEnabled) {
        val raw = "$authUsername:$authPassword".toByteArray(StandardCharsets.UTF_8)
        Base64.getEncoder().encodeToString(raw)
    } else {
        null
    }

    fun start() {
        if (!running.compareAndSet(false, true)) return
        val socket = ServerSocket()
        socket.reuseAddress = true
        if (bindHost == "0.0.0.0" || bindHost == "::") {
            // Dual-stack wildcard so both IPv4 and IPv6 clients on Hotspot/Wi-Fi can connect
            socket.bind(InetSocketAddress(port), 256)
        } else {
            val bindAddress = InetAddress.getByName(bindHost)
            socket.bind(InetSocketAddress(bindAddress, port), 256)
        }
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
                    handleClient(client, serverScope)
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

    private fun handleClient(clientSocket: Socket, serverScope: CoroutineScope) {
        val clientIp = cleanClientIp(clientSocket.inetAddress?.hostAddress)
        val closeToken = TrafficTelemetry.onConnectionOpened(clientIp)
        try {
            clientSocket.soTimeout = 30_000
            clientSocket.tcpNoDelay = true
            val clientIn = BufferedInputStream(clientSocket.getInputStream(), 16 * 1024)
            val clientOut = clientSocket.getOutputStream()

            // Peek first byte to detect SOCKS5 client accidentally sent to HTTP port
            clientIn.mark(1)
            val firstByte = clientIn.read()
            if (firstByte == -1) return
            if (firstByte == 0x05) {
                TrafficTelemetry.addLog(
                    protocol = ProxyProtocol.HTTP,
                    clientIp = clientIp,
                    target = "port:$port",
                    status = "WRONG PORT (SOCKS5)",
                    isSuccess = false
                )
                return
            }
            clientIn.reset()

            val headerBytes = readHeaders(clientIn) ?: return
            TrafficTelemetry.recordUpload(clientIp, headerBytes.size.toLong())
            val headerText = String(headerBytes, StandardCharsets.ISO_8859_1)
            val lines = headerText.split("\r\n")
            val requestLine = lines.firstOrNull()?.trim().orEmpty()
            val parts = requestLine.split(Regex("\\s+"))
            if (parts.size < 3) {
                TrafficTelemetry.addLog(
                    protocol = ProxyProtocol.HTTP,
                    clientIp = clientIp,
                    target = requestLine.take(40).ifBlank { "empty" },
                    status = "400 BAD REQ",
                    isSuccess = false
                )
                sendSimpleResponse(clientOut, "400 Bad Request", "Malformed proxy request.")
                return
            }

            val method = parts[0].uppercase()
            val rawTarget = parts[1]
            val version = parts[2]

            val headers = mutableListOf<Pair<String, String>>()
            for (i in 1 until lines.size) {
                val line = lines[i]
                val colon = line.indexOf(':')
                if (colon > 0) {
                    headers.add(line.substring(0, colon).trim() to line.substring(colon + 1).trim())
                }
            }

            // Serve PAC auto-config or browser help page on direct origin requests
            if (method == "GET" && (rawTarget == "/proxy.pac" || rawTarget == "/wpad.dat")) {
                servePacFile(clientIp, clientOut, headers)
                return
            }
            if (method == "GET" && (rawTarget == "/" || rawTarget == "/index.html" || rawTarget == "/status")) {
                serveHelpPage(clientIp, clientOut, headers)
                return
            }

            // Check optional Basic Proxy-Authorization
            if (expectedBasicToken != null) {
                val authHeader = headers.firstOrNull {
                    it.first.equals("Proxy-Authorization", ignoreCase = true)
                }?.second
                if (!isAuthorized(authHeader, expectedBasicToken)) {
                    TrafficTelemetry.addLog(
                        protocol = if (method == "CONNECT") ProxyProtocol.HTTPS else ProxyProtocol.HTTP,
                        clientIp = clientIp,
                        target = rawTarget,
                        status = "407 Auth Required",
                        isSuccess = false
                    )
                    val response = buildString {
                        append("HTTP/1.1 407 Proxy Authentication Required\r\n")
                        append("Proxy-Authenticate: Basic realm=\"Bridge Proxy\"\r\n")
                        append("Content-Type: text/plain; charset=utf-8\r\n")
                        append("Content-Length: 29\r\n")
                        append("Connection: close\r\n\r\n")
                        append("Proxy authentication required")
                    }.toByteArray(StandardCharsets.UTF_8)
                    clientOut.write(response)
                    clientOut.flush()
                    return
                }
            }

            if (method == "CONNECT") {
                handleConnectTunnel(clientSocket, clientIn, clientOut, clientIp, rawTarget, serverScope)
            } else {
                handleHttpForward(clientSocket, clientIn, clientOut, clientIp, method, rawTarget, version, headers, serverScope)
            }
        } catch (e: Exception) {
            // Only log unexpected errors (not normal EOF/timeout)
            val name = e.javaClass.simpleName
            if (name != "SocketTimeoutException" && name != "EOFException" && name != "SocketException") {
                TrafficTelemetry.addLog(
                    protocol = ProxyProtocol.HTTP,
                    clientIp = clientIp,
                    target = "proxy:$port",
                    status = "ERR $name",
                    isSuccess = false
                )
            }
        } finally {
            runCatching { clientSocket.close() }
            closeToken()
        }
    }

    private fun handleConnectTunnel(
        clientSocket: Socket,
        clientIn: InputStream,
        clientOut: OutputStream,
        clientIp: String,
        target: String,
        serverScope: CoroutineScope
    ) {
        val (host, portNum) = parseHostPort(target, defaultPort = 443) ?: run {
            sendSimpleResponse(clientOut, "400 Bad Request", "Invalid CONNECT host:port.")
            return
        }
        val label = "$host:$portNum"
        TrafficTelemetry.onRequestStarted(clientIp, label)

        val remote = try {
            UpstreamConnector.connect(
                host = host,
                port = portNum,
                timeoutMs = 12_000,
                soTimeoutMs = 120_000
            )
        } catch (e: Exception) {
            TrafficTelemetry.addLog(
                protocol = ProxyProtocol.HTTPS,
                clientIp = clientIp,
                target = label,
                status = "502 ${e.javaClass.simpleName}",
                isSuccess = false
            )
            runCatching { sendSimpleResponse(clientOut, "502 Bad Gateway", "Cannot reach $label (${e.javaClass.simpleName})") }
            return
        }

        try {
            clientSocket.soTimeout = 120_000

            val established = "HTTP/1.1 200 Connection Established\r\n\r\n"
                .toByteArray(StandardCharsets.ISO_8859_1)
            clientOut.write(established)
            clientOut.flush()
            TrafficTelemetry.recordDownload(clientIp, established.size.toLong())

            val remoteIn = remote.getInputStream()
            val remoteOut = remote.getOutputStream()

            var upBytes = 0L
            var downBytes = 0L

            val downJob = serverScope.launch(Dispatchers.IO) {
                try {
                    downBytes = TrafficTelemetry.relay(remoteIn, clientOut, clientIp, isUpload = false)
                } catch (_: Exception) {
                } finally {
                    runCatching { clientSocket.shutdownOutput() }
                }
            }

            try {
                upBytes = TrafficTelemetry.relay(clientIn, remoteOut, clientIp, isUpload = true)
            } catch (_: Exception) {
            } finally {
                runCatching { remote.shutdownOutput() }
            }

            runBlocking {
                runCatching { downJob.join() }
            }

            TrafficTelemetry.addLog(
                protocol = ProxyProtocol.HTTPS,
                clientIp = clientIp,
                target = label,
                status = "200 TUNNEL",
                isSuccess = true,
                bytesTransferred = upBytes + downBytes
            )
        } catch (e: Exception) {
            TrafficTelemetry.addLog(
                protocol = ProxyProtocol.HTTPS,
                clientIp = clientIp,
                target = label,
                status = "502 ${e.javaClass.simpleName}",
                isSuccess = false
            )
        } finally {
            runCatching { remote.close() }
        }
    }

    private fun handleHttpForward(
        clientSocket: Socket,
        clientIn: InputStream,
        clientOut: OutputStream,
        clientIp: String,
        method: String,
        rawTarget: String,
        version: String,
        headers: List<Pair<String, String>>,
        serverScope: CoroutineScope
    ) {
        val uri = runCatching { URI(rawTarget) }.getOrNull()
        val hostHeader = headers.firstOrNull { it.first.equals("Host", ignoreCase = true) }?.second

        val targetHost: String
        val targetPort: Int
        val originPath: String

        if (uri != null && !uri.host.isNullOrBlank()) {
            targetHost = uri.host
            targetPort = if (uri.port > 0) uri.port else 80
            val path = uri.rawPath.takeUnless { it.isNullOrEmpty() } ?: "/"
            val query = uri.rawQuery?.let { "?$it" }.orEmpty()
            originPath = path + query
        } else if (!hostHeader.isNullOrBlank()) {
            val parsed = parseHostPort(hostHeader, 80) ?: run {
                sendSimpleResponse(clientOut, "400 Bad Request", "Invalid Host header.")
                return
            }
            targetHost = parsed.first
            targetPort = parsed.second
            originPath = rawTarget
        } else {
            sendSimpleResponse(clientOut, "400 Bad Request", "Missing target host.")
            return
        }

        val label = if (targetPort == 80) targetHost else "$targetHost:$targetPort"
        TrafficTelemetry.onRequestStarted(clientIp, label)

        val remote = try {
            UpstreamConnector.connect(
                host = targetHost,
                port = targetPort,
                timeoutMs = 12_000,
                soTimeoutMs = 120_000
            )
        } catch (e: Exception) {
            TrafficTelemetry.addLog(
                protocol = ProxyProtocol.HTTP,
                clientIp = clientIp,
                target = label,
                status = "502 ${e.javaClass.simpleName}",
                isSuccess = false
            )
            runCatching { sendSimpleResponse(clientOut, "502 Bad Gateway", "Cannot reach $label (${e.javaClass.simpleName})") }
            return
        }

        try {
            clientSocket.soTimeout = 120_000

            val remoteOut = remote.getOutputStream()
            val remoteIn = remote.getInputStream()

            val isUpgrade = headers.any { it.first.equals("Upgrade", ignoreCase = true) }
            val expectContinue = headers.any {
                it.first.equals("Expect", ignoreCase = true) &&
                    it.second.contains("100-continue", ignoreCase = true)
            }
            val isChunked = headers.any {
                it.first.equals("Transfer-Encoding", ignoreCase = true) &&
                    it.second.contains("chunked", ignoreCase = true)
            }

            val sb = StringBuilder()
            sb.append("$method $originPath $version\r\n")
            var hasHost = false
            var hasConn = false
            for ((k, v) in headers) {
                if (k.equals("Proxy-Connection", ignoreCase = true) ||
                    k.equals("Proxy-Authorization", ignoreCase = true) ||
                    k.equals("Keep-Alive", ignoreCase = true) ||
                    k.equals("Expect", ignoreCase = true)
                ) continue
                if (k.equals("Host", ignoreCase = true)) hasHost = true
                if (k.equals("Connection", ignoreCase = true)) {
                    if (isUpgrade) {
                        sb.append("Connection: $v\r\n")
                    } else {
                        sb.append("Connection: close\r\n")
                    }
                    hasConn = true
                    continue
                }
                sb.append("$k: $v\r\n")
            }
            if (!hasHost) {
                sb.append("Host: $label\r\n")
            }
            if (!hasConn && !isUpgrade) {
                sb.append("Connection: close\r\n")
            }
            sb.append("\r\n")

            val reqBytes = sb.toString().toByteArray(StandardCharsets.ISO_8859_1)
            remoteOut.write(reqBytes)
            remoteOut.flush()

            // Immediately satisfy Expect: 100-continue so upload clients start sending body bytes
            if (expectContinue) {
                val cont = "HTTP/1.1 100 Continue\r\n\r\n".toByteArray(StandardCharsets.ISO_8859_1)
                clientOut.write(cont)
                clientOut.flush()
            }

            var bodySent = 0L
            if (isUpgrade) {
                // Full-duplex relay for WebSocket / HTTP upgrades
                var downBytes = 0L
                val downJob = serverScope.launch(Dispatchers.IO) {
                    try {
                        downBytes = TrafficTelemetry.relay(remoteIn, clientOut, clientIp, isUpload = false)
                    } catch (_: Exception) {
                    } finally {
                        runCatching { clientSocket.shutdownOutput() }
                    }
                }
                try {
                    bodySent = TrafficTelemetry.relay(clientIn, remoteOut, clientIp, isUpload = true)
                } catch (_: Exception) {
                } finally {
                    runCatching { remote.shutdownOutput() }
                }
                runBlocking { runCatching { downJob.join() } }
                TrafficTelemetry.addLog(
                    protocol = ProxyProtocol.HTTP,
                    clientIp = clientIp,
                    target = label,
                    status = "101 WS",
                    isSuccess = true,
                    bytesTransferred = reqBytes.size + bodySent + downBytes
                )
                return
            }

            // Forward request body (Content-Length or Transfer-Encoding: chunked)
            val contentLength = headers.firstOrNull {
                it.first.equals("Content-Length", ignoreCase = true)
            }?.second?.toLongOrNull() ?: 0L

            if (isChunked) {
                bodySent = copyChunkedBody(clientIn, remoteOut, clientIp)
            } else if (contentLength > 0L) {
                bodySent = copyExact(clientIn, remoteOut, contentLength, clientIp)
            }

            val downBytes = TrafficTelemetry.relay(remoteIn, clientOut, clientIp, isUpload = false)
            TrafficTelemetry.addLog(
                protocol = ProxyProtocol.HTTP,
                clientIp = clientIp,
                target = label,
                status = "200 $method",
                isSuccess = true,
                bytesTransferred = reqBytes.size + bodySent + downBytes
            )
        } catch (e: Exception) {
            TrafficTelemetry.addLog(
                protocol = ProxyProtocol.HTTP,
                clientIp = clientIp,
                target = label,
                status = "502 ${e.javaClass.simpleName}",
                isSuccess = false
            )
            runCatching { sendSimpleResponse(clientOut, "502 Bad Gateway", "Cannot reach $label") }
        } finally {
            runCatching { remote.close() }
        }
    }

    private fun servePacFile(clientIp: String, out: OutputStream, headers: List<Pair<String, String>>) {
        val hostHdr = headers.firstOrNull { it.first.equals("Host", ignoreCase = true) }?.second
        val parsedHost = hostHdr?.substringBefore(':')?.trim()?.removePrefix("[")?.removeSuffix("]")
        val proxyHost = parsedHost?.takeIf {
            it.isNotBlank() && it != "0.0.0.0" && it != "127.0.0.1" && it != "localhost"
        } ?: advertisedIpProvider()

        // No dnsResolve()! Calling dnsResolve() on the client device causes timeouts
        // and poisoned DNS (e.g. 10.x.x.x) to match private ranges and bypass the proxy.
        val pac = """
            function FindProxyForURL(url, host) {
                if (isPlainHostName(host) ||
                    host === "localhost" ||
                    shExpMatch(host, "*.local") ||
                    shExpMatch(host, "127.*") ||
                    shExpMatch(host, "10.*") ||
                    shExpMatch(host, "192.168.*") ||
                    /^172\.(1[6-9]|2[0-9]|3[0-1])\./.test(host)) {
                    return "DIRECT";
                }
                return "PROXY $proxyHost:$port";
            }
        """.trimIndent().toByteArray(StandardCharsets.UTF_8)

        val response = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: application/x-ns-proxy-autoconfig\r\n")
            append("Content-Length: ${pac.size}\r\n")
            append("Cache-Control: no-cache, no-store, must-revalidate\r\n")
            append("Connection: close\r\n\r\n")
        }.toByteArray(StandardCharsets.ISO_8859_1)

        out.write(response)
        out.write(pac)
        out.flush()
        TrafficTelemetry.recordDownload(clientIp, (response.size + pac.size).toLong())
        TrafficTelemetry.addLog(ProxyProtocol.PAC, clientIp, "/proxy.pac", "200 PAC", true, pac.size.toLong())
    }

    private fun serveHelpPage(clientIp: String, out: OutputStream, headers: List<Pair<String, String>>) {
        val hostHdr = headers.firstOrNull { it.first.equals("Host", ignoreCase = true) }?.second
        val parsedHost = hostHdr?.substringBefore(':')?.trim()?.removePrefix("[")?.removeSuffix("]")
        val proxyHost = parsedHost?.takeIf {
            it.isNotBlank() && it != "0.0.0.0" && it != "127.0.0.1"
        } ?: advertisedIpProvider()
        val html = """
            <!doctype html>
            <html lang="fa" dir="rtl">
            <head>
              <meta charset="utf-8"/>
              <meta name="viewport" content="width=device-width,initial-scale=1"/>
              <title>Bridge Proxy</title>
              <style>
                body{font-family:system-ui,sans-serif;background:#0b1018;color:#e8f1f8;margin:0;padding:24px;line-height:1.7}
                .card{max-width:480px;margin:20px auto;background:#121a26;border:1px solid #243247;border-radius:20px;padding:24px}
                h1{color:#14e0c8;margin:0 0 8px;font-size:22px}
                code{background:#1b2638;padding:4px 8px;border-radius:8px;color:#14e0c8;direction:ltr;display:inline-block}
                a{color:#14e0c8}
              </style>
            </head>
            <body>
              <div class="card">
                <h1>Bridge Proxy</h1>
                <p>پروکسی اشتراک‌گذاری VPN فعال است. تنظیمات زیر را روی این دستگاه وارد کنید:</p>
                <p>سرور (Host): <code>$proxyHost</code></p>
                <p>پورت HTTP/HTTPS: <code>$port</code></p>
                <p>لینک تنظیم خودکار (PAC):<br/><a href="/proxy.pac"><code>http://$proxyHost:$port/proxy.pac</code></a></p>
              </div>
            </body>
            </html>
        """.trimIndent().toByteArray(StandardCharsets.UTF_8)

        val response = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: text/html; charset=utf-8\r\n")
            append("Content-Length: ${html.size}\r\n")
            append("Connection: close\r\n\r\n")
        }.toByteArray(StandardCharsets.ISO_8859_1)

        out.write(response)
        out.write(html)
        out.flush()
        TrafficTelemetry.recordDownload(clientIp, (response.size + html.size).toLong())
    }

    private fun readHeaders(input: InputStream): ByteArray? {
        val out = ByteArrayOutputStream(1024)
        var state = 0
        while (out.size() < 32 * 1024) {
            val b = input.read()
            if (b == -1) return null
            out.write(b)
            state = when {
                state == 0 && b == '\r'.code -> 1
                state == 1 && b == '\n'.code -> 2
                state == 2 && b == '\r'.code -> 3
                state == 3 && b == '\n'.code -> return out.toByteArray()
                b == '\r'.code -> 1
                else -> 0
            }
        }
        return null
    }

    private fun readAsciiLine(input: InputStream): String? {
        val out = ByteArrayOutputStream(64)
        while (out.size() < 4096) {
            val b = input.read()
            if (b == -1) return if (out.size() == 0) null else out.toString("ISO-8859-1")
            if (b == '\n'.code) return out.toString("ISO-8859-1").trimEnd('\r')
            out.write(b)
        }
        return null
    }

    private fun copyChunkedBody(input: InputStream, output: OutputStream, clientIp: String): Long {
        var total = 0L
        while (true) {
            val sizeLine = readAsciiLine(input) ?: break
            val sizeLineBytes = "$sizeLine\r\n".toByteArray(StandardCharsets.ISO_8859_1)
            output.write(sizeLineBytes)
            total += sizeLineBytes.size
            TrafficTelemetry.recordUpload(clientIp, sizeLineBytes.size.toLong())

            val chunkSizeHex = sizeLine.substringBefore(';').trim()
            val chunkSize = chunkSizeHex.toLongOrNull(16) ?: break
            if (chunkSize == 0L) {
                // Forward optional trailer headers up to blank line
                while (true) {
                    val trailer = readAsciiLine(input) ?: break
                    val trailerBytes = "$trailer\r\n".toByteArray(StandardCharsets.ISO_8859_1)
                    output.write(trailerBytes)
                    total += trailerBytes.size
                    TrafficTelemetry.recordUpload(clientIp, trailerBytes.size.toLong())
                    if (trailer.isEmpty()) break
                }
                output.flush()
                break
            }
            total += copyExact(input, output, chunkSize, clientIp)
            val crlf = ByteArray(2)
            var got = 0
            while (got < 2) {
                val r = input.read(crlf, got, 2 - got)
                if (r == -1) break
                got += r
            }
            if (got > 0) {
                output.write(crlf, 0, got)
                output.flush()
                total += got
                TrafficTelemetry.recordUpload(clientIp, got.toLong())
            }
        }
        return total
    }

    private fun copyExact(input: InputStream, output: OutputStream, length: Long, clientIp: String): Long {
        var remaining = length
        val buffer = ByteArray(16 * 1024)
        var sent = 0L
        while (remaining > 0) {
            val toRead = minOf(remaining, buffer.size.toLong()).toInt()
            val read = input.read(buffer, 0, toRead)
            if (read == -1) break
            output.write(buffer, 0, read)
            output.flush()
            remaining -= read
            sent += read
            TrafficTelemetry.recordUpload(clientIp, read.toLong())
        }
        return sent
    }

    private fun isAuthorized(headerValue: String?, expectedToken: String): Boolean {
        if (headerValue == null || !headerValue.startsWith("Basic ", ignoreCase = true)) return false
        val provided = headerValue.substring(6).trim().toByteArray(StandardCharsets.UTF_8)
        val expected = expectedToken.toByteArray(StandardCharsets.UTF_8)
        return MessageDigest.isEqual(provided, expected)
    }

    private fun parseHostPort(input: String, defaultPort: Int): Pair<String, Int>? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        return if (trimmed.startsWith("[")) {
            val closeBracket = trimmed.indexOf(']')
            if (closeBracket <= 1) return null
            val host = trimmed.substring(1, closeBracket)
            val portPart = trimmed.substring(closeBracket + 1)
            val p = if (portPart.startsWith(":")) portPart.substring(1).toIntOrNull() else defaultPort
            if (p == null || p !in 1..65535) null else host to p
        } else {
            val colon = trimmed.lastIndexOf(':')
            if (colon == -1) {
                trimmed to defaultPort
            } else {
                val host = trimmed.substring(0, colon)
                val p = trimmed.substring(colon + 1).toIntOrNull()
                if (host.isBlank() || p == null || p !in 1..65535) null else host to p
            }
        }
    }

    private fun sendSimpleResponse(out: OutputStream, status: String, message: String) {
        val body = message.toByteArray(StandardCharsets.UTF_8)
        val header = buildString {
            append("HTTP/1.1 $status\r\n")
            append("Content-Type: text/plain; charset=utf-8\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Connection: close\r\n\r\n")
        }.toByteArray(StandardCharsets.ISO_8859_1)
        out.write(header)
        out.write(body)
        out.flush()
    }

    private fun cleanClientIp(raw: String?): String {
        if (raw.isNullOrBlank()) return "unknown"
        return raw.removePrefix("::ffff:")
    }
}
