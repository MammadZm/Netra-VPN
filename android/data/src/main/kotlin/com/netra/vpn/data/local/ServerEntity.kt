package com.netra.vpn.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "servers")
data class ServerEntity(
    @PrimaryKey val id: String,
    val name: String,
    val country: String,
    val city: String,
    val host: String,
    val port: Int,
    val protocolsCsv: String,
    val isAvailable: Boolean,
    val load: Int,
    val isPremium: Boolean,
)
