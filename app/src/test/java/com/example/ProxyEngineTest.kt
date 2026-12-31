package com.example

import com.example.proxy.HttpProxyServer
import com.example.proxy.Socks5ProxyServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.DataInputStream
import java.io.InputStreamReader
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.Base64

class ProxyEngineTest {

    private fun pickFreePort(): Int = ServerSocket(0).use { it.localPort }

    @Test
    fun httpProxy_servesPacAndEnforcesBasicAuth() {
        val proxyPort = pickFreePort()
        val server = HttpProxyServer(
            bindHost = "127.0.0.1",
            port = proxyPort,
            authEnabled = true,
            authUsername = "alice",
            authPassword = "secret",
            advertisedIpProvider = { "192.168.43.1" }
        )
        server.start()
        try {
            // 1. PAC file should work without auth
            Socket("127.0.0.1", proxyPort).use { s ->
                val out = s.getOutputStream()
                out.write("GET /proxy.pac HTTP/1.1\r\nHost: 192.168.43.1:$proxyPort\r\n\r\n".toByteArray())
                out.flush()
                val body = s.getInputStream().bufferedReader().readText()
                assertTrue("Expected 200 OK for PAC", body.contains("200 OK"))
                assertTrue("Expected PROXY directive", body.contains("PROXY 192.168.43.1:$proxyPort"))
                assertTrue("PAC must not call dnsResolve", !body.contains("dnsResolve"))
            }

            // 2. Unauthenticated CONNECT should return 407
            Socket("127.0.0.1", proxyPort).use { s ->
                val out = s.getOutputStream()
                out.write("CONNECT 127.0.0.1:443 HTTP/1.1\r\nHost: 127.0.0.1:443\r\n\r\n".toByteArray())
                out.flush()
                val firstLine = BufferedReader(InputStreamReader(s.getInputStream())).readLine()
                assertTrue("Expected 407, got $firstLine", firstLine.contains("407"))
            }

            // 3. Authenticated CONNECT to a local echo server should tunnel bytes cleanly
            val echoServer = ServerSocket(0)
            val echoPort = echoServer.localPort
            val echoThread = Thread {
                echoServer.use { ss ->
                    ss.accept().use { client ->
                        val line = BufferedReader(InputStreamReader(client.getInputStream())).readLine()
                        client.getOutputStream().write("ECHO:$line\n".toByteArray(StandardCharsets.UTF_8))
                        client.getOutputStream().flush()
                    }
                }
            }
            echoThread.start()

            val token = Base64.getEncoder().encodeToString("alice:secret".toByteArray(StandardCharsets.UTF_8))
            Socket("127.0.0.1", proxyPort).use { s ->
                val out = s.getOutputStream()
                val req = "CONNECT 127.0.0.1:$echoPort HTTP/1.1\r\n" +
                    "Host: 127.0.0.1:$echoPort\r\n" +
                    "Proxy-Authorization: Basic $token\r\n\r\n"
                out.write(req.toByteArray(StandardCharsets.ISO_8859_1))
                out.flush()
                val reader = BufferedReader(InputStreamReader(s.getInputStream()))
                val statusLine = reader.readLine()
                assertTrue("Expected 200 Established, got $statusLine", statusLine.contains("200"))
                reader.readLine() // blank line

                out.write("hello-vpn\n".toByteArray(StandardCharsets.UTF_8))
                out.flush()
                val echoed = reader.readLine()
                assertEquals("ECHO:hello-vpn", echoed)
            }
            echoThread.join(3000)
        } finally {
            server.stop()
        }
    }

    @Test
    fun socks5Proxy_authenticatesAndTunnelsTcp() {
        val echoServer = ServerSocket(0)
        val echoPort = echoServer.localPort
        val echoThread = Thread {
            echoServer.use { ss ->
                ss.accept().use { client ->
                    val line = BufferedReader(InputStreamReader(client.getInputStream())).readLine()
                    client.getOutputStream().write("S5:$line\n".toByteArray(StandardCharsets.UTF_8))
                    client.getOutputStream().flush()
                }
            }
        }
        echoThread.start()

        val proxyPort = pickFreePort()
        val socks = Socks5ProxyServer(
            bindHost = "127.0.0.1",
            port = proxyPort,
            authEnabled = true,
            authUsername = "u1",
            authPassword = "p1"
        )
        socks.start()
        try {
            Socket("127.0.0.1", proxyPort).use { s ->
                val out = s.getOutputStream()
                val input = DataInputStream(s.getInputStream())

                // Greeting: SOCKS5, 1 method, user/pass (0x02)
                out.write(byteArrayOf(0x05, 0x01, 0x02))
                out.flush()
                assertEquals(0x05, input.readUnsignedByte())
                assertEquals(0x02, input.readUnsignedByte())

                // RFC 1929 auth
                val u = "u1".toByteArray(StandardCharsets.UTF_8)
                val p = "p1".toByteArray(StandardCharsets.UTF_8)
                out.write(byteArrayOf(0x01, u.size.toByte()) + u + byteArrayOf(p.size.toByte()) + p)
                out.flush()
                assertEquals(0x01, input.readUnsignedByte())
                assertEquals(0x00, input.readUnsignedByte())

                // CONNECT 127.0.0.1:echoPort
                val req = byteArrayOf(
                    0x05, 0x01, 0x00, 0x01,
                    127, 0, 0, 1,
                    ((echoPort ushr 8) and 0xFF).toByte(),
                    (echoPort and 0xFF).toByte()
                )
                out.write(req)
                out.flush()
                val reply = ByteArray(10)
                input.readFully(reply)
                assertEquals(0x05, reply[0].toInt() and 0xFF)
                assertEquals(0x00, reply[1].toInt() and 0xFF)

                // Send payload over tunnel
                out.write("ping\n".toByteArray(StandardCharsets.UTF_8))
                out.flush()
                val echoed = BufferedReader(InputStreamReader(input)).readLine()
                assertEquals("S5:ping", echoed)
            }
            echoThread.join(3000)
        } finally {
            socks.stop()
        }
    }
}
