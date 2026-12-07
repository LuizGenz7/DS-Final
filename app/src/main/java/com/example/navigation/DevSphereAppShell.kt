package com.example.navigation

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.AppContainer
import com.example.core.common.SimpleViewModelFactory
import com.example.core.database.PostEntity
import com.example.core.designsystem.DevSphereEmptyState
import com.example.core.designsystem.DevSphereTopBar
import com.example.core.designsystem.FullScreenImageViewer
import com.example.core.designsystem.LiquidGlassBottomNav
import com.example.core.designsystem.LucideIcons
import com.example.core.designsystem.MainNavTab
import com.example.core.designsystem.OfflineStatusBanner
import com.example.core.security.AuthSessionMetadata
import com.example.feature.assistant.AssistantScreen
import com.example.feature.assistant.AssistantViewModel
import com.example.feature.auth.AuthScreen
import com.example.feature.auth.AuthViewModel
import com.example.feature.communities.CommunitiesScreen
import com.example.feature.communities.CommunitiesViewModel
import com.example.feature.communities.CommunityDetailScreen
import com.example.feature.communities.CommunityDetailViewModel
import com.example.feature.create.CreateCommunityScreen
import com.example.feature.create.CreateMenuSheet
import com.example.feature.create.CreatePostScreen
import com.example.feature.create.CreateProjectScreen
import com.example.feature.drive.ui.GoogleDriveScreen
import com.example.feature.drive.ui.GoogleDriveViewModel
import com.example.feature.home.EditPostDialog
import com.example.feature.home.HomeScreen
import com.example.feature.home.HomeViewModel
import com.example.feature.home.PostCard
import com.example.feature.home.PostDetailScreen
import com.example.feature.home.PostDetailViewModel
import com.example.feature.home.isPostOwner
import com.example.feature.home.sharePostExternally
import com.example.feature.ide.CloudProvidersViewModel
import com.example.feature.ide.ui.CloudProvidersScreen
import com.example.feature.messaging.ChatScreen
import com.example.feature.messaging.ChatViewModel
import com.example.feature.messaging.ConversationsScreen
import com.example.feature.messaging.ConversationsViewModel
import com.example.feature.notifications.NotificationPreferencesScreen
import com.example.feature.notifications.NotificationsScreen
import com.example.feature.notifications.NotificationsViewModel
import com.example.feature.onboarding.OnboardingScreen
import com.example.feature.onboarding.OnboardingViewModel
import com.example.feature.profiles.EditProfileScreen
import com.example.feature.profiles.EditProfileViewModel
import com.example.feature.profiles.FollowRequestsScreen
import com.example.feature.profiles.FollowRequestsViewModel
import com.example.feature.profiles.ProfileScreen
import com.example.feature.profiles.ProfileViewModel
import com.example.feature.projects.MyApplicationsScreen
import com.example.feature.projects.ProjectApplicationScreen
import com.example.feature.projects.ProjectDetailScreen
import com.example.feature.projects.ProjectDetailViewModel
import com.example.feature.projects.ProjectWorkspaceScreen
import com.example.feature.projects.ProjectWorkspaceViewModel
import com.example.feature.projects.ProjectsDiscoveryScreen
import com.example.feature.projects.ProjectsViewModel
import com.example.feature.search.SearchScreen
import com.example.feature.search.SearchViewModel
import com.example.feature.settings.ActiveSessionsScreen
import com.example.feature.settings.LegalDocumentsScreen
import com.example.feature.settings.SettingsScreen
import com.example.feature.settings.SettingsViewModel
import com.example.feature.support.SupportScreen
import com.example.feature.support.SupportViewModel
import com.example.feature.ide.IdeProjectsViewModel
import com.example.feature.ide.IdeWorkspaceViewModel
import com.example.feature.ide.ui.IdeProjectsScreen
import com.example.feature.ide.ui.IdeWorkspaceScreen
import com.example.notifications.DeepLinkDestination
import com.example.ui.theme.DevSphereTheme
import kotlinx.coroutines.launch

