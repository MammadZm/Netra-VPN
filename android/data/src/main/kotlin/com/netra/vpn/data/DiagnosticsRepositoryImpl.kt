package com.netra.vpn.data

import com.netra.vpn.core.network.NetraApi
import com.netra.vpn.domain.BackendHealth
import com.netra.vpn.domain.DiagnosticsRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DiagnosticsRepositoryImpl @Inject constructor(
    private val api: NetraApi,
) : DiagnosticsRepository {

    override suspend fun health(): Result<BackendHealth> = safeCall {
        api.health().toDomain()
    }
}
