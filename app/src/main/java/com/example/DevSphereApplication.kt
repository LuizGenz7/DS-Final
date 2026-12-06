package com.example

import android.app.Application
import com.example.notifications.NotificationChannels

class DevSphereApplication : Application() {

  lateinit var appContainer: AppContainer
    private set

  override fun onCreate() {
    super.onCreate()
    // Keep Application.onCreate lightweight; initialize channels & DI container cleanly
    NotificationChannels.createAll(this)
    appContainer = AppContainer(this)
  }
}