@Composable
fun DevSphereAppShell(
  container: AppContainer,
  pendingDeepLink: DeepLinkDestination?,
  onDeepLinkConsumed: () -> Unit,
) {
  val sessionMetadata by container.authRepository.sessionMetadata.collectAsStateWithLifecycle()
  val guestMode by container.authRepository.guestMode.collectAsStateWithLifecycle()
  val isOnline by container.networkMonitor.isOnline.collectAsStateWithLifecycle(
    initialValue = container.networkMonitor.isCurrentlyOnline(),
  )
  val settings by container.preferencesRepository.settings.collectAsStateWithLifecycle(
    initialValue = com.example.core.datastore.UserSettings(),
  )
  val unreadNotifications by container.notificationRepository.observeUnreadCount().collectAsStateWithLifecycle(initialValue = 0)
  val unreadMessages by container.messagingRepository.observeTotalUnreadCount().collectAsStateWithLifecycle(initialValue = 0)

  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }
  val navController = rememberNavController()

  var showCreateMenu by remember { mutableStateOf(false) }
  var viewerImages by remember { mutableStateOf<List<String>?>(null) }
  var viewerIndex by remember { mutableStateOf(0) }
  var askedNotificationPermission by rememberSaveable { mutableStateOf(false) }

  val notificationPermissionLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestPermission(),
  ) { granted ->
    if (granted) {
      scope.launch { container.pushTokenManager.registerCurrentTokenIfAvailable() }
    }
  }

  // Contextual post-sign-in notification permission & push registration
  LaunchedEffect(sessionMetadata?.accountId) {
    if (sessionMetadata != null) {
      container.authRepository.refreshMeAndBootstrap()
      container.outboxManager.scheduleSync()
      container.notificationRepository.refreshUnreadCount()
      container.messagingRepository.refreshConversations()
      container.messagingRepository.refreshMessageRequests()

      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !askedNotificationPermission) {
        val status = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
        if (status != PackageManager.PERMISSION_GRANTED) {
          askedNotificationPermission = true
          notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
      }
    }
  }

  // Re-sync pending outbox whenever connectivity returns
  LaunchedEffect(isOnline) {
    if (isOnline && sessionMetadata != null) {
      container.outboxManager.scheduleSync()
    }
  }

  // Global Firebase session revocation/invalidation handler -> clear local session and route to Auth
  LaunchedEffect(Unit) {
    container.authInterceptor.sessionInvalidatedEvents.collect { event ->
      container.authRepository.clearLocalSessionOnly()
      snackbarHostState.showSnackbar(event.message.ifBlank { "Session expired. Please sign in again." })
      navController.navigate(DevSphereRoute.AuthRoute) {
        popUpTo(0) { inclusive = true }
      }
    }
  }

  val startDestination: DevSphereRoute = remember {
    when {
      container.authRepository.hasActiveSession() -> {
        if (container.authRepository.sessionMetadata.value?.onboardingRequired == true) {
          DevSphereRoute.OnboardingRoute
        } else {
          DevSphereRoute.HomeRoute
        }
      }
      guestMode -> DevSphereRoute.HomeRoute
      else -> DevSphereRoute.AuthRoute
    }
  }

  fun navigateDeepLink(dest: DeepLinkDestination) {
    if (dest is DeepLinkDestination.GitHubOAuthCallback) {
      scope.launch {
        when (val res = container.settingsRepository.completeGitHubOAuth(dest)) {
          is com.example.core.common.AppResult.Success -> {
            val handle = res.data.username?.takeIf { it.isNotBlank() }?.let { "@$it" } ?: "GitHub"
            snackbarHostState.showSnackbar("GitHub account connected as $handle.")
          }
          is com.example.core.common.AppResult.Error -> {
            snackbarHostState.showSnackbar(res.message)
          }
        }
      }
      return
    }
    if (dest is DeepLinkDestination.GoogleDriveOAuthCallback) {
      scope.launch {
        when (val res = container.googleDriveRepository.completeGoogleDriveOAuth(dest)) {
          is com.example.core.common.AppResult.Success -> {
            val label = res.data.email?.takeIf { it.isNotBlank() } ?: res.data.displayName ?: "Google Drive"
            snackbarHostState.showSnackbar("Google Drive connected as $label.")
          }
          is com.example.core.common.AppResult.Error -> {
            snackbarHostState.showSnackbar(res.message)
          }
        }
      }
      return
    }
    val route: DevSphereRoute = when (dest) {
      is DeepLinkDestination.Post -> DevSphereRoute.PostDetailRoute(dest.postId)
      is DeepLinkDestination.Profile -> DevSphereRoute.UserProfileRoute(dest.username)
      is DeepLinkDestination.Project -> DevSphereRoute.ProjectDetailRoute(dest.projectId)
      is DeepLinkDestination.Community -> DevSphereRoute.CommunityDetailRoute(dest.communityId)
      is DeepLinkDestination.Conversation -> DevSphereRoute.ChatRoute(dest.conversationId)
      is DeepLinkDestination.SupportReceipt -> DevSphereRoute.SupportRoute(dest.contributionId)
      is DeepLinkDestination.GitHubOAuthCallback -> DevSphereRoute.SettingsRoute
      is DeepLinkDestination.GoogleDriveOAuthCallback -> DevSphereRoute.GoogleDriveRoute()
      DeepLinkDestination.Notifications -> DevSphereRoute.NotificationsRoute
      DeepLinkDestination.FollowRequests -> DevSphereRoute.FollowRequestsRoute
    }
    navController.navigate(route) {
      launchSingleTop = true
    }
  }

  LaunchedEffect(pendingDeepLink) {
    if (pendingDeepLink != null) {
      navigateDeepLink(pendingDeepLink)
      onDeepLinkConsumed()
    }
  }

  fun showMessage(msg: String) {
    scope.launch { snackbarHostState.showSnackbar(msg) }
  }

  fun requireAuth() {
    navController.navigate(DevSphereRoute.AuthRoute)
  }

  // Shared top-level ViewModels
  val homeViewModel: HomeViewModel = viewModel(
    factory = SimpleViewModelFactory {
      HomeViewModel(container.socialRepository, container.preferencesRepository, container.authRepository)
    },
  )
  val communitiesViewModel: CommunitiesViewModel = viewModel(
    factory = SimpleViewModelFactory {
      CommunitiesViewModel(container.communityRepository, container.authRepository)
    },
  )
  val conversationsViewModel: ConversationsViewModel = viewModel(
    factory = SimpleViewModelFactory {
      ConversationsViewModel(container.messagingRepository)
    },
  )

  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentDest = backStackEntry?.destination
  val isHomeTab = currentDest?.hasRoute<DevSphereRoute.HomeRoute>() == true
  val isCommunitiesTab = currentDest?.hasRoute<DevSphereRoute.CommunitiesRoute>() == true
  val isMessagesTab = currentDest?.hasRoute<DevSphereRoute.MessagesRoute>() == true
  val isProfileTab = currentDest?.hasRoute<DevSphereRoute.MyProfileRoute>() == true
  val showBottomNav = isHomeTab || isCommunitiesTab || isMessagesTab || isProfileTab

  val activeBottomTab = when {
    isCommunitiesTab -> MainNavTab.COMMUNITIES
    isMessagesTab -> MainNavTab.MESSAGES
    isProfileTab -> MainNavTab.PROFILE
    else -> MainNavTab.HOME
  }

  val navInsetBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
  val bottomContentPadding = 92.dp + navInsetBottom

  androidx.compose.runtime.CompositionLocalProvider(
    com.example.core.designsystem.LocalAudioPlaybackController provides container.audioPlaybackController,
  ) {
  Scaffold(
    containerColor = DevSphereTheme.colors.colorBackground,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    snackbarHost = {
      SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier.padding(bottom = if (showBottomNav) bottomContentPadding else navInsetBottom),
      )
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
    ) {
      NavHost(
        navController = navController,
        startDestination = startDestination,
        enterTransition = { fadeIn(animationSpec = tween(120)) },
        exitTransition = { fadeOut(animationSpec = tween(100)) },
        popEnterTransition = { fadeIn(animationSpec = tween(120)) },
        popExitTransition = { fadeOut(animationSpec = tween(100)) },
        modifier = Modifier
          .fillMaxSize()
          .background(DevSphereTheme.colors.colorBackground),
      ) {
        composable<DevSphereRoute.AuthRoute> {
          val authVm: AuthViewModel = viewModel(
            factory = SimpleViewModelFactory { AuthViewModel(container.authRepository) },
          )
          AuthScreen(
            viewModel = authVm,
            onAuthenticated = { onboardingRequired ->
              val next = if (onboardingRequired) DevSphereRoute.OnboardingRoute else DevSphereRoute.HomeRoute
              navController.navigate(next) {
                popUpTo(0) { inclusive = true }
              }
            },
            onExploreGuest = {
              navController.navigate(DevSphereRoute.HomeRoute) {
                popUpTo(0) { inclusive = true }
              }
            },
            onOpenLegal = { navController.navigate(DevSphereRoute.LegalDocumentsRoute) },
          )
        }

        composable<DevSphereRoute.OnboardingRoute> {
          val onboardingVm: OnboardingViewModel = viewModel(
            factory = SimpleViewModelFactory { OnboardingViewModel(container.onboardingRepository) },
          )
          OnboardingScreen(
            viewModel = onboardingVm,
            onCompleted = {
              navController.navigate(DevSphereRoute.HomeRoute) {
                popUpTo(0) { inclusive = true }
              }
            },
          )
        }

        composable<DevSphereRoute.HomeRoute> {
          HomeScreen(
            viewModel = homeViewModel,
            sessionMetadata = sessionMetadata,
            unreadNotifications = unreadNotifications,
            isOnline = isOnline,
            dataSaver = settings.dataSaver,
            bottomContentPadding = bottomContentPadding,
            onOpenSearch = { navController.navigate(DevSphereRoute.SearchRoute()) },
            onOpenNotifications = {
              if (sessionMetadata == null) requireAuth() else navController.navigate(DevSphereRoute.NotificationsRoute)
            },
            onOpenAssistant = {
              if (sessionMetadata == null) requireAuth() else navController.navigate(DevSphereRoute.AssistantRoute)
            },
            onOpenProjects = { navController.navigate(DevSphereRoute.ProjectsRoute) },
            onOpenCodeIde = { navController.navigate(DevSphereRoute.IdeProjectsRoute) },
            onOpenCreatePost = {
              if (sessionMetadata == null) requireAuth() else navController.navigate(DevSphereRoute.CreatePostRoute())
            },
            onOpenPostDetail = { postId -> navController.navigate(DevSphereRoute.PostDetailRoute(postId)) },
            onOpenProfile = { username -> navController.navigate(DevSphereRoute.UserProfileRoute(username)) },
            onOpenImageViewer = { urls, index ->
              viewerImages = urls
              viewerIndex = index
            },
            onRequireAuth = ::requireAuth,
            onShowMessage = ::showMessage,
          )
        }

        composable<DevSphereRoute.CommunitiesRoute> {
          CommunitiesScreen(
            viewModel = communitiesViewModel,
            isOnline = isOnline,
            bottomContentPadding = bottomContentPadding,
            onOpenCommunity = { id -> navController.navigate(DevSphereRoute.CommunityDetailRoute(id)) },
            onCreateCommunity = {
              if (sessionMetadata == null) requireAuth() else navController.navigate(DevSphereRoute.CreateCommunityRoute)
            },
          )
        }

        composable<DevSphereRoute.MessagesRoute> {
          ConversationsScreen(
            viewModel = conversationsViewModel,
            sessionMetadata = sessionMetadata,
            isOnline = isOnline,
            bottomContentPadding = bottomContentPadding,
            onOpenChat = { convId -> navController.navigate(DevSphereRoute.ChatRoute(convId)) },
            onRequireAuth = ::requireAuth,
            onShowMessage = ::showMessage,
          )
        }

        composable<DevSphereRoute.MyProfileRoute> {
          val profileVm: ProfileViewModel = viewModel(
            key = "self_${sessionMetadata?.accountId ?: "guest"}",
            factory = SimpleViewModelFactory {
              ProfileViewModel(null, container.profileRepository, container.messagingRepository, container.authRepository)
            },
          )
          ProfileScreen(
            viewModel = profileVm,
            homeViewModel = homeViewModel,
            isSelfTab = true,
            sessionMetadata = sessionMetadata,
            isOnline = isOnline,
            dataSaver = settings.dataSaver,
            bottomContentPadding = bottomContentPadding,
            onOpenSettings = { navController.navigate(DevSphereRoute.SettingsRoute) },
            onOpenEditProfile = { navController.navigate(DevSphereRoute.EditProfileRoute) },
            onOpenFollowRequests = { navController.navigate(DevSphereRoute.FollowRequestsRoute) },
            onOpenBookmarks = { navController.navigate(DevSphereRoute.BookmarksRoute) },
            onOpenSupport = { navController.navigate(DevSphereRoute.SupportRoute()) },
            onOpenMyApplications = { navController.navigate(DevSphereRoute.MyApplicationsRoute) },
            onOpenPostDetail = { postId -> navController.navigate(DevSphereRoute.PostDetailRoute(postId)) },
            onOpenProjectDetail = { projId -> navController.navigate(DevSphereRoute.ProjectDetailRoute(projId)) },
            onOpenProfile = { username -> navController.navigate(DevSphereRoute.UserProfileRoute(username)) },
            onOpenChat = { convId -> navController.navigate(DevSphereRoute.ChatRoute(convId)) },
            onOpenImageViewer = { urls, index ->
              viewerImages = urls
              viewerIndex = index
            },
            onRequireAuth = ::requireAuth,
            onShowMessage = ::showMessage,
          )
        }

        composable<DevSphereRoute.UserProfileRoute> { entry ->
          val args = entry.toRoute<DevSphereRoute.UserProfileRoute>()
          val profileVm: ProfileViewModel = viewModel(
            key = "user_${args.username}_${sessionMetadata?.accountId ?: "guest"}",
            factory = SimpleViewModelFactory {
              ProfileViewModel(args.username, container.profileRepository, container.messagingRepository, container.authRepository)
            },
          )
          ProfileScreen(
            viewModel = profileVm,
            homeViewModel = homeViewModel,
            isSelfTab = false,
            sessionMetadata = sessionMetadata,
            isOnline = isOnline,
            dataSaver = settings.dataSaver,
            bottomContentPadding = 16.dp,
            onBack = { navController.popBackStack() },
            onOpenSettings = { navController.navigate(DevSphereRoute.SettingsRoute) },
            onOpenEditProfile = { navController.navigate(DevSphereRoute.EditProfileRoute) },
            onOpenFollowRequests = { navController.navigate(DevSphereRoute.FollowRequestsRoute) },
            onOpenBookmarks = { navController.navigate(DevSphereRoute.BookmarksRoute) },
            onOpenSupport = { navController.navigate(DevSphereRoute.SupportRoute()) },
            onOpenMyApplications = { navController.navigate(DevSphereRoute.MyApplicationsRoute) },
            onOpenPostDetail = { postId -> navController.navigate(DevSphereRoute.PostDetailRoute(postId)) },
            onOpenProjectDetail = { projId -> navController.navigate(DevSphereRoute.ProjectDetailRoute(projId)) },
            onOpenProfile = { username ->
              if (!username.equals(args.username, ignoreCase = true)) {
                navController.navigate(DevSphereRoute.UserProfileRoute(username))
              }
            },
            onOpenChat = { convId -> navController.navigate(DevSphereRoute.ChatRoute(convId)) },
            onOpenImageViewer = { urls, index ->
              viewerImages = urls
              viewerIndex = index
            },
            onRequireAuth = ::requireAuth,
            onShowMessage = ::showMessage,
          )
        }

        composable<DevSphereRoute.EditProfileRoute> {
          val editVm: EditProfileViewModel = viewModel(
            factory = SimpleViewModelFactory { EditProfileViewModel(container.profileRepository) },
          )
          EditProfileScreen(
            profileRepository = container.profileRepository,
            editViewModel = editVm,
            sessionMetadata = sessionMetadata,
            onBack = { navController.popBackStack() },
            onSaved = { navController.popBackStack() },
            onShowMessage = ::showMessage,
          )
        }

        composable<DevSphereRoute.FollowRequestsRoute> {
          val reqVm: FollowRequestsViewModel = viewModel(
            factory = SimpleViewModelFactory { FollowRequestsViewModel(container.profileRepository) },
          )
          FollowRequestsScreen(
            viewModel = reqVm,
            onBack = { navController.popBackStack() },
            onOpenProfile = { username -> navController.navigate(DevSphereRoute.UserProfileRoute(username)) },
            onShowMessage = ::showMessage,
          )
        }

        composable<DevSphereRoute.CreatePostRoute> { entry ->
          val args = entry.toRoute<DevSphereRoute.CreatePostRoute>()
          CreatePostScreen(
            socialRepository = container.socialRepository,
            communityId = args.communityId,
            onBack = { navController.popBackStack() },
            onPublished = { msg ->
              showMessage(msg)
              navController.popBackStack()
            },
          )
        }

        composable<DevSphereRoute.CreateProjectRoute> {
          CreateProjectScreen(
            projectRepository = container.projectRepository,
            onBack = { navController.popBackStack() },
            onCreated = { projectId ->
              showMessage("Project created!")
              navController.popBackStack()
              navController.navigate(DevSphereRoute.ProjectDetailRoute(projectId))
            },
          )
        }

        composable<DevSphereRoute.CreateCommunityRoute> {
          CreateCommunityScreen(
            communityRepository = container.communityRepository,
            onBack = { navController.popBackStack() },
            onCreated = { communityId ->
              showMessage("Community created!")
              navController.popBackStack()
              navController.navigate(DevSphereRoute.CommunityDetailRoute(communityId))
            },
          )
        }

        composable<DevSphereRoute.PostDetailRoute> { entry ->
          val args = entry.toRoute<DevSphereRoute.PostDetailRoute>()
          val postDetailVm: PostDetailViewModel = viewModel(
            key = "post_${args.postId}",
            factory = SimpleViewModelFactory {
              PostDetailViewModel(args.postId, container.socialRepository, container.authRepository)
            },
          )
          PostDetailScreen(
            viewModel = postDetailVm,
            homeViewModel = homeViewModel,
            sessionMetadata = sessionMetadata,
            isOnline = isOnline,
            dataSaver = settings.dataSaver,
            onBack = { navController.popBackStack() },
            onOpenProfile = { username -> navController.navigate(DevSphereRoute.UserProfileRoute(username)) },
            onOpenImageViewer = { urls, index ->
              viewerImages = urls
              viewerIndex = index
            },
            onRequireAuth = ::requireAuth,
            onShowMessage = ::showMessage,
          )
        }

        composable<DevSphereRoute.BookmarksRoute> {
          BookmarksScreen(
            socialRepository = container.socialRepository,
            homeViewModel = homeViewModel,
            sessionMetadata = sessionMetadata,
            isOnline = isOnline,
            dataSaver = settings.dataSaver,
            onBack = { navController.popBackStack() },
            onOpenPostDetail = { postId -> navController.navigate(DevSphereRoute.PostDetailRoute(postId)) },
            onOpenProfile = { username -> navController.navigate(DevSphereRoute.UserProfileRoute(username)) },
            onOpenImageViewer = { urls, index ->
              viewerImages = urls
              viewerIndex = index
            },
            onRequireAuth = ::requireAuth,
            onShowMessage = ::showMessage,
          )
        }

        composable<DevSphereRoute.CommunityDetailRoute> { entry ->
          val args = entry.toRoute<DevSphereRoute.CommunityDetailRoute>()
          val commVm: CommunityDetailViewModel = viewModel(
            key = "comm_${args.communityId}",
            factory = SimpleViewModelFactory {
              CommunityDetailViewModel(args.communityId, container.communityRepository, container.authRepository)
            },
          )
          CommunityDetailScreen(
            viewModel = commVm,
            homeViewModel = homeViewModel,
            sessionMetadata = sessionMetadata,
            isOnline = isOnline,
            dataSaver = settings.dataSaver,
            onBack = { navController.popBackStack() },
            onCreateCommunityPost = { id ->
              if (sessionMetadata == null) requireAuth() else navController.navigate(DevSphereRoute.CreatePostRoute(id))
            },
            onOpenPostDetail = { postId -> navController.navigate(DevSphereRoute.PostDetailRoute(postId)) },
            onOpenProfile = { username -> navController.navigate(DevSphereRoute.UserProfileRoute(username)) },
            onOpenImageViewer = { urls, index ->
              viewerImages = urls
              viewerIndex = index
            },
            onRequireAuth = ::requireAuth,
            onShowMessage = ::showMessage,
          )
        }

        composable<DevSphereRoute.ProjectsRoute> {
          val projectsVm: ProjectsViewModel = viewModel(
            factory = SimpleViewModelFactory { ProjectsViewModel(container.projectRepository) },
          )
          ProjectsDiscoveryScreen(
            viewModel = projectsVm,
            isOnline = isOnline,
            onBack = { navController.popBackStack() },
            onOpenProject = { id -> navController.navigate(DevSphereRoute.ProjectDetailRoute(id)) },
            onOpenCreateProject = {
              if (sessionMetadata == null) requireAuth() else navController.navigate(DevSphereRoute.CreateProjectRoute)
            },
            onOpenMyApplications = {
              if (sessionMetadata == null) requireAuth() else navController.navigate(DevSphereRoute.MyApplicationsRoute)
            },
          )
        }

        composable<DevSphereRoute.ProjectDetailRoute> { entry ->
          val args = entry.toRoute<DevSphereRoute.ProjectDetailRoute>()
          val detailVm: ProjectDetailViewModel = viewModel(
            key = "proj_${args.projectId}",
            factory = SimpleViewModelFactory {
              ProjectDetailViewModel(args.projectId, container.projectRepository, container.authRepository)
            },
          )
          ProjectDetailScreen(
            viewModel = detailVm,
            repository = container.projectRepository,
            sessionMetadata = sessionMetadata,
            isOnline = isOnline,
            onBack = { navController.popBackStack() },
            onOpenApply = { id -> navController.navigate(DevSphereRoute.ProjectApplicationRoute(id)) },
            onOpenWorkspace = { id -> navController.navigate(DevSphereRoute.ProjectWorkspaceRoute(id)) },
            onOpenCodeIde = { remoteProj ->
              scope.launch {
                val localWs = container.workspaceRepository.openOrCreateForRemoteProject(remoteProj)
                navController.navigate(DevSphereRoute.IdeWorkspaceRoute(localWs.id))
              }
            },
            onOpenProfile = { username -> navController.navigate(DevSphereRoute.UserProfileRoute(username)) },
            onRequireAuth = ::requireAuth,
            onShowMessage = ::showMessage,
          )
        }

        composable<DevSphereRoute.ProjectApplicationRoute> { entry ->
          val args = entry.toRoute<DevSphereRoute.ProjectApplicationRoute>()
          ProjectApplicationScreen(
            projectId = args.projectId,
            repository = container.projectRepository,
            onBack = { navController.popBackStack() },
            onSubmitted = { navController.popBackStack() },
            onShowMessage = ::showMessage,
          )
        }

        composable<DevSphereRoute.MyApplicationsRoute> {
          MyApplicationsScreen(
            repository = container.projectRepository,
            onBack = { navController.popBackStack() },
            onOpenProject = { id -> navController.navigate(DevSphereRoute.ProjectDetailRoute(id)) },
            onShowMessage = ::showMessage,
          )
        }

        composable<DevSphereRoute.ProjectWorkspaceRoute> { entry ->
          val args = entry.toRoute<DevSphereRoute.ProjectWorkspaceRoute>()
          val wsVm: ProjectWorkspaceViewModel = viewModel(
            key = "ws_${args.projectId}",
            factory = SimpleViewModelFactory {
              ProjectWorkspaceViewModel(args.projectId, container.projectRepository)
            },
          )
          ProjectWorkspaceScreen(
            viewModel = wsVm,
            sessionMetadata = sessionMetadata,
            isOnline = isOnline,
            googleDriveRepository = container.googleDriveRepository,
            onBack = { navController.popBackStack() },
            onOpenProfile = { username -> navController.navigate(DevSphereRoute.UserProfileRoute(username)) },
            onOpenCodeIde = { remoteProj ->
              scope.launch {
                val localWs = container.workspaceRepository.openOrCreateForRemoteProject(remoteProj)
                navController.navigate(DevSphereRoute.IdeWorkspaceRoute(localWs.id))
              }
            },
            onShowMessage = ::showMessage,
          )
        }

        composable<DevSphereRoute.IdeProjectsRoute> {
          val ideProjectsVm: IdeProjectsViewModel = viewModel(
            factory = SimpleViewModelFactory { IdeProjectsViewModel(container.workspaceRepository) },
          )
          IdeProjectsScreen(
            viewModel = ideProjectsVm,
            onBack = { navController.popBackStack() },
            onOpenProject = { id -> navController.navigate(DevSphereRoute.IdeWorkspaceRoute(id)) },
            onOpenCloudProviders = { navController.navigate(DevSphereRoute.CloudProvidersRoute) },
            onOpenGoogleDrive = { navController.navigate(DevSphereRoute.GoogleDriveRoute()) },
            onShowMessage = ::showMessage,
          )
        }

        composable<DevSphereRoute.IdeWorkspaceRoute> { entry ->
          val args = entry.toRoute<DevSphereRoute.IdeWorkspaceRoute>()
          val isSystemDark = androidx.compose.foundation.isSystemInDarkTheme()
          val appDark = when (settings.themeMode) {
            com.example.core.common.ThemeMode.LIGHT -> false
            com.example.core.common.ThemeMode.DARK -> true
            com.example.core.common.ThemeMode.SYSTEM -> isSystemDark
          }
          val ideVm: IdeWorkspaceViewModel = viewModel(
            key = "ide_ws_${args.projectId}",
            factory = SimpleViewModelFactory {
              IdeWorkspaceViewModel(
                projectId = args.projectId,
                workspaceRepository = container.workspaceRepository,
                preferencesRepository = container.preferencesRepository,
                assistantRepository = container.assistantRepository,
                isAuthenticated = { container.authRepository.sessionMetadata.value != null },
              )
            },
          )
          IdeWorkspaceScreen(
            viewModel = ideVm,
            isAppDarkTheme = appDark,
            onBack = { navController.popBackStack() },
            onOpenCloudProviders = { navController.navigate(DevSphereRoute.CloudProvidersRoute) },
            onOpenGoogleDrive = {
              navController.navigate(DevSphereRoute.GoogleDriveRoute(projectId = args.projectId, initialTab = 2))
            },
            onShowMessage = ::showMessage,
          )
        }

        composable<DevSphereRoute.CloudProvidersRoute> {
          val providersVm: CloudProvidersViewModel = viewModel(
            factory = SimpleViewModelFactory {
              CloudProvidersViewModel(container.workspaceRepository, container.settingsRepository)
            },
          )
          CloudProvidersScreen(
            viewModel = providersVm,
            onBack = { navController.popBackStack() },
            onShowMessage = ::showMessage,
          )
        }

        composable<DevSphereRoute.GoogleDriveRoute> { entry ->
          val args = entry.toRoute<DevSphereRoute.GoogleDriveRoute>()
          val driveVm: GoogleDriveViewModel = viewModel(
            key = "gdrive_${args.projectId ?: "all"}_${args.initialTab}",
            factory = SimpleViewModelFactory {
              GoogleDriveViewModel(
                initialProjectId = args.projectId,
                initialTab = args.initialTab,
                driveRepository = container.googleDriveRepository,
                workspaceRepository = container.workspaceRepository,
                authRepository = container.authRepository,
                appContext = container.appContext,
              )
            },
          )
          GoogleDriveScreen(
            viewModel = driveVm,
            isOnline = isOnline,
            onBack = { navController.popBackStack() },
            onOpenIdeProject = { projectId ->
              navController.navigate(DevSphereRoute.IdeWorkspaceRoute(projectId)) {
                launchSingleTop = true
              }
            },
            onShowMessage = ::showMessage,
          )
        }

        composable<DevSphereRoute.ChatRoute> { entry ->
          val args = entry.toRoute<DevSphereRoute.ChatRoute>()
          val chatVm: ChatViewModel = viewModel(
            key = "chat_${args.conversationId}",
            factory = SimpleViewModelFactory {
              ChatViewModel(args.conversationId, container.messagingRepository)
            },
          )
          ChatScreen(
            viewModel = chatVm,
            sessionMetadata = sessionMetadata,
            isOnline = isOnline,
            onBack = { navController.popBackStack() },
            onOpenProfile = { username -> navController.navigate(DevSphereRoute.UserProfileRoute(username)) },
            onOpenImageViewer = { urls, idx ->
              viewerImages = urls
              viewerIndex = idx
            },
            onShowMessage = ::showMessage,
          )
        }

        composable<DevSphereRoute.NotificationsRoute> {
          val notifVm: NotificationsViewModel = viewModel(
            factory = SimpleViewModelFactory { NotificationsViewModel(container.notificationRepository) },
          )
          NotificationsScreen(
            viewModel = notifVm,
            isOnline = isOnline,
            onBack = { navController.popBackStack() },
            onOpenPreferences = { navController.navigate(DevSphereRoute.NotificationPreferencesRoute) },
            onNavigateTarget = ::navigateDeepLink,
            onShowMessage = ::showMessage,
          )
        }

        composable<DevSphereRoute.NotificationPreferencesRoute> {
          val notifVm: NotificationsViewModel = viewModel(
            factory = SimpleViewModelFactory { NotificationsViewModel(container.notificationRepository) },
          )
          NotificationPreferencesScreen(
            viewModel = notifVm,
            onBack = { navController.popBackStack() },
            onShowMessage = ::showMessage,
          )
        }

        composable<DevSphereRoute.AssistantRoute> {
          val aiVm: AssistantViewModel = viewModel(
            factory = SimpleViewModelFactory { AssistantViewModel(container.assistantRepository, container.authRepository) },
          )
          AssistantScreen(
            viewModel = aiVm,
            sessionMetadata = sessionMetadata,
            isOnline = isOnline,
            onBack = { navController.popBackStack() },
            onRequireAuth = ::requireAuth,
            onShowMessage = ::showMessage,
          )
        }

        composable<DevSphereRoute.SupportRoute> { entry ->
          val args = entry.toRoute<DevSphereRoute.SupportRoute>()
          val supportVm: SupportViewModel = viewModel(
            factory = SimpleViewModelFactory { SupportViewModel(container.supportRepository) },
          )
          SupportScreen(
            viewModel = supportVm,
            initialContributionId = args.contributionId,
            sessionMetadata = sessionMetadata,
            isOnline = isOnline,
            onBack = { navController.popBackStack() },
            onRequireAuth = ::requireAuth,
            onShowMessage = ::showMessage,
          )
        }

        composable<DevSphereRoute.SearchRoute> { entry ->
          val args = entry.toRoute<DevSphereRoute.SearchRoute>()
          val searchVm: SearchViewModel = viewModel(
            factory = SimpleViewModelFactory { SearchViewModel(container.searchRepository) },
          )
          SearchScreen(
            viewModel = searchVm,
            initialQuery = args.initialQuery,
            isOnline = isOnline,
            onBack = { navController.popBackStack() },
            onOpenProfile = { username -> navController.navigate(DevSphereRoute.UserProfileRoute(username)) },
            onOpenProject = { id -> navController.navigate(DevSphereRoute.ProjectDetailRoute(id)) },
            onOpenCommunity = { id -> navController.navigate(DevSphereRoute.CommunityDetailRoute(id)) },
            onOpenPost = { id -> navController.navigate(DevSphereRoute.PostDetailRoute(id)) },
            onShowMessage = ::showMessage,
          )
        }

        composable<DevSphereRoute.SettingsRoute> {
          val settingsVm: SettingsViewModel = viewModel(
            factory = SimpleViewModelFactory {
              SettingsViewModel(
                container.settingsRepository,
                container.preferencesRepository,
                container.authRepository,
                container.outboxManager,
                container.googleDriveRepository,
                container.workspaceRepository,
              )
            },
          )
          SettingsScreen(
            viewModel = settingsVm,
            sessionMetadata = sessionMetadata,
            onBack = { navController.popBackStack() },
            onOpenNotificationsPrefs = { navController.navigate(DevSphereRoute.NotificationPreferencesRoute) },
            onOpenSessions = { navController.navigate(DevSphereRoute.ActiveSessionsRoute) },
            onOpenSupport = { navController.navigate(DevSphereRoute.SupportRoute()) },
            onOpenAssistant = { navController.navigate(DevSphereRoute.AssistantRoute) },
            onOpenCloudProviders = { navController.navigate(DevSphereRoute.CloudProvidersRoute) },
            onOpenGoogleDrive = { navController.navigate(DevSphereRoute.GoogleDriveRoute()) },
            onOpenLegal = { navController.navigate(DevSphereRoute.LegalDocumentsRoute) },
            onSignedOut = {
              navController.navigate(DevSphereRoute.AuthRoute) {
                popUpTo(0) { inclusive = true }
              }
            },
            onShowMessage = ::showMessage,
          )
        }

        composable<DevSphereRoute.ActiveSessionsRoute> {
          val settingsVm: SettingsViewModel = viewModel(
            factory = SimpleViewModelFactory {
              SettingsViewModel(
                container.settingsRepository,
                container.preferencesRepository,
                container.authRepository,
                container.outboxManager,
                container.googleDriveRepository,
                container.workspaceRepository,
              )
            },
          )
          ActiveSessionsScreen(
            viewModel = settingsVm,
            onBack = { navController.popBackStack() },
            onSignedOut = {
              navController.navigate(DevSphereRoute.AuthRoute) {
                popUpTo(0) { inclusive = true }
              }
            },
            onShowMessage = ::showMessage,
          )
        }

        composable<DevSphereRoute.LegalDocumentsRoute> {
          val settingsVm: SettingsViewModel = viewModel(
            factory = SimpleViewModelFactory {
              SettingsViewModel(
                container.settingsRepository,
                container.preferencesRepository,
                container.authRepository,
                container.outboxManager,
                container.googleDriveRepository,
                container.workspaceRepository,
              )
            },
          )
          LegalDocumentsScreen(
            viewModel = settingsVm,
            onBack = { navController.popBackStack() },
          )
        }
      }

      // Liquid Glass is restricted strictly to this 5-tab floating capsule on top-level tabs.
      if (showBottomNav) {
        LiquidGlassBottomNav(
          selectedTab = activeBottomTab,
          unreadMessagesCount = unreadMessages,
          onSelectTab = { tab ->
            when (tab) {
              MainNavTab.CREATE -> {
                if (sessionMetadata == null) requireAuth() else showCreateMenu = true
              }
              MainNavTab.HOME -> {
                navController.navigate(DevSphereRoute.HomeRoute) {
                  popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                  launchSingleTop = true
                  restoreState = true
                }
              }
              MainNavTab.COMMUNITIES -> {
                navController.navigate(DevSphereRoute.CommunitiesRoute) {
                  popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                  launchSingleTop = true
                  restoreState = true
                }
              }
              MainNavTab.MESSAGES -> {
                navController.navigate(DevSphereRoute.MessagesRoute) {
                  popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                  launchSingleTop = true
                  restoreState = true
                }
              }
              MainNavTab.PROFILE -> {
                navController.navigate(DevSphereRoute.MyProfileRoute) {
                  popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                  launchSingleTop = true
                  restoreState = true
                }
              }
            }
          },
          modifier = Modifier.align(Alignment.BottomCenter),
        )
      }
    }
  }

  if (showCreateMenu) {
    CreateMenuSheet(
      onDismiss = { showCreateMenu = false },
      onCreatePost = { navController.navigate(DevSphereRoute.CreatePostRoute()) },
      onCreateProject = { navController.navigate(DevSphereRoute.CreateProjectRoute) },
      onCreateCommunity = { navController.navigate(DevSphereRoute.CreateCommunityRoute) },
      onOpenCodeIde = { navController.navigate(DevSphereRoute.IdeProjectsRoute) },
    )
  }

  val activeViewerUrl = viewerImages?.getOrNull(viewerIndex)
  if (activeViewerUrl != null) {
    FullScreenImageViewer(
      imageUrl = activeViewerUrl,
      onDismiss = { viewerImages = null },
    )
  }
  }
}

