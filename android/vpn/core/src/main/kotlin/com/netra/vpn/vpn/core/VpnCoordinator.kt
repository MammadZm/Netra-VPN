package com.netra.vpn.vpn.core

import com.netra.vpn.vpn.api.VpnActionResult
import com.netra.vpn.vpn.api.VpnCapability
import com.netra.vpn.vpn.api.VpnConnectionState
import com.netra.vpn.vpn.api.VpnConnectionStatus
import com.netra.vpn.vpn.api.VpnCredentials
import com.netra.vpn.vpn.api.VpnEventLevel
import com.netra.vpn.vpn.api.VpnProtocolId
import com.netra.vpn.vpn.api.VpnStartRequest
import com.netra.vpn.vpn.api.VpnSystemStatusProvider
import com.netra.vpn.domain.VpnConfigRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Single source of truth for VPN connection state. Protocol adapters only
 * translate requests to platform APIs; the coordinator enforces state
 * transitions, checks configuration and reflects OS-level state changes.
 */
@Singleton
class VpnCoordinator @Inject constructor(
    private val registry: VpnProtocolRegistry,
    private val configRepository: VpnConfigRepository,
    private val eventLog: VpnEventLog,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val _status = MutableStateFlow(VpnConnectionStatus())
    val status: StateFlow<VpnConnectionStatus> = _status.asStateFlow()

    private var awaitingSystemStart = false
    private var awaitingSinceMs = 0L

    init {
        scope.launch {
            syncFromSystem()
            while (isActive) {
                delay(POLL_INTERVAL_MS)
                val current = _status.value
                val shouldSync = awaitingSystemStart ||
                    current.state == VpnConnectionState.PREPARING ||
                    current.state == VpnConnectionState.CONNECTING ||
                    current.state == VpnConnectionState.CONNECTED ||
                    current.state == VpnConnectionState.DISCONNECTING
                if (shouldSync) {
                    syncFromSystem()
                }
            }
        }
    }

    suspend fun connect(
        protocolId: VpnProtocolId,
        serverName: String?,
        serverHost: String?,
    ): VpnActionResult {
        val current = _status.value
        if (current.state == VpnConnectionState.CONNECTED ||
            current.state == VpnConnectionState.CONNECTING ||
            current.state == VpnConnectionState.PREPARING
        ) {
            return VpnActionResult(false, "A VPN connection is already active or starting")
        }

        val adapter = registry.adapter(protocolId)
            ?: return fail("Unknown VPN protocol: ${protocolId.wireValue}", protocolId)
        val info = adapter.info
        if (!info.isSelectable) {
            val message = when (info.capability) {
                VpnCapability.UNSUPPORTED_BY_PLATFORM ->
                    "${info.displayName} cannot be enabled: Android exposes no public API to establish this protocol"
                VpnCapability.REQUIRES_NEWER_ANDROID ->
                    "${info.displayName} requires Android API ${info.requiresApiLevel} or newer"
                else -> "${info.displayName} is not available"
            }
            return fail(message, protocolId)
        }

        _status.value = VpnConnectionStatus(
            state = VpnConnectionState.PREPARING,
            protocolId = protocolId,
            serverName = serverName,
            serverHost = serverHost,
            message = "Preparing ${info.displayName}",
        )
        eventLog.log(VpnEventLevel.INFO, "vpn.preparing", "Preparing ${info.displayName}")

        val request = when (protocolId) {
            VpnProtocolId.IKEV2 -> {
                val config = configRepository.getIkev2Config()
                    ?: return fail(
                        "IKEv2/IPsec is not configured. Enter server host, username and password in Protocols.",
                        protocolId,
                    )
                VpnStartRequest(
                    protocolId = protocolId,
                    serverHost = config.serverHost,
                    displayName = serverName ?: "NETRA VPN",
                    credentials = VpnCredentials(
                        host = config.serverHost,
                        username = config.username,
                        password = config.password,
                    ),
                )
            }
            else -> VpnStartRequest(
                protocolId = protocolId,
                serverHost = serverHost.orEmpty(),
                displayName = serverName ?: "NETRA VPN",
            )
        }

        val result = adapter.connect(request)
        if (!result.started) {
            return fail(result.message, protocolId)
        }

        awaitingSystemStart = result.pendingConsent
        awaitingSinceMs = System.currentTimeMillis()
        _status.update {
            it.copy(
                state = VpnConnectionState.CONNECTING,
                serverHost = request.serverHost,
                message = result.message,
                lastError = null,
            )
        }
        eventLog.log(
            VpnEventLevel.INFO,
            "vpn.starting",
            if (result.pendingConsent) "Waiting for system VPN approval" else result.message,
        )
        return result
    }

    suspend fun disconnect(): VpnActionResult {
        val current = _status.value
        val protocolId = current.protocolId ?: VpnProtocolId.IKEV2
        _status.update {
            it.copy(state = VpnConnectionState.DISCONNECTING, message = "Disconnecting")
        }
        awaitingSystemStart = false
        val adapter = registry.adapter(protocolId)
        val result = adapter?.disconnect() ?: VpnActionResult(true, "Disconnected")
        if (!result.started) {
            return fail(result.message, protocolId)
        }
        _status.value = VpnConnectionStatus(
            state = VpnConnectionState.DISCONNECTED,
            message = result.message,
        )
        eventLog.log(VpnEventLevel.INFO, "vpn.disconnected", "VPN disconnected")
        return result
    }

    private fun fail(message: String, protocolId: VpnProtocolId?): VpnActionResult {
        val previous = _status.value
        _status.value = VpnConnectionStatus(
            state = VpnConnectionState.ERROR,
            protocolId = protocolId ?: previous.protocolId,
            serverName = previous.serverName,
            serverHost = previous.serverHost,
            message = message,
            lastError = message,
        )
        eventLog.log(VpnEventLevel.ERROR, "vpn.error", message)
        return VpnActionResult(false, message)
    }

    private suspend fun syncFromSystem() {
        val provider = registry.adapter(VpnProtocolId.IKEV2) as? VpnSystemStatusProvider ?: return
        val systemStatus = try {
            provider.systemStatus()
        } catch (_: Exception) {
            null
        }
        val current = _status.value

        if (systemStatus == null) {
            if (awaitingSystemStart &&
                System.currentTimeMillis() - awaitingSinceMs > CONSENT_TIMEOUT_MS
            ) {
                awaitingSystemStart = false
                val message = "VPN setup was not approved in the system dialog"
                _status.value = VpnConnectionStatus(
                    state = VpnConnectionState.DISCONNECTED,
                    message = message,
                )
                eventLog.log(VpnEventLevel.WARN, "vpn.consent.timeout", message)
            }
            return
        }

        when (systemStatus.state) {
            VpnConnectionState.CONNECTED -> {
                if (current.state != VpnConnectionState.CONNECTED) {
                    awaitingSystemStart = false
                    _status.update {
                        it.copy(
                            state = VpnConnectionState.CONNECTED,
                            protocolId = VpnProtocolId.IKEV2,
                            connectedAtEpochMs = it.connectedAtEpochMs ?: System.currentTimeMillis(),
                            message = systemStatus.message ?: "Connected",
                            lastError = null,
                        )
                    }
                    eventLog.log(VpnEventLevel.INFO, "vpn.connected", "IKEv2/IPsec tunnel connected")
                }
            }

            VpnConnectionState.CONNECTING -> {
                val adoptSystemState = awaitingSystemStart ||
                    current.state == VpnConnectionState.DISCONNECTED ||
                    current.state == VpnConnectionState.PREPARING ||
                    current.state == VpnConnectionState.ERROR
                if (adoptSystemState && current.state != VpnConnectionState.CONNECTING) {
                    _status.update {
                        it.copy(
                            state = VpnConnectionState.CONNECTING,
                            protocolId = VpnProtocolId.IKEV2,
                            message = systemStatus.message ?: "Connecting",
                            lastError = null,
                        )
                    }
                }
            }

            VpnConnectionState.ERROR -> {
                if (current.state == VpnConnectionState.CONNECTING ||
                    current.state == VpnConnectionState.CONNECTED
                ) {
                    awaitingSystemStart = false
                    val message = systemStatus.message ?: "IKEv2/IPsec connection failed"
                    _status.update {
                        it.copy(
                            state = VpnConnectionState.ERROR,
                            protocolId = VpnProtocolId.IKEV2,
                            connectedAtEpochMs = null,
                            message = message,
                            lastError = message,
                        )
                    }
                    eventLog.log(VpnEventLevel.ERROR, "vpn.system.failed", message)
                }
            }

            VpnConnectionState.DISCONNECTED -> {
                if (!awaitingSystemStart &&
                    (current.state == VpnConnectionState.CONNECTED ||
                        current.state == VpnConnectionState.CONNECTING)
                ) {
                    _status.update {
                        it.copy(
                            state = VpnConnectionState.DISCONNECTED,
                            connectedAtEpochMs = null,
                            message = "VPN connection was stopped",
                        )
                    }
                    eventLog.log(
                        VpnEventLevel.WARN,
                        "vpn.system.disconnected",
                        "VPN connection was stopped outside the app",
                    )
                }
            }

            else -> Unit
        }
    }

    private companion object {
        const val POLL_INTERVAL_MS = 1_000L
        const val CONSENT_TIMEOUT_MS = 90_000L
    }
}
