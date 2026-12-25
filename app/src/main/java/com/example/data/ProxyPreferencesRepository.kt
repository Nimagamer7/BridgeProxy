package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppLanguage
import com.example.model.AppThemeMode
import com.example.model.ProxySettings
import com.example.model.ShareMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.proxyDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "tunnel_share_prefs"
)

class ProxyPreferencesRepository(private val context: Context) {

    private object Keys {
        val HTTP_ENABLED = booleanPreferencesKey("http_enabled")
        val HTTP_PORT = intPreferencesKey("http_port")
        val SOCKS_ENABLED = booleanPreferencesKey("socks_enabled")
        val SOCKS_PORT = intPreferencesKey("socks_port")
        val SHARE_MODE = stringPreferencesKey("share_mode")
        val BIND_ALL = booleanPreferencesKey("bind_all_interfaces")
        val AUTH_ENABLED = booleanPreferencesKey("auth_enabled")
        val AUTH_USERNAME = stringPreferencesKey("auth_username")
        val AUTH_PASSWORD = stringPreferencesKey("auth_password")
        val KEEP_AWAKE = booleanPreferencesKey("keep_cpu_awake")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LANGUAGE = stringPreferencesKey("language")
    }

    val settingsFlow: Flow<ProxySettings> = context.proxyDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(androidx.datastore.preferences.core.emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            ProxySettings(
                httpEnabled = prefs[Keys.HTTP_ENABLED] ?: true,
                httpPort = (prefs[Keys.HTTP_PORT] ?: 8080).coerceIn(1024, 65535),
                socksEnabled = prefs[Keys.SOCKS_ENABLED] ?: true,
                socksPort = (prefs[Keys.SOCKS_PORT] ?: 1080).coerceIn(1024, 65535),
                shareMode = prefs[Keys.SHARE_MODE]?.let { name ->
                    runCatching { ShareMode.valueOf(name) }.getOrNull()
                } ?: ShareMode.HOTSPOT,
                bindAllInterfaces = prefs[Keys.BIND_ALL] ?: true,
                authEnabled = prefs[Keys.AUTH_ENABLED] ?: false,
                authUsername = prefs[Keys.AUTH_USERNAME] ?: "tunnel",
                authPassword = prefs[Keys.AUTH_PASSWORD] ?: "123456",
                keepCpuAwake = prefs[Keys.KEEP_AWAKE] ?: true,
                themeMode = prefs[Keys.THEME_MODE]?.let { name ->
                    runCatching { AppThemeMode.valueOf(name) }.getOrNull()
                } ?: AppThemeMode.DARK,
                language = prefs[Keys.LANGUAGE]?.let { name ->
                    runCatching { AppLanguage.valueOf(name) }.getOrNull()
                } ?: AppLanguage.FA
            )
        }

    suspend fun updateSettings(transform: (ProxySettings) -> ProxySettings) {
        context.proxyDataStore.edit { prefs ->
            val current = ProxySettings(
                httpEnabled = prefs[Keys.HTTP_ENABLED] ?: true,
                httpPort = prefs[Keys.HTTP_PORT] ?: 8080,
                socksEnabled = prefs[Keys.SOCKS_ENABLED] ?: true,
                socksPort = prefs[Keys.SOCKS_PORT] ?: 1080,
                shareMode = prefs[Keys.SHARE_MODE]?.let {
                    runCatching { ShareMode.valueOf(it) }.getOrNull()
                } ?: ShareMode.HOTSPOT,
                bindAllInterfaces = prefs[Keys.BIND_ALL] ?: true,
                authEnabled = prefs[Keys.AUTH_ENABLED] ?: false,
                authUsername = prefs[Keys.AUTH_USERNAME] ?: "tunnel",
                authPassword = prefs[Keys.AUTH_PASSWORD] ?: "123456",
                keepCpuAwake = prefs[Keys.KEEP_AWAKE] ?: true,
                themeMode = prefs[Keys.THEME_MODE]?.let {
                    runCatching { AppThemeMode.valueOf(it) }.getOrNull()
                } ?: AppThemeMode.DARK,
                language = prefs[Keys.LANGUAGE]?.let {
                    runCatching { AppLanguage.valueOf(it) }.getOrNull()
                } ?: AppLanguage.FA
            )
            val updated = transform(current)
            prefs[Keys.HTTP_ENABLED] = updated.httpEnabled
            prefs[Keys.HTTP_PORT] = updated.httpPort.coerceIn(1024, 65535)
            prefs[Keys.SOCKS_ENABLED] = updated.socksEnabled
            prefs[Keys.SOCKS_PORT] = updated.socksPort.coerceIn(1024, 65535)
            prefs[Keys.SHARE_MODE] = updated.shareMode.name
            prefs[Keys.BIND_ALL] = updated.bindAllInterfaces
            prefs[Keys.AUTH_ENABLED] = updated.authEnabled
            prefs[Keys.AUTH_USERNAME] = updated.authUsername.trim().ifEmpty { "tunnel" }
            prefs[Keys.AUTH_PASSWORD] = updated.authPassword
            prefs[Keys.KEEP_AWAKE] = updated.keepCpuAwake
            prefs[Keys.THEME_MODE] = updated.themeMode.name
            prefs[Keys.LANGUAGE] = updated.language.name
        }
    }
}
