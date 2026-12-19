package com.netra.vpn.vpn.protocol.ikev2

import android.content.Context
import android.content.Intent
import android.net.Ikev2VpnProfile
import android.net.VpnManager
import android.net.VpnProfileState
import android.os.Build
import com.netra.vpn.vpn.api.VpnActionResult
import com.netra.vpn.vpn.api.VpnCapability
import com.netra.vpn.vpn.api.VpnConnectionState
import com.netra.vpn.vpn.api.VpnProtocolAdapter
import com.netra.vpn.vpn.api.VpnProtocolId
import com.netra.vpn.vpn.api.VpnProtocolInfo
import com.netra.vpn.vpn.api.VpnStartRequest
import com.netra.vpn.vpn.api.VpnSystemStatus
import com.netra.vpn.vpn.api.VpnSystemStatusProvider
import com.netra.vpn.vpn.core.VpnConsentBroker
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Real IKEv2/IPsec adapter backed by the platform [VpnManager].
 *
 * Android 11+ (API 30) exposes [VpnManager.provisionVpnProfile] together with
 * [Ikev2VpnProfile], letting the OS run and own the IKEv2/IPsec tunnel. This
 * adapter never fakes a connection: state is read back from the OS profile.
 */
@Singleton
class Ikev2VpnAdapter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val consentBroker: VpnConsentBroker,
) : VpnProtocolAdapter, VpnSystemStatusProvider {

    override val info: VpnProtocolInfo = VpnProtocolInfo(
        id = VpnProtocolId.IKEV2,
        displayName = "IKEv2/IPsec",
        description = "System-managed IKEv2/IPsec tunnel via Android VpnManager using username/password authentication. The operating system owns and runs the tunnel.",
        capability = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            VpnCapability.SUPPORTED_SYSTEM_MANAGED
        } else {
            VpnCapability.REQUIRES_NEWER_ANDROID
        },
        requiresApiLevel = Build.VERSION_CODES.R,
        isSelectable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R,
    )

    override suspend fun connect(request: VpnStartRequest): VpnActionResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return VpnActionResult(false, "IKEv2/IPsec requires Android 11 (API 30) or newer")
        }
        val credentials = request.credentials
            ?: return VpnActionResult(false, "IKEv2/IPsec is not configured")
        val host = credentials.host.trim()
        val username = credentials.username.trim()
        if (host.isEmpty() || username.isEmpty() || credentials.password.isEmpty()) {
            return VpnActionResult(false, "IKEv2/IPsec configuration is incomplete")
        }
        val manager = context.getSystemService(VpnManager::class.java)
            ?: return VpnActionResult(false, "VPN service is unavailable on this device")

        return try {
            val profile = Ikev2VpnProfile.Builder(host, username)
                .setAuthUsernamePassword(username, credentials.password, null)
                .setMaxMtu(MAX_MTU)
                .setBypassable(false)
                .setMetered(false)
                .build()

            val consentIntent: Intent? = manager.provisionVpnProfile(profile)
            if (consentIntent != null) {
                consentBroker.launchConsent(consentIntent)
                VpnActionResult(
                    started = true,
                    message = "Approve the system VPN request to connect",
                    pendingConsent = true,
                )
            } else {
                val alreadyActive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val state = manager.getProvisionedVpnProfileState()
                    state != null &&
                        (state.state == VpnProfileState.STATE_CONNECTED ||
                            state.state == VpnProfileState.STATE_CONNECTING)
                } else {
                    false
                }
                if (!alreadyActive) {
                    startSystemProfile(manager)
                }
                VpnActionResult(
                    started = true,
                    message = "Starting IKEv2/IPsec tunnel",
                    pendingConsent = false,
                )
            }
        } catch (error: Exception) {
            VpnActionResult(false, "Could not start IKEv2/IPsec (${error.javaClass.simpleName})")
        }
    }

    override suspend fun disconnect(): VpnActionResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return VpnActionResult(false, "IKEv2/IPsec requires Android 11 (API 30) or newer")
        }
        val manager = context.getSystemService(VpnManager::class.java)
            ?: return VpnActionResult(false, "VPN service is unavailable on this device")
        return try {
            manager.stopProvisionedVpnProfile()
            VpnActionResult(true, "Disconnected")
        } catch (error: Exception) {
            VpnActionResult(false, "Could not stop IKEv2/IPsec (${error.javaClass.simpleName})")
        }
    }

    override suspend fun isConfigured(request: VpnStartRequest): Boolean {
        val credentials = request.credentials ?: return false
        return credentials.host.isNotBlank() &&
            credentials.username.isNotBlank() &&
            credentials.password.isNotEmpty()
    }

    override fun systemStatus(): VpnSystemStatus? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return try {
            val manager = context.getSystemService(VpnManager::class.java) ?: return null
            val state = manager.getProvisionedVpnProfileState() ?: return null
            when (state.state) {
                VpnProfileState.STATE_CONNECTED -> VpnSystemStatus(
                    state = VpnConnectionState.CONNECTED,
                    message = "Connected via system IKEv2/IPsec",
                )
                VpnProfileState.STATE_CONNECTING -> VpnSystemStatus(
                    state = VpnConnectionState.CONNECTING,
                    message = "Negotiating IKEv2/IPsec tunnel",
                )
                VpnProfileState.STATE_DISCONNECTED -> VpnSystemStatus(
                    state = VpnConnectionState.DISCONNECTED,
                    message = null,
                )
                VpnProfileState.STATE_FAILED -> VpnSystemStatus(
                    state = VpnConnectionState.ERROR,
                    message = "System failed to establish the IKEv2/IPsec tunnel",
                )
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    override fun deleteProvisionedProfile() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        try {
            context.getSystemService(VpnManager::class.java)?.deleteProvisionedVpnProfile()
        } catch (_: Exception) {
            // Best-effort cleanup only.
        }
    }

    private fun startSystemProfile(manager: VpnManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager.startProvisionedVpnProfileSession()
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            manager.startProvisionedVpnProfile()
        }
    }

    private companion object {
        const val MAX_MTU = 1400
    }
}
