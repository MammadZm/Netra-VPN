package com.netra.vpn.data

import com.google.common.truth.Truth.assertThat
import com.netra.vpn.core.network.ServerDto
import org.junit.Test

class MappersTest {

    @Test
    fun serverDtoRoundTripsThroughEntity() {
        val dto = ServerDto(
            id = "s1",
            name = "Frankfurt",
            country = "Germany",
            city = "Frankfurt",
            host = "de1.example.com",
            port = 500,
            protocols = listOf("ikev2", "l2tp"),
            status = "online",
            load = 42,
            isPremium = true,
        )
        val domain = dto.toEntity().toDomain()
        assertThat(domain.id).isEqualTo("s1")
        assertThat(domain.protocols).containsExactly("ikev2", "l2tp").inOrder()
        assertThat(domain.isAvailable).isTrue()
        assertThat(domain.load).isEqualTo(42)
        assertThat(domain.isPremium).isTrue()
        assertThat(domain.port).isEqualTo(500)
    }

    @Test
    fun offlineServerIsUnavailableAndLoadIsClamped() {
        val dto = ServerDto(
            id = "s2",
            name = "Tehran",
            country = "Iran",
            city = "Tehran",
            host = "ir1.example.com",
            port = 4500,
            protocols = listOf("ikev2"),
            status = "offline",
            load = 150,
        )
        val entity = dto.toEntity()
        assertThat(entity.isAvailable).isFalse()
        assertThat(entity.load).isEqualTo(100)
        assertThat(entity.toDomain().isAvailable).isFalse()
        assertThat(entity.toDomain().protocols).containsExactly("ikev2")
    }
}
