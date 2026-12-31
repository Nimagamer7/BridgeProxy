package com.example

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Help
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.MainViewModel
import com.example.ui.components.QrCodeDialog
import com.example.ui.i18n.stringsFor
import com.example.ui.screens.DevicesScreen
import com.example.ui.screens.GuideScreen
import com.example.ui.screens.HubScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.TunnelShareTheme
import com.example.ui.util.QrCodeUtil
import kotlinx.coroutines.launch

private enum class AppTab(
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    HUB(Icons.Rounded.WifiTethering, Icons.Outlined.WifiTethering, "tab_hub"),
    DEVICES(Icons.Rounded.Devices, Icons.Outlined.Devices, "tab_devices"),
    GUIDE(Icons.Rounded.Help, Icons.Outlined.HelpOutline, "tab_guide"),
    SETTINGS(Icons.Rounded.Settings, Icons.Outlined.Settings, "tab_settings")
}

private data class QrModalData(
    val title: String,
    val subtitle: String,
    val payload: String,
    val displayValue: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TunnelShareApp()
        }
    }
}

@Composable
fun TunnelShareApp(
    viewModel: MainViewModel = viewModel()
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val engineState by viewModel.engineState.collectAsStateWithLifecycle()
    val networkSnapshot by viewModel.networkSnapshot.collectAsStateWithLifecycle()
    val localApState by viewModel.localApState.collectAsStateWithLifecycle()
    val selectedIpOverride by viewModel.selectedIpOverride.collectAsStateWithLifecycle()
    val selfTestState by viewModel.selfTestState.collectAsStateWithLifecycle()
    val logsPaused by viewModel.logsPaused.collectAsStateWithLifecycle()
    val uptimeMs by viewModel.uptimeMs.collectAsStateWithLifecycle()

    val strings = remember(settings.language) { stringsFor(settings.language) }
    val layoutDirection = if (strings.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    var currentTab by rememberSaveable { mutableStateOf(AppTab.HUB) }
    var qrModal by remember { mutableStateOf<QrModalData?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun showToast(message: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    fun copyToClipboard(text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("Bridge Proxy", text))
        showToast(strings.copiedToast)
    }

    fun shareConnectionDetails() {
        val ip = networkSnapshot.bestIpFor(settings.shareMode, localApState.ipAddress, selectedIpOverride)
        val httpPort = engineState.httpListeningPort ?: settings.httpPort
        val socksPort = engineState.socksListeningPort ?: settings.socksPort
        val pacUrl = "http://$ip:$httpPort/proxy.pac"
        val shareBody = buildString {
            appendLine("${strings.appName} — VPN Proxy")
            if (settings.httpEnabled) {
                appendLine("HTTP/HTTPS: $ip:$httpPort")
                appendLine("PAC URL: $pacUrl")
            }
            if (settings.socksEnabled) {
                appendLine("SOCKS5: $ip:$socksPort")
            }
            if (settings.authEnabled) {
                appendLine("Username: ${settings.authUsername}")
                appendLine("Password: ${settings.authPassword}")
            }
        }.trim()
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareBody)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, strings.shareSettings))
        }
    }

    // Back handler returns to Hub tab from secondary tabs
    BackHandler(enabled = currentTab != AppTab.HUB) {
        currentTab = AppTab.HUB
    }

    // Runtime permission launcher for notifications (API 33+)
    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        // Proxy starts regardless of notification permission result
        viewModel.toggleProxy()
    }

    // Runtime permission launcher for LocalOnlyHotspot
    val localApPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results.values.any { it }
        if (granted) {
            viewModel.startLocalHotspot()
        } else {
            showToast(strings.permissionNeededLocalAp)
        }
    }

    fun onToggleProxyWithPermission() {
        if (!engineState.isRunning &&
            !engineState.isStarting &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        viewModel.toggleProxy()
    }

    fun onStartLocalApWithPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.NEARBY_WIFI_DEVICES
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                viewModel.startLocalHotspot()
            } else {
                localApPermLauncher.launch(arrayOf(Manifest.permission.NEARBY_WIFI_DEVICES))
            }
        } else {
            val fineGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            if (fineGranted) {
                viewModel.startLocalHotspot()
            } else {
                localApPermLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshNetwork()
    }

    TunnelShareTheme(themeMode = settings.themeMode) {
        CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 680.dp

                val tabLabel: (AppTab) -> String = { tab ->
                    when (tab) {
                        AppTab.HUB -> strings.tabHub
                        AppTab.DEVICES -> strings.tabDevices
                        AppTab.GUIDE -> strings.tabGuide
                        AppTab.SETTINGS -> strings.tabSettings
                    }
                }

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        if (!useRail) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                tonalElevation = 0.dp
                            ) {
                                AppTab.entries.forEach { tab ->
                                    val selected = currentTab == tab
                                    val label = tabLabel(tab)
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { currentTab = tab },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = label
                                            )
                                        },
                                        label = { Text(label, maxLines = 1) },
                                        modifier = Modifier.testTag(tab.testTag)
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useRail) {
                            NavigationRail(
                                modifier = Modifier.fillMaxHeight(),
                                containerColor = MaterialTheme.colorScheme.surface
                            ) {
                                Spacer(modifier = Modifier.weight(1f))
                                AppTab.entries.forEach { tab ->
                                    val selected = currentTab == tab
                                    val label = tabLabel(tab)
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { currentTab = tab },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = label
                                            )
                                        },
                                        label = { Text(label, maxLines = 1) },
                                        modifier = Modifier.testTag(tab.testTag)
                                    )
                                }
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }

                        when (currentTab) {
                            AppTab.HUB -> HubScreen(
                                strings = strings,
                                settings = settings,
                                engineState = engineState,
                                networkSnapshot = networkSnapshot,
                                localApState = localApState,
                                selectedIpOverride = selectedIpOverride,
                                selfTestState = selfTestState,
                                uptimeMs = uptimeMs,
                                onToggleProxy = { onToggleProxyWithPermission() },
                                onSelectMode = { viewModel.setShareMode(it) },
                                onSelectIp = { viewModel.selectIpOverride(it) },
                                onRunSelfTest = { viewModel.runProxySelfTest() },
                                onOpenHotspotSettings = { viewModel.openHotspotSettings(context) },
                                onOpenWifiSettings = { viewModel.openWifiSettings(context) },
                                onOpenVpnSettings = { viewModel.openVpnSettings(context) },
                                onStartLocalAp = { onStartLocalApWithPermission() },
                                onStopLocalAp = { viewModel.stopLocalHotspot() },
                                onRefreshNetwork = { viewModel.refreshNetwork() },
                                onCopyText = { copyToClipboard(it) },
                                onShareConnection = { shareConnectionDetails() },
                                onShowPacQr = { url ->
                                    qrModal = QrModalData(
                                        title = strings.qrTitlePac,
                                        subtitle = strings.qrSubtitlePac,
                                        payload = url,
                                        displayValue = url
                                    )
                                },
                                onShowSocksQr = { uri ->
                                    qrModal = QrModalData(
                                        title = strings.qrTitleSocks,
                                        subtitle = strings.qrSubtitleSocks,
                                        payload = uri,
                                        displayValue = uri
                                    )
                                },
                                onShowWifiQr = { ssid, password ->
                                    val payload = QrCodeUtil.buildWifiQrPayload(ssid, password)
                                    qrModal = QrModalData(
                                        title = strings.qrTitleWifi,
                                        subtitle = strings.qrSubtitleWifi,
                                        payload = payload,
                                        displayValue = "$ssid  /  $password"
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )

                            AppTab.DEVICES -> DevicesScreen(
                                strings = strings,
                                engineState = engineState,
                                logsPaused = logsPaused,
                                onToggleLogsPaused = { viewModel.toggleLogsPaused() },
                                onClearLogs = { viewModel.clearLogs() },
                                modifier = Modifier.weight(1f)
                            )

                            AppTab.GUIDE -> GuideScreen(
                                strings = strings,
                                settings = settings,
                                engineState = engineState,
                                networkSnapshot = networkSnapshot,
                                localApState = localApState,
                                selectedIpOverride = selectedIpOverride,
                                onCopyText = { copyToClipboard(it) },
                                onShareConnection = { shareConnectionDetails() },
                                onShowPacQr = { url ->
                                    qrModal = QrModalData(
                                        title = strings.qrTitlePac,
                                        subtitle = strings.qrSubtitlePac,
                                        payload = url,
                                        displayValue = url
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )

                            AppTab.SETTINGS -> SettingsScreen(
                                strings = strings,
                                settings = settings,
                                engineState = engineState,
                                onUpdateHttp = { en, port -> viewModel.updateHttpConfig(en, port) },
                                onUpdateSocks = { en, port -> viewModel.updateSocksConfig(en, port) },
                                onUpdateAuth = { en, u, p -> viewModel.updateAuth(en, u, p) },
                                onUpdateBindAll = { viewModel.updateBindAll(it) },
                                onUpdateKeepAwake = { viewModel.updateKeepAwake(it) },
                                onSelectLanguage = { viewModel.setLanguage(it) },
                                onSelectTheme = { viewModel.setThemeMode(it) },
                                onApplyAndRestart = {
                                    viewModel.restartProxyWithCurrentSettings()
                                    showToast(strings.statusStarting)
                                },
                                onShowToast = { showToast(it) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            qrModal?.let { modal ->
                QrCodeDialog(
                    title = modal.title,
                    subtitle = modal.subtitle,
                    payload = modal.payload,
                    displayValue = modal.displayValue,
                    copyLabel = strings.copy,
                    closeLabel = strings.close,
                    onCopy = { copyToClipboard(modal.payload) },
                    onDismiss = { qrModal = null }
                )
            }
        }
    }
}
