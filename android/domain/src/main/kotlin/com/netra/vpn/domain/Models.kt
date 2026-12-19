package com.netra.vpn.domain

data class User(
    val id: String,
    val email: String,
    val displayName: String?,
    val createdAt: String,
)

data class Subscription(
    val id: String,
    val plan: String,
    val status: String,
    val expiresAt: String,
    val trafficUsedBytes: Long,
    val trafficLimitBytes: Long,
)

data class Device(
    val id: String,
    val deviceName: String,
    val platform: String,
    val lastSeenAt: String?,
)

data class Server(
    val id: String,
    val name: String,
    val country: String,
    val city: String,
    val host: String,
    val port: Int,
    val protocols: List<String>,
    val isAvailable: Boolean,
    val load: Int,
    val isPremium: Boolean,
)

data class BackendHealth(
    val status: String,
    val database: String,
    val version: String,
)

data class Ikev2Config(
    val serverHost: String,
    val username: String,
    val password: String,
)
