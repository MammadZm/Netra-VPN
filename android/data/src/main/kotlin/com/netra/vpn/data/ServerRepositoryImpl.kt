package com.netra.vpn.data

import com.netra.vpn.core.network.NetraApi
import com.netra.vpn.data.local.ServerDao
import com.netra.vpn.domain.Server
import com.netra.vpn.domain.ServerRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class ServerRepositoryImpl @Inject constructor(
    private val dao: ServerDao,
    private val api: NetraApi,
) : ServerRepository {

    override fun observeServers(): Flow<List<Server>> =
        dao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override suspend fun refreshServers(): Result<Unit> = safeCall {
        val items = api.servers().items.map { it.toEntity() }
        dao.replaceAll(items)
    }
}
