package com.netra.vpn.core.security

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class RedactorTest {

    @Test
    fun redactsBearerTokens() {
        val out = Redactor.redact("Authorization: Bearer abc.def.ghi")
        assertThat(out).doesNotContain("abc.def.ghi")
        assertThat(out).contains("[REDACTED]")
    }

    @Test
    fun redactsKeyValueSecrets() {
        val out = Redactor.redact("password=hunter2&user=me token:xyz123")
        assertThat(out).doesNotContain("hunter2")
        assertThat(out).doesNotContain("xyz123")
        assertThat(out).contains("user=me")
    }

    @Test
    fun redactsJsonSecrets() {
        val out = Redactor.redact("{\"access_token\":\"secret123\",\"email\":\"a@b.c\"}")
        assertThat(out).doesNotContain("secret123")
        assertThat(out).contains("a@b.c")
    }

    @Test
    fun sensitiveKeysAreCaseInsensitive() {
        assertThat(Redactor.isSensitiveKey("PASSWORD")).isTrue()
        assertThat(Redactor.isSensitiveKey("display_name")).isFalse()
    }
}
