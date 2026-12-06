package com.example.core.common

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object TimeUtils {
  private val isoRegex = Regex(
    "^(\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2})(?:\\.(\\d+))?(Z|[+-]\\d{2}:?\\d{2})?$",
  )

  private val isoFormats = listOf(
    "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
    "yyyy-MM-dd'T'HH:mm:ssXXX",
    "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
    "yyyy-MM-dd'T'HH:mm:ss'Z'",
  )

  fun nowIsoUtc(): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
    fmt.timeZone = TimeZone.getTimeZone("UTC")
    return fmt.format(Date())
  }

  fun parseIsoMillis(iso: String?): Long {
    val trimmed = iso?.trim()?.takeIf { it.isNotBlank() } ?: return 0L
    if (trimmed.all { it.isDigit() }) {
      val num = trimmed.toLongOrNull() ?: return 0L
      return if (num > 1_000_000_000_000L) num else num * 1000L
    }

    val normalized = isoRegex.matchEntire(trimmed)?.let { match ->
      val base = match.groupValues[1]
      val fracRaw = match.groupValues[2]
      val tzRaw = match.groupValues[3]
      val millisPart = if (fracRaw.isNotEmpty()) {
        "." + fracRaw.take(3).padEnd(3, '0')
      } else {
        ""
      }
      val tzPart = when {
        tzRaw.isEmpty() || tzRaw == "Z" -> "Z"
        tzRaw.length == 5 && (tzRaw[0] == '+' || tzRaw[0] == '-') ->
          "${tzRaw.substring(0, 3)}:${tzRaw.substring(3, 5)}"
        else -> tzRaw
      }
      "$base$millisPart$tzPart"
    } ?: trimmed

    for (pattern in isoFormats) {
      try {
        val fmt = SimpleDateFormat(pattern, Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        val date = fmt.parse(normalized)
        if (date != null) return date.time
      } catch (_: Exception) {
      }
    }
    return 0L
  }

  fun relativeShort(iso: String?): String = formatRelativeTime(iso)

  fun formatRelativeTime(iso: String?): String {
    val millis = parseIsoMillis(iso)
    if (millis <= 0L) return "just now"
    val diffSeconds = ((System.currentTimeMillis() - millis) / 1000L).coerceAtLeast(0L)
    return when {
      diffSeconds < 60 -> "just now"
      diffSeconds < 3600 -> "${diffSeconds / 60}m"
      diffSeconds < 86400 -> "${diffSeconds / 3600}h"
      diffSeconds < 604800 -> "${diffSeconds / 86400}d"
      else -> {
        val fmt = SimpleDateFormat("MMM d", Locale.getDefault())
        fmt.format(Date(millis))
      }
    }
  }

  fun formatNotificationGroup(iso: String?): String {
    val millis = parseIsoMillis(iso)
    if (millis <= 0L) return "Earlier"
    val diffHours = (System.currentTimeMillis() - millis) / 3_600_000L
    return when {
      diffHours < 24L -> "Today"
      diffHours < 168L -> "Earlier"
      else -> "Older"
    }
  }

  fun formatZmwMinor(amountMinor: Long): String {
    val kwacha = amountMinor / 100.0
    val nf = NumberFormat.getNumberInstance(Locale.getDefault()).apply {
      minimumFractionDigits = if (amountMinor % 100L == 0L) 0 else 2
      maximumFractionDigits = 2
    }
    return "K${nf.format(kwacha)}"
  }

  fun formatCompactNumber(value: Long): String {
    val safe = value.coerceAtLeast(0L)
    return when {
      safe >= 1_000_000L -> {
        val div = safe / 100_000L
        if (div % 10L == 0L) "${div / 10L}M" else "${div / 10.0}M"
      }
      safe >= 1_000L -> {
        val div = safe / 100L
        if (div % 10L == 0L) "${div / 10L}k" else "${div / 10.0}k"
      }
      else -> safe.toString()
    }
  }

  fun formatCompactNumber(value: Int): String = formatCompactNumber(value.toLong())

  fun formatMentions(text: String?): String {
    if (text.isNullOrBlank()) return text.orEmpty()
    val regex = Regex("(?i)@(lghp|luizgenz|techgu)\\b")
    return regex.replace(text) { "LuizGenz – Founder of Tech Generative Universe" }
  }
}
