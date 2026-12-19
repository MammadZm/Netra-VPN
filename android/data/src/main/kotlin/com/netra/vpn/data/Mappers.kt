package com.netra.vpn.data

import com.netra.vpn.core.network.DeviceDto
import com.netra.vpn.core.network.HealthDto
import com.netra.vpn.core.network.ServerDto
import com.netra.vpn.core.network.SubscriptionDto
import com.netra.vpn.core.network.UserDto
import com.netra.vpn.data.local.ServerEntity
import com.netra.vpn.domain.BackendHealth
import com.netra.vpn.domain.Device
import com.netra.vpn.domain.Server
import com.netra.vpn.domain.Subscription
import com.netra.vpn.domain.User

fun UserDto.toDomain(): User = User(
    id = id,
    email = email,
    displayName = displayName,
    createdAt = createdAt,
)

fun SubscriptionDto.toDomain(): Subscription = Subscription(
    id = id,
    plan = plan,
    status = status,
    expiresAt = expiresAt,
    trafficUsedBytes = trafficUsedBytes,
    trafficLimitBytes = trafficLimitBytes,
)

fun DeviceDto.toDomain(): Device = Device(
    id = id,
    deviceName = deviceName,
    platform = platform,
    lastSeenAt = lastSeenAt,
)

fun HealthDto.toDomain(): BackendHealth = BackendHealth(
    status = status,
    database = database,
    version = version,
)

fun ServerDto.toEntity(): ServerEntity = ServerEntity(
    id = id,
    name = name,
    country = country,
    city = city,
    host = host,
    port = port,
    protocolsCsv = protocols.joinToString(","),
    isAvailable = status.equals("online", ignoreCase = true),
    load = load.coerceIn(0, 100),
    isPremium = isPremium,
)

fun ServerEntity.toDomain(): Server = Server(
    id = id,
    name = name,
    country = country,
    city = city,
    host = host,
    port = port,
    protocols = protocolsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() },
    isAvailable = isAvailable,
    load = load,
    isPremium = isPremium,
)
