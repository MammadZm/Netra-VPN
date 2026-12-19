package com.netra.vpn.core.security

/**
 * Redacts credentials and secret values before any log or diagnostic output.
 * Never rely on this as the only defense: callers must avoid logging secrets at all.
 */
object Redactor {

    private val bearerPattern = Regex("(?i)Bearer\\s+[A-Za-z0-9._~+/=-]+")
    private val secretPairPattern = Regex(
        "(?i)\\b(password|passwd|psk|preshared|secret|token|access_token|refresh_token|authorization)\\b\"?\\s*[=:]\\s*\"?[^\\s\"&;,}]+"
    )

    fun redact(value: String): String {
        var output = bearerPattern.replace(value, "Bearer [REDACTED]")
        output = secretPairPattern.replace(output) { match ->
            "${match.groupValues[1]}=[REDACTED]"
        }
        return output
    }

    fun isSensitiveKey(key: String): Boolean = SENSITIVE_KEYS.contains(key.lowercase())

    private val SENSITIVE_KEYS = setOf(
        "authorization",
        "password",
        "passwd",
        "psk",
        "preshared",
        "secret",
        "token",
        "access_token",
        "refresh_token",
        "private_key",
        "privatekey",
        "certificate",
    )
}