@Composable
private fun BookmarksScreen(
  socialRepository: com.example.feature.home.SocialRepository,
  homeViewModel: HomeViewModel,
  sessionMetadata: AuthSessionMetadata?,
  isOnline: Boolean,
  dataSaver: Boolean,
  onBack: () -> Unit,
  onOpenPostDetail: (String) -> Unit,
  onOpenProfile: (String) -> Unit,
  onOpenImageViewer: (List<String>, Int) -> Unit,
  onRequireAuth: () -> Unit,
  onShowMessage: (String) -> Unit,
) {
  val colors = DevSphereTheme.colors
  val context = LocalContext.current
  var editingPost by remember { mutableStateOf<PostEntity?>(null) }
  val bookmarks by socialRepository.observeFeed("bookmarks")
    .collectAsStateWithLifecycle(initialValue = emptyList<PostEntity>())

  LaunchedEffect(Unit) {
    socialRepository.refreshFeed("bookmarks")
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(colors.colorBackground),
  ) {
    DevSphereTopBar(title = "Saved Bookmarks", onBackClick = onBack)
    OfflineStatusBanner(visible = !isOnline)

    LazyColumn(
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier.fillMaxSize(),
    ) {
      if (bookmarks.isEmpty()) {
        item {
          DevSphereEmptyState(
            icon = LucideIcons.Bookmark,
            title = "No saved bookmarks yet",
            message = "Bookmark posts from the feed to reference them offline anytime.",
          )
        }
      } else {
        items(bookmarks, key = { it.localKey }) { post ->
          val isOwner = isPostOwner(post, sessionMetadata?.accountId, sessionMetadata?.username)
          Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            PostCard(
              post = post,
              currentUserId = sessionMetadata?.accountId,
              currentUsername = sessionMetadata?.username,
              dataSaver = dataSaver,
              onPostClick = { onOpenPostDetail(post.id) },
              onAuthorClick = onOpenProfile,
              onHashtagClick = {},
              onImageClick = onOpenImageViewer,
              onLikeClick = { homeViewModel.toggleLike(post, onRequireAuth, onShowMessage) },
              onCommentClick = { onOpenPostDetail(post.id) },
              onRepostClick = { homeViewModel.toggleRepost(post, onRequireAuth, onShowMessage) },
              onBookmarkClick = { homeViewModel.toggleBookmark(post, onRequireAuth, onShowMessage) },
              onReactionClick = { emoji -> homeViewModel.togglePostReaction(post, emoji, onRequireAuth, onShowMessage) },
              onShareExternal = { sharePostExternally(context, post) },
              onEditPost = if (isOwner) {
                { editingPost = post }
              } else {
                null
              },
              onDeletePost = if (isOwner) {
                { homeViewModel.deletePost(post.id, onShowMessage) }
              } else {
                null
              },
              onReportPost = { onShowMessage("Report submitted for moderation review.") },
              modifier = Modifier.widthIn(max = 680.dp),
            )
          }
        }
      }
    }
  }

  editingPost?.let { target ->
    EditPostDialog(
      post = target,
      onDismiss = { editingPost = null },
      onSave = { updatedText ->
        editingPost = null
        homeViewModel.updatePost(target.id, updatedText, onShowMessage)
      },
    )
  }
}
