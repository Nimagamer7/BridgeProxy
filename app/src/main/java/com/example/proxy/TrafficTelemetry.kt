package com.example.proxy

import com.example.model.ConnectedClient
import com.example.model.ConnectionLogEntry
import com.example.model.ProxyEngineState
import com.example.model.ProxyProtocol
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.InputStream
import java.io.OutputStream
import java.util.ArrayDeque
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

object TrafficTelemetry {
    private const val MAX_LOGS = 120
    private const val MAX_SPEED_SAMPLES = 40

    private val _state = MutableStateFlow(ProxyEngineState())
    val state: StateFlow<ProxyEngineState> = _state.asStateFlow()

    private val activeConnections = AtomicInteger(0)
    private val totalRequests = AtomicLong(0L)
    private val totalBytesUp = AtomicLong(0L)
    private val totalBytesDown = AtomicLong(0L)
    private val logIdCounter = AtomicLong(1L)

    private var lastSampleUp = 0L
    private var lastSampleDown = 0L
    private var lastSampleTimeMs = 0L

    @Volatile
    var logsPaused: Boolean = false

    private class MutableClientStats(
        val ip: String,
        val active: AtomicInteger = AtomicInteger(0),
        val requests: AtomicLong = AtomicLong(0L),
        val bytesIn: AtomicLong = AtomicLong(0L),
        val bytesOut: AtomicLong = AtomicLong(0L),
        @Volatile var lastHost: String = "",
        @Volatile var lastSeenMs: Long = System.currentTimeMillis()
    )

    private val clientsMap = ConcurrentHashMap<String, MutableClientStats>()
    private val logsLock = Any()
    private val logsBuffer = ArrayDeque<ConnectionLogEntry>(MAX_LOGS)

    fun resetForStart(
        boundAddress: String,
        httpPort: Int?,
        socksPort: Int?
    ) {
        activeConnections.set(0)
        totalRequests.set(0L)
        totalBytesUp.set(0L)
        totalBytesDown.set(0L)
        lastSampleUp = 0L
        lastSampleDown = 0L
        lastSampleTimeMs = System.currentTimeMillis()
        clientsMap.clear()
        synchronized(logsLock) { logsBuffer.clear() }
        val now = System.currentTimeMillis()
        _state.value = ProxyEngineState(
            isRunning = true,
            isStarting = false,
            httpListeningPort = httpPort,
            socksListeningPort = socksPort,
            boundAddress = boundAddress,
            startedAtMs = now,
            speedHistoryDown = List(MAX_SPEED_SAMPLES) { 0f },
            speedHistoryUp = List(MAX_SPEED_SAMPLES) { 0f },
            lastError = null
        )
    }

    fun markStarting() {
        _state.update { it.copy(isStarting = true, lastError = null) }
    }

    fun markStopped(error: String? = null) {
        activeConnections.set(0)
        clientsMap.values.forEach { it.active.set(0) }
        _state.update {
            it.copy(
                isRunning = false,
                isStarting = false,
                httpListeningPort = null,
                socksListeningPort = null,
                activeConnections = 0,
                uploadSpeedBps = 0L,
                downloadSpeedBps = 0L,
                lastError = error
            )
        }
    }

    fun onConnectionOpened(clientIp: String): () -> Unit {
        activeConnections.incrementAndGet()
        val client = clientsMap.getOrPut(clientIp) { MutableClientStats(clientIp) }
        client.active.incrementAndGet()
        client.lastSeenMs = System.currentTimeMillis()
        val closed = AtomicInteger(0)
        return {
            if (closed.compareAndSet(0, 1)) {
                activeConnections.decrementAndGet().coerceAtLeast(0)
                client.active.updateAndGet { (it - 1).coerceAtLeast(0) }
                client.lastSeenMs = System.currentTimeMillis()
            }
        }
    }

    fun onRequestStarted(clientIp: String, target: String) {
        totalRequests.incrementAndGet()
        val client = clientsMap.getOrPut(clientIp) { MutableClientStats(clientIp) }
        client.requests.incrementAndGet()
        client.lastHost = target
        client.lastSeenMs = System.currentTimeMillis()
    }

