package com.netra.vpn.vpn.api

import java.util.UUID

enum class VpnConnectionState {
    DISCONNECTED,
    PREPARING,
    CONNECTING,
    CONNECTED,
    DISCONNECTING,
    ERROR,
}

enum class VpnProtocolId(val wireValue: String) {
    IKEV2("ikev2"),
    L2TP("l2tp");

    companion object {
        fun fromWire(value: String): VpnProtocolId? = entries.firstOrNull {
            it.wireValue.equals(value, ignoreCase = true) || it.name.equals(value, ignoreCase = true)
        }
    }
}

enum class VpnCapability {
    SUPPORTED_SYSTEM_MANAGED,
    REQUIRES_NEWER_ANDROID,
    UNSUPPORTED_BY_PLATFORM,
}

data class VpnProtocolInfo(
    val id: VpnProtocolId,
    val displayName: String,
    val description: String,
    val capability: VpnCapability,
    val requiresApiLevel: Int,
    val isSelectable: Boolean,
)

data class VpnCredentials(
    val host: String,
    val username: String,
    val password: String,
)

data class VpnStartRequest(
    val protocolId: VpnProtocolId,
    val serverHost: String,
    val displayName: String = "NETRA VPN",
    val credentials: VpnCredentials? = null,
)

data class VpnActionResult(
    val started: Boolean,
    val message: String,
    val pendingConsent: Boolean = false,
)

data class VpnConnectionStatus(
    val state: VpnConnectionState = VpnConnectionState.DISCONNECTED,
    val protocolId: VpnProtocolId? = null,
    val serverName: String? = null,
    val serverHost: String? = null,
    val message: String? = null,
    val connectedAtEpochMs: Long? = null,
    val lastError: String? = null,
)

enum class VpnEventLevel { INFO, WARN, ERROR }

data class VpnEvent(
    val id: String = UUID.randomUUID().toString(),
    val timestampMs: Long = System.currentTimeMillis(),
    val level: VpnEventLevel,
    val code: String,
    val message: String,
)

data class VpnSystemStatus(
    val state: VpnConnectionState,
    val message: String? = null,
)

interface VpnProtocolAdapter {
    val info: VpnProtocolInfo

    suspend fun connect(request: VpnStartRequest): VpnActionResult

    suspend fun disconnect(): VpnActionResult

    suspend fun isConfigured(request: VpnStartRequest): Boolean = true
}

/**
 * Implemented by adapters that are backed by the system VPN manager, so the
 * coordinator can reflect OS-level connection changes and revocations.
 */
interface VpnSystemStatusProvider {
    fun systemStatus(): VpnSystemStatus?

    fun deleteProvisionedProfile()
}
