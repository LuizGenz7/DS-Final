package com.example

import android.content.Intent
import com.example.core.database.PostEntity
import com.example.core.database.toEntity
import com.example.core.network.ChatMessageDto
import com.example.core.network.ConversationDto
import com.example.core.network.DevSphereJson
import com.example.core.network.DeveloperProfileDto
import com.example.core.network.ReactionsSummaryDto
import com.example.core.network.SearchResponseDto
import com.example.feature.home.isPostOwner
import com.example.feature.projects.matchesProjectCategory
import com.example.feature.projects.toApiProjectCategorySlug
import com.example.feature.search.filterSearchResponseByType
import com.example.notifications.DeepLinkDestination
import com.example.notifications.DeepLinkParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FeatureEnhancementsTest {

  private val moshi = DevSphereJson.newMoshi()
  private val reactionsSummaryAdapter = moshi.adapter(ReactionsSummaryDto::class.java)
  private val chatMessageAdapter = moshi.adapter(ChatMessageDto::class.java)
  private val conversationAdapter = moshi.adapter(ConversationDto::class.java)
  private val profileAdapter = moshi.adapter(DeveloperProfileDto::class.java)

  @Test
  fun reactionsSummaryMarksEmptyOkEnvelopeAsNonAuthoritative() {
    val ackOnly = reactionsSummaryAdapter.fromJson("""{"ok":true,"updated":true}""")!!
    assertFalse(ackOnly.authoritative)
    assertTrue(ackOnly.reactions.isEmpty())

    val fullSummary = reactionsSummaryAdapter.fromJson(
      """{"reactions":[{"emoji":"🚀","count":3,"reactedByMe":true}]}""",
    )!!
    assertTrue(fullSummary.authoritative)
    assertEquals(1, fullSummary.reactions.size)
    assertEquals("🚀", fullSummary.reactions.first().emoji)
    assertEquals(3, fullSummary.reactions.first().count)
    assertTrue(fullSummary.reactions.first().reactedByMe)

    val emptyListAuthoritative = reactionsSummaryAdapter.fromJson("""{"reactions":[]}""")!!
    assertTrue(emptyListAuthoritative.authoritative)
  }

  @Test
  fun postOwnershipMatchesByAuthorIdOrCaseInsensitiveUsername() {
    val post = PostEntity(
      localKey = "u1::personalized::p1",
      id = "p1",
      accountId = "u1",
      feedMode = "personalized",
      authorId = "u_author",
      authorUsername = "DevAlice",
      authorDisplayName = "Alice",
      authorAvatarUrl = null,
      text = "Hello",
    )
    assertTrue(isPostOwner(post, currentUserId = "u_author", currentUsername = null))
    assertTrue(isPostOwner(post, currentUserId = "other", currentUsername = "devalice"))
    assertFalse(isPostOwner(post, currentUserId = "other", currentUsername = "bob"))
  }

  @Test
  fun conversationToEntityPrefersOtherParticipantOverSelf() {
    val convJson = """
      {
        "id": "conv_99",
        "participant": {
          "id": "u_me",
          "username": "me_dev",
          "displayName": "Me",
          "avatarUrl": "https://cdn.example.com/me.png"
        },
        "participants": [
          {
            "id": "u_me",
            "username": "me_dev",
            "displayName": "Me",
            "avatarUrl": "https://cdn.example.com/me.png"
          },
          {
            "id": "u_other",
            "username": "sarah_dev",
            "displayName": "Sarah",
            "avatarUrl": "https://cdn.example.com/sarah.png",
            "online": true
          }
        ]
      }
    """.trimIndent()
    val entity = conversationAdapter.fromJson(convJson)!!.toEntity(
      accountId = "u_me",
      selfUsername = "me_dev",
    )
    assertEquals("u_other", entity.peerId)
    assertEquals("sarah_dev", entity.peerUsername)
    assertEquals("Sarah", entity.peerDisplayName)
    assertEquals("https://cdn.example.com/sarah.png", entity.peerAvatarUrl)
    assertTrue(entity.peerOnline)
  }

  @Test
  fun chatMessageParsesReplyMetadataAndMediaAttachments() {
    val json = """
      {
        "id": "msg_reply_1",
        "conversationId": "conv_1",
        "senderId": "u_other",
        "text": "Looks solid!",
        "replyTo": {
          "id": "msg_orig",
          "senderName": "Ada",
          "text": "Shipped the PR"
        },
        "attachments": [
          {
            "id": "att_1",
            "url": "https://cdn.example.com/spec.pdf",
            "mimeType": "application/pdf",
            "fileName": "architecture.pdf",
            "sizeBytes": 409600,
            "mediaType": "document"
          }
        ],
        "createdAt": "2026-12-05T10:00:00Z"
      }
    """.trimIndent()
    val dto = chatMessageAdapter.fromJson(json)!!
    assertEquals("msg_orig", dto.replyToMessageId)
    assertEquals("Ada", dto.replyToSenderName)
    assertEquals("Shipped the PR", dto.replyToText)
    assertEquals(1, dto.attachments.size)
    assertEquals("architecture.pdf", dto.attachments.first().fileName)
    assertEquals("document", dto.attachments.first().mediaType)
  }

  @Test
  fun developerProfileExtractsNestedStackAndOnboardingTechnologies() {
    val json = """
      {
        "id": "u_stack",
        "username": "stacker",
        "displayName": "Stacker",
        "onboarding": {
          "answers": {
            "technologyIds": ["kotlin", "jetpack_compose"],
            "customTechnologies": ["Room"],
            "specializationIds": ["mobile"],
            "experienceLevel": "Senior"
          }
        }
      }
    """.trimIndent()
    val dto = profileAdapter.fromJson(json)!!
    assertTrue(dto.technologies.containsAll(listOf("kotlin", "jetpack_compose", "Room")))
    assertEquals(listOf("mobile"), dto.specializations)
    assertEquals("Senior", dto.experienceLevel)
  }

  @Test
  fun searchFilterNarrowsDevelopersProjectsCommunitiesAndPosts() {
    val response = SearchResponseDto(
      developers = listOf(DeveloperProfileDto(id = "d1", username = "ada", displayName = "Ada")),
      query = "ada",
    )
    val devsOnly = filterSearchResponseByType(response, "developer")
    assertEquals(1, devsOnly.developers.size)

    val projectsOnly = filterSearchResponseByType(response, "project")
    assertTrue(projectsOnly.developers.isEmpty())
    assertFalse(projectsOnly.hasAny)
  }

  @Test
  fun projectCategorySlugNormalizationMatchesBackendAndChipLabels() {
    assertEquals("mobile-apps", toApiProjectCategorySlug("mobile"))
    assertEquals("web-apps", toApiProjectCategorySlug("web"))
    assertEquals("ai-ml", toApiProjectCategorySlug("ai_ml"))
    assertEquals("cloud-devops", toApiProjectCategorySlug("backend"))
    assertEquals("open-source", toApiProjectCategorySlug("open_source"))

    assertTrue(matchesProjectCategory("mobile-apps", "Mobile Apps", "mobile"))
    assertTrue(matchesProjectCategory("web-development", null, "web"))
    assertTrue(matchesProjectCategory("cloud-devops", "Backend & Cloud", "backend"))
    assertFalse(matchesProjectCategory("ai-ml", "AI & ML", "mobile"))
  }

  @Test
  fun sharePostUrlsParseToPostDeepLink() {
    assertEquals(
      DeepLinkDestination.Post("post_xyz"),
      DeepLinkParser.fromIntent(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://devsphereio.netlify.app/posts/post_xyz"))),
    )
    assertEquals(
      DeepLinkDestination.Post("post_abc"),
      DeepLinkParser.fromIntent(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://devsphereio.netlify.app/p/post_abc"))),
    )
    assertEquals(
      DeepLinkDestination.Post("post_share"),
      DeepLinkParser.fromIntent(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://devsphereio.netlify.app/share/posts/post_share"))),
    )
    assertEquals(
      DeepLinkDestination.Post("post_scheme"),
      DeepLinkParser.fromIntent(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("devsphere://posts/post_scheme"))),
    )
    assertEquals(
      DeepLinkDestination.Profile("ada"),
      DeepLinkParser.fromIntent(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://devsphereio.netlify.app/@ada"))),
    )
  }

  @Test
  fun negativeCountsAreClampedToZeroEverywhere() {
    assertEquals("0", com.example.core.common.TimeUtils.formatCompactNumber(-1))
    assertEquals("0", com.example.core.common.TimeUtils.formatCompactNumber(-4200L))

    val profile = profileAdapter.fromJson(
      """
      {
        "id": "u_neg",
        "username": "neguser",
        "displayName": "Neg User",
        "counts": { "followers": -3, "following": -1, "projects": -2, "posts": -5 }
      }
      """.trimIndent(),
    )!!.toEntity()
    assertEquals(0, profile.followersCount)
    assertEquals(0, profile.followingCount)
    assertEquals(0, profile.projectsCount)
    assertEquals(0, profile.postsCount)

    val postAdapter = moshi.adapter(com.example.core.network.PostDto::class.java)
    val post = postAdapter.fromJson(
      """
      {
        "id": "p_neg",
        "text": "Test",
        "likeCount": -7,
        "commentCount": -2,
        "repostCount": -1,
        "reactions": [{ "emoji": "🔥", "count": -4, "reactedByMe": false }]
      }
      """.trimIndent(),
    )!!.toEntity("u_me", "personalized", 0)
    assertEquals(0, post.likeCount)
    assertEquals(0, post.commentCount)
    assertEquals(0, post.repostCount)
    assertEquals(0, com.example.core.database.JsonCodec.decodeReactions(post.reactionsJson).first().count)

    val conv = conversationAdapter.fromJson(
      """{ "id": "conv_neg", "unreadCount": -3 }""",
    )!!.toEntity("u_me")
    assertEquals(0, conv.unreadCount)
  }
}
