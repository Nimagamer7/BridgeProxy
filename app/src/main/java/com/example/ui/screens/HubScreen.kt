package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.LocalApState
import com.example.model.NetworkSnapshot
import com.example.model.ProxyEngineState
import com.example.model.ProxySettings
import com.example.model.ShareMode
import com.example.ui.SelfTestState
import com.example.ui.components.EndpointRow
import com.example.ui.components.LtrMonoText
import com.example.ui.components.PowerToggleOrb
import com.example.ui.components.SpeedSparkline
import com.example.ui.i18n.AppStrings
import com.example.ui.i18n.formatBytes
import com.example.ui.i18n.formatSpeed
import com.example.ui.i18n.formatUptime
import com.example.ui.theme.AmberContainerDark
import com.example.ui.theme.AmberWarn

@Composable
fun HubScreen(
    strings: AppStrings,
    settings: ProxySettings,
    engineState: ProxyEngineState,
    networkSnapshot: NetworkSnapshot,
    localApState: LocalApState,
    selectedIpOverride: String?,
    selfTestState: SelfTestState,
    uptimeMs: Long,
    onToggleProxy: () -> Unit,
    onSelectMode: (ShareMode) -> Unit,
    onSelectIp: (String) -> Unit,
    onRunSelfTest: () -> Unit,
    onOpenHotspotSettings: () -> Unit,
    onOpenWifiSettings: () -> Unit,
    onOpenVpnSettings: () -> Unit,
    onStartLocalAp: () -> Unit,
    onStopLocalAp: () -> Unit,
    onRefreshNetwork: () -> Unit,
    onCopyText: (String) -> Unit,
    onShareConnection: () -> Unit,
    onShowPacQr: (String) -> Unit,
    onShowSocksQr: (String) -> Unit,
    onShowWifiQr: (ssid: String, password: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeIp = networkSnapshot.bestIpFor(settings.shareMode, localApState.ipAddress, selectedIpOverride)
    val httpPort = engineState.httpListeningPort ?: settings.httpPort
    val socksPort = engineState.socksListeningPort ?: settings.socksPort
    val pacUrl = "http://$activeIp:$httpPort/proxy.pac"
    val socksUri = if (settings.authEnabled) {
        "socks5://${settings.authUsername}:${settings.authPassword}@$activeIp:$socksPort"
    } else {
        "socks5://$activeIp:$socksPort"
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Brand & Live VPN Chip
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.appName,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = strings.appTagline,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    VpnStatusChip(
                        isActive = networkSnapshot.isVpnActive,
                        label = if (networkSnapshot.isVpnActive) strings.vpnActive else strings.vpnInactive,
                        onClick = onOpenVpnSettings
                    )
                }
            }

            // Hero Power Toggle Orb
            item {
                PowerToggleOrb(
                    isRunning = engineState.isRunning,
                    isStarting = engineState.isStarting,
                    statusLabel = when {
                        engineState.isStarting -> strings.statusStarting
                        engineState.isRunning -> strings.statusRunning
                        else -> strings.statusStopped
                    },
                    actionHint = if (engineState.isRunning) strings.tapToStop else strings.tapToStart,
                    uptimeText = if (engineState.isRunning) formatUptime(uptimeMs) else null,
                    onClick = onToggleProxy,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }

            // Error banner if proxy failed to start
            item {
                AnimatedVisibility(
                    visible = engineState.lastError != null,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    WarningBanner(
                        message = "${strings.startFailedPrefix}${engineState.lastError.orEmpty()}",
                        isError = true
                    )
                }
            }

            // Contextual warning when VPN is not detected
            item {
                AnimatedVisibility(
                    visible = !networkSnapshot.isVpnActive,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    WarningBanner(
                        message = strings.vpnWarningBanner,
                        isError = false,
                        actionLabel = strings.vpnInactive,
                        onAction = onOpenVpnSettings
                    )
                }
            }

            // Share Mode Selector Card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = strings.shareModeTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            IconButton(
                                onClick = onRefreshNetwork,
                                modifier = Modifier.testTag("refresh_network_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = strings.refreshNetwork,
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ModeTile(
                                title = strings.modeHotspot,
                                icon = Icons.Rounded.WifiTethering,
                                selected = settings.shareMode == ShareMode.HOTSPOT,
                                onClick = { onSelectMode(ShareMode.HOTSPOT) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("mode_hotspot_button")
                            )
                            ModeTile(
                                title = strings.modeWifi,
                                icon = Icons.Rounded.Wifi,
                                selected = settings.shareMode == ShareMode.WIFI_LAN,
                                onClick = { onSelectMode(ShareMode.WIFI_LAN) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("mode_wifi_button")
                            )
                            ModeTile(
                                title = strings.modeLocalAp,
                                icon = Icons.Rounded.Router,
                                selected = settings.shareMode == ShareMode.LOCAL_AP,
                                onClick = { onSelectMode(ShareMode.LOCAL_AP) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("mode_local_ap_button")
                            )
                        }

                        val modeSubtitle = when (settings.shareMode) {
                            ShareMode.HOTSPOT -> strings.modeHotspotSub
                            ShareMode.WIFI_LAN -> strings.modeWifiSub
                            ShareMode.LOCAL_AP -> strings.modeLocalApSub
                        }
                        Text(
                            text = modeSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        // Contextual Mode Action
                        when (settings.shareMode) {
                            ShareMode.HOTSPOT -> {
                                if (!networkSnapshot.isHotspotLikelyActive) {
                                    Text(
                                        text = strings.hotspotWarningBanner,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = AmberWarn
                                    )
                                }
                                OutlinedButton(
                                    onClick = onOpenHotspotSettings,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("open_hotspot_settings_button"),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Settings,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(strings.openHotspotSettings)
                                }
                            }

                            ShareMode.WIFI_LAN -> {
                                if (!networkSnapshot.isWifiConnected) {
                                    Text(
                                        text = strings.wifiWarningBanner,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = AmberWarn
                                    )
                                } else {
                                    Text(
                                        text = strings.wifiIsolationNote,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OutlinedButton(
                                    onClick = onOpenWifiSettings,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("open_wifi_settings_button"),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Wifi,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(strings.openWifiSettings)
                                }
                            }

                            ShareMode.LOCAL_AP -> {
                                if (localApState.errorMessage != null) {
                                    Text(
                                        text = localApState.errorMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                                if (localApState.isRunning && localApState.ssid != null) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                        border = BorderStroke(
                                            1.dp,
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                                        )
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = strings.localApSsidLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                LtrMonoText(
                                                    text = localApState.ssid,
                                                    fontSizeSp = 13f,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            if (!localApState.password.isNullOrBlank()) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = strings.localApPasswordLabel,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    LtrMonoText(
                                                        text = localApState.password,
                                                        fontSizeSp = 13f,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Column(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                OutlinedButton(
                                                    onClick = {
                                                        onShowWifiQr(
                                                            localApState.ssid,
                                                            localApState.password.orEmpty()
                                                        )
                                                    },
                                                    modifier = Modifier.fillMaxWidth(),
                                                    shape = RoundedCornerShape(12.dp),
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.QrCode2,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(strings.localApShowQr, maxLines = 1, softWrap = false)
                                                }
                                                Button(
                                                    onClick = onStopLocalAp,
                                                    modifier = Modifier.fillMaxWidth(),
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = MaterialTheme.colorScheme.errorContainer,
                                                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                                                    ),
                                                    shape = RoundedCornerShape(12.dp),
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                                                ) {
                                                    Text(strings.stopLocalAp, maxLines = 1, softWrap = false)
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    Button(
                                        onClick = onStartLocalAp,
                                        enabled = !localApState.isStarting,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("start_local_ap_button"),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        if (localApState.isStarting) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp,
                                                color = MaterialTheme.colorScheme.onPrimary
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(strings.startingLocalAp)
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.Router,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(strings.startLocalAp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Live Connection Endpoints Card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = strings.connectionDetailsTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            TextButton(
                                onClick = onShareConnection,
                                modifier = Modifier.testTag("share_connection_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.shareSettings)
                            }
                        }

                        EndpointRow(
                            label = strings.ipAddressLabel,
                            value = activeIp,
                            badgeText = if (settings.authEnabled) strings.authBadge else null,
                            onCopy = { onCopyText(activeIp) },
                            copyTestTag = "copy_ip_button"
                        )

                        if (settings.httpEnabled) {
                            EndpointRow(
                                label = strings.httpProxyLabel,
                                value = "$activeIp:$httpPort",
                                onCopy = { onCopyText("$activeIp:$httpPort") },
                                copyTestTag = "copy_http_button"
                            )
                            EndpointRow(
                                label = strings.pacUrlLabel,
                                value = pacUrl,
                                onCopy = { onCopyText(pacUrl) },
                                onShowQr = { onShowPacQr(pacUrl) },
                                copyTestTag = "copy_pac_button"
                            )
                        }

                        if (settings.socksEnabled) {
                            EndpointRow(
                                label = strings.socksProxyLabel,
                                value = "$activeIp:$socksPort",
                                onCopy = { onCopyText("$activeIp:$socksPort") },
                                onShowQr = { onShowSocksQr(socksUri) },
                                copyTestTag = "copy_socks_button"
                            )
                        }

                        if (!settings.bindAllInterfaces) {
                            Text(
                                text = strings.bindWarningSingleIp,
                                style = MaterialTheme.typography.bodySmall,
                                color = AmberWarn
                            )
                        }

                        if (engineState.isRunning) {
                            OutlinedButton(
                                onClick = onRunSelfTest,
                                enabled = selfTestState !is SelfTestState.Running,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("self_test_button"),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                if (selfTestState is SelfTestState.Running) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(strings.testingProxy)
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Shield,
                                        contentDescription = null,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(strings.testProxy)
                                }
                            }
                            when (selfTestState) {
                                is SelfTestState.Success -> {
                                    LtrMonoText(
                                        text = "✓ ${selfTestState.message}",
                                        fontSizeSp = 12f,
                                        color = MaterialTheme.colorScheme.secondary,
                                        maxLines = 2
                                    )
                                }
                                is SelfTestState.Failure -> {
                                    LtrMonoText(
                                        text = "✕ ${selfTestState.message}",
                                        fontSizeSp = 12f,
                                        color = MaterialTheme.colorScheme.error,
                                        maxLines = 3
                                    )
                                }
                                else -> Unit
                            }
                        }
                    }
                }
            }

            // Live Throughput Sparkline Card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = strings.liveThroughput,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MetricPill(
                                label = strings.downloadLabel,
                                value = formatSpeed(engineState.downloadSpeedBps),
                                subValue = "${strings.totalDownLabel}: ${formatBytes(engineState.totalBytesDown)}",
                                accentColor = MaterialTheme.colorScheme.primary,
                                icon = Icons.Rounded.ArrowDownward,
                                modifier = Modifier.weight(1f)
                            )
                            MetricPill(
                                label = strings.uploadLabel,
                                value = formatSpeed(engineState.uploadSpeedBps),
                                subValue = "${strings.totalUpLabel}: ${formatBytes(engineState.totalBytesUp)}",
                                accentColor = MaterialTheme.colorScheme.tertiary,
                                icon = Icons.Rounded.ArrowUpward,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        SpeedSparkline(
                            downSamples = engineState.speedHistoryDown.ifEmpty { listOf(0f, 0f) },
                            upSamples = engineState.speedHistoryUp.ifEmpty { listOf(0f, 0f) },
                            downColor = MaterialTheme.colorScheme.primary,
                            upColor = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(78.dp)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            StatMini(strings.activeConnsLabel, engineState.activeConnections.toString())
                            StatMini(strings.requestsLabel, engineState.totalRequests.toString())
                            StatMini(
                                strings.uptimeLabel,
                                if (engineState.isRunning) formatUptime(uptimeMs) else "00:00"
                            )
                        }
                    }
                }
            }

            // Detected Network Interfaces
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Lan,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = strings.detectedInterfaces,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (networkSnapshot.interfaces.isEmpty()) {
                            Text(
                                text = strings.noInterfacesFound,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Text(
                                text = strings.tapInterfaceHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            networkSnapshot.interfaces.forEach { info ->
                                val isSelected = info.address == activeIp
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSelectIp(info.address) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainer
                                    },
                                    border = BorderStroke(
                                        width = 1.dp,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        }
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${info.name} • ${info.modeHint.name}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                        LtrMonoText(
                                            text = info.address,
                                            fontSizeSp = 12.5f,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(10.dp)) }
        }
    }
}

@Composable
private fun VpnStatusChip(
    isActive: Boolean,
    label: String,
    onClick: () -> Unit
) {
    val bg = if (isActive) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        AmberContainerDark.copy(alpha = 0.72f)
    }
    val fg = if (isActive) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        AmberWarn
    }
    Surface(
        shape = CircleShape,
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.45f)),
        modifier = Modifier
            .testTag("vpn_status_chip")
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isActive) Icons.Rounded.Shield else Icons.Rounded.WarningAmber,
                contentDescription = label,
                modifier = Modifier.size(16.dp),
                tint = fg
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = fg,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ModeTile(
    title: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    val border = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val fg = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = bg,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, border)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                modifier = Modifier.size(22.dp),
                tint = fg
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun WarningBanner(
    message: String,
    isError: Boolean,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val bg = if (isError) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        AmberContainerDark.copy(alpha = 0.65f)
    }
    val fg = if (isError) MaterialTheme.colorScheme.onErrorContainer else AmberWarn

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = if (isError) fg else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            if (actionLabel != null && onAction != null) {
                TextButton(onClick = onAction) {
                    Text(actionLabel, color = fg, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun MetricPill(
    label: String,
    value: String,
    subValue: String,
    accentColor: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    modifier = Modifier.size(15.dp),
                    tint = accentColor
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            LtrMonoText(
                text = value,
                fontSizeSp = 15f,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subValue,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StatMini(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        LtrMonoText(
            text = value,
            fontSizeSp = 14f,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
