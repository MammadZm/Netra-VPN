package com.netra.vpn.core.network

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

interface NetraApi {

    @GET("api/v1/health")
    suspend fun health(): HealthDto

    @POST("api/v1/auth/register")
    suspend fun register(@Body request: RegisterRequest): UserDto

    @POST("api/v1/auth/login")
    suspend fun login(@Body request: LoginRequest): TokenResponse

    @POST("api/v1/auth/refresh")
    suspend fun refresh(@Body request: RefreshRequest): TokenResponse

    @POST("api/v1/auth/logout")
    suspend fun logout()

    @GET("api/v1/users/me")
    suspend fun me(): UserDto

    @GET("api/v1/subscriptions")
    suspend fun subscriptions(): SubscriptionListDto

    @GET("api/v1/devices")
    suspend fun devices(): DeviceListDto

    @POST("api/v1/devices")
    suspend fun registerDevice(@Body request: DeviceRequest): DeviceDto

    @GET("api/v1/servers")
    suspend fun servers(): ServerListDto
}
