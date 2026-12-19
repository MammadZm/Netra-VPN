package com.netra.vpn.feature.splash

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.netra.vpn.core.designsystem.LocalAppStrings
import com.netra.vpn.core.designsystem.NetraColors
import com.netra.vpn.core.designsystem.NetraLogo
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    LaunchedEffect(Unit) {
        delay(900)
        onFinished()
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(NetraColors.MidnightNavy),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            NetraLogo(modifier = Modifier.size(132.dp))
            Spacer(Modifier.height(20.dp))
            Text(
                text = strings.appName,
                style = MaterialTheme.typography.headlineLarge,
                color = NetraColors.White,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = strings.tagline,
                style = MaterialTheme.typography.bodyMedium,
                color = NetraColors.OnSurfaceMuted,
            )
        }
    }
}
