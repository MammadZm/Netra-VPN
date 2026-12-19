package com.netra.vpn.vpn.protocol.l2tp

import com.google.common.truth.Truth.assertThat
import com.netra.vpn.vpn.api.VpnCapability
import com.netra.vpn.vpn.api.VpnProtocolId
import com.netra.vpn.vpn.api.VpnStartRequest
import kotlinx.coroutines.runBlocking
import org.junit.Test

class L2tpIpsecAdapterTest {

    private val adapter = L2tpIpsecAdapter()

    @Test
    fun reportsUnsupportedByPlatform() {
        assertThat(adapter.info.id).isEqualTo(VpnProtocolId.L2TP)
        assertThat(adapter.info.capability).isEqualTo(VpnCapability.UNSUPPORTED_BY_PLATFORM)
        assertThat(adapter.info.isSelectable).isFalse()
    }

    @Test
    fun connectNeverStartsOrPretendsToConnect() = runBlocking {
        val result = adapter.connect(VpnStartRequest(VpnProtocolId.L2TP, "vpn.example.com"))
        assertThat(result.started).isFalse()
        assertThat(result.pendingConsent).isFalse()
        assertThat(result.message).contains("unsupported")
    }
}
