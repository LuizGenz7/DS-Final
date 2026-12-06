package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.core.database.AssistantConversationEntity
import com.example.core.designsystem.ContentSegment
import com.example.core.designsystem.parseMarkdownSegments
import com.example.core.network.AiUsageDto
import com.example.feature.assistant.AssistantAttachmentHelper
import com.example.feature.assistant.AssistantComposer
import com.example.feature.assistant.AssistantErrorKind
import com.example.feature.assistant.AssistantMode
import com.example.feature.assistant.AssistantPromptFormatter
import com.example.feature.assistant.DevSphereAiHero
import com.example.feature.assistant.DevSphereStarterTemplates
import com.example.feature.assistant.StarterTemplatesSection
import com.example.feature.assistant.TemplateCategory
import com.example.feature.assistant.classifyAssistantError
import com.example.feature.assistant.groupAndFilterConversations
import com.example.feature.assistant.rememberDevSphereAiPalette
import com.example.ui.theme.DevSphereTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DevSphereAiRedesignTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun starterTemplatesIncludeAll12TemplatesAcross5Categories() {
    assertEquals(12, DevSphereStarterTemplates.size)
    val categories = DevSphereStarterTemplates.map { it.category }.toSet()
    assertTrue(
      categories.containsAll(
        listOf(
          TemplateCategory.BUILD,
          TemplateCategory.DEBUG,
          TemplateCategory.REVIEW,
          TemplateCategory.ARCHITECTURE,
          TemplateCategory.LEARN,
        ),
      ),
    )
    DevSphereStarterTemplates.forEach { tpl ->
      assertTrue("Title blank for ${tpl.id}", tpl.title.isNotBlank())
      assertTrue("Prompt blank for ${tpl.id}", tpl.prompt.isNotBlank())
    }
  }

  @Test
  fun assistantModesMapAllSevenApiValuesAndRoundTripPrompts() {
    assertEquals(7, AssistantMode.entries.size)
    val expected = mapOf(
      AssistantMode.ASK to "chat",
      AssistantMode.CODE to "code",
      AssistantMode.DEBUG to "debug",
      AssistantMode.REVIEW to "review",
      AssistantMode.ARCHITECTURE to "architecture",
      AssistantMode.LEARN to "learn",
      AssistantMode.EXPLAIN to "explain",
    )
    expected.forEach { (mode, apiValue) ->
      assertEquals(apiValue, mode.apiValue)
      assertEquals(mode, AssistantMode.fromApiValue(apiValue))
    }

    val formatted = AssistantPromptFormatter.formatOutgoingPrompt(
      prompt = "Fix my coroutine cancellation bug",
      mode = AssistantMode.DEBUG,
      templateCategory = "debug",
    )
    val parsed = AssistantPromptFormatter.parseStoredPrompt(formatted)
    assertEquals("Fix my coroutine cancellation bug", parsed.cleanText)
    assertEquals(AssistantMode.DEBUG, parsed.mode)
    assertEquals("debug", parsed.templateCategory)
  }

  @Test
  fun parseMarkdownSegmentsDetectsMultiFilePathsIndentationAndStreamingFence() {
    val markdown = """
      Here are two updated files:

      File: app/Main.kt
      ```kotlin
      fun main() {
          println("hello")
      }
      ```

      ```ts:src/api/client.ts
      export const ping = () => true;
      ```

      ```py
      def pending_stream():
          return 42
    """.trimIndent()

    val segments = parseMarkdownSegments(markdown)
    val codeBlocks = segments.filterIsInstance<ContentSegment.Code>()
    assertEquals(3, codeBlocks.size)

    assertEquals("kotlin", codeBlocks[0].language)
    assertEquals("app/Main.kt", codeBlocks[0].filePath)
    assertTrue(codeBlocks[0].code.contains("    println(\"hello\")"))

    assertEquals("ts", codeBlocks[1].language)
    assertEquals("src/api/client.ts", codeBlocks[1].filePath)

    assertEquals("py", codeBlocks[2].language)
    assertTrue(codeBlocks[2].code.contains("def pending_stream():"))
  }

  @Test
  fun attachmentValidationAcceptsSupportedCodeAndRejectsBinaryOrOversized() {
    assertNull(AssistantAttachmentHelper.validateExtensionAndSize("ViewModel.kt", 2048L))
    assertNull(AssistantAttachmentHelper.validateExtensionAndSize("schema.sql", 1024L))
    assertNull(AssistantAttachmentHelper.validateExtensionAndSize("App.tsx", 65_536L))

    val binaryErr = AssistantAttachmentHelper.validateExtensionAndSize("photo.png", 1024L)
    assertNotNull(binaryErr)
    assertTrue(binaryErr!!.contains("Unsupported file type"))

    val sizeErr = AssistantAttachmentHelper.validateExtensionAndSize("HugeFile.kt", 70_000L)
    assertNotNull(sizeErr)
    assertTrue(sizeErr!!.contains("64 KB"))
  }

  @Test
  fun errorClassifierSanitizesProviderErrorsAndHandlesQuotaNetworkAndEmpty() {
    val quota = classifyAssistantError(code = "RATE_LIMITED", httpStatus = 429, rawMessage = "Daily limit reached")
    assertEquals(AssistantErrorKind.QUOTA_REACHED, quota.kind)

    val provider = classifyAssistantError(
      code = "AI_ERROR",
      httpStatus = 502,
      rawMessage = "Gemini generativelanguage API key quota exceeded internal upstream",
    )
    assertEquals(AssistantErrorKind.PROVIDER_UNAVAILABLE, provider.kind)
    assertTrue(!provider.userMessage.contains("generativelanguage", ignoreCase = true))
    assertTrue(!provider.userMessage.contains("API key", ignoreCase = true))

    val empty = classifyAssistantError(code = "EMPTY_RESPONSE", httpStatus = 200, rawMessage = "")
    assertEquals(AssistantErrorKind.EMPTY_RESPONSE, empty.kind)

    val offline = classifyAssistantError(code = "NETWORK_UNAVAILABLE", httpStatus = null, rawMessage = "offline")
    assertEquals(AssistantErrorKind.NETWORK_OFFLINE, offline.kind)
  }

  @Test
  fun conversationGroupingBucketsByDateAndFiltersByQuery() {
    val now = 1_765_000_000_000L // fixed epoch reference
    fun isoAt(millis: Long): String {
      val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
      fmt.timeZone = TimeZone.getTimeZone("UTC")
      return fmt.format(Date(millis))
    }

    val conversations = listOf(
      AssistantConversationEntity(
        localKey = "u::1",
        id = "c_today",
        accountId = "u",
        title = "Compose Navigation Fix",
        lastMessagePreview = "Use NavHost backstack",
        updatedAt = isoAt(now - 30 * 60_000L),
      ),
      AssistantConversationEntity(
        localKey = "u::2",
        id = "c_yesterday",
        accountId = "u",
        title = "Room Migration Plan",
        lastMessagePreview = "Add fallback migration",
        updatedAt = isoAt(now - 26 * 3_600_000L),
      ),
      AssistantConversationEntity(
        localKey = "u::3",
        id = "c_old",
        accountId = "u",
        title = "SQLite Indexing",
        lastMessagePreview = "Create composite index",
        updatedAt = isoAt(now - 20 * 86_400_000L),
      ),
    )

    val allGroups = groupAndFilterConversations(conversations, "", nowMillis = now)
    assertEquals(listOf("Today", "Yesterday", "Older"), allGroups.map { it.label })

    val filtered = groupAndFilterConversations(conversations, "migration", nowMillis = now)
    assertEquals(1, filtered.size)
    assertEquals("c_yesterday", filtered.first().items.first().id)
  }

  @Test
  fun tappingStarterTemplatePopulatesComposerWithoutAutoSending() {
    var composerText by mutableStateOf("")
    var selectedMode by mutableStateOf(AssistantMode.ASK)
    var sendCallCount = 0

    composeTestRule.setContent {
      DevSphereTheme(darkTheme = true) {
        val palette = rememberDevSphereAiPalette()
        androidx.compose.foundation.layout.Column {
          DevSphereAiHero(
            palette = palette,
            usage = AiUsageDto(dailyLimit = 20, usedRequests = 8, remaining = 12),
          )
          StarterTemplatesSection(
            palette = palette,
            selectedCategory = TemplateCategory.ALL,
            showAllTemplates = false,
            serverSuggestions = emptyList(),
            onSelectCategory = {},
            onToggleShowAll = {},
            onSelectTemplate = { tpl ->
              composerText = tpl.prompt
              selectedMode = tpl.recommendedMode
            },
            onSelectServerSuggestion = {},
          )
          AssistantComposer(
            palette = palette,
            value = composerText,
            selectedMode = selectedMode,
            attachedFile = null,
            attachmentError = null,
            isOnline = true,
            isStreaming = false,
            onValueChange = { composerText = it },
            onOpenModeSelector = {},
            onPickAttachment = {},
            onClearAttachment = {},
            onDismissAttachmentError = {},
            onSend = { sendCallCount++ },
            onStopStreaming = {},
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("What are we building today?").assertIsDisplayed()
    composeTestRule.onNodeWithText("12/20 daily prompts remaining").assertIsDisplayed()

    composeTestRule.onNodeWithTag("starter_template_debug_error").performClick()
    composeTestRule.waitForIdle()

    assertTrue(composerText.contains("Help me debug this error"))
    assertEquals(AssistantMode.DEBUG, selectedMode)
    assertEquals(0, sendCallCount)
  }
}
