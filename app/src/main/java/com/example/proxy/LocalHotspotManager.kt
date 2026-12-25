package com.example.proxy

import android.annotation.SuppressLint
import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.example.model.LocalApState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class LocalHotspotManager(private val context: Context) {

    private val _state = MutableStateFlow(LocalApState())
    val state: StateFlow<LocalApState> = _state.asStateFlow()

    private var reservation: WifiManager.LocalOnlyHotspotReservation? = null

    @SuppressLint("MissingPermission")
    fun start() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            _state.update {
                it.copy(
                    isStarting = false,
                    isRunning = false,
                    errorMessage = "Requires Android 8.0 or newer."
                )
            }
            return
        }
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        if (wm == null) {
            _state.update {
                it.copy(
                    isStarting = false,
                    isRunning = false,
                    errorMessage = "Wi-Fi service unavailable on this device."
                )
            }
            return
        }

        stop()
        _state.value = LocalApState(isStarting = true)

        try {
            wm.startLocalOnlyHotspot(
                object : WifiManager.LocalOnlyHotspotCallback() {
                    override fun onStarted(res: WifiManager.LocalOnlyHotspotReservation) {
                        reservation = res
                        val ssid: String?
                        val password: String?
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            val cfg = res.softApConfiguration
                            ssid = cfg.ssid
                            password = cfg.passphrase
                        } else {
                            @Suppress("DEPRECATION")
                            val cfg = res.wifiConfiguration
                            ssid = cfg?.SSID
                            password = cfg?.preSharedKey
                        }
                        val net = NetworkDetector.inspect(context)
                        val apIp = net.primaryLocalApIp ?: net.primaryHotspotIp ?: "192.168.49.1"
                        _state.value = LocalApState(
                            isRunning = true,
                            isStarting = false,
                            ssid = ssid,
                            password = password,
                            ipAddress = apIp,
                            errorMessage = null
                        )
                    }

                    override fun onStopped() {
                        reservation = null
                        _state.value = LocalApState()
                    }

                    override fun onFailed(reason: Int) {
                        reservation = null
                        val reasonText = when (reason) {
                            ERROR_NO_CHANNEL -> "No Wi-Fi channel available right now."
                            ERROR_GENERIC -> "Could not start local hotspot."
                            ERROR_INCOMPATIBLE_MODE -> "Incompatible Wi-Fi mode. Turn off regular hotspot first."
                            ERROR_TETHERING_DISALLOWED -> "Hotspot tethering is disabled by system policy."
                            else -> "Hotspot error code: $reason"
                        }
                        _state.value = LocalApState(
                            isRunning = false,
                            isStarting = false,
                            errorMessage = reasonText
                        )
                    }
                },
                Handler(Looper.getMainLooper())
            )
        } catch (se: SecurityException) {
            _state.value = LocalApState(
                isRunning = false,
                isStarting = false,
                errorMessage = se.localizedMessage ?: "Permission denied."
            )
        } catch (e: Exception) {
            _state.value = LocalApState(
                isRunning = false,
                isStarting = false,
                errorMessage = e.localizedMessage ?: "Unable to start local hotspot."
            )
        }
    }

    fun stop() {
        runCatching { reservation?.close() }
        reservation = null
        _state.value = LocalApState()
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }
}
