package com.netra.vpn.vpn.core

import com.netra.vpn.vpn.api.VpnProtocolAdapter
import com.netra.vpn.vpn.api.VpnProtocolId
import com.netra.vpn.vpn.api.VpnProtocolInfo
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VpnProtocolRegistry @Inject constructor(
    adapters: Set<@JvmSuppressWildcards VpnProtocolAdapter>,
) {
    private val adaptersById: Map<VpnProtocolId, VpnProtocolAdapter> =
        adapters.associateBy { it.info.id }

    val protocols: List<VpnProtocolInfo> =
        adapters.map { it.info }.sortedBy { it.id.ordinal }

    fun adapter(protocolId: VpnProtocolId): VpnProtocolAdapter? = adaptersById[protocolId]

    fun info(protocolId: VpnProtocolId): VpnProtocolInfo? = adaptersById[protocolId]?.info
}
