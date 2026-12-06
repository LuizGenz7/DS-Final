package com.example

import android.content.Intent
import com.example.core.common.TimeUtils
import com.example.core.database.toEntity
import com.example.core.network.ApiSuccessEnvelope
import com.example.core.network.ChatMessageDto
import com.example.core.network.ConversationDto
import com.example.core.network.ConversationListDto
import com.example.core.network.DevSphereJson
import com.example.core.network.MessageRequestListDto
import com.example.core.network.MessagesListDto
import com.example.core.network.MessagingApiTraceEntry
import com.example.core.network.MessagingApiTraceStore
import com.example.notifications.DeepLinkDestination
import com.example.notifications.DeepLinkParser
import com.squareup.moshi.Types
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MessagingParsingAndDeepLinkTest {

  private val moshi = DevSphereJson.newMoshi()
  private val messageAdapter = moshi.adapter(ChatMessageDto::class.java)
  private val messagesListAdapter = moshi.adapter(MessagesListDto::class.java)
  private val messagesEnvelopeAdapter = moshi.adapter<ApiSuccessEnvelope<MessagesListDto>>(
    Types.newParameterizedType(ApiSuccessEnvelope::class.java, MessagesListDto::class.java),
  )
  private val conversationAdapter = moshi.adapter(ConversationDto::class.java)
  private val conversationListAdapter = moshi.adapter(ConversationListDto::class.java)
  private val messageRequestListAdapter = moshi.adapter(MessageRequestListDto::class.java)

  @Test
  fun parsesResilientChatMessageVariantsAndNulls() {
    val wrappedJson = """
      {
        "message": {
          "message_id": "msg_1",
          "conversation_id": "conv_1",
          "sender": {
            "uid": "uid_sender",
            "username": "ada",
            "displayName": "Ada Lovelace"
          },
          "content": "Hey there!",
          "attachments": null,
          "imageUrls": ["https://cdn.example.com/chat.png"],
          "clientMessageId": "   ",
          "deliveryStatus": null,
          "readByRecipient": null,
          "readAt": "2026-12-04T12:00:00.000Z",
          "reactions": null,
          "reactionCounts": { "❤️": 2, "🚀": 0 },
          "createdAt": { "_seconds": 1764850000, "_nanoseconds": 500000000 }
        }
      }
    """.trimIndent()

    val dto = messageAdapter.fromJson(wrappedJson)
    assertNotNull(dto)
    assertEquals("msg_1", dto!!.id)
    assertEquals("conv_1", dto.conversationId)
    assertEquals("uid_sender", dto.senderId)
    assertEquals("Ada Lovelace", dto.senderName)
    assertEquals("ada", dto.senderUsername)
    assertEquals("Hey there!", dto.text)
    assertNull(dto.clientMessageId)
    assertEquals("sent", dto.deliveryStatus)
    assertTrue(dto.readByRecipient)
    assertEquals(1, dto.attachments.size)
    assertEquals("https://cdn.example.com/chat.png", dto.attachments.first().url)
    assertEquals(1, dto.reactions.size)
    assertEquals("❤️", dto.reactions.first().emoji)
    assertEquals(2, dto.reactions.first().count)
    assertTrue(dto.createdAt.endsWith("Z"))
  }

  @Test
  fun parsesMessagesListWithAlternateKeysNullItemsAndRawArray() {
    val altKeyJson = """
      {
        "messages": [
          {
            "id": "m1",
            "authorId": "u1",
            "body": "First",
            "attachments": null,
            "reactions": null,
            "createdAt": "2026-12-04T10:00:00Z"
          },
          {
            "id": "m2",
            "userId": "u2",
            "message": "Second",
            "readByUserIds": ["u1", "u2"],
            "createdAt": 1764850000000
          }
        ],
        "next_cursor": "cur_2"
      }
    """.trimIndent()

    val listDto = messagesListAdapter.fromJson(altKeyJson)!!
    assertEquals(2, listDto.items.size)
    assertEquals("cur_2", listDto.nextCursor)
    assertEquals("First", listDto.items[0].text)
    assertEquals("Second", listDto.items[1].text)
    assertTrue(listDto.items[1].readByRecipient)

    val nullItems = messagesListAdapter.fromJson("""{"items": null}""")!!
    assertTrue(nullItems.items.isEmpty())

    val rawArray = messagesListAdapter.fromJson("""[{"id":"m3","senderId":"u1","text":"Array msg","createdAt":"2026-12-04T10:05:00Z"}]""")!!
    assertEquals(1, rawArray.items.size)
    assertEquals("Array msg", rawArray.items.first().text)
  }

  @Test
  fun parsesConversationsAndMessageRequestsWithNestedLastMessage() {
    val convsJson = """
      {
        "conversations": [
          {
            "conversationId": "conv_9",
            "status": null,
            "peer": {
              "uid": "u_peer",
              "handle": "dev_peer",
              "name": "Dev Peer",
              "photoURL": "https://cdn.example.com/peer.png",
              "isOnline": true
            },
            "lastMessage": {
              "text": "Latest ping",
              "createdAt": "2026-12-04T13:00:00Z"
            },
            "unread_count": 3
          }
        ]
      }
    """.trimIndent()

    val convList = conversationListAdapter.fromJson(convsJson)!!
    assertEquals(1, convList.items.size)
    val entity = convList.items.first().toEntity("u_me")
    assertEquals("conv_9", entity.id)
    assertEquals("active", entity.status)
    assertEquals("u_peer", entity.peerId)
    assertEquals("Dev Peer", entity.peerDisplayName)
    assertTrue(entity.peerOnline)
    assertEquals("Latest ping", entity.lastMessageText)
    assertEquals("2026-12-04T13:00:00Z", entity.lastMessageAt)
    assertEquals(3, entity.unreadCount)

    val reqsJson = """
      {
        "requests": [
          {
            "requestId": "req_1",
            "conversationId": "conv_req_1",
            "from": {
              "uid": "u_stranger",
              "handle": "stranger",
              "name": "New Dev"
            },
            "preview_text": "Want to collaborate?",
            "status": null,
            "createdAt": "2026-12-04T14:00:00Z"
          }
        ]
      }
    """.trimIndent()
    val reqList = messageRequestListAdapter.fromJson(reqsJson)!!
    assertEquals(1, reqList.items.size)
    val reqEntity = reqList.items.first().toEntity("u_me")
    assertEquals("req_1", reqEntity.id)
    assertEquals("conv_req_1", reqEntity.conversationId)
    assertEquals("New Dev", reqEntity.senderDisplayName)
    assertEquals("Want to collaborate?", reqEntity.previewText)
  }

  @Test
  fun entityMapperPreventsBlankClientMessageIdCollisionsAndAppliesFallbackConversationId() {
    val msg1 = messageAdapter.fromJson("""{"id":"m1","senderId":"u2","text":"Hi","clientMessageId":""}""")!!
      .toEntity(accountId = "u_me", fallbackConversationId = "conv_42")
    val msg2 = messageAdapter.fromJson("""{"id":"m2","senderId":"u2","text":"How are you?","clientMessageId":""}""")!!
      .toEntity(accountId = "u_me", fallbackConversationId = "conv_42")

    assertEquals("conv_42", msg1.conversationId)
    assertEquals("conv_42", msg2.conversationId)
    assertNotEquals(msg1.localId, msg2.localId)
    assertNull(msg1.clientMessageId)
    assertFalse(msg1.localId.endsWith("::"))
  }

  @Test
  fun deepLinkParserHandlesRawFcmExtrasConversationIdAndRouteHints() {
    val rawFcmMessageIntent = Intent().apply {
      putExtra("type", "message")
      putExtra("targetType", "message")
      putExtra("targetId", "msg_888")
      putExtra("conversationId", "conv_123")
    }
    assertEquals(
      DeepLinkDestination.Conversation("conv_123"),
      DeepLinkParser.fromIntent(rawFcmMessageIntent),
    )

    val customExtrasIntent = Intent().apply {
      putExtra(DeepLinkParser.EXTRA_TARGET_TYPE, "conversation")
      putExtra(DeepLinkParser.EXTRA_TARGET_ID, "conv_456")
      putExtra(DeepLinkParser.EXTRA_NOTIFICATION_TYPE, "message")
    }
    assertEquals(
      DeepLinkDestination.Conversation("conv_456"),
      DeepLinkParser.fromIntent(customExtrasIntent),
    )

    val routeHintIntent = Intent().apply {
      putExtra("routeHint", "/conversations/conv_789")
    }
    assertEquals(
      DeepLinkDestination.Conversation("conv_789"),
      DeepLinkParser.fromIntent(routeHintIntent),
    )

    assertEquals(
      DeepLinkDestination.Conversation("conv_fallback"),
      DeepLinkParser.fromTarget(targetType = "", targetId = "conv_fallback", notificationType = "message"),
    )

    assertEquals(
      DeepLinkDestination.FollowRequests,
      DeepLinkParser.fromTarget(targetType = null, targetId = "alice", notificationType = "follow_request"),
    )

    val singleConv = conversationAdapter.fromJson("""{"id":"c1","participant":null,"participants":null,"unreadCount":null}""")
    assertNotNull(singleConv)
    assertEquals(0, singleConv!!.unreadCount)
  }

  @Test
  fun timeUtilsNormalizesMicrosecondsAndTimezoneOffsets() {
    val tMicro = TimeUtils.parseIsoMillis("2026-12-04T12:00:00.123456Z")
    val tMilli = TimeUtils.parseIsoMillis("2026-12-04T12:00:00.123Z")
    val tLater = TimeUtils.parseIsoMillis("2026-12-04T12:00:01.000Z")
    assertTrue(tMicro > 0L)
    assertEquals(tMilli, tMicro)
    assertTrue(tMicro < tLater)

    val tOffsetColon = TimeUtils.parseIsoMillis("2026-12-04T14:00:00.123456+02:00")
    val tOffsetCompact = TimeUtils.parseIsoMillis("2026-12-04T14:00:00.123+0200")
    assertEquals(tMilli, tOffsetColon)
    assertEquals(tMilli, tOffsetCompact)
  }

  @Test
  fun parsesPaginationEnvelopeParticipantProfilesAndNonEnvelopeMessageData() {
    val envelopeJson = """
      {
        "success": true,
        "data": {
          "items": [
            {
              "id": "m_10",
              "conversationId": "c_10",
              "senderId": "u_alice",
              "text": "Keep outer id and text",
              "data": { "preview": "ignored subpayload" },
              "createdAt": "2026-12-04T15:00:00.123456Z"
            }
          ],
          "hasMore": null
        },
        "meta": {
          "pagination": {
            "nextCursor": "cursor_page_2",
            "hasMore": true,
            "limit": null
          }
        }
      }
    """.trimIndent()
    val env = messagesEnvelopeAdapter.fromJson(envelopeJson)!!
    assertEquals("cursor_page_2", env.meta?.pagination?.nextCursor)
    assertEquals(true, env.meta?.pagination?.hasMore)
    val data = env.data!!
    assertEquals("m_10", data.items.first().id)
    assertEquals("Keep outer id and text", data.items.first().text)

    val convJson = """
      {
        "id": "conv_map",
        "participantIds": ["u_me", "u_bob"],
        "participantProfiles": {
          "u_me": { "id": "u_me", "username": "me", "displayName": "Me" },
          "u_bob": { "id": "u_bob", "username": "bob_dev", "displayName": "Bob Builder" }
        }
      }
    """.trimIndent()
    val convEntity = conversationAdapter.fromJson(convJson)!!.toEntity("u_me")
    assertEquals("u_bob", convEntity.peerId)
    assertEquals("bob_dev", convEntity.peerUsername)
    assertEquals("Bob Builder", convEntity.peerDisplayName)
  }

  @Test
  fun forceConversationIdOverridesMismatchAndNormalizesRequestPendingAndUnknownListKeys() {
    val mismatchedMsg = messageAdapter.fromJson(
      """{"id":"m_peer","conversationId":"wrong_conv_id","senderId":"u_lewis","text":"Hello from Lewis","createdAt":"2026-12-04T16:00:00Z"}""",
    )!!.toEntity(
      accountId = "u_me",
      fallbackConversationId = "conv_expected",
      forceConversationId = true,
    )
    assertEquals("conv_expected", mismatchedMsg.conversationId)
    assertEquals("u_lewis", mismatchedMsg.senderId)
    assertEquals("Hello from Lewis", mismatchedMsg.text)

    val pendingConv = conversationAdapter.fromJson(
      """{"conversationId":"conv_req","status":"request-pending","participantIds":["u_me","u_lewis"]}""",
    )!!.toEntity("u_me")
    assertEquals("request_pending", pendingConv.status)

    val unknownListJson = """
      {
        "history": [
          {"id": "m_hist_1", "senderId": "u_lewis", "text": "From history key", "createdAt": "2026-12-04T16:01:00Z"}
        ]
      }
    """.trimIndent()
    val parsedUnknown = messagesListAdapter.fromJson(unknownListJson)!!
    assertEquals(1, parsedUnknown.items.size)
    assertEquals("m_hist_1", parsedUnknown.items.first().id)
    assertEquals("From history key", parsedUnknown.items.first().text)
  }

  @Test
  fun messagingApiTraceStoreRecordsNewestFirstAndCapsAt20() {
    val store = MessagingApiTraceStore()
    repeat(25) { index ->
      store.record(
        MessagingApiTraceEntry(
          timestampIso = "2026-12-04T12:00:%02dZ".format(index),
          method = "GET",
          url = "https://devsphereio.netlify.app/api/v1/conversations/c1/messages?step=$index",
          httpStatus = 200,
          responseBody = """{"step":$index}""",
        ),
      )
    }

    val recorded = store.entries.value
    assertEquals(20, recorded.size)
    assertTrue(recorded.first().url.endsWith("step=24"))
    assertTrue(recorded.last().url.endsWith("step=5"))
  }
}
