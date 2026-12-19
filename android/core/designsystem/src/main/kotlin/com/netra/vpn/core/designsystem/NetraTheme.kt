package com.netra.vpn.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import com.netra.vpn.core.common.ThemeMode

@Composable
fun NetraTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit,
) {
    val colorScheme = when (themeMode) {
        ThemeMode.DARK -> NetraColors.DarkColorScheme
        ThemeMode.LIGHT -> NetraColors.LightColorScheme
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = NetraTypography,
        content = content,
    )
}
