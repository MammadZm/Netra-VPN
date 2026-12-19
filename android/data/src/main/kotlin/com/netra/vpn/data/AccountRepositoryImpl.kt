package com.netra.vpn.data

import android.os.Build
import com.netra.vpn.core.network.DeviceRequest
import com.netra.vpn.core.network.NetraApi
import com.netra.vpn.domain.AccountRepository
import com.netra.vpn.domain.Device
import com.netra.vpn.domain.Subscription
import com.netra.vpn.domain.User
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AccountRepositoryImpl @Inject constructor(
    private val api: NetraApi,
) : AccountRepository {

    override suspend fun getProfile(): Result<User> = safeCall {
        api.me().toDomain()
    }

    override suspend fun getSubscriptions(): Result<List<Subscription>> = safeCall {
        api.subscriptions().items.map { it.toDomain() }
    }

    override suspend fun getDevices(): Result<List<Device>> = safeCall {
        api.devices().items.map { it.toDomain() }
    }

    override suspend fun registerDevice(): Result<Device> = safeCall {
        val deviceName = Build.MODEL.orEmpty().trim().ifEmpty { "Android device" }.take(64)
        api.registerDevice(DeviceRequest(deviceName = deviceName, platform = "android")).toDomain()
    }
}
