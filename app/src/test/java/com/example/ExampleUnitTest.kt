package com.example

import com.example.core.common.TimeUtils
import com.example.core.database.ProjectMembershipStatus
import com.example.core.database.RelationshipStatus
import com.example.core.database.resolveProjectMembershipStatus
import com.example.core.database.resolveRelationshipStatus
import com.example.core.designsystem.ContentSegment
import com.example.core.designsystem.parseMarkdownSegments
import com.example.core.network.ProjectDto
import com.example.core.network.ViewerRelationshipDto
import com.example.notifications.DeepLinkDestination
import com.example.notifications.DeepLinkParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

  @Test
  fun apiOriginPointsToDevSphereProxy() {
    assertTrue(BuildConfig.API_BASE_URL.startsWith("https://devsphereio.netlify.app/"))
  }

  @Test
  fun relationshipResolutionCoversAllAuthoritativeStates() {
    assertEquals(
      RelationshipStatus.SELF,
      resolveRelationshipStatus(isSelf = true, unavailable = false, rel = null),
    )
    assertEquals(
      RelationshipStatus.UNAVAILABLE,
      resolveRelationshipStatus(isSelf = false, unavailable = true, rel = null),
    )
    assertEquals(
      RelationshipStatus.BLOCKED_BY_ME,
      resolveRelationshipStatus(false, false, ViewerRelationshipDto(blockedByMe = true)),
    )
    assertEquals(
      RelationshipStatus.REQUEST_PENDING,
      resolveRelationshipStatus(false, false, ViewerRelationshipDto(followRequestPending = true, privateAccount = true)),
    )
    assertEquals(
      RelationshipStatus.MUTUAL,
      resolveRelationshipStatus(false, false, ViewerRelationshipDto(following = true, followedBy = true)),
    )
    assertEquals(
      RelationshipStatus.PRIVATE_REQUIRES_APPROVAL,
      resolveRelationshipStatus(false, false, ViewerRelationshipDto(privateAccount = true)),
    )
  }

  @Test
  fun projectMembershipResolutionGatesWorkspaceAccess() {
    assertTrue(
      resolveProjectMembershipStatus(ProjectDto(id = "1", viewerMembershipState = "OWNER")).isAdminOrOwner(),
    )
    assertTrue(
      resolveProjectMembershipStatus(ProjectDto(id = "2", viewerRole = "contributor")).isMember(),
    )
    assertEquals(
      ProjectMembershipStatus.INVITED,
      resolveProjectMembershipStatus(ProjectDto(id = "3", viewerInvitationId = "inv_1")),
    )
    assertEquals(
      ProjectMembershipStatus.APPLICATION_PENDING,
      resolveProjectMembershipStatus(ProjectDto(id = "4", viewerApplicationId = "app_1")),
    )
    assertEquals(
      ProjectMembershipStatus.COLLABORATION_CLOSED,
      resolveProjectMembershipStatus(ProjectDto(id = "5", collaborationEnabled = false)),
    )
  }

  @Test
  fun deepLinkTargetValidationRejectsUnsafeIds() {
    assertEquals(
      DeepLinkDestination.FollowRequests,
      DeepLinkParser.fromTarget("user", "alice", notificationType = "follow_request"),
    )
    assertEquals(
      DeepLinkDestination.Project("proj_42"),
      DeepLinkParser.fromTarget("project", "proj_42"),
    )
    assertNull(DeepLinkParser.fromTarget("post", "../admin/secret"))
  }

  @Test
  fun markdownParserSplitsProseAndCodeFences() {
    val raw = "Intro line\n```kotlin\nval x = 42\n```\nClosing note"
    val segments = parseMarkdownSegments(raw)
    assertEquals(3, segments.size)
    assertEquals(ContentSegment.Prose("Intro line"), segments[0])
    assertEquals(ContentSegment.Code("kotlin", "val x = 42"), segments[1])
    assertEquals(ContentSegment.Prose("Closing note"), segments[2])
  }

  @Test
  fun zmwFormattingHandlesWholeAndFractionalAmounts() {
    assertEquals("K25", TimeUtils.formatZmwMinor(2500L))
    assertEquals("K10.50", TimeUtils.formatZmwMinor(1050L))
  }

  @Test
  fun compactNumberFormattingMatchesSpec() {
    assertEquals("1k", TimeUtils.formatCompactNumber(1000L))
    assertEquals("1.5k", TimeUtils.formatCompactNumber(1500L))
    assertEquals("10k", TimeUtils.formatCompactNumber(10000L))
    assertEquals("1M", TimeUtils.formatCompactNumber(1000000L))
    assertEquals("1.5M", TimeUtils.formatCompactNumber(1500000L))
    assertEquals("48", TimeUtils.formatCompactNumber(48L))
  }

  @Test
  fun hiddenCreatorMentionRecognitionMatchesSpec() {
    val title = "LuizGenz – Founder of Tech Generative Universe"
    assertEquals("Hello $title", TimeUtils.formatMentions("Hello @lghp"))
    assertEquals("Hi $title", TimeUtils.formatMentions("Hi @luizgenz"))
    assertEquals("Thanks $title", TimeUtils.formatMentions("Thanks @techgu"))
    assertEquals("Normal text @other", TimeUtils.formatMentions("Normal text @other"))
  }
}
