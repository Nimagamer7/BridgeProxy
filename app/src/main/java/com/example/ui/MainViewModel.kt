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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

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

    private val _logsPaused = MutableStateFlow(false)
    val logsPaused: StateFlow<Boolean> = _logsPaused.asStateFlow()

    private val _uptimeMs = MutableStateFlow(0L)
    val uptimeMs: StateFlow<Long> = _uptimeMs.asStateFlow()

    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    init {
        registerNetworkWatcher()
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
        }
        networkCallback = callback
        runCatching {
            cm.registerNetworkCallback(NetworkRequest.Builder().build(), callback)
        }
    }

    fun refreshNetwork() {
        _networkSnapshot.value = NetworkDetector.inspect(appContext)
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
