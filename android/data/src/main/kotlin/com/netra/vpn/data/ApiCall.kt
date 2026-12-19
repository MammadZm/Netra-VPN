package com.netra.vpn.data

import java.io.IOException
import retrofit2.HttpException

class ApiException(message: String) : Exception(message)

internal suspend fun <T> safeCall(block: suspend () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (error: Exception) {
        Result.failure(ApiException(mapErrorMessage(error)))
    }

private fun mapErrorMessage(error: Throwable): String = when (error) {
    is IOException -> "Cannot reach the NETRA backend. Check your connection."
    is HttpException -> when (error.code()) {
        400 -> "Invalid request"
        401 -> "Incorrect credentials or session expired"
        403 -> "Access denied"
        404 -> "Resource not found"
        409 -> "This account or resource already exists"
        422 -> "Please check the entered values"
        429 -> "Too many requests. Try again shortly."
        in 500..599 -> "NETRA backend is temporarily unavailable"
        else -> "Request failed (HTTP ${error.code()})"
    }
    else -> "Unexpected error (${error.javaClass.simpleName})"
}
