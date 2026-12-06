package com.example.core.network

import com.example.BuildConfig

object NetworkConfig {
  val baseUrl: String = BuildConfig.API_BASE_URL
  const val AUTH_HEADER_PREFIX = "Bearer "
  const val FIREBASE_TOKEN_TIMEOUT_SECONDS = 15L
  const val CONNECT_TIMEOUT_SECONDS = 15L
  const val READ_TIMEOUT_SECONDS = 30L
  const val WRITE_TIMEOUT_SECONDS = 30L
  const val CALL_TIMEOUT_SECONDS = 45L
  const val AI_READ_TIMEOUT_SECONDS = 90L
  const val DEFAULT_PAGE_LIMIT = 20
}
