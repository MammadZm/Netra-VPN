package com.netra.vpn.core.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class HealthDto(
    val status: String,
    val database: String = "unknown",
    val version: String = "unknown",
)

@Serializable
data class RegisterRequest(
    val email: String,
    val password: String,
    @SerialName("display_name") val displayName: String? = null,
)

@Serializable
data class LoginRequest(
    val email: String,
    val password: String,
)

@Serializable
data class RefreshRequest(
    @SerialName("refresh_token") val refreshToken: String,
)

@Serializable
data class TokenResponse(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String,
    @SerialName("token_type") val tokenType: String = "bearer",
)

@Serializable
data class UserDto(
    val id: String,
    val email: String,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("created_at") val createdAt: String = "",
)

@Serializable
data class SubscriptionDto(
    val id: String,
    val plan: String,
    val status: String,
    @SerialName("expires_at") val expiresAt: String,
    @SerialName("traffic_used_bytes") val trafficUsedBytes: Long = 0,
    @SerialName("traffic_limit_bytes") val trafficLimitBytes: Long = 0,
)

@Serializable
data class ServerDto(
    val id: String,
    val name: String,
    val country: String,
    val city: String,
    val host: String,
    val port: Int = 0,
    val protocols: List<String> = emptyList(),
    val status: String = "offline",
    val load: Int = 0,
    @SerialName("is_premium") val isPremium: Boolean = false,
)

@Serializable
data class DeviceDto(
    val id: String,
    @SerialName("device_name") val deviceName: String,
    @SerialName("platform") val platform: String,
    @SerialName("last_seen_at") val lastSeenAt: String? = null,
)

@Serializable
data class DeviceRequest(
    @SerialName("device_name") val deviceName: String,
    @SerialName("platform") val platform: String = "android",
)

@Serializable
data class ServerListDto(
    val items: List<ServerDto> = emptyList(),
)

@Serializable
data class SubscriptionListDto(
    val items: List<SubscriptionDto> = emptyList(),
)

@Serializable
data class DeviceListDto(
    val items: List<DeviceDto> = emptyList(),
)

@Serializable
data class ErrorDto(
    val detail: String? = null,
)
