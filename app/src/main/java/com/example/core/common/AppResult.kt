package com.example.core.common

enum class ThemeMode(val label: String) {
  SYSTEM("System default"),
  LIGHT("Light"),
  DARK("Dark"),
}

sealed class AppResult<out T> {
  data class Success<T>(val data: T, val requestId: String? = null) : AppResult<T>()
  data class Error(
    val code: String,
    val message: String,
    val httpStatus: Int? = null,
    val retryable: Boolean = false,
    val requestId: String? = null,
    val retryAfterSeconds: Long? = null,
  ) : AppResult<Nothing>()
}
