package com.netra.vpn.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.netra.vpn.core.common.AppLanguage
import com.netra.vpn.core.common.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.userPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "netra_user_prefs"
)

data class UserPreferences(
    val language: AppLanguage = AppLanguage.ENGLISH,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val notificationsEnabled: Boolean = true,
    val selectedProtocolId: String? = null,
    val selectedServerId: String? = null,
)

@Singleton
class UserPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    val preferences: Flow<UserPreferences> = context.userPreferencesDataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { prefs ->
            UserPreferences(
                language = parseEnum(prefs[Keys.LANGUAGE], AppLanguage.ENGLISH),
                themeMode = parseEnum(prefs[Keys.THEME_MODE], ThemeMode.DARK),
                notificationsEnabled = prefs[Keys.NOTIFICATIONS] ?: true,
                selectedProtocolId = prefs[Keys.SELECTED_PROTOCOL],
                selectedServerId = prefs[Keys.SELECTED_SERVER],
            )
        }

    suspend fun setLanguage(language: AppLanguage) {
        context.userPreferencesDataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun setThemeMode(themeMode: ThemeMode) {
        context.userPreferencesDataStore.edit { it[Keys.THEME_MODE] = themeMode.name }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.userPreferencesDataStore.edit { it[Keys.NOTIFICATIONS] = enabled }
    }

    suspend fun setSelectedProtocol(protocolId: String?) {
        context.userPreferencesDataStore.edit { prefs ->
            if (protocolId == null) prefs.remove(Keys.SELECTED_PROTOCOL)
            else prefs[Keys.SELECTED_PROTOCOL] = protocolId
        }
    }

    suspend fun setSelectedServer(serverId: String?) {
        context.userPreferencesDataStore.edit { prefs ->
            if (serverId == null) prefs.remove(Keys.SELECTED_SERVER)
            else prefs[Keys.SELECTED_SERVER] = serverId
        }
    }

    private inline fun <reified T : Enum<T>> parseEnum(name: String?, default: T): T =
        name?.let { runCatching { enumValueOf<T>(it) }.getOrNull() } ?: default

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val NOTIFICATIONS = booleanPreferencesKey("notifications_enabled")
        val SELECTED_PROTOCOL = stringPreferencesKey("selected_protocol_id")
        val SELECTED_SERVER = stringPreferencesKey("selected_server_id")
    }
}
