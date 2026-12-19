package com.netra.vpn.feature.diagnostics

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.netra.vpn.core.designsystem.NetraSecondaryButton
import com.netra.vpn.core.ui.ScreenScaffold
import com.netra.vpn.core.ui.UiState
import com.netra.vpn.vpn.api.VpnConnectionState
import com.netra.vpn.vpn.api.VpnEvent
import com.netra.vpn.vpn.api.VpnEventLevel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DiagnosticsScreen(
    onBack: () -> Unit,
    viewModel: DiagnosticsViewModel = hiltViewModel(),
) {
    val s = LocalAppStrings.current
    val health by viewModel.health.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val events by viewModel.events.collectAsStateWithLifecycle()

    ScreenScaffold(
        title = s.diagnosticsTitle,
        onBack = onBack,
        actions = {
            IconButton(onClick = viewModel::checkBackend) {
                Text(text = "↻", style = MaterialTheme.typography.titleLarge)
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            NetraCard {
                Text(text = s.backendStatus, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                when (val state = health) {
                    is UiState.Loading -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(text = s.loading, style = MaterialTheme.typography.bodyMedium)
                        }
                    }

                    is UiState.Success -> {
                        NetraLabeledValue(
                            label = s.backendStatus,
                            value = "${state.data.status} (${state.data.database})",
                        )
                        NetraLabeledValue(label = s.version, value = state.data.version)
                    }

                    is UiState.Error -> {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Spacer(Modifier.height(10.dp))
                        NetraSecondaryButton(text = s.retry, onClick = viewModel::checkBackend)
                    }
                }
            }

            NetraCard {
                Text(text = s.connectionState, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                NetraLabeledValue(
                    label = s.connectionState,
                    value = statusLabel(status.state, s),
                )
                status.message?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                status.lastError?.let { error ->
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            NetraCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = s.recentEvents,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    if (events.isNotEmpty()) {
                        Text(
                            text = s.clearEvents,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .clickable { viewModel.clearEvents() },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (events.isEmpty()) {
                    Text(
                        text = s.noEvents,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        events.take(40).forEach { event ->
                            EventRow(event)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EventRow(event: VpnEvent) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .padding(top = 5.dp)
                .size(8.dp)
                .background(eventColor(event.level), CircleShape),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = event.code,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = event.message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = formatTime(event.timestampMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun eventColor(level: VpnEventLevel): Color = when (level) {
    VpnEventLevel.INFO -> MaterialTheme.colorScheme.primary
    VpnEventLevel.WARN -> MaterialTheme.colorScheme.secondary
    VpnEventLevel.ERROR -> MaterialTheme.colorScheme.error
}

private fun formatTime(timestampMs: Long): String =
    SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(timestampMs))

private fun statusLabel(state: VpnConnectionState, s: AppStrings): String = when (state) {
    VpnConnectionState.DISCONNECTED -> s.statusDisconnected
    VpnConnectionState.PREPARING -> s.statusPreparing
    VpnConnectionState.CONNECTING -> s.statusConnecting
    VpnConnectionState.CONNECTED -> s.statusConnected
    VpnConnectionState.DISCONNECTING -> s.statusDisconnecting
    VpnConnectionState.ERROR -> s.statusError
}
