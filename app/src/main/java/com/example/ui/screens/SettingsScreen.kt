package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.model.AppThemeMode
import com.example.model.ProxyEngineState
import com.example.model.ProxySettings
import com.example.ui.i18n.AppStrings

@Composable
fun SettingsScreen(
    strings: AppStrings,
    settings: ProxySettings,
    engineState: ProxyEngineState,
    onUpdateHttp: (Boolean, Int) -> Unit,
    onUpdateSocks: (Boolean, Int) -> Unit,
    onUpdateAuth: (Boolean, String, String) -> Unit,
    onUpdateBindAll: (Boolean) -> Unit,
    onUpdateKeepAwake: (Boolean) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSelectTheme: (AppThemeMode) -> Unit,
    onApplyAndRestart: () -> Unit,
    onShowToast: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var httpPortText by remember(settings.httpPort) { mutableStateOf(settings.httpPort.toString()) }
    var socksPortText by remember(settings.socksPort) { mutableStateOf(settings.socksPort.toString()) }
    var usernameText by remember(settings.authUsername) { mutableStateOf(settings.authUsername) }
    var passwordText by remember(settings.authPassword) { mutableStateOf(settings.authPassword) }
    var showPassword by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(settings.httpPort) { httpPortText = settings.httpPort.toString() }
    LaunchedEffect(settings.socksPort) { socksPortText = settings.socksPort.toString() }

    fun validateAndSavePorts(): Boolean {
        val hPort = httpPortText.toIntOrNull()
        val sPort = socksPortText.toIntOrNull()
        if (hPort == null || hPort !in 1024..65535 || sPort == null || sPort !in 1024..65535) {
            validationError = strings.invalidPortError
            return false
        }
        if (settings.httpEnabled && settings.socksEnabled && hPort == sPort) {
            validationError = strings.samePortError
            return false
        }
        validationError = null
        onUpdateHttp(settings.httpEnabled, hPort)
        onUpdateSocks(settings.socksEnabled, sPort)
        onUpdateAuth(settings.authEnabled, usernameText, passwordText)
        return true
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
                Text(
                    text = strings.settingsTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            // Servers Section
            item {
                SettingsCard(title = strings.sectionServers) {
                    SwitchSettingRow(
                        title = strings.httpEnabledTitle,
                        subtitle = strings.httpEnabledSub,
                        checked = settings.httpEnabled,
                        onCheckedChange = { checked ->
                            if (!checked && !settings.socksEnabled) {
                                onShowToast(strings.needAtLeastOneProxy)
                            } else {
                                onUpdateHttp(checked, settings.httpPort)
                            }
                        },
                        testTag = "http_enabled_switch"
                    )
                    AnimatedVisibility(visible = settings.httpEnabled) {
                        OutlinedTextField(
                            value = httpPortText,
                            onValueChange = { value ->
                                httpPortText = value.filter { it.isDigit() }.take(5)
                                validationError = null
                            },
                            label = { Text(strings.httpPortTitle) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp)
                                .testTag("http_port_input")
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 10.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )

                    SwitchSettingRow(
                        title = strings.socksEnabledTitle,
                        subtitle = strings.socksEnabledSub,
                        checked = settings.socksEnabled,
                        onCheckedChange = { checked ->
                            if (!checked && !settings.httpEnabled) {
                                onShowToast(strings.needAtLeastOneProxy)
                            } else {
                                onUpdateSocks(checked, settings.socksPort)
                            }
                        },
                        testTag = "socks_enabled_switch"
                    )
                    AnimatedVisibility(visible = settings.socksEnabled) {
                        OutlinedTextField(
                            value = socksPortText,
                            onValueChange = { value ->
                                socksPortText = value.filter { it.isDigit() }.take(5)
                                validationError = null
                            },
                            label = { Text(strings.socksPortTitle) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp)
                                .testTag("socks_port_input")
                        )
                    }

                    if (validationError != null) {
                        Text(
                            text = validationError.orEmpty(),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
            }

            // Security & Network Section
            item {
                SettingsCard(title = strings.sectionSecurity) {
                    SwitchSettingRow(
                        title = strings.authTitle,
                        subtitle = strings.authSub,
                        checked = settings.authEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateAuth(enabled, usernameText, passwordText)
                        },
                        testTag = "auth_enabled_switch"
                    )
                    AnimatedVisibility(visible = settings.authEnabled) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = usernameText,
                                onValueChange = { usernameText = it },
                                label = { Text(strings.usernameLabel) },
                                singleLine = true,
                                leadingIcon = { Icon(Icons.Rounded.Public, contentDescription = null) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("auth_username_input")
                            )
                            OutlinedTextField(
                                value = passwordText,
                                onValueChange = { passwordText = it },
                                label = { Text(strings.passwordLabel) },
                                singleLine = true,
                                visualTransformation = if (showPassword) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                                trailingIcon = {
                                    IconButton(onClick = { showPassword = !showPassword }) {
                                        Icon(
                                            imageVector = if (showPassword) {
                                                Icons.Rounded.VisibilityOff
                                            } else {
                                                Icons.Rounded.Visibility
                                            },
                                            contentDescription = strings.passwordLabel
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("auth_password_input")
                            )
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 10.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )

                    SwitchSettingRow(
                        title = strings.bindAllTitle,
                        subtitle = strings.bindAllSub,
                        checked = settings.bindAllInterfaces,
                        onCheckedChange = onUpdateBindAll,
                        testTag = "bind_all_switch"
                    )
                }
            }

            // Apply & Restart Button
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = {
                            if (validateAndSavePorts()) {
                                if (engineState.isRunning) {
                                    onApplyAndRestart()
                                } else {
                                    onShowToast(strings.save)
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("apply_settings_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (engineState.isRunning) strings.applyAndRestart else strings.save)
                    }
                    if (engineState.isRunning) {
                        Text(
                            text = strings.restartRequiredHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }
            }

            // System & Appearance Section
            item {
                SettingsCard(title = strings.sectionSystem) {
                    SwitchSettingRow(
                        title = strings.keepAwakeTitle,
                        subtitle = strings.keepAwakeSub,
                        checked = settings.keepCpuAwake,
                        onCheckedChange = onUpdateKeepAwake,
                        testTag = "keep_awake_switch"
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 12.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )

                    Text(
                        text = strings.languageTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = settings.language == AppLanguage.FA,
                            onClick = { onSelectLanguage(AppLanguage.FA) },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                            modifier = Modifier.testTag("lang_fa_button")
                        ) {
                            Text("فارسی")
                        }
                        SegmentedButton(
                            selected = settings.language == AppLanguage.EN,
                            onClick = { onSelectLanguage(AppLanguage.EN) },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                            modifier = Modifier.testTag("lang_en_button")
                        ) {
                            Text("English")
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = strings.themeTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        val options = listOf(
                            AppThemeMode.DARK to strings.themeDark,
                            AppThemeMode.LIGHT to strings.themeLight,
                            AppThemeMode.SYSTEM to strings.themeSystem
                        )
                        options.forEachIndexed { idx, (mode, label) ->
                            SegmentedButton(
                                selected = settings.themeMode == mode,
                                onClick = { onSelectTheme(mode) },
                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = options.size)
                            ) {
                                Text(label, maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Helpful built-in web page note
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = strings.aboutCardTitle,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = strings.aboutCardBody,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(10.dp)) }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SwitchSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
