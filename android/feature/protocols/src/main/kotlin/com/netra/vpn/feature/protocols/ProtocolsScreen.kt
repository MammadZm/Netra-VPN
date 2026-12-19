package com.netra.vpn.feature.protocols

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.netra.vpn.core.designsystem.LocalAppStrings
import com.netra.vpn.core.designsystem.NetraCard
import com.netra.vpn.core.designsystem.NetraPrimaryButton
import com.netra.vpn.core.designsystem.NetraSecondaryButton
import com.netra.vpn.core.designsystem.NetraStatusPill
import com.netra.vpn.core.ui.NetraTextField
import com.netra.vpn.core.ui.ScreenScaffold
import com.netra.vpn.vpn.api.VpnCapability
import com.netra.vpn.vpn.api.VpnProtocolInfo

@Composable
fun ProtocolsScreen(
    onBack: () -> Unit,
    viewModel: ProtocolsViewModel = hiltViewModel(),
) {
    val s = LocalAppStrings.current
    val context = LocalContext.current
    val selectedProtocolId by viewModel.selectedProtocolId.collectAsStateWithLifecycle()
    val savedConfig by viewModel.savedConfig.collectAsStateWithLifecycle()
    val host by viewModel.host.collectAsStateWithLifecycle()
    val username by viewModel.username.collectAsStateWithLifecycle()
    val password by viewModel.password.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()

    ScreenScaffold(title = s.protocolsTitle, onBack = onBack) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            viewModel.protocols.forEach { info ->
                ProtocolCard(
                    info = info,
                    isSelected = selectedProtocolId == info.id.wireValue,
                    onSelect = { viewModel.selectProtocol(info) },
                    onOpenSystemVpnSettings = { openSystemVpnSettings(context) },
                )
            }

            NetraCard {
                Text(text = s.ikev2ConfigTitle, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                NetraStatusPill(
                    text = if (savedConfig != null) s.saved else s.notConfigured,
                    color = if (savedConfig != null) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Spacer(Modifier.height(12.dp))
                NetraTextField(
                    value = host,
                    onValueChange = viewModel::setHost,
                    label = s.serverHost,
                )
                Spacer(Modifier.height(8.dp))
                NetraTextField(
                    value = username,
                    onValueChange = viewModel::setUsername,
                    label = s.username,
                )
                Spacer(Modifier.height(8.dp))
                NetraTextField(
                    value = password,
                    onValueChange = viewModel::setPassword,
                    label = s.password,
                    isPassword = true,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NetraPrimaryButton(
                        text = s.save,
                        onClick = viewModel::saveIkev2Config,
                        modifier = Modifier.weight(1f),
                    )
                    NetraSecondaryButton(
                        text = s.clear,
                        onClick = viewModel::clearIkev2Config,
                        modifier = Modifier.weight(1f),
                    )
                }
                message?.let { msg ->
                    Spacer(Modifier.height(8.dp))
                    val localized = when (msg) {
                        ProtocolsMessage.SAVED -> s.saved
                        ProtocolsMessage.INVALID_INPUT -> s.invalidIkev2Config
                        ProtocolsMessage.CLEARED -> s.configCleared
                    }
                    Text(
                        text = localized,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (msg == ProtocolsMessage.INVALID_INPUT) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ProtocolCard(
    info: VpnProtocolInfo,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onOpenSystemVpnSettings: () -> Unit,
) {
    val s = LocalAppStrings.current
    NetraCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = info.displayName,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            when (info.capability) {
                VpnCapability.SUPPORTED_SYSTEM_MANAGED -> NetraStatusPill(
                    text = s.supported,
                    color = MaterialTheme.colorScheme.primary,
                )

                VpnCapability.REQUIRES_NEWER_ANDROID -> NetraStatusPill(
                    text = s.requiresAndroid,
                    color = MaterialTheme.colorScheme.secondary,
                )

                VpnCapability.UNSUPPORTED_BY_PLATFORM -> NetraStatusPill(
                    text = s.unsupported,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = info.description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        when (info.capability) {
            VpnCapability.SUPPORTED_SYSTEM_MANAGED -> Text(
                text = s.systemManaged,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            VpnCapability.REQUIRES_NEWER_ANDROID -> Text(
                text = "Android API ${info.requiresApiLevel}+",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            VpnCapability.UNSUPPORTED_BY_PLATFORM -> {
                Text(
                    text = s.unsupportedHintL2tp,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.height(8.dp))
                NetraSecondaryButton(
                    text = s.openSystemVpnSettings,
                    onClick = onOpenSystemVpnSettings,
                )
            }
        }
        if (info.isSelectable) {
            Spacer(Modifier.height(12.dp))
            NetraPrimaryButton(
                text = if (isSelected) s.selected else s.select,
                onClick = onSelect,
                enabled = !isSelected,
            )
        }
    }
}

private fun openSystemVpnSettings(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_VPN_SETTINGS))
    } catch (_: Exception) {
        // Device has no system VPN settings activity.
    }
}
