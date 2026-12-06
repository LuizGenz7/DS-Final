package com.example

import com.example.core.database.ProfileEntity
import com.example.core.database.toEntity
import com.example.core.database.withAuthorFallback
import com.example.core.network.CommentDto
import com.example.core.network.DevSphereJson
import com.example.core.network.DeveloperProfileDto
import com.example.core.network.PostDto
import com.example.core.network.SupportConfigDto
import com.example.core.network.SupportContributionDto
import com.example.core.network.SupportCreateRequestDto
import com.example.core.security.AuthSessionMetadata
import com.example.feature.support.SupportViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PostAuthorParsingTest {

  private val moshi = DevSphereJson.newMoshi()
  private val postAdapter = moshi.adapter(PostDto::class.java)
  private val commentAdapter = moshi.adapter(CommentDto::class.java)
  private val profileAdapter = moshi.adapter(DeveloperProfileDto::class.java)
  private val supportRequestAdapter = moshi.adapter(SupportCreateRequestDto::class.java)
  private val supportConfigAdapter = moshi.adapter(SupportConfigDto::class.java)
  private val supportContributionAdapter = moshi.adapter(SupportContributionDto::class.java)

  @Test
  fun parsesCanonicalNestedAuthor() {
    val json = """
      {
        "id": "post_1",
        "author": {
          "id": "uid_1",
          "username": "luizgenz",
          "displayName": "LuizGenz",
          "avatarUrl": "https://cdn.example.com/a.jpg",
          "verified": true
        },
        "text": "Hello DevSphere",
        "createdAt": "2026-12-04T10:00:00Z"
      }
    """.trimIndent()

    val post = postAdapter.fromJson(json)
    assertNotNull(post)
    assertEquals("uid_1", post!!.author.id)
    assertEquals("luizgenz", post.author.username)
    assertEquals("LuizGenz", post.author.displayName)
    assertEquals("https://cdn.example.com/a.jpg", post.author.avatarUrl)
    assertTrue(post.author.verified)
  }

  @Test
  fun parsesFlatAuthorFieldsAndNullAuthor() {
    val json = """
      {
        "id": "post_2",
        "author": null,
        "authorId": "uid_2",
        "authorUsername": "techu",
        "authorName": "Tech Universe",
        "authorAvatarUrl": "https://cdn.example.com/b.png",
        "authorVerified": true,
        "text": "@techu wow @pro",
        "images": null,
        "imageUrls": ["https://cdn.example.com/p1.png"],
        "createdAt": "2026-12-04T11:00:00Z"
      }
    """.trimIndent()

    val post = postAdapter.fromJson(json)
    assertNotNull(post)
    assertEquals("uid_2", post!!.author.id)
    assertEquals("techu", post.author.username)
    assertEquals("Tech Universe", post.author.displayName)
    assertEquals("https://cdn.example.com/b.png", post.author.avatarUrl)
    assertTrue(post.author.verified)
    assertEquals(1, post.images.size)
    assertEquals("https://cdn.example.com/p1.png", post.images.first().url)
  }

  @Test
  fun parsesUserObjectWithAlternateKeys() {
    val json = """
      {
        "postId": "post_3",
        "user": {
          "uid": "uid_3",
          "handle": "ada_dev",
          "name": "Ada Lovelace",
          "photoURL": "https://cdn.example.com/ada.png",
          "isVerified": true
        },
        "content": "Kotlin Multiplatform update",
        "createdAt": "2026-12-04T12:00:00Z"
      }
    """.trimIndent()

    val post = postAdapter.fromJson(json)
    assertNotNull(post)
    assertEquals("post_3", post!!.id)
    assertEquals("Kotlin Multiplatform update", post.text)
    assertEquals("uid_3", post.author.id)
    assertEquals("ada_dev", post.author.username)
    assertEquals("Ada Lovelace", post.author.displayName)
    assertEquals("https://cdn.example.com/ada.png", post.author.avatarUrl)
    assertTrue(post.author.verified)
  }

  @Test
  fun parsesCommentWithFlatAndCreatorAliases() {
    val json = """
      {
        "id": "cmt_1",
        "postId": "post_1",
        "creator": {
          "userId": "uid_4",
          "userName": "grace_h",
          "fullName": "Grace Hopper",
          "avatar": "https://cdn.example.com/grace.png"
        },
        "text": "Great architecture!",
        "createdAt": "2026-12-04T12:05:00Z"
      }
    """.trimIndent()

    val comment = commentAdapter.fromJson(json)
    assertNotNull(comment)
    assertEquals("uid_4", comment!!.author.id)
    assertEquals("grace_h", comment.author.username)
    assertEquals("Grace Hopper", comment.author.displayName)
    assertEquals("https://cdn.example.com/grace.png", comment.author.avatarUrl)
  }

  @Test
  fun hydratesMissingPostAuthorFromSessionAndCachedProfiles() {
    val meta = AuthSessionMetadata(
      accountId = "uid_me",
      username = "luizgenz",
      displayName = "Luiz Genz",
      email = "luiz@example.com",
      avatarUrl = "https://cdn.example.com/me.png",
      emailVerified = true,
      onboardingRequired = false,
    )
    val cachedProfile = ProfileEntity(
      id = "uid_other",
      username = "dev_friend",
      displayName = "Dev Friend",
      avatarUrl = "https://cdn.example.com/friend.png",
      coverUrl = null,
      bio = null,
      publicLocation = null,
      specializationsJson = "[]",
      technologiesJson = "[]",
      interestsJson = "[]",
      experienceLevel = null,
      supporterBadge = false,
      verified = true,
      roleBadge = null,
      linksJson = null,
      followersCount = 1,
      followingCount = 1,
      projectsCount = 0,
      postsCount = 1,
      privateAccount = false,
      privacyJson = null,
      unavailable = false,
    )

    val selfPost = postAdapter.fromJson("""{"id":"p1","authorId":"uid_me","text":"hi","createdAt":"2026-12-04T12:00:00Z"}""")!!
      .toEntity("uid_me", "personalized", 0)
      .withAuthorFallback(meta = meta, cachedProfiles = emptyMap())

    assertEquals("luizgenz", selfPost.authorUsername)
    assertEquals("Luiz Genz", selfPost.authorDisplayName)
    assertEquals("https://cdn.example.com/me.png", selfPost.authorAvatarUrl)

    val otherPost = postAdapter.fromJson("""{"id":"p2","authorId":"uid_other","text":"yo","createdAt":"2026-12-04T12:00:00Z"}""")!!
      .toEntity("uid_me", "personalized", 1)
      .withAuthorFallback(meta = meta, cachedProfiles = mapOf("uid_other" to cachedProfile))

    assertEquals("dev_friend", otherPost.authorUsername)
    assertEquals("Dev Friend", otherPost.authorDisplayName)
    assertEquals("https://cdn.example.com/friend.png", otherPost.authorAvatarUrl)
    assertTrue(otherPost.authorVerified)
  }

  @Test
  fun parsesWrappedAndFlatDeveloperProfileCountsAndStack() {
    val wrappedJson = """
      {
        "profile": {
          "uid": "uid_pro",
          "handle": "pro",
          "name": "Pro Builder",
          "photoURL": "https://cdn.example.com/pro.png",
          "about": "Building DevSphere Android",
          "city": "Lusaka, ZM",
          "experience_level": "Senior",
          "role": "Founder",
          "isVerified": true,
          "isSupporter": true,
          "followersCount": 14,
          "followingCount": 8,
          "projectsCount": 3,
          "postsCount": 2,
          "specializations": [
            { "id": "mobile", "name": "Mobile Systems" }
          ],
          "technologies": [
            "Kotlin",
            { "id": "compose", "label": "Jetpack Compose" }
          ],
          "interests": null
        }
      }
    """.trimIndent()

    val prof = profileAdapter.fromJson(wrappedJson)
    assertNotNull(prof)
    assertEquals("uid_pro", prof!!.id)
    assertEquals("pro", prof.username)
    assertEquals("Pro Builder", prof.displayName)
    assertEquals("https://cdn.example.com/pro.png", prof.avatarUrl)
    assertEquals("Building DevSphere Android", prof.bio)
    assertEquals("Lusaka, ZM", prof.location)
    assertEquals("Senior", prof.experienceLevel)
    assertEquals("Founder", prof.roleBadge)
    assertTrue(prof.verified)
    assertTrue(prof.supporterBadge)
    assertEquals(14, prof.counts.followers)
    assertEquals(8, prof.counts.following)
    assertEquals(3, prof.counts.projects)
    assertEquals(2, prof.counts.posts)
    assertEquals(listOf("Mobile Systems"), prof.specializations)
    assertEquals(listOf("Kotlin", "Jetpack Compose"), prof.technologies)
    assertEquals(emptyList<String>(), prof.interests)

    val statsJson = """
      {
        "id": "uid_stats",
        "username": "stats_user",
        "displayName": "Stats User",
        "_count": {
          "followers": 21,
          "following": 5,
          "projectsCount": 4,
          "postsCount": 9
        }
      }
    """.trimIndent()
    val statsProf = profileAdapter.fromJson(statsJson)!!
    assertEquals(21, statsProf.counts.followers)
    assertEquals(5, statsProf.counts.following)
    assertEquals(4, statsProf.counts.projects)
    assertEquals(9, statsProf.counts.posts)
  }

  @Test
  fun normalizesMobileMoneyNumbersAndSerializesSupportDtos() {
    assertEquals("260977123456", SupportViewModel.normalizeMobileNumber("0977123456"))
    assertEquals("260761234567", SupportViewModel.normalizeMobileNumber("761234567"))
    assertEquals("260966554433", SupportViewModel.normalizeMobileNumber("+260966554433"))
    assertEquals("260955112233", SupportViewModel.normalizeMobileNumber("260 955 112 233"))
    assertNull(SupportViewModel.normalizeMobileNumber("12345"))

    val req = SupportCreateRequestDto(
      amountMinor = 5000L,
      currency = "ZMW",
      phoneNumber = "260977123456",
      anonymous = false,
      displaySupporterBadge = true,
    )
    val reqJson = supportRequestAdapter.toJson(req)
    assertTrue(reqJson.contains("\"phoneNumber\":\"260977123456\""))
    assertTrue(reqJson.contains("\"amountMinor\":5000"))

    val cfg = supportConfigAdapter.fromJson(
      """{"enabled":true,"currency":"ZMW","recipientPhoneNumber":"+260970000111","supportedNetworks":["MTN","Airtel"]}""",
    )!!
    assertEquals("+260970000111", cfg.recipientPhoneNumber)
    assertEquals(listOf("MTN", "Airtel"), cfg.supportedNetworks)

    val contrib = supportContributionAdapter.fromJson(
      """
      {
        "id": "c_1",
        "status": "pending",
        "amountMinor": 5000,
        "phoneNumber": "260977123456",
        "recipientPhoneNumber": "+260970000111",
        "paymentInstructions": {
          "provider": "lipila",
          "phonePrompt": "Approve K50.00 prompt on 260977123456",
          "recipientPhoneNumber": "+260970000111",
          "payerPhoneNumber": "260977123456"
        }
      }
      """.trimIndent(),
    )!!
    val entity = contrib.toEntity("uid_1")
    assertEquals("260977123456", entity.payerPhoneNumber)
    assertEquals("+260970000111", entity.recipientPhoneNumber)
    assertEquals("Approve K50.00 prompt on 260977123456", entity.phonePrompt)
  }
}
