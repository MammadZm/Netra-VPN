package com.netra.vpn.feature.servers

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.netra.vpn.core.designsystem.LocalAppStrings
import com.netra.vpn.core.designsystem.NetraCard
import com.netra.vpn.core.designsystem.NetraChoiceChip
import com.netra.vpn.core.designsystem.NetraStatusPill
import com.netra.vpn.core.ui.NetraEmptyState
import com.netra.vpn.core.ui.NetraErrorState
import com.netra.vpn.core.ui.NetraTextField
import com.netra.vpn.core.ui.ScreenScaffold
import kotlinx.coroutines.delay

@Composable
fun ServersScreen(
    onBack: () -> Unit,
    viewModel: ServersViewModel = hiltViewModel(),
) {
    val s = LocalAppStrings.current
    val servers by viewModel.filteredServers.collectAsStateWithLifecycle()
    val loading by viewModel.loading.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val region by viewModel.region.collectAsStateWithLifecycle()
    val regions by viewModel.regions.collectAsStateWithLifecycle()
    val selectedId by viewModel.selectedServerId.collectAsStateWithLifecycle()

    LaunchedEffect(message) {
        val current = message
        if (current != null) {
            delay(5_000)
            viewModel.clearMessage()
        }
    }

    ScreenScaffold(
        title = s.serversTitle,
        onBack = onBack,
        actions = {
            IconButton(onClick = viewModel::refresh) {
                Text(text = "↻", style = MaterialTheme.typography.titleLarge)
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(4.dp))
            NetraTextField(
                value = query,
                onValueChange = viewModel::setQuery,
                label = s.search,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NetraChoiceChip(
                    text = s.allRegions,
                    selected = region == null,
                    onClick = { viewModel.setRegion(null) },
                )
                regions.forEach { name ->
                    NetraChoiceChip(
                        text = name,
                        selected = region == name,
                        onClick = { viewModel.setRegion(name) },
                    )
                }
            }
            message?.let { text ->
                Spacer(Modifier.height(8.dp))
                Text(
                    text = text,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Spacer(Modifier.height(8.dp))

            when {
                loading && servers.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }

                error != null -> {
                    NetraErrorState(
                        message = error.orEmpty(),
                        retryLabel = s.retry,
                        onRetry = viewModel::refresh,
                    )
                }

                servers.isEmpty() -> {
                    NetraEmptyState(message = s.empty)
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 16.dp),
                    ) {
                        items(items = servers, key = { it.id }) { server ->
                            NetraCard(
                                modifier = Modifier.clickable(enabled = server.isAvailable) {
                                    viewModel.selectServer(server)
                                },
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = server.name,
                                            style = MaterialTheme.typography.titleMedium,
                                        )
                                        Text(
                                            text = "${server.city}, ${server.country}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = server.protocols.joinToString(" · ").uppercase(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Column(
                                        horizontalAlignment = Alignment.End,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        NetraStatusPill(
                                            text = if (server.isAvailable) s.available else s.unavailable,
                                            color = if (server.isAvailable) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.error
                                            },
                                        )
                                        if (server.id == selectedId) {
                                            NetraStatusPill(
                                                text = s.selected,
                                                color = MaterialTheme.colorScheme.secondary,
                                            )
                                        } else {
                                            Text(
                                                text = s.select,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
