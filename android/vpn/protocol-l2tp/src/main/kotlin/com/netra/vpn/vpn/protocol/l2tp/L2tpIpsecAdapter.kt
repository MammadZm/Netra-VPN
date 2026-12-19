package com.netra.vpn.vpn.protocol.l2tp

import com.netra.vpn.vpn.api.VpnActionResult
import com.netra.vpn.vpn.api.VpnCapability
import com.netra.vpn.vpn.api.VpnProtocolAdapter
import com.netra.vpn.vpn.api.VpnProtocolId
import com.netra.vpn.vpn.api.VpnProtocolInfo
import com.netra.vpn.vpn.api.VpnStartRequest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * L2TP/IPsec is NOT implementable by third-party Android apps through public
 * APIs: VpnService only provides a TUN device, and VpnManager only supports
 * IKEv2. This adapter therefore reports UNSUPPORTED_BY_PLATFORM and never
 * pretends to connect.
 */
@Singleton
class L2tpIpsecAdapter @Inject constructor() : VpnProtocolAdapter {

    override val info: VpnProtocolInfo = VpnProtocolInfo(
        id = VpnProtocolId.L2TP,
        displayName = "L2TP/IPsec",
        description = "Legacy L2TP/IPsec. Android provides no public app API to establish this tunnel, so it is detected as unsupported rather than simulated.",
        capability = VpnCapability.UNSUPPORTED_BY_PLATFORM,
        requiresApiLevel = 26,
        isSelectable = false,
    )

    override suspend fun connect(request: VpnStartRequest): VpnActionResult =
        VpnActionResult(
            started = false,
            message = UNSUPPORTED_MESSAGE,
        )

    override suspend fun disconnect(): VpnActionResult =
        VpnActionResult(started = true, message = "Nothing to disconnect")

    override suspend fun isConfigured(request: VpnStartRequest): Boolean = false

    private companion object {
        const val UNSUPPORTED_MESSAGE =
            "L2TP/IPsec is unsupported by the Android platform API; automatic connection is unavailable"
    }
}
