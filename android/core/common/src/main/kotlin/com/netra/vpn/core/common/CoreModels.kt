package com.netra.vpn.core.common

enum class AppLanguage(val tag: String) {
    ENGLISH("en"),
    PERSIAN("fa"),
}

enum class ThemeMode {
    DARK,
    LIGHT,
}

object NetraBuildInfo {
    const val VERSION_NAME = "0.1.0"
    const val VERSION_CODE = 1
}
