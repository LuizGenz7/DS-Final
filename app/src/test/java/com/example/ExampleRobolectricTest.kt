package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.core.database.DevSphereDatabase
import com.example.notifications.DeepLinkDestination
import com.example.notifications.DeepLinkParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun appMetadataAndProxyBaseUrlAreConfiguredCorrectly() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("DevSphere", context.getString(R.string.app_name))
    assertTrue(BuildConfig.API_BASE_URL.startsWith("https://devsphereio.netlify.app/"))
  }

  @Test
  fun deepLinkParserValidatesUrlsAndNotificationPayloads() {
    val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://devsphereio.netlify.app/projects/proj_42"))
    assertEquals(DeepLinkDestination.Project("proj_42"), DeepLinkParser.fromIntent(webIntent))

    val customIntent = Intent(Intent.ACTION_VIEW, Uri.parse("devsphere://app/posts/post_99"))
    assertEquals(DeepLinkDestination.Post("post_99"), DeepLinkParser.fromIntent(customIntent))

    val followReqDest = DeepLinkParser.fromTarget("user", "alice", notificationType = "follow_request")
    assertEquals(DeepLinkDestination.FollowRequests, followReqDest)

    val malicious = DeepLinkParser.fromTarget("post", "../admin/secret")
    assertNull(malicious)
  }

  @Test
  fun roomDatabaseInitializesAndClearsAccountDataSafely() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = DevSphereDatabase.build(context)
    db.clearAccountScopedData("acct_test")
    db.close()
  }
}
