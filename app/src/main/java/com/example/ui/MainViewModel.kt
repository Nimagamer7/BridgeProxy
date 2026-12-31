package com.example.ui

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkRequest
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ProxyPreferencesRepository
import com.example.model.AppLanguage
import com.example.model.AppThemeMode
import com.example.model.LocalApState
import com.example.model.NetworkSnapshot
import com.example.model.ProxyEngineState
import com.example.model.ProxySettings
import com.example.model.ShareMode
import com.example.proxy.LocalHotspotManager
import com.example.proxy.NetworkDetector
import com.example.proxy.ProxyForegroundService
import com.example.proxy.TrafficTelemetry
import com.example.proxy.UpstreamConnector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.DataInputStream
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.Base64

sealed class SelfTestState {
    data object Idle : SelfTestState()
    data object Running : SelfTestState()
    data class Success(val message: String) : SelfTestState()
    data class Failure(val message: String) : SelfTestState()
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val prefsRepo = ProxyPreferencesRepository(appContext)
    private val localHotspotManager = LocalHotspotManager(appContext)

    val settings: StateFlow<ProxySettings> = prefsRepo.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = ProxySettings()
    )

    val engineState: StateFlow<ProxyEngineState> = TrafficTelemetry.state
    val localApState: StateFlow<LocalApState> = localHotspotManager.state

    private val _networkSnapshot = MutableStateFlow(NetworkDetector.inspect(appContext))
    val networkSnapshot: StateFlow<NetworkSnapshot> = _networkSnapshot.asStateFlow()

    private val _selectedIpOverride = MutableStateFlow<String?>(null)
    val selectedIpOverride: StateFlow<String?> = _selectedIpOverride.asStateFlow()

    private val _selfTestState = MutableStateFlow<SelfTestState>(SelfTestState.Idle)
    val selfTestState: StateFlow<SelfTestState> = _selfTestState.asStateFlow()

    private val _logsPaused = MutableStateFlow(false)
    val logsPaused: StateFlow<Boolean> = _logsPaused.asStateFlow()

    private val _uptimeMs = MutableStateFlow(0L)
    val uptimeMs: StateFlow<Long> = _uptimeMs.asStateFlow()

    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    init {
        UpstreamConnector.init(appContext)
        registerNetworkWatcher()
        viewModelScope.launch {
            localApState.collect { ap ->
                ProxyForegroundService.activeLocalApIp = ap.ipAddress
            }
        }
        viewModelScope.launch {
            settings.collect { cfg ->
                ProxyForegroundService.activeShareMode = cfg.shareMode
            }
        }
        viewModelScope.launch {
            while (isActive) {
                val eng = engineState.value
                if (eng.isRunning && eng.startedAtMs > 0L) {
                    _uptimeMs.value = System.currentTimeMillis() - eng.startedAtMs
                } else {
                    _uptimeMs.value = 0L
                }
                delay(1000L)
            }
        }
    }

    private fun registerNetworkWatcher() {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = refreshNetwork()
            override fun onLost(network: Network) = refreshNetwork()
            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: android.net.NetworkCapabilities
            ) = refreshNetwork()
            override fun onLinkPropertiesChanged(
                network: Network,
                linkProperties: android.net.LinkProperties
            ) = refreshNetwork()
        }
        networkCallback = callback
        runCatching {
            cm.registerNetworkCallback(NetworkRequest.Builder().build(), callback)
        }
    }

    fun refreshNetwork() {
        val snapshot = NetworkDetector.inspect(appContext)
        _networkSnapshot.value = snapshot
        val override = _selectedIpOverride.value
        if (override != null && snapshot.interfaces.none { it.address == override }) {
            _selectedIpOverride.value = null
            ProxyForegroundService.activePreferredIp = null
        }
    }

    fun selectIpOverride(ip: String?) {
        val next = if (_selectedIpOverride.value == ip) null else ip
        _selectedIpOverride.value = next
        ProxyForegroundService.activePreferredIp = next
    }

    fun runProxySelfTest() {
        if (_selfTestState.value is SelfTestState.Running) return
        val eng = engineState.value
        val cfg = settings.value
        val httpPort = eng.httpListeningPort ?: if (cfg.httpEnabled) cfg.httpPort else null
        val socksPort = eng.socksListeningPort ?: if (cfg.socksEnabled) cfg.socksPort else null

        if (!eng.isRunning || (httpPort == null && socksPort == null)) {
            _selfTestState.value = SelfTestState.Failure(
                if (cfg.language == AppLanguage.FA) "ابتدا پروکسی را روشن کنید."
                else "Start the proxy first."
            )
            return
        }

        _selfTestState.value = SelfTestState.Running
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                val startMs = System.currentTimeMillis()
                try {
                    if (httpPort != null) {
                        Socket().use { s ->
                            s.connect(InetSocketAddress("127.0.0.1", httpPort), 4_000)
                            s.soTimeout = 10_000
                            val authLine = if (cfg.authEnabled) {
                                val token = Base64.getEncoder().encodeToString(
                                    "${cfg.authUsername}:${cfg.authPassword}".toByteArray(StandardCharsets.UTF_8)
                                )
                                "Proxy-Authorization: Basic $token\r\n"
                            } else {
                                ""
                            }
                            val req = "GET http://connectivitycheck.gstatic.com/generate_204 HTTP/1.1\r\n" +
                                "Host: connectivitycheck.gstatic.com\r\n" +
                                authLine +
                                "Connection: close\r\n\r\n"
                            s.getOutputStream().write(req.toByteArray(StandardCharsets.ISO_8859_1))
                            s.getOutputStream().flush()
                            val statusLine = BufferedReader(InputStreamReader(s.getInputStream())).readLine().orEmpty()
                            val rtt = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                            if (statusLine.contains("204") || statusLine.contains("200")) {
                                SelfTestState.Success("OK ($statusLine) • ${rtt} ms")
                            } else {
                                SelfTestState.Failure(statusLine.ifBlank { "Empty response from proxy" })
                            }
                        }
                    } else {
                        val sp = socksPort!!
                        Socket().use { s ->
                            s.connect(InetSocketAddress("127.0.0.1", sp), 4_000)
                            s.soTimeout = 10_000
                            val out = s.getOutputStream()
                            val inp = DataInputStream(s.getInputStream())
                            val method = if (cfg.authEnabled) 0x02.toByte() else 0x00.toByte()
                            out.write(byteArrayOf(0x05, 0x01, method))
                            out.flush()
                            inp.readUnsignedByte() // ver
                            val chosen = inp.readUnsignedByte()
                            if (chosen == 0x02) {
                                val u = cfg.authUsername.toByteArray(StandardCharsets.UTF_8)
                                val p = cfg.authPassword.toByteArray(StandardCharsets.UTF_8)
                                out.write(byteArrayOf(0x01, u.size.toByte()) + u + byteArrayOf(p.size.toByte()) + p)
                                out.flush()
                                inp.readUnsignedByte()
                                val authStatus = inp.readUnsignedByte()
                                if (authStatus != 0x00) {
                                    return@withContext SelfTestState.Failure("SOCKS5 Auth Failed")
                                }
                            }
                            val hostBytes = "connectivitycheck.gstatic.com".toByteArray(StandardCharsets.UTF_8)
                            out.write(byteArrayOf(0x05, 0x01, 0x00, 0x03, hostBytes.size.toByte()) + hostBytes + byteArrayOf(0x00, 80))
                            out.flush()
                            val reply = ByteArray(10)
                            inp.readFully(reply)
                            val rtt = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                            if (reply[1].toInt() == 0) {
                                SelfTestState.Success("SOCKS5 OK • ${rtt} ms")
                            } else {
                                SelfTestState.Failure("SOCKS5 Error code: ${reply[1].toInt() and 0xFF}")
                            }
                        }
                    }
                } catch (e: Exception) {
                    SelfTestState.Failure("${e.javaClass.simpleName}: ${e.localizedMessage.orEmpty()}")
                }
            }
            _selfTestState.value = result
        }
    }

    fun toggleProxy() {
        if (engineState.value.isRunning || engineState.value.isStarting) {
            stopProxy()
        } else {
            startProxy()
        }
    }

    fun startProxy(overrideSettings: ProxySettings? = null) {
        val cfg = overrideSettings ?: settings.value
        ProxyForegroundService.activeShareMode = cfg.shareMode
        ProxyForegroundService.activeLocalApIp = localApState.value.ipAddress
        ProxyForegroundService.activePreferredIp = _selectedIpOverride.value
        _selfTestState.value = SelfTestState.Idle

        val intent = Intent(appContext, ProxyForegroundService::class.java).apply {
            action = ProxyForegroundService.ACTION_START
            putExtra(ProxyForegroundService.EXTRA_HTTP_ENABLED, cfg.httpEnabled)
            putExtra(ProxyForegroundService.EXTRA_HTTP_PORT, cfg.httpPort)
            putExtra(ProxyForegroundService.EXTRA_SOCKS_ENABLED, cfg.socksEnabled)
            putExtra(ProxyForegroundService.EXTRA_SOCKS_PORT, cfg.socksPort)
            putExtra(ProxyForegroundService.EXTRA_BIND_ALL, cfg.bindAllInterfaces)
            putExtra(ProxyForegroundService.EXTRA_SHARE_MODE, cfg.shareMode.name)
            putExtra(ProxyForegroundService.EXTRA_AUTH_ENABLED, cfg.authEnabled)
            putExtra(ProxyForegroundService.EXTRA_AUTH_USER, cfg.authUsername)
            putExtra(ProxyForegroundService.EXTRA_AUTH_PASS, cfg.authPassword)
            putExtra(ProxyForegroundService.EXTRA_KEEP_AWAKE, cfg.keepCpuAwake)
            putExtra(ProxyForegroundService.EXTRA_LANGUAGE, cfg.language.name)
        }
        ContextCompat.startForegroundService(appContext, intent)
        refreshNetwork()
    }

    fun stopProxy() {
        _selfTestState.value = SelfTestState.Idle
        val intent = Intent(appContext, ProxyForegroundService::class.java).apply {
            action = ProxyForegroundService.ACTION_STOP
        }
        appContext.startService(intent)
    }

    fun restartProxyWithCurrentSettings() {
        viewModelScope.launch {
            val cfg = settings.value
            if (engineState.value.isRunning) {
                stopProxy()
                delay(350L)
            }
            startProxy(cfg)
        }
    }

    fun setShareMode(mode: ShareMode) {
        _selectedIpOverride.value = null
        ProxyForegroundService.activePreferredIp = null
        ProxyForegroundService.activeShareMode = mode
        viewModelScope.launch {
            prefsRepo.updateSettings { it.copy(shareMode = mode) }
        }
        refreshNetwork()
    }

    fun startLocalHotspot() {
        localHotspotManager.start()
        viewModelScope.launch {
            delay(1500L)
            refreshNetwork()
        }
    }

    fun stopLocalHotspot() {
        localHotspotManager.stop()
        refreshNetwork()
    }

    fun clearLocalApError() {
        localHotspotManager.clearError()
    }

    fun toggleLogsPaused() {
        val next = !_logsPaused.value
        _logsPaused.value = next
        TrafficTelemetry.logsPaused = next
    }

    fun clearLogs() {
        TrafficTelemetry.clearLogs()
    }

    fun updateHttpConfig(enabled: Boolean, port: Int) {
        viewModelScope.launch {
            prefsRepo.updateSettings { it.copy(httpEnabled = enabled, httpPort = port) }
        }
    }

    fun updateSocksConfig(enabled: Boolean, port: Int) {
        viewModelScope.launch {
            prefsRepo.updateSettings { it.copy(socksEnabled = enabled, socksPort = port) }
        }
    }

    fun updateAuth(enabled: Boolean, username: String, password: String) {
        viewModelScope.launch {
            prefsRepo.updateSettings {
                it.copy(
                    authEnabled = enabled,
                    authUsername = username.trim().ifEmpty { "tunnel" },
                    authPassword = password
                )
            }
        }
    }

    fun updateBindAll(bindAll: Boolean) {
        viewModelScope.launch {
            prefsRepo.updateSettings { it.copy(bindAllInterfaces = bindAll) }
        }
    }

    fun updateKeepAwake(keepAwake: Boolean) {
        viewModelScope.launch {
            prefsRepo.updateSettings { it.copy(keepCpuAwake = keepAwake) }
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            prefsRepo.updateSettings { it.copy(themeMode = mode) }
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            prefsRepo.updateSettings { it.copy(language = language) }
        }
    }

    fun openHotspotSettings(context: Context) {
        val candidates = listOf(
            Intent().apply {
                component = ComponentName(
                    "com.android.settings",
                    "com.android.settings.TetherSettings"
                )
            },
            Intent(Settings.ACTION_WIRELESS_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(intent) }.isSuccess) return
        }
    }

    fun openWifiSettings(context: Context) {
        val intent = Intent(Settings.ACTION_WIFI_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openVpnSettings(context: Context) {
        val intent = Intent(Settings.ACTION_VPN_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivity(intent) }.isFailure) {
            openWifiSettings(context)
        }
    }

    override fun onCleared() {
        networkCallback?.let { cb ->
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            runCatching { cm?.unregisterNetworkCallback(cb) }
        }
        localHotspotManager.stop()
        super.onCleared()
    }
}
