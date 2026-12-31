package com.example.proxy

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.model.AppLanguage
import com.example.model.ShareMode
import com.example.ui.i18n.formatSpeed
import com.example.ui.i18n.stringsFor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class ProxyForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var httpServer: HttpProxyServer? = null
    private var socksServer: Socks5ProxyServer? = null
    private var telemetryJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    private var currentAdvertisedIp: String = "192.168.43.1"
    private var currentDisplayPort: Int = 8080
    private var currentLanguage: AppLanguage = AppLanguage.FA

    override fun onCreate() {
        super.onCreate()
        UpstreamConnector.init(applicationContext)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopServersAndSelf()
                return START_NOT_STICKY
            }
            ACTION_START, null -> {
                val httpEnabled = intent?.getBooleanExtra(EXTRA_HTTP_ENABLED, true) ?: true
                val httpPort = intent?.getIntExtra(EXTRA_HTTP_PORT, 8080) ?: 8080
                val socksEnabled = intent?.getBooleanExtra(EXTRA_SOCKS_ENABLED, true) ?: true
                val socksPort = intent?.getIntExtra(EXTRA_SOCKS_PORT, 1080) ?: 1080
                val bindAll = intent?.getBooleanExtra(EXTRA_BIND_ALL, true) ?: true
                val shareModeName = intent?.getStringExtra(EXTRA_SHARE_MODE) ?: ShareMode.HOTSPOT.name
                val shareMode = runCatching { ShareMode.valueOf(shareModeName) }.getOrDefault(ShareMode.HOTSPOT)
                val authEnabled = intent?.getBooleanExtra(EXTRA_AUTH_ENABLED, false) ?: false
                val authUser = intent?.getStringExtra(EXTRA_AUTH_USER) ?: "tunnel"
                val authPass = intent?.getStringExtra(EXTRA_AUTH_PASS) ?: "123456"
                val keepAwake = intent?.getBooleanExtra(EXTRA_KEEP_AWAKE, true) ?: true
                val langName = intent?.getStringExtra(EXTRA_LANGUAGE) ?: AppLanguage.FA.name
                currentLanguage = runCatching { AppLanguage.valueOf(langName) }.getOrDefault(AppLanguage.FA)

                activeShareMode = shareMode
                val snapshot = NetworkDetector.inspect(applicationContext)
                currentAdvertisedIp = snapshot.bestIpFor(activeShareMode, activeLocalApIp, activePreferredIp)
                currentDisplayPort = if (httpEnabled) httpPort else socksPort

                startInForeground(buildNotification(0, 0L, 0L))
                TrafficTelemetry.markStarting()

                serviceScope.launch {
                    startServers(
                        httpEnabled = httpEnabled,
                        httpPort = httpPort,
                        socksEnabled = socksEnabled,
                        socksPort = socksPort,
                        bindAll = bindAll,
                        shareMode = shareMode,
                        authEnabled = authEnabled,
                        authUser = authUser,
                        authPass = authPass,
                        keepAwake = keepAwake
                    )
                }
            }
        }
        return START_STICKY
    }

    private fun startServers(
        httpEnabled: Boolean,
        httpPort: Int,
        socksEnabled: Boolean,
        socksPort: Int,
        bindAll: Boolean,
        shareMode: ShareMode,
        authEnabled: Boolean,
        authUser: String,
        authPass: String,
        keepAwake: Boolean
    ) {
        // Stop any existing listeners first
        stopServersOnly()

        if (!httpEnabled && !socksEnabled) {
            TrafficTelemetry.markStopped("No proxy protocol enabled.")
            stopSelf()
            return
        }

        val snapshot = NetworkDetector.inspect(applicationContext)
        val initialIp = snapshot.bestIpFor(activeShareMode, activeLocalApIp, activePreferredIp)
        val bindHost = if (bindAll) "0.0.0.0" else initialIp
        currentAdvertisedIp = initialIp

        try {
            if (httpEnabled) {
                val http = HttpProxyServer(
                    bindHost = bindHost,
                    port = httpPort,
                    authEnabled = authEnabled,
                    authUsername = authUser,
                    authPassword = authPass,
                    advertisedIpProvider = {
                        NetworkDetector.inspect(applicationContext)
                            .bestIpFor(activeShareMode, activeLocalApIp, activePreferredIp)
                    }
                )
                http.start()
                httpServer = http
            }
            if (socksEnabled) {
                val socks = Socks5ProxyServer(
                    bindHost = bindHost,
                    port = socksPort,
                    authEnabled = authEnabled,
                    authUsername = authUser,
                    authPassword = authPass
                )
                socks.start()
                socksServer = socks
            }

            acquireLocks(keepAwake)
            TrafficTelemetry.resetForStart(
                boundAddress = bindHost,
                httpPort = if (httpEnabled) httpPort else null,
                socksPort = if (socksEnabled) socksPort else null
            )

            telemetryJob?.cancel()
            telemetryJob = serviceScope.launch {
                while (isActive) {
                    delay(1000L)
                    TrafficTelemetry.publishSnapshot()
                    val st = TrafficTelemetry.state.value
                    val liveSnapshot = NetworkDetector.inspect(applicationContext)
                    currentAdvertisedIp = liveSnapshot.bestIpFor(
                        activeShareMode,
                        activeLocalApIp,
                        activePreferredIp
                    )
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    nm.notify(
                        NOTIFICATION_ID,
                        buildNotification(
                            clients = st.clients.count { it.activeConnections > 0 },
                            downSpeed = st.downloadSpeedBps,
                            upSpeed = st.uploadSpeedBps
                        )
                    )
                }
            }
        } catch (e: Exception) {
            stopServersOnly()
            releaseLocks()
            TrafficTelemetry.markStopped(e.localizedMessage ?: e.javaClass.simpleName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
            stopSelf()
        }
    }

    private fun stopServersOnly() {
        telemetryJob?.cancel()
        telemetryJob = null
        httpServer?.stop()
        httpServer = null
        socksServer?.stop()
        socksServer = null
    }

    private fun stopServersAndSelf() {
        stopServersOnly()
        releaseLocks()
        TrafficTelemetry.markStopped()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    private fun acquireLocks(keepCpuAwake: Boolean) {
        releaseLocks()
        val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        if (wm != null) {
            @Suppress("DEPRECATION")
            val lockMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            wifiLock = wm.createWifiLock(lockMode, "BridgeProxy:WifiLock").apply {
                setReferenceCounted(false)
                runCatching { acquire() }
            }
        }
        if (keepCpuAwake) {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "BridgeProxy:WakeLock")?.apply {
                setReferenceCounted(false)
                runCatching { acquire(12 * 60 * 60 * 1000L) }
            }
        }
    }

    private fun releaseLocks() {
        runCatching { if (wifiLock?.isHeld == true) wifiLock?.release() }
        wifiLock = null
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        wakeLock = null
    }

    private fun startInForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(clients: Int, downSpeed: Long, upSpeed: Long): Notification {
        val strings = stringsFor(currentLanguage)
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, ProxyForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPi = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val line1 = strings.notificationSubtextFmt(currentAdvertisedIp, currentDisplayPort, clients)
        val speedLine = "↓ ${formatSpeed(downSpeed)}   ↑ ${formatSpeed(upSpeed)}"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_tunnel)
            .setContentTitle(strings.statusRunning)
            .setContentText(line1)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$line1\n$speedLine"))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(contentPi)
            .addAction(0, strings.stopActionLabel, stopPi)
            .build()
    }

    override fun onDestroy() {
        stopServersOnly()
        releaseLocks()
        TrafficTelemetry.markStopped()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "tunnel_share_proxy_channel"
        private const val NOTIFICATION_ID = 4201

        const val ACTION_START = "com.example.proxy.action.START"
        const val ACTION_STOP = "com.example.proxy.action.STOP"

        const val EXTRA_HTTP_ENABLED = "extra_http_enabled"
        const val EXTRA_HTTP_PORT = "extra_http_port"
        const val EXTRA_SOCKS_ENABLED = "extra_socks_enabled"
        const val EXTRA_SOCKS_PORT = "extra_socks_port"
        const val EXTRA_BIND_ALL = "extra_bind_all"
        const val EXTRA_SHARE_MODE = "extra_share_mode"
        const val EXTRA_AUTH_ENABLED = "extra_auth_enabled"
        const val EXTRA_AUTH_USER = "extra_auth_user"
        const val EXTRA_AUTH_PASS = "extra_auth_pass"
        const val EXTRA_KEEP_AWAKE = "extra_keep_awake"
        const val EXTRA_LANGUAGE = "extra_language"

        @Volatile
        var activeShareMode: ShareMode = ShareMode.HOTSPOT

        @Volatile
        var activeLocalApIp: String? = null

        @Volatile
        var activePreferredIp: String? = null
    }
}
