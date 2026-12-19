package com.netra.vpn.data

import com.netra.vpn.core.network.LoginRequest
import com.netra.vpn.core.network.NetraApi
import com.netra.vpn.core.network.RegisterRequest
import com.netra.vpn.core.security.TokenStorage
import com.netra.vpn.domain.AuthRepository
import com.netra.vpn.domain.User
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.StateFlow

@Singleton
class AuthRepositoryImpl @Inject constructor(
    private val api: NetraApi,
    private val tokenStorage: TokenStorage,
) : AuthRepository {

    override val authenticated: StateFlow<Boolean> = tokenStorage.authenticated

    override suspend fun login(email: String, password: String): Result<User> = safeCall {
        val normalizedEmail = email.trim().lowercase()
        val tokens = api.login(LoginRequest(normalizedEmail, password))
        tokenStorage.saveTokens(tokens.accessToken, tokens.refreshToken)
        api.me().toDomain()
    }

    override suspend fun register(
        email: String,
        password: String,
        displayName: String?,
    ): Result<User> = safeCall {
        val normalizedEmail = email.trim().lowercase()
        val cleanName = displayName?.trim()?.takeIf { it.isNotEmpty() }
        api.register(RegisterRequest(normalizedEmail, password, cleanName))
        val tokens = api.login(LoginRequest(normalizedEmail, password))
        tokenStorage.saveTokens(tokens.accessToken, tokens.refreshToken)
        api.me().toDomain()
    }

    override suspend fun logout(): Result<Unit> = runCatching {
        runCatching { api.logout() }
        tokenStorage.clear()
    }
}
