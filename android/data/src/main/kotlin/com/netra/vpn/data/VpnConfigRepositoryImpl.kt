package com.netra.vpn.data

import com.netra.vpn.core.security.SecureStorage
import com.netra.vpn.domain.Ikev2Config
import com.netra.vpn.domain.VpnConfigRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VpnConfigRepositoryImpl @Inject constructor(
    private val secureStorage: SecureStorage,
) : VpnConfigRepository {

    override fun getIkev2Config(): Ikev2Config? {
        val host = secureStorage.getString(KEY_HOST) ?: return null
        val username = secureStorage.getString(KEY_USERNAME) ?: return null
        val password = secureStorage.getString(KEY_PASSWORD) ?: return null
        if (host.isBlank() || username.isBlank() || password.isEmpty()) return null
        return Ikev2Config(serverHost = host, username = username, password = password)
    }

    override fun saveIkev2Config(config: Ikev2Config) {
        secureStorage.putString(KEY_HOST, config.serverHost.trim())
        secureStorage.putString(KEY_USERNAME, config.username.trim())
        secureStorage.putString(KEY_PASSWORD, config.password)
    }

    override fun clearIkev2Config() {
        secureStorage.remove(KEY_HOST)
        secureStorage.remove(KEY_USERNAME)
        secureStorage.remove(KEY_PASSWORD)
    }

    private companion object {
        const val KEY_HOST = "ikev2_host"
        const val KEY_USERNAME = "ikev2_username"
        const val KEY_PASSWORD = "ikev2_password"
    }
}
