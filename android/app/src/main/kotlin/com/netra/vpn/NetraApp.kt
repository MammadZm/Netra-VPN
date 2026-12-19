package com.netra.vpn

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.netra.vpn.core.designsystem.LocalAppStrings
import com.netra.vpn.core.designsystem.NetraTheme
import com.netra.vpn.core.designsystem.ProvideNetraStrings
import com.netra.vpn.feature.account.AccountScreen
import com.netra.vpn.feature.dashboard.DashboardScreen
import com.netra.vpn.feature.diagnostics.DiagnosticsScreen
import com.netra.vpn.feature.protocols.ProtocolsScreen
import com.netra.vpn.feature.servers.ServersScreen
import com.netra.vpn.feature.settings.SettingsScreen
import com.netra.vpn.feature.splash.SplashScreen

private object Routes {
    const val DASHBOARD = "dashboard"
    const val SERVERS = "servers"
    const val PROTOCOLS = "protocols"
    const val ACCOUNT = "account"
    const val SETTINGS = "settings"
    const val DIAGNOSTICS = "diagnostics"
}

@Composable
fun NetraApp() {
    val appViewModel: AppViewModel = hiltViewModel()
    val preferences by appViewModel.preferences.collectAsStateWithLifecycle()

    ProvideNetraStrings(language = preferences.language) {
        NetraTheme(themeMode = preferences.themeMode) {
            var showSplash by rememberSaveable { mutableStateOf(true) }
            val navController = rememberNavController()
            val backStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = backStackEntry?.destination?.route ?: Routes.DASHBOARD
            val s = LocalAppStrings.current
            val topLevelRoutes = setOf(
                Routes.DASHBOARD,
                Routes.SERVERS,
                Routes.PROTOCOLS,
                Routes.ACCOUNT,
                Routes.SETTINGS,
            )

            Box(modifier = Modifier.fillMaxSize()) {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    bottomBar = {
                        if (currentRoute in topLevelRoutes) {
                            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                                NavigationBarItem(
                                    selected = currentRoute == Routes.DASHBOARD,
                                    onClick = { navController.navigateTopLevel(Routes.DASHBOARD) },
                                    icon = { Text("⌂") },
                                    label = { Text(s.navDashboard) },
                                )
                                NavigationBarItem(
                                    selected = currentRoute == Routes.SERVERS,
                                    onClick = { navController.navigateTopLevel(Routes.SERVERS) },
                                    icon = { Text("▤") },
                                    label = { Text(s.navServers) },
                                )
                                NavigationBarItem(
                                    selected = currentRoute == Routes.PROTOCOLS,
                                    onClick = { navController.navigateTopLevel(Routes.PROTOCOLS) },
                                    icon = { Text("⇄") },
                                    label = { Text(s.navProtocols) },
                                )
                                NavigationBarItem(
                                    selected = currentRoute == Routes.ACCOUNT,
                                    onClick = { navController.navigateTopLevel(Routes.ACCOUNT) },
                                    icon = { Text("◉") },
                                    label = { Text(s.navAccount) },
                                )
                                NavigationBarItem(
                                    selected = currentRoute == Routes.SETTINGS,
                                    onClick = { navController.navigateTopLevel(Routes.SETTINGS) },
                                    icon = { Text("≡") },
                                    label = { Text(s.navSettings) },
                                )
                            }
                        }
                    },
                ) { innerPadding ->
                    NavHost(
                        navController = navController,
                        startDestination = Routes.DASHBOARD,
                        modifier = Modifier.padding(innerPadding),
                    ) {
                        composable(Routes.DASHBOARD) {
                            DashboardScreen(
                                onOpenServers = { navController.navigate(Routes.SERVERS) },
                                onOpenProtocols = { navController.navigate(Routes.PROTOCOLS) },
                                onOpenDiagnostics = { navController.navigate(Routes.DIAGNOSTICS) },
                            )
                        }
                        composable(Routes.SERVERS) {
                            ServersScreen(onBack = { navController.popBackStack() })
                        }
                        composable(Routes.PROTOCOLS) {
                            ProtocolsScreen(onBack = { navController.popBackStack() })
                        }
                        composable(Routes.ACCOUNT) {
                            AccountScreen(onBack = { navController.popBackStack() })
                        }
                        composable(Routes.SETTINGS) {
                            SettingsScreen(onBack = { navController.popBackStack() })
                        }
                        composable(Routes.DIAGNOSTICS) {
                            DiagnosticsScreen(onBack = { navController.popBackStack() })
                        }
                    }
                }
                if (showSplash) {
                    SplashScreen(onFinished = { showSplash = false })
                }
            }
        }
    }
}

private fun NavHostController.navigateTopLevel(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
