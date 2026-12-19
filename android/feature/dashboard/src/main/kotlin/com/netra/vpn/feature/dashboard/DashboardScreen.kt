package com.netra.vpn.feature.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.netra.vpn.core.designsystem.AppStrings
import com.netra.vpn.core.designsystem.LocalAppStrings
import com.netra.vpn.core.designsystem.NetraCard
import com.netra.vpn.core.designsystem.NetraLabeledValue
import com.netra.vpn.core.designsystem.NetraLogo
import com.netra.vpn.core.designsystem.NetraPrimaryButton
import com.netra.vpn.core.designsystem.NetraSecondaryButton
import com.netra.vpn.core.designsystem.NetraStatusPill
import com.netra.vpn.core.ui.ScreenScaffold
import com.netra.vpn.vpn.api.VpnConnectionState
import com.netra.vpn.vpn.api.VpnProtocolId
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
fun DashboardScreen(
    onOpenServers: () -> Unit,
    onOpenProtocols: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val s = LocalAppStrings.current
    val status by viewModel.status.collectAsStateWithLifecycle()
    val selectedServer by viewModel.selectedServer.collectAsStateWithLifecycle()
    val selectedProtocolId by viewModel.selectedProtocolId.collectAsStateWithLifecycle()
    val hasIkev2Config by viewModel.hasIkev2Config.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()
    val authenticated by viewModel.authenticated.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.refreshConfigState() }
    LaunchedEffect(actionMessage) {
        val message = actionMessage
        if (message != null) {
            delay(5_000)
            viewModel.clearMessage()
        }
    }

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(status.state, status.connectedAtEpochMs) {
        while (status.state == VpnConnectionState.CONNECTED && status.connectedAtEpochMs != null) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    val connectedAt = status.connectedAtEpochMs
    val duration = if (status.state == VpnConnectionState.CONNECTED && connectedAt != null) {
        formatDuration((now - connectedAt).coerceAtLeast(0))
    } else {
        "--:--"
    }

    val protocolId = VpnProtocolId.fromWire(selectedProtocolId.orEmpty())
    val protocolLabel = when (protocolId) {
        VpnProtocolId.IKEV2 -> s.ikev2Title
        VpnProtocolId.L2TP -> s.l2tpTitle
        null -> s.noProtocolSelected
    }
    val active = status.state == VpnConnectionState.CONNECTED ||
        status.state == VpnConnectionState.CONNECTING
    val transitionBusy = status.state == VpnConnectionState.PREPARING ||
        status.state == VpnConnectionState.DISCONNECTING

    ScreenScaffold(title = s.navDashboard) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NetraLogo(modifier = Modifier.size(56.dp))
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(text = s.appName, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = s.tagline,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            NetraCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NetraStatusPill(
                        text = statusLabel(status.state, s),
                        color = statusColor(status.state),
                    )
                    Spacer(Modifier.weight(1f))
                    Text(text = duration, style = MaterialTheme.typography.titleMedium)
                }
                status.message?.let { message ->
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                status.lastError?.let { error ->
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Spacer(Modifier.height(16.dp))
                NetraPrimaryButton(
                    text = if (active) s.disconnect else s.connect,
                    onClick = {
                        if (active) viewModel.disconnect() else viewModel.connect()
                    },
                    enabled = !transitionBusy,
                )
                if (protocolId == VpnProtocolId.IKEV2 && !hasIkev2Config) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = s.missingIkev2Config,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                actionMessage?.let { message ->
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            NetraCard {
                NetraLabeledValue(
                    label = s.selectedServer,
                    value = selectedServer?.let { "${it.name} (${it.city})" } ?: s.noServerSelected,
                )
                NetraLabeledValue(label = s.selectedProtocol, value = protocolLabel)
                NetraLabeledValue(
                    label = s.accountStatus,
                    value = if (authenticated) s.signedIn else s.signedOut,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NetraSecondaryButton(
                    text = s.navServers,
                    onClick = onOpenServers,
                    modifier = Modifier.weight(1f),
                )
                NetraSecondaryButton(
                    text = s.navProtocols,
                    onClick = onOpenProtocols,
                    modifier = Modifier.weight(1f),
                )
                NetraSecondaryButton(
                    text = s.diagnosticsTitle,
                    onClick = onOpenDiagnostics,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun statusColor(state: VpnConnectionState): Color = when (state) {
    VpnConnectionState.CONNECTED -> com.netra.vpn.core.designsystem.NetraColors.Connected
    VpnConnectionState.CONNECTING,
    VpnConnectionState.PREPARING,
    VpnConnectionState.DISCONNECTING,
    -> com.netra.vpn.core.designsystem.NetraColors.Connecting
    VpnConnectionState.ERROR -> com.netra.vpn.core.designsystem.NetraColors.Error
    VpnConnectionState.DISCONNECTED -> com.netra.vpn.core.designsystem.NetraColors.Disconnected
}

private fun statusLabel(state: VpnConnectionState, s: AppStrings): String = when (state) {
    VpnConnectionState.DISCONNECTED -> s.statusDisconnected
    VpnConnectionState.PREPARING -> s.statusPreparing
    VpnConnectionState.CONNECTING -> s.statusConnecting
    VpnConnectionState.CONNECTED -> s.statusConnected
    VpnConnectionState.DISCONNECTING -> s.statusDisconnecting
    VpnConnectionState.ERROR -> s.statusError
}

private fun formatDuration(ms: Long): String {
    val totalSeconds = ms / 1_000
    val hours = totalSeconds / 3_600
    val minutes = (totalSeconds % 3_600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}
