package com.example

import android.content.Context
import com.example.core.common.NetworkMonitor
import com.example.core.database.DevSphereDatabase
import com.example.core.datastore.PreferencesRepository
import com.example.core.network.AuthInterceptor
import com.example.core.network.CloudinaryUploader
import com.example.core.network.DevSphereApiService
import com.example.core.network.DevSphereJson
import com.example.core.network.MessagingApiTraceInterceptor
import com.example.core.network.MessagingApiTraceStore
import com.example.core.network.NetworkConfig
import com.example.core.security.AuthSessionStorage
import com.example.core.security.FirebaseAuthGateway
import com.example.core.security.FirebaseAuthGatewayImpl
import com.example.core.sync.OutboxManager
import com.example.feature.assistant.AssistantRepository
import com.example.feature.auth.AuthRepository
import com.example.feature.communities.CommunityRepository
import com.example.feature.home.SocialRepository
import com.example.feature.messaging.MessagingRepository
import com.example.feature.notifications.NotificationRepository
import com.example.feature.onboarding.OnboardingRepository
import com.example.feature.profiles.ProfileRepository
import com.example.feature.projects.ProjectRepository
import com.example.feature.search.SearchRepository
import com.example.feature.settings.SettingsRepository
import com.example.feature.support.SupportRepository
import com.example.notifications.PushTokenManager
import com.squareup.moshi.Moshi
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

class AppContainer(context: Context) {

  val appContext: Context = context.applicationContext

  val moshi: Moshi = DevSphereJson.newMoshi()
  val firebaseAuthGateway: FirebaseAuthGateway = FirebaseAuthGatewayImpl(appContext)
  val sessionStorage = AuthSessionStorage(
    context = appContext,
    isFirebaseSignedIn = { firebaseAuthGateway.currentUser() != null },
  )
  val preferencesRepository = PreferencesRepository(appContext)
  val networkMonitor = NetworkMonitor(appContext)
  val database: DevSphereDatabase = DevSphereDatabase.build(appContext)

  val messagingTraceStore = MessagingApiTraceStore()

  private val loggingInterceptor = HttpLoggingInterceptor().apply {
    level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.HEADERS else HttpLoggingInterceptor.Level.NONE
    redactHeader("Authorization")
    redactHeader("Cookie")
    redactHeader("Set-Cookie")
  }

  private val plainHttpClient: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(NetworkConfig.CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
    .readTimeout(NetworkConfig.READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
    .writeTimeout(NetworkConfig.WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
    .callTimeout(NetworkConfig.CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
    .build()

  val authInterceptor = AuthInterceptor(
    firebaseAuthGateway = firebaseAuthGateway,
    moshi = moshi,
  )

  private val authedHttpClient: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(NetworkConfig.CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
    .readTimeout(NetworkConfig.AI_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
    .writeTimeout(NetworkConfig.WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
    .callTimeout(NetworkConfig.AI_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
    .addInterceptor(authInterceptor)
    .addInterceptor(MessagingApiTraceInterceptor(messagingTraceStore))
    .addInterceptor(loggingInterceptor)
    .build()

  private val retrofit: Retrofit = Retrofit.Builder()
    .baseUrl(NetworkConfig.baseUrl)
    .client(authedHttpClient)
    .addConverterFactory(MoshiConverterFactory.create(moshi))
    .build()

  val apiService: DevSphereApiService = retrofit.create(DevSphereApiService::class.java)

  val outboxManager = OutboxManager(
    context = appContext,
    dao = database.catalogueAndSyncDao(),
    tokenStorage = sessionStorage,
    moshi = moshi,
  )

  val pushTokenManager = PushTokenManager(
    context = appContext,
    apiService = apiService,
    tokenStorage = sessionStorage,
  )

  val cloudinaryUploader = CloudinaryUploader(
    context = appContext,
    apiService = apiService,
    plainHttpClient = plainHttpClient,
    moshi = moshi,
  )

  val audioPlaybackController = com.example.core.media.AudioPlaybackController(appContext)

  val authRepository = AuthRepository(
    api = apiService,
    firebaseAuth = firebaseAuthGateway,
    sessionStorage = sessionStorage,
    database = database,
    outboxManager = outboxManager,
    pushTokenManager = pushTokenManager,
  )

  val onboardingRepository = OnboardingRepository(
    api = apiService,
    catalogueDao = database.catalogueAndSyncDao(),
    tokenStorage = sessionStorage,
  )

  val socialRepository = SocialRepository(
    api = apiService,
    postDao = database.postDao(),
    tokenStorage = sessionStorage,
    outboxManager = outboxManager,
    cloudinaryUploader = cloudinaryUploader,
    profileDao = database.profileDao(),
  )

  val profileRepository = ProfileRepository(
    api = apiService,
    profileDao = database.profileDao(),
    postDao = database.postDao(),
    tokenStorage = sessionStorage,
    cloudinaryUploader = cloudinaryUploader,
    catalogueDao = database.catalogueAndSyncDao(),
  )

  val communityRepository = CommunityRepository(
    api = apiService,
    dao = database.communityProjectDao(),
    postDao = database.postDao(),
    tokenStorage = sessionStorage,
    cloudinaryUploader = cloudinaryUploader,
    profileDao = database.profileDao(),
  )

  val projectRepository = ProjectRepository(
    api = apiService,
    dao = database.communityProjectDao(),
    tokenStorage = sessionStorage,
    cloudinaryUploader = cloudinaryUploader,
  )

  val messagingRepository = MessagingRepository(
    api = apiService,
    dao = database.messagingDao(),
    tokenStorage = sessionStorage,
    outboxManager = outboxManager,
    profileDao = database.profileDao(),
    apiTraceStore = messagingTraceStore,
    cloudinaryUploader = cloudinaryUploader,
  )

  val notificationRepository = NotificationRepository(
    api = apiService,
    dao = database.notificationDao(),
    tokenStorage = sessionStorage,
  )

  val searchRepository = SearchRepository(
    api = apiService,
    syncDao = database.catalogueAndSyncDao(),
    tokenStorage = sessionStorage,
  )

  val assistantRepository = AssistantRepository(
    api = apiService,
    dao = database.assistantSupportDao(),
    tokenStorage = sessionStorage,
    moshi = moshi,
  )

  val supportRepository = SupportRepository(
    api = apiService,
    dao = database.assistantSupportDao(),
    tokenStorage = sessionStorage,
  )

  val credentialsVault = com.example.core.security.CloudCredentialsVault(appContext)

  val settingsRepository = SettingsRepository(
    api = apiService,
    database = database,
    tokenStorage = sessionStorage,
    credentialsVault = credentialsVault,
  )

  val appUpdateManager = com.example.core.updates.AppUpdateManager(
    context = appContext,
    api = apiService,
    httpClient = plainHttpClient,
  )

  val workspaceRepository = com.example.feature.ide.WorkspaceRepository(
    context = appContext,
    dao = database.workspaceDao(),
    tokenStorage = sessionStorage,
    plainHttpClient = plainHttpClient,
    authedHttpClient = authedHttpClient,
    preferencesRepository = preferencesRepository,
    apiService = apiService,
  )

  val googleDriveRepository = com.example.feature.drive.GoogleDriveRepository(
    context = appContext,
    api = apiService,
    workspaceDao = database.workspaceDao(),
    tokenStorage = sessionStorage,
    preferencesRepository = preferencesRepository,
    credentialsVault = credentialsVault,
    plainHttpClient = plainHttpClient,
  )
}
