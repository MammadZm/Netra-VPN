package com.netra.vpn.core.security

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Small encrypted key-value store used for tokens and VPN credentials.
 * Values are encrypted with an Android Keystore key before touching disk.
 */
@Singleton
class SecureStorage @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val crypto = CryptoManager()

    fun putString(key: String, value: String) {
        prefs.edit().putString(key, crypto.encrypt(value)).apply()
    }

    fun getString(key: String): String? =
        prefs.getString(key, null)?.let { crypto.decrypt(it) }

    fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }

    private companion object {
        const val PREFS_NAME = "netra_secure_prefs"
    }
}

@Singleton
class TokenStorage @Inject constructor(
    private val secureStorage: SecureStorage,
) {
    private val _authenticated = MutableStateFlow(!secureStorage.getString(KEY_ACCESS).isNullOrEmpty())
    val authenticated: StateFlow<Boolean> = _authenticated.asStateFlow()

    fun accessToken(): String? = secureStorage.getString(KEY_ACCESS)

    fun refreshToken(): String? = secureStorage.getString(KEY_REFRESH)

    fun saveTokens(accessToken: String, refreshToken: String) {
        secureStorage.putString(KEY_ACCESS, accessToken)
        secureStorage.putString(KEY_REFRESH, refreshToken)
        _authenticated.value = true
    }

    fun clear() {
        secureStorage.remove(KEY_ACCESS)
        secureStorage.remove(KEY_REFRESH)
        _authenticated.value = false
    }

    private companion object {
        const val KEY_ACCESS = "auth_access_token"
        const val KEY_REFRESH = "auth_refresh_token"
    }
}
