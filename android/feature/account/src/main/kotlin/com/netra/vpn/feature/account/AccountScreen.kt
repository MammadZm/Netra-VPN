package com.netra.vpn.feature.account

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.netra.vpn.core.designsystem.LocalAppStrings
import com.netra.vpn.core.designsystem.NetraCard
import com.netra.vpn.core.designsystem.NetraLabeledValue
import com.netra.vpn.core.designsystem.NetraPrimaryButton
import com.netra.vpn.core.designsystem.NetraSecondaryButton
import com.netra.vpn.core.ui.NetraTextField
import com.netra.vpn.core.ui.ScreenScaffold
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
fun AccountScreen(
    onBack: () -> Unit,
    viewModel: AccountViewModel = hiltViewModel(),
) {
    val s = LocalAppStrings.current
    val authenticated by viewModel.authenticated.collectAsStateWithLifecycle()
    val email by viewModel.email.collectAsStateWithLifecycle()
    val password by viewModel.password.collectAsStateWithLifecycle()
    val displayName by viewModel.displayName.collectAsStateWithLifecycle()
    val registerMode by viewModel.registerMode.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val subscriptions by viewModel.subscriptions.collectAsStateWithLifecycle()
    val devices by viewModel.devices.collectAsStateWithLifecycle()

    LaunchedEffect(message) {
        val current = message
        if (current != null) {
            delay(6_000)
            viewModel.clearMessage()
        }
    }

    ScreenScaffold(title = s.accountTitle, onBack = onBack) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            message?.let { text ->
                Text(
                    text = text,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            if (!authenticated) {
                NetraCard {
                    Text(
                        text = if (registerMode) s.register else s.login,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.height(12.dp))
                    NetraTextField(
                        value = email,
                        onValueChange = viewModel::setEmail,
                        label = s.email,
                    )
                    Spacer(Modifier.height(8.dp))
                    NetraTextField(
                        value = password,
                        onValueChange = viewModel::setPassword,
                        label = s.password,
                        isPassword = true,
                    )
                    if (registerMode) {
                        Spacer(Modifier.height(8.dp))
                        NetraTextField(
                            value = displayName,
                            onValueChange = viewModel::setDisplayName,
                            label = s.displayName,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    NetraPrimaryButton(
                        text = if (registerMode) s.register else s.login,
                        onClick = if (registerMode) viewModel::register else viewModel::login,
                        enabled = !busy,
                    )
                    Spacer(Modifier.height(8.dp))
                    NetraSecondaryButton(
                        text = if (registerMode) s.login else s.register,
                        onClick = viewModel::toggleMode,
                        enabled = !busy,
                    )
                }
            } else {
                NetraCard {
                    Text(text = s.profile, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    NetraLabeledValue(label = s.email, value = profile?.email ?: "-")
                    NetraLabeledValue(
                        label = s.displayName,
                        value = profile?.displayName?.takeIf { it.isNotBlank() } ?: "-",
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NetraSecondaryButton(
                            text = s.refresh,
                            onClick = viewModel::refreshAccount,
                            enabled = !busy,
                            modifier = Modifier.weight(1f),
                        )
                        NetraSecondaryButton(
                            text = s.logout,
                            onClick = viewModel::logout,
                            enabled = !busy,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                NetraCard {
                    Text(text = s.subscription, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    if (subscriptions.isEmpty()) {
                        Text(
                            text = s.noSubscription,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            subscriptions.forEach { subscription ->
                                Column {
                                    Text(
                                        text = "${subscription.plan} · ${subscription.status}",
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Text(
                                        text = subscription.expiresAt,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = "${formatBytes(subscription.trafficUsedBytes)} / ${formatBytes(subscription.trafficLimitBytes)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }

                NetraCard {
                    Text(text = s.devices, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    if (devices.isEmpty()) {
                        Text(
                            text = s.noDevices,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            devices.forEach { device ->
                                Column {
                                    Text(text = device.deviceName, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = device.platform,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    device.lastSeenAt?.let { lastSeen ->
                                        Text(
                                            text = lastSeen,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    NetraSecondaryButton(
                        text = s.addDevice,
                        onClick = viewModel::registerDevice,
                        enabled = !busy,
                    )
                }
            }
        }
    }
}

private fun formatBytes(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        String.format(Locale.US, "%.1f GB", mb / 1024.0)
    } else {
        String.format(Locale.US, "%.1f MB", mb)
    }
}
