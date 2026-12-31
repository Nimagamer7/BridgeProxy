package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LaptopMac
import androidx.compose.material.icons.rounded.PhoneIphone
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.LocalApState
import com.example.model.NetworkSnapshot
import com.example.model.ProxyEngineState
import com.example.model.ProxySettings
import com.example.ui.components.LtrMonoText
import com.example.ui.i18n.AppStrings

private enum class GuidePlatform { ANDROID, IOS, WINDOWS, MAC, CONSOLE }

@Composable
fun GuideScreen(
    strings: AppStrings,
    settings: ProxySettings,
    engineState: ProxyEngineState,
    networkSnapshot: NetworkSnapshot,
    localApState: LocalApState,
    selectedIpOverride: String? = null,
    onCopyText: (String) -> Unit,
    onShareConnection: () -> Unit,
    onShowPacQr: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedPlatform by rememberSaveable { mutableStateOf(GuidePlatform.ANDROID) }

    val activeIp = networkSnapshot.bestIpFor(settings.shareMode, localApState.ipAddress, selectedIpOverride)
    val httpPort = engineState.httpListeningPort ?: settings.httpPort
    val socksPort = engineState.socksListeningPort ?: settings.socksPort
    val pacUrl = "http://$activeIp:$httpPort/proxy.pac"

    val steps = when (selectedPlatform) {
        GuidePlatform.ANDROID -> strings.guideAndroidSteps(activeIp, httpPort, pacUrl, settings.authEnabled)
        GuidePlatform.IOS -> strings.guideIosSteps(activeIp, httpPort, pacUrl, settings.authEnabled)
        GuidePlatform.WINDOWS -> strings.guideWindowsSteps(activeIp, httpPort, pacUrl, socksPort)
        GuidePlatform.MAC -> strings.guideMacSteps(activeIp, httpPort, pacUrl, socksPort)
        GuidePlatform.CONSOLE -> strings.guideConsoleSteps(activeIp, httpPort)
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
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = strings.guideTitle,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = strings.guideIntro,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Live Endpoint Summary Pill
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "HTTP / HTTPS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                LtrMonoText(
                                    text = "$activeIp:$httpPort",
                                    fontSizeSp = 13.5f,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (settings.socksEnabled) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.End
                                ) {
                                    Text(
                                        text = "SOCKS5",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    LtrMonoText(
                                        text = "$activeIp:$socksPort",
                                        fontSizeSp = 13.5f,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.tertiary
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onCopyText(pacUrl) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("guide_copy_pac_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("PAC", maxLines = 1, softWrap = false)
                                }
                                OutlinedButton(
                                    onClick = { onShowPacQr(pacUrl) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("guide_qr_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.QrCode2,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.showQr, maxLines = 1, softWrap = false)
                                }
                            }
                            Button(
                                onClick = onShareConnection,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("guide_share_button"),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 11.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(strings.shareSettings, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }

            // Platform Picker Row
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PlatformChip(strings.guideAndroid, Icons.Rounded.Android, selectedPlatform == GuidePlatform.ANDROID) {
                        selectedPlatform = GuidePlatform.ANDROID
                    }
                    PlatformChip(strings.guideIos, Icons.Rounded.PhoneIphone, selectedPlatform == GuidePlatform.IOS) {
                        selectedPlatform = GuidePlatform.IOS
                    }
                    PlatformChip(strings.guideWindows, Icons.Rounded.Computer, selectedPlatform == GuidePlatform.WINDOWS) {
                        selectedPlatform = GuidePlatform.WINDOWS
                    }
                    PlatformChip(strings.guideMac, Icons.Rounded.LaptopMac, selectedPlatform == GuidePlatform.MAC) {
                        selectedPlatform = GuidePlatform.MAC
                    }
                    PlatformChip(strings.guideConsole, Icons.Rounded.Tv, selectedPlatform == GuidePlatform.CONSOLE) {
                        selectedPlatform = GuidePlatform.CONSOLE
                    }
                }
            }

            // Step-by-step Instructions Card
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
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        steps.forEachIndexed { idx, stepText ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    modifier = Modifier.size(28.dp),
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        LtrMonoText(
                                            text = "${idx + 1}",
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            fontSizeSp = 12.5f,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Text(
                                    text = stepText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(top = 3.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Architecture explanation card
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(22.dp)
                                .padding(top = 2.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = strings.guideTipTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = strings.guideTipBody,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(10.dp)) }
        }
    }
}

@Composable
private fun PlatformChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, maxLines = 1) },
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
        }
    )
}
