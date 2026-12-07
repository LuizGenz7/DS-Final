package com.example

import android.content.Context
import android.content.SharedPreferences
import com.example.core.common.AppResult
import com.example.core.database.AssistantSupportDao
import com.example.core.database.CatalogueAndSyncDao
import com.example.core.database.CommunityProjectDao
import com.example.core.database.DevSphereDatabase
import com.example.core.database.MessagingDao
import com.example.core.database.NotificationDao
import com.example.core.database.PostDao
import com.example.core.database.ProfileDao
import com.example.core.network.ApiErrorBodyDto
import com.example.core.network.ApiErrorEnvelope
import com.example.core.network.ApiSuccessEnvelope
import com.example.core.network.AppBootstrapDto
import com.example.core.network.AuthInterceptor
import com.example.core.network.AuthUserDto
import com.example.core.network.DevSphereApiService
import com.example.core.network.GenericStatusResponseDto
import com.example.core.network.LoginRequestDto
import com.example.core.network.LoginResponseDto
import com.example.core.network.LogoutRequestDto
import com.example.core.network.MeResponseDto
import com.example.core.network.RegisterRequestDto
import com.example.core.network.RegisterResponseDto
import com.example.core.security.AuthSessionMetadata
import com.example.core.security.AuthSessionStorage
import com.example.core.security.FirebaseAuthGateway
import com.example.core.security.FirebaseAuthOpResult
import com.example.core.security.FirebaseUserSnapshot
import com.example.core.security.TokenFetchResult
import com.example.core.sync.OutboxManager
import com.example.feature.auth.AuthRepository
import com.example.notifications.PushTokenManager
import com.squareup.moshi.Moshi
import java.io.BufferedReader
import java.io.InputStreamReader
import java.lang.reflect.Proxy
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class FirebaseAuthMigrationTest {

  private val moshi = Moshi.Builder().build()

  @Test
  fun registrationCreatesFirebaseUserSendsVerificationAndSyncsWithFirebaseUid() = runBlocking {
    val gateway = FakeFirebaseAuthGateway()
    val api = FakeAuthApiService()
    val harness = createAuthHarness(gateway, api)

    val result = harness.authRepository.register(
      displayName = "Ada Lovelace",
      username = "ada_dev",
      email = "ada@devsphere.io",
      password = "StrongPassword123!",
    )

    assertTrue(result is AppResult.Success)
    val data = (result as AppResult.Success).data
    assertEquals("fb_uid_ada", data.firebaseUid)
    assertTrue(data.emailVerificationRequired)
    assertTrue(gateway.verificationEmailsSent.get() == 1)
    assertEquals("fb_uid_ada", api.lastRegisterRequest?.firebaseUid)
    // Verification required -> not signed into full feed until email verified
    assertFalse(harness.sessionStorage.hasActiveSession())
  }

  @Test
  fun registrationCleansUpFreshFirebaseUserIfBackendRejectsUsernameConflict() = runBlocking {
    val gateway = FakeFirebaseAuthGateway()
    val api = FakeAuthApiService().apply {
      registerError = errorResponse(409, "USERNAME_TAKEN", "Username already taken")
    }
    val harness = createAuthHarness(gateway, api)

    val result = harness.authRepository.register(
      displayName = "Ada",
      username = "taken_user",
      email = "ada@devsphere.io",
      password = "StrongPassword123!",
    )

    assertTrue(result is AppResult.Error)
    assertEquals("USERNAME_TAKEN", (result as AppResult.Error).code)
    assertTrue(gateway.deletedFreshUserCount.get() == 1)
    assertNull(gateway.currentUser())
  }

  @Test
  fun loginSignsInViaFirebaseSyncsBackendAndUsesFirebaseUidAsAccountId() = runBlocking {
    val gateway = FakeFirebaseAuthGateway().apply {
      registeredAccounts["ada@devsphere.io"] = "SecretPass123!" to FirebaseUserSnapshot(
        uid = "fb_uid_42",
        email = "ada@devsphere.io",
        displayName = "Ada",
        photoUrl = null,
        emailVerified = true,
      )
    }
    val api = FakeAuthApiService().apply {
      loginUserResponse = AuthUserDto(
        id = "fb_uid_42",
        firebaseUid = "fb_uid_42",
        username = "ada_dev",
        displayName = "Ada Lovelace",
        email = "ada@devsphere.io",
        emailVerified = true,
        onboardingRequired = false,
      )
    }
    val harness = createAuthHarness(gateway, api)

    val result = harness.authRepository.login("ada@devsphere.io", "SecretPass123!")

    assertTrue(result is AppResult.Success)
    assertTrue(harness.authRepository.hasActiveSession())
    assertEquals("fb_uid_42", harness.sessionStorage.getCurrentAccountId())
    assertEquals("fb_uid_42", api.lastLoginRequest?.firebaseUid)
    assertTrue(harness.sessionStorage.hasActiveSession()) // Outbox gate matches Firebase user presence
  }

  @Test
  fun loginRetriesTransientAccountStatusFailureAndFallsBackToAuthMe() = runBlocking {
    val gateway = FakeFirebaseAuthGateway().apply {
      registeredAccounts["ada@devsphere.io"] = "SecretPass123!" to FirebaseUserSnapshot(
        uid = "fb_uid_42",
        email = "ada@devsphere.io",
        displayName = "Ada",
        photoUrl = null,
        emailVerified = true,
      )
    }
    val api = FakeAuthApiService().apply {
      loginResponses.add(errorResponse(503, "ACCOUNT_STATUS_ERROR", "DevSphere could not verify your account status. Please retry."))
      loginResponses.add(errorResponse(503, "ACCOUNT_STATUS_ERROR", "DevSphere could not verify your account status. Please retry."))
      meUserResponse = AuthUserDto(
        id = "fb_uid_42",
        firebaseUid = "fb_uid_42",
        username = "ada_dev",
        displayName = "Ada Lovelace",
        email = "ada@devsphere.io",
        emailVerified = true,
        onboardingRequired = false,
      )
    }
    val harness = createAuthHarness(gateway, api)

    val result = harness.authRepository.login("ada@devsphere.io", "SecretPass123!")

    assertTrue(result is AppResult.Success)
    assertEquals(2, api.loginCallCount)
    assertTrue(harness.authRepository.hasActiveSession())
  }

  @Test
  fun emailVerificationReloadAndBackendSyncCompletesOnboardingGate() = runBlocking {
    val gateway = FakeFirebaseAuthGateway()
    val api = FakeAuthApiService().apply {
      loginUserResponse = AuthUserDto(
        id = "fb_uid_ada",
        firebaseUid = "fb_uid_ada",
        username = "ada_dev",
        displayName = "Ada",
        email = "ada@devsphere.io",
        emailVerified = true,
        onboardingRequired = true,
      )
    }
    val harness = createAuthHarness(gateway, api)

    harness.authRepository.register("Ada", "ada_dev", "ada@devsphere.io", "StrongPassword123!")

    // Before user clicks verification link
    val pendingCheck = harness.authRepository.checkEmailVerification()
    assertTrue(pendingCheck is AppResult.Success)
    assertNull((pendingCheck as AppResult.Success).data)
    assertFalse(harness.authRepository.hasActiveSession())

    // Resend verification link
    val resendRes = harness.authRepository.resendVerification()
    assertTrue(resendRes is AppResult.Success)
    assertEquals(2, gateway.verificationEmailsSent.get())

    // Simulate user clicking Firebase email verification link
    gateway.simulateEmailVerified()
    val verifiedCheck = harness.authRepository.checkEmailVerification()
    assertTrue(verifiedCheck is AppResult.Success)
    assertNotNull((verifiedCheck as AppResult.Success).data)
    assertTrue(harness.authRepository.hasActiveSession())
    assertTrue(harness.sessionStorage.sessionMetadata.value?.onboardingRequired == true)
  }

  @Test
  fun passwordResetDelegatesToFirebaseSdkWithoutBackendEndpoint() = runBlocking {
    val gateway = FakeFirebaseAuthGateway()
    val api = FakeAuthApiService()
    val harness = createAuthHarness(gateway, api)

    val res = harness.authRepository.sendPasswordResetEmail("ada@devsphere.io")
    assertTrue(res is AppResult.Success)
    assertEquals(listOf("ada@devsphere.io"), gateway.passwordResetEmailsSent)
  }

  @Test
  fun coldRestartWithExistingFirebaseSessionRefreshesViaAuthMeAndPreservesOfflineSession() = runBlocking {
    val gateway = FakeFirebaseAuthGateway().apply {
      setCurrentUser(
        FirebaseUserSnapshot(
          uid = "fb_persisted_1",
          email = "dev@sphere.io",
          displayName = "Dev User",
          photoUrl = null,
          emailVerified = true,
        ),
      )
    }
    val api = FakeAuthApiService().apply {
      meUserResponse = AuthUserDto(
        id = "fb_persisted_1",
        firebaseUid = "fb_persisted_1",
        username = "dev_user",
        displayName = "Dev User Updated",
        email = "dev@sphere.io",
        emailVerified = true,
        onboardingRequired = false,
      )
      bootstrapResponse = AppBootstrapDto(onboardingRequired = false)
    }
    val harness = createAuthHarness(gateway, api)
    harness.sessionStorage.saveSessionMetadata(
      AuthSessionMetadata(
        accountId = "fb_persisted_1",
        username = "dev_user",
        displayName = "Dev User",
        email = "dev@sphere.io",
        avatarUrl = null,
        emailVerified = false,
        onboardingRequired = true,
      ),
    )

    val boot = harness.authRepository.refreshMeAndBootstrap()
    assertTrue(boot is AppResult.Success)
    assertEquals("Dev User Updated", harness.sessionStorage.sessionMetadata.value?.displayName)
    assertEquals(false, harness.sessionStorage.sessionMetadata.value?.onboardingRequired)

    // Now simulate network outage: session must NOT be cleared!
    gateway.nextTokenResult = TokenFetchResult.RecoverableError("NETWORK_UNAVAILABLE", "Offline")
    val offlineBoot = harness.authRepository.refreshMeAndBootstrap()
    assertTrue(offlineBoot is AppResult.Success)
    assertTrue(harness.authRepository.hasActiveSession())
  }

  @Test
  fun logoutSignsOutFirebaseClearsAccountDataAndSendsDeviceCleanup() = runBlocking {
    val gateway = FakeFirebaseAuthGateway().apply {
      setCurrentUser(
        FirebaseUserSnapshot(
          uid = "fb_logout_1",
          email = "dev@sphere.io",
          displayName = "Dev",
          photoUrl = null,
          emailVerified = true,
        ),
      )
    }
    val api = FakeAuthApiService()
    val harness = createAuthHarness(gateway, api)
    harness.sessionStorage.saveSessionMetadata(
      AuthSessionMetadata(
        accountId = "fb_logout_1",
        username = "dev",
        displayName = "Dev",
        email = "dev@sphere.io",
        avatarUrl = null,
        emailVerified = true,
        onboardingRequired = false,
      ),
    )

    val result = harness.authRepository.logout()
    assertTrue(result is AppResult.Success)
    assertNull(gateway.currentUser())
    assertFalse(harness.authRepository.hasActiveSession())
    assertFalse(harness.sessionStorage.hasActiveSession())
    assertNotNull(api.lastLogoutRequest?.deviceId)
    assertEquals("fb_logout_1", harness.fakeDatabase.lastClearedAccountId)
  }

  @Test
  fun legacyJwtKeysAreScrubbedFromSharedPreferencesOnInit() {
    val prefs = InMemorySharedPreferences()
    prefs.edit()
      .putString("access_token", "old.jwt.token")
      .putString("refresh_token", "old_refresh")
      .putString("access_expires_at", "2026-01-01T00:00:00Z")
      .putString("refresh_expires_at", "2026-02-01T00:00:00Z")
      .putString("device_id", "and_keep_me")
      .apply()

    val storage = AuthSessionStorage(prefs) { false }

    assertFalse(prefs.contains("access_token"))
    assertFalse(prefs.contains("refresh_token"))
    assertFalse(prefs.contains("access_expires_at"))
    assertFalse(prefs.contains("refresh_expires_at"))
    assertEquals("and_keep_me", storage.getOrCreateDeviceId())
  }

  @Test
  fun interceptorAttachesFirebaseBearerTokenAndRefreshesOnceOnRecoverable401WithoutLoop() {
    val gateway = FakeFirebaseAuthGateway().apply {
      setCurrentUser(
        FirebaseUserSnapshot("fb_1", "u@dev.io", "User", null, true),
      )
      cachedToken = "firebase_token_v1"
      refreshedToken = "firebase_token_v2"
    }
    val interceptor = AuthInterceptor(firebaseAuthGateway = gateway, moshi = moshi, appVersion = "1.0.0")
    val client = OkHttpClient.Builder().addInterceptor(interceptor).build()

    LoopbackTestServer { attempt, authHeader ->
      if (attempt == 1) {
        assertEquals("Bearer firebase_token_v1", authHeader)
        HttpResponseSpec(401, """{"success":false,"error":{"code":"ID_TOKEN_EXPIRED","message":"Expired"}}""")
      } else {
        assertEquals("Bearer firebase_token_v2", authHeader)
        HttpResponseSpec(200, """{"success":true,"data":{"ok":true}}""")
      }
    }.use { server ->
      val req = Request.Builder().url("${server.baseUrl}/api/v1/feed").get().build()
      client.newCall(req).execute().use { resp ->
        assertEquals(200, resp.code)
      }
      assertEquals(2, server.requestCount.get())
      assertEquals(1, gateway.forceRefreshCount.get())
      assertNotNull(gateway.currentUser()) // Session preserved!
    }
  }

  @Test
  fun interceptorStopsAfterSingleRetryOnRepeated401PreventingInfiniteLoops() {
    val gateway = FakeFirebaseAuthGateway().apply {
      setCurrentUser(FirebaseUserSnapshot("fb_1", "u@dev.io", "User", null, true))
      cachedToken = "token_1"
      refreshedToken = "token_2"
    }
    val interceptor = AuthInterceptor(firebaseAuthGateway = gateway, moshi = moshi, appVersion = "1.0.0")
    val client = OkHttpClient.Builder().addInterceptor(interceptor).build()

    LoopbackTestServer { _, _ ->
      HttpResponseSpec(401, """{"success":false,"error":{"code":"UNAUTHORIZED","message":"Still unauthorized"}}""")
    }.use { server ->
      val req = Request.Builder()
        .url("${server.baseUrl}/api/v1/posts")
        .post("{}".toRequestBody("application/json".toMediaType()))
        .build()
      client.newCall(req).execute().use { resp ->
        assertEquals(401, resp.code)
      }
      assertEquals(2, server.requestCount.get())
      assertEquals(1, gateway.forceRefreshCount.get())
    }
  }

  @Test
  fun interceptorSignsOutOnRevokedTokenButPreservesSessionOnDomain401AndNetworkError() = runBlocking {
    val gateway = FakeFirebaseAuthGateway().apply {
      setCurrentUser(FirebaseUserSnapshot("fb_1", "u@dev.io", "User", null, true))
      cachedToken = "token_1"
    }
    val interceptor = AuthInterceptor(firebaseAuthGateway = gateway, moshi = moshi, appVersion = "1.0.0")
    val client = OkHttpClient.Builder().addInterceptor(interceptor).build()

    // 1. Domain 401 (EMAIL_NOT_VERIFIED) must NOT trigger force refresh or sign out
    LoopbackTestServer { _, _ ->
      HttpResponseSpec(401, """{"success":false,"error":{"code":"EMAIL_NOT_VERIFIED","message":"Verify email"}}""")
    }.use { server ->
      val req = Request.Builder().url("${server.baseUrl}/api/v1/auth/me").get().build()
      client.newCall(req).execute().use { resp ->
        assertEquals(401, resp.code)
      }
      assertEquals(1, server.requestCount.get())
      assertEquals(0, gateway.forceRefreshCount.get())
      assertNotNull(gateway.currentUser())
    }

    // 2. Transient Firebase error must NOT sign out user
    gateway.nextTokenResult = TokenFetchResult.RecoverableError("FIREBASE_UNAVAILABLE", "Try later")
    LoopbackTestServer { _, _ ->
      HttpResponseSpec(200, "{}")
    }.use { server ->
      val req = Request.Builder().url("${server.baseUrl}/api/v1/auth/me").get().build()
      client.newCall(req).execute().use { resp ->
        assertEquals(503, resp.code)
      }
      assertEquals(0, server.requestCount.get())
      assertNotNull(gateway.currentUser())
    }

    // 3. Permanently revoked token MUST sign out user & emit invalidation event
    gateway.nextTokenResult = null
    val eventDeferred = async(Dispatchers.Unconfined) {
      withTimeout(3000) { interceptor.sessionInvalidatedEvents.first() }
    }
    LoopbackTestServer { _, _ ->
      HttpResponseSpec(401, """{"success":false,"error":{"code":"TOKEN_REVOKED","message":"Revoked"}}""")
    }.use { server ->
      val req = Request.Builder().url("${server.baseUrl}/api/v1/auth/me").get().build()
      client.newCall(req).execute().use { resp ->
        assertEquals(401, resp.code)
      }
      assertEquals(1, server.requestCount.get())
      assertNull(gateway.currentUser())
      val event = eventDeferred.await()
      assertEquals("TOKEN_REVOKED", event.code)
    }
  }

  @Test
  fun interceptorBlocksProtectedCallsLocallyWhenSignedOutButAllowsPublicGuestFeed() {
    val gateway = FakeFirebaseAuthGateway() // No signed-in user
    val interceptor = AuthInterceptor(firebaseAuthGateway = gateway, moshi = moshi, appVersion = "1.0.0")
    val client = OkHttpClient.Builder().addInterceptor(interceptor).build()

    LoopbackTestServer { _, authHeader ->
      assertNull(authHeader)
      HttpResponseSpec(200, """{"success":true,"data":[]}""")
    }.use { server ->
      // Protected call rejected locally without hitting server
      val protectedReq = Request.Builder().url("${server.baseUrl}/api/v1/auth/me").get().build()
      client.newCall(protectedReq).execute().use { resp ->
        assertEquals(401, resp.code)
      }
      assertEquals(0, server.requestCount.get())

      // Public guest GET route proceeds without Authorization header
      val guestReq = Request.Builder().url("${server.baseUrl}/api/v1/feed").get().build()
      client.newCall(guestReq).execute().use { resp ->
        assertEquals(200, resp.code)
      }
      assertEquals(1, server.requestCount.get())
    }
  }

  // ==================== TEST HARNESS & FAKES ====================

  private data class AuthHarness(
    val sessionStorage: AuthSessionStorage,
    val fakeDatabase: FakeDevSphereDatabase,
    val authRepository: AuthRepository,
  )

  private fun createAuthHarness(
    gateway: FakeFirebaseAuthGateway,
    api: DevSphereApiService,
  ): AuthHarness {
    val prefs = InMemorySharedPreferences()
    val sessionStorage = AuthSessionStorage(prefs) { gateway.currentUser() != null }
    val fakeDb = FakeDevSphereDatabase()
    val outbox = OutboxManager(null, fakeDb.catalogueAndSyncDao(), sessionStorage, moshi)
    val pushManager = PushTokenManager(null, api, sessionStorage)
    val repo = AuthRepository(
      api = api,
      firebaseAuth = gateway,
      sessionStorage = sessionStorage,
      database = fakeDb,
      outboxManager = outbox,
      pushTokenManager = pushManager,
      externalScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
      appVersion = "1.0.0",
    )
    return AuthHarness(sessionStorage, fakeDb, repo)
  }

  private fun <T> errorResponse(httpCode: Int, code: String, message: String): Response<ApiSuccessEnvelope<T>> {
    val envelope = ApiErrorEnvelope(
      success = false,
      error = ApiErrorBodyDto(code = code, message = message, retryable = false),
    )
    val json = moshi.adapter(ApiErrorEnvelope::class.java).toJson(envelope)
    return Response.error(httpCode, json.toResponseBody("application/json".toMediaType()))
  }

  private class FakeFirebaseAuthGateway : FirebaseAuthGateway {
    private val state = MutableStateFlow<FirebaseUserSnapshot?>(null)
    val registeredAccounts = mutableMapOf<String, Pair<String, FirebaseUserSnapshot>>()
    val verificationEmailsSent = AtomicInteger(0)
    val deletedFreshUserCount = AtomicInteger(0)
    val forceRefreshCount = AtomicInteger(0)
    val passwordResetEmailsSent = mutableListOf<String>()

    var cachedToken: String = "fake_firebase_id_token"
    var refreshedToken: String = "fake_refreshed_id_token"
    var nextTokenResult: TokenFetchResult? = null

    fun setCurrentUser(user: FirebaseUserSnapshot?) {
      state.value = user
    }

    fun simulateEmailVerified() {
      val current = state.value ?: return
      state.value = current.copy(emailVerified = true)
    }

    override fun isConfigured(): Boolean = true
    override fun currentUser(): FirebaseUserSnapshot? = state.value
    override fun observeAuthState(): Flow<FirebaseUserSnapshot?> = state

    override fun fetchIdTokenBlocking(forceRefresh: Boolean): TokenFetchResult {
      nextTokenResult?.let { return it }
      if (state.value == null) return TokenFetchResult.NoUser
      return if (forceRefresh) {
        forceRefreshCount.incrementAndGet()
        TokenFetchResult.Token(refreshedToken)
      } else {
        TokenFetchResult.Token(cachedToken)
      }
    }

    override suspend fun fetchIdToken(forceRefresh: Boolean): TokenFetchResult =
      fetchIdTokenBlocking(forceRefresh)

    override suspend fun createUserWithEmailAndPassword(
      email: String,
      password: String,
      displayName: String,
    ): FirebaseAuthOpResult<FirebaseUserSnapshot> {
      if (registeredAccounts.containsKey(email)) {
        return FirebaseAuthOpResult.Error("EMAIL_ALREADY_IN_USE", "Email already exists")
      }
      val uid = "fb_uid_${displayName.lowercase().substringBefore(' ')}"
      val user = FirebaseUserSnapshot(
        uid = uid,
        email = email,
        displayName = displayName,
        photoUrl = null,
        emailVerified = false,
      )
      registeredAccounts[email] = password to user
      state.value = user
      return FirebaseAuthOpResult.Success(user)
    }

    override suspend fun signInWithEmailAndPassword(
      email: String,
      password: String,
    ): FirebaseAuthOpResult<FirebaseUserSnapshot> {
      val entry = registeredAccounts[email]
        ?: return FirebaseAuthOpResult.Error("ERROR_USER_NOT_FOUND", "No user found")
      if (entry.first != password) {
        return FirebaseAuthOpResult.Error("ERROR_WRONG_PASSWORD", "Incorrect password")
      }
      state.value = entry.second
      return FirebaseAuthOpResult.Success(entry.second)
    }

    override suspend fun sendEmailVerification(): FirebaseAuthOpResult<Unit> {
      state.value ?: return FirebaseAuthOpResult.Error("NO_SIGNED_IN_USER", "No user")
      verificationEmailsSent.incrementAndGet()
      return FirebaseAuthOpResult.Success(Unit)
    }

    override suspend fun reloadCurrentUser(): FirebaseAuthOpResult<FirebaseUserSnapshot?> =
      FirebaseAuthOpResult.Success(state.value)

    override suspend fun sendPasswordResetEmail(email: String): FirebaseAuthOpResult<Unit> {
      passwordResetEmailsSent.add(email)
      return FirebaseAuthOpResult.Success(Unit)
    }

    override suspend fun deleteCurrentUserIfFresh(): Boolean {
      deletedFreshUserCount.incrementAndGet()
      state.value?.email?.let { registeredAccounts.remove(it) }
      state.value = null
      return true
    }

    override fun signOut() {
      state.value = null
    }
  }

  private class FakeAuthApiService private constructor(
    private val state: FakeApiState,
  ) : DevSphereApiService by createNoOpApiDelegate(state) {

    constructor() : this(FakeApiState())

    var lastRegisterRequest: RegisterRequestDto?
      get() = state.lastRegisterRequest
      set(value) { state.lastRegisterRequest = value }

    var registerError: Response<ApiSuccessEnvelope<RegisterResponseDto>>?
      get() = state.registerError
      set(value) { state.registerError = value }

    var lastLoginRequest: LoginRequestDto?
      get() = state.lastLoginRequest
      set(value) { state.lastLoginRequest = value }

    var loginUserResponse: AuthUserDto
      get() = state.loginUserResponse
      set(value) { state.loginUserResponse = value }

    val loginResponses: MutableList<Response<ApiSuccessEnvelope<LoginResponseDto>>>
      get() = state.loginResponses

    val loginCallCount: Int
      get() = state.loginCallCount

    var meUserResponse: AuthUserDto?
      get() = state.meUserResponse
      set(value) { state.meUserResponse = value }

    var bootstrapResponse: AppBootstrapDto
      get() = state.bootstrapResponse
      set(value) { state.bootstrapResponse = value }

    var lastLogoutRequest: LogoutRequestDto?
      get() = state.lastLogoutRequest
      set(value) { state.lastLogoutRequest = value }

    private class FakeApiState {
      var lastRegisterRequest: RegisterRequestDto? = null
      var registerError: Response<ApiSuccessEnvelope<RegisterResponseDto>>? = null
      var lastLoginRequest: LoginRequestDto? = null
      var loginUserResponse: AuthUserDto = AuthUserDto(id = "fb_uid", username = "user")
      val loginResponses = mutableListOf<Response<ApiSuccessEnvelope<LoginResponseDto>>>()
      var loginCallCount: Int = 0
      var meUserResponse: AuthUserDto? = null
      var bootstrapResponse: AppBootstrapDto = AppBootstrapDto()
      var lastLogoutRequest: LogoutRequestDto? = null
    }

    companion object {
      private fun createNoOpApiDelegate(state: FakeApiState): DevSphereApiService =
        Proxy.newProxyInstance(
          DevSphereApiService::class.java.classLoader,
          arrayOf(DevSphereApiService::class.java),
        ) { _, method, args ->
          when (method.name) {
            "register" -> {
              val body = args!![0] as RegisterRequestDto
              state.lastRegisterRequest = body
              state.registerError ?: Response.success(
                ApiSuccessEnvelope(
                  data = RegisterResponseDto(
                    userId = body.firebaseUid,
                    firebaseUid = body.firebaseUid,
                    email = body.email,
                    username = body.username,
                    emailVerificationRequired = true,
                    verificationSent = true,
                  ),
                ),
              )
            }
            "login" -> {
              val body = args!![0] as LoginRequestDto
              state.lastLoginRequest = body
              state.loginCallCount++
              if (state.loginResponses.isNotEmpty()) {
                state.loginResponses.removeAt(0)
              } else {
                Response.success(
                  ApiSuccessEnvelope(
                    data = LoginResponseDto(user = state.loginUserResponse),
                  ),
                )
              }
            }
            "getAuthMe" -> {
              val u = state.meUserResponse ?: state.loginUserResponse
              Response.success(ApiSuccessEnvelope(data = MeResponseDto(user = u)))
            }
            "getAppBootstrap" -> {
              Response.success(ApiSuccessEnvelope(data = state.bootstrapResponse))
            }
            "logout" -> {
              state.lastLogoutRequest = args!![0] as LogoutRequestDto
              Response.success(ApiSuccessEnvelope(data = GenericStatusResponseDto(ok = true, loggedOut = true)))
            }
            "unregisterDevice" -> {
              Response.success(ApiSuccessEnvelope(data = GenericStatusResponseDto(ok = true)))
            }
            else -> throw UnsupportedOperationException("Unexpected API call in test: ${method.name}")
          }
        } as DevSphereApiService
    }
  }

  private class FakeDevSphereDatabase : DevSphereDatabase() {
    var lastClearedAccountId: String? = null
    var clearedCatalogueTable: Boolean = false

    private val syncDaoProxy: CatalogueAndSyncDao =
      Proxy.newProxyInstance(
        CatalogueAndSyncDao::class.java.classLoader,
        arrayOf(CatalogueAndSyncDao::class.java),
      ) { _, method, args ->
        if (method.name == "clearSearchHistory" && args != null && args.isNotEmpty()) {
          lastClearedAccountId = args[0] as? String
        }
        null
      } as CatalogueAndSyncDao

    private inline fun <reified T> noopDao(): T =
      Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, _, _ -> null } as T

    override fun clearAllTables() {}
    override fun createInvalidationTracker() = throw UnsupportedOperationException()
    override fun profileDao(): ProfileDao = noopDao()
    override fun postDao(): PostDao = noopDao()
    override fun communityProjectDao(): CommunityProjectDao = noopDao()
    override fun messagingDao(): MessagingDao = noopDao()
    override fun notificationDao(): NotificationDao = noopDao()
    override fun assistantSupportDao(): AssistantSupportDao = noopDao()
    override fun catalogueAndSyncDao(): CatalogueAndSyncDao = syncDaoProxy
    override fun workspaceDao(): com.example.core.database.WorkspaceDao = noopDao()
  }

  private class InMemorySharedPreferences : SharedPreferences {
    private val map = linkedMapOf<String, Any?>()

    override fun getAll(): MutableMap<String, *> = map.toMutableMap()
    override fun getString(key: String?, defValue: String?): String? = map[key] as? String ?: defValue
    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
      map[key] as? MutableSet<String> ?: defValues
    override fun getInt(key: String?, defValue: Int): Int = map[key] as? Int ?: defValue
    override fun getLong(key: String?, defValue: Long): Long = map[key] as? Long ?: defValue
    override fun getFloat(key: String?, defValue: Float): Float = map[key] as? Float ?: defValue
    override fun getBoolean(key: String?, defValue: Boolean): Boolean = map[key] as? Boolean ?: defValue
    override fun contains(key: String?): Boolean = map.containsKey(key)
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}

    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
      private var clearFlag = false
      private val pending = linkedMapOf<String, Any?>()
      private val removals = linkedSetOf<String>()

      override fun putString(key: String?, value: String?) = apply { if (key != null) pending[key] = value }
      override fun putStringSet(key: String?, values: MutableSet<String>?) = apply { if (key != null) pending[key] = values }
      override fun putInt(key: String?, value: Int) = apply { if (key != null) pending[key] = value }
      override fun putLong(key: String?, value: Long) = apply { if (key != null) pending[key] = value }
      override fun putFloat(key: String?, value: Float) = apply { if (key != null) pending[key] = value }
      override fun putBoolean(key: String?, value: Boolean) = apply { if (key != null) pending[key] = value }
      override fun remove(key: String?) = apply { if (key != null) removals.add(key) }
      override fun clear() = apply { clearFlag = true }
      override fun commit(): Boolean {
        apply()
        return true
      }

      override fun apply() {
        if (clearFlag) map.clear()
        removals.forEach { map.remove(it) }
        pending.forEach { (k, v) ->
          if (v == null) map.remove(k) else map[k] = v
        }
      }
    }
  }

  private data class HttpResponseSpec(val code: Int, val body: String)

  private class LoopbackTestServer(
    private val handler: (attempt: Int, authHeader: String?) -> HttpResponseSpec,
  ) : AutoCloseable {
    private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val requestCount = AtomicInteger(0)
    val baseUrl: String = "http://127.0.0.1:${socket.localPort}"
    @Volatile private var running = true

    private val worker = Thread {
      while (running) {
        val client = runCatching { socket.accept() }.getOrNull() ?: break
        runCatching {
          client.use { s ->
            val reader = BufferedReader(InputStreamReader(s.getInputStream()))
            var contentLength = 0
            var authHeader: String? = null
            var line = reader.readLine()
            while (!line.isNullOrEmpty()) {
              if (line.startsWith("Authorization:", ignoreCase = true)) {
                authHeader = line.substringAfter(':').trim()
              } else if (line.startsWith("Content-Length:", ignoreCase = true)) {
                contentLength = line.substringAfter(':').trim().toIntOrNull() ?: 0
              }
              line = reader.readLine()
            }
            if (contentLength > 0) {
              val buf = CharArray(contentLength)
              var read = 0
              while (read < contentLength) {
                val r = reader.read(buf, read, contentLength - read)
                if (r < 0) break
                read += r
              }
            }
            val attempt = requestCount.incrementAndGet()
            val spec = handler(attempt, authHeader)
            val bytes = spec.body.toByteArray(Charsets.UTF_8)
            val out = s.getOutputStream()
            val header = buildString {
              append("HTTP/1.1 ${spec.code} OK\r\n")
              append("Content-Type: application/json\r\n")
              append("Content-Length: ${bytes.size}\r\n")
              append("Connection: close\r\n\r\n")
            }
            out.write(header.toByteArray(Charsets.US_ASCII))
            out.write(bytes)
            out.flush()
          }
        }
      }
    }.apply {
      isDaemon = true
      start()
    }

    override fun close() {
      running = false
      runCatching { socket.close() }
      worker.join(1000)
    }
  }
}