    fun recordUpload(clientIp: String, bytes: Long) {
        if (bytes <= 0) return
        totalBytesUp.addAndGet(bytes)
        clientsMap[clientIp]?.let {
            it.bytesIn.addAndGet(bytes)
            it.lastSeenMs = System.currentTimeMillis()
        }
    }

    fun recordDownload(clientIp: String, bytes: Long) {
        if (bytes <= 0) return
        totalBytesDown.addAndGet(bytes)
        clientsMap[clientIp]?.let {
            it.bytesOut.addAndGet(bytes)
            it.lastSeenMs = System.currentTimeMillis()
        }
    }

    fun addLog(
        protocol: ProxyProtocol,
        clientIp: String,
        target: String,
        status: String,
        isSuccess: Boolean,
        bytesTransferred: Long = 0L
    ) {
        if (logsPaused) return
        val entry = ConnectionLogEntry(
            id = logIdCounter.getAndIncrement(),
            timestampMs = System.currentTimeMillis(),
            protocol = protocol,
            clientIp = clientIp,
            target = target.take(80),
            status = status,
            isSuccess = isSuccess,
            bytesTransferred = bytesTransferred
        )
        synchronized(logsLock) {
            logsBuffer.addFirst(entry)
            while (logsBuffer.size > MAX_LOGS) {
                logsBuffer.removeLast()
            }
        }
    }

    fun clearLogs() {
        synchronized(logsLock) { logsBuffer.clear() }
        _state.update { it.copy(logs = emptyList()) }
    }

    fun publishSnapshot() {
        val now = System.currentTimeMillis()
        val curUp = totalBytesUp.get()
        val curDown = totalBytesDown.get()
        val elapsedSec = ((now - lastSampleTimeMs).coerceAtLeast(250L)) / 1000.0
        val upSpeed = if (lastSampleTimeMs > 0L) ((curUp - lastSampleUp).coerceAtLeast(0L) / elapsedSec).toLong() else 0L
        val downSpeed = if (lastSampleTimeMs > 0L) ((curDown - lastSampleDown).coerceAtLeast(0L) / elapsedSec).toLong() else 0L
        lastSampleUp = curUp
        lastSampleDown = curDown
        lastSampleTimeMs = now

        val clientsList = clientsMap.values
            .map {
                ConnectedClient(
                    ipAddress = it.ip,
                    activeConnections = it.active.get(),
                    totalRequests = it.requests.get(),
                    bytesIn = it.bytesIn.get(),
                    bytesOut = it.bytesOut.get(),
                    lastHost = it.lastHost,
                    lastSeenMs = it.lastSeenMs
                )
            }
            .sortedWith(compareByDescending<ConnectedClient> { it.activeConnections > 0 }.thenByDescending { it.lastSeenMs })

        val logsSnapshot = synchronized(logsLock) { logsBuffer.toList() }

        _state.update { current ->
            val nextDown = (current.speedHistoryDown + downSpeed.toFloat()).takeLast(MAX_SPEED_SAMPLES)
            val nextUp = (current.speedHistoryUp + upSpeed.toFloat()).takeLast(MAX_SPEED_SAMPLES)
            current.copy(
                activeConnections = activeConnections.get().coerceAtLeast(0),
                totalRequests = totalRequests.get(),
                totalBytesUp = curUp,
                totalBytesDown = curDown,
                uploadSpeedBps = upSpeed,
                downloadSpeedBps = downSpeed,
                speedHistoryDown = nextDown,
                speedHistoryUp = nextUp,
                clients = clientsList,
                logs = logsSnapshot
            )
        }
    }

    fun relay(
        input: InputStream,
        output: OutputStream,
        clientIp: String,
        isUpload: Boolean,
        bufferSize: Int = 16 * 1024
    ): Long {
        val buffer = ByteArray(bufferSize)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            output.write(buffer, 0, read)
            output.flush()
            total += read
            if (isUpload) {
                recordUpload(clientIp, read.toLong())
            } else {
                recordDownload(clientIp, read.toLong())
            }
        }
        return total
    }
}
