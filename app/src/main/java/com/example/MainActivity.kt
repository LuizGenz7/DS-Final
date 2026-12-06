package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.common.ThemeMode
import com.example.core.datastore.UserSettings
import com.example.feature.splash.DevSphereSplashScreen
import com.example.navigation.DevSphereAppShell
import com.example.notifications.DeepLinkDestination
import com.example.notifications.DeepLinkParser
import com.example.ui.theme.DevSphereTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

  private val pendingDeepLink = MutableStateFlow<DeepLinkDestination?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    installSplashScreen()
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    pendingDeepLink.value = DeepLinkParser.fromIntent(intent)

    val container = (application as DevSphereApplication).appContainer

    setContent {
      val settings by container.preferencesRepository.settings
        .collectAsStateWithLifecycle(initialValue = UserSettings())
      val deepLink by pendingDeepLink.collectAsStateWithLifecycle()
      var showSplash by rememberSaveable { mutableStateOf(deepLink == null) }

      LaunchedEffect(deepLink) {
        if (deepLink != null) {
          showSplash = false
        }
      }

      val darkTheme = when (settings.themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
      }

      val useDarkBars = showSplash || darkTheme
      LaunchedEffect(useDarkBars) {
        val barStyle = if (useDarkBars) {
          SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        } else {
          SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
      }

      DevSphereTheme(
        darkTheme = darkTheme,
        reduceTransparency = settings.reduceTransparency,
        reduceMotion = settings.reduceMotion,
      ) {
        Crossfade(
          targetState = showSplash,
          animationSpec = tween(durationMillis = 300),
          label = "splash_transition",
        ) { splashVisible ->
          if (splashVisible) {
            DevSphereSplashScreen(
              reduceMotion = settings.reduceMotion,
              onFinished = { showSplash = false },
            )
          } else {
            DevSphereAppShell(
              container = container,
              pendingDeepLink = deepLink,
              onDeepLinkConsumed = { pendingDeepLink.value = null },
            )
          }
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    DeepLinkParser.fromIntent(intent)?.let { dest ->
      pendingDeepLink.value = dest
    }
  }
}
