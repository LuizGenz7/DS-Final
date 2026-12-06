package com.example.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.core.network.MediaAttachmentDto
import com.example.ui.theme.DevSphereTheme

@Composable
fun PostImageGallery(
  images: List<MediaAttachmentDto>,
  dataSaver: Boolean,
  onImageClick: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  if (images.isEmpty()) return
  val resolvedUrls = images.map { media ->
    if (dataSaver && !media.thumbnailUrl.isNullOrBlank()) media.thumbnailUrl else media.url
  }
  PostImageGallery(
    imageUrls = resolvedUrls,
    onImageClick = { clickedUrl ->
      val idx = resolvedUrls.indexOf(clickedUrl).coerceAtLeast(0)
      onImageClick(idx)
    },
    modifier = modifier,
  )
}

@Composable
fun PostImageGallery(
  imageUrls: List<String>,
  onImageClick: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  if (imageUrls.isEmpty()) return
  val colors = DevSphereTheme.colors
  val shape = RoundedCornerShape(16.dp)

  when (imageUrls.size) {
    1 -> {
      AsyncImage(
        model = imageUrls.first(),
        contentDescription = "Post image",
        contentScale = ContentScale.Crop,
        modifier = modifier
          .fillMaxWidth()
          .aspectRatio(16f / 10f)
          .clip(shape)
          .background(colors.colorSurfaceElevated)
          .clickable { onImageClick(imageUrls.first()) },
      )
    }
    2 -> {
      Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        imageUrls.forEach { url ->
          AsyncImage(
            model = url,
            contentDescription = "Post image",
            contentScale = ContentScale.Crop,
            modifier = Modifier
              .weight(1f)
              .height(170.dp)
              .clip(shape)
              .background(colors.colorSurfaceElevated)
              .clickable { onImageClick(url) },
          )
        }
      }
    }
    else -> {
      Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        val topRow = imageUrls.take(2)
        val bottomRow = imageUrls.drop(2).take(2)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          topRow.forEach { url ->
            AsyncImage(
              model = url,
              contentDescription = "Post image",
              contentScale = ContentScale.Crop,
              modifier = Modifier
                .weight(1f)
                .height(140.dp)
                .clip(shape)
                .background(colors.colorSurfaceElevated)
                .clickable { onImageClick(url) },
            )
          }
        }
        if (bottomRow.isNotEmpty()) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            bottomRow.forEach { url ->
              AsyncImage(
                model = url,
                contentDescription = "Post image",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                  .weight(1f)
                  .height(140.dp)
                  .clip(shape)
                  .background(colors.colorSurfaceElevated)
                  .clickable { onImageClick(url) },
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun FullScreenImageViewer(
  imageUrl: String?,
  onDismiss: () -> Unit,
) {
  if (imageUrl == null) return
  val context = androidx.compose.ui.platform.LocalContext.current
  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(Color.Black),
    ) {
      AsyncImage(
        model = imageUrl,
        contentDescription = "Full screen image",
        contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxSize(),
      )
      Row(
        modifier = Modifier
          .align(Alignment.TopEnd)
          .statusBarsPadding()
          .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = {
            downloadImageToDevice(context, imageUrl)
          },
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("image_viewer_download_button"),
        ) {
          Icon(
            imageVector = LucideIcons.Download,
            contentDescription = "Download image",
            tint = Color.White,
          )
        }
        IconButton(
          onClick = onDismiss,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("image_viewer_close_button"),
        ) {
          Icon(
            imageVector = LucideIcons.X,
            contentDescription = "Close image viewer",
            tint = Color.White,
          )
        }
      }
    }
  }
}

private fun downloadImageToDevice(context: android.content.Context, imageUrl: String) {
  runCatching {
    val parsed = android.net.Uri.parse(imageUrl)
    val scheme = parsed.scheme?.lowercase()
    val cleanPath = (parsed.lastPathSegment ?: "").lowercase()
    val ext = when {
      cleanPath.endsWith(".png") || imageUrl.contains(".png", ignoreCase = true) -> "png"
      cleanPath.endsWith(".webp") || imageUrl.contains(".webp", ignoreCase = true) -> "webp"
      cleanPath.endsWith(".gif") || imageUrl.contains(".gif", ignoreCase = true) -> "gif"
      else -> "jpg"
    }
    val mimeType = when (ext) {
      "png" -> "image/png"
      "webp" -> "image/webp"
      "gif" -> "image/gif"
      else -> "image/jpeg"
    }
    val fileName = "devsphere_${System.currentTimeMillis()}.$ext"

    if (scheme == "http" || scheme == "https") {
      val request = android.app.DownloadManager.Request(parsed)
        .setTitle(fileName)
        .setDescription("Downloading image from DevSphere")
        .setMimeType(mimeType)
        .setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        .setAllowedOverMetered(true)
        .setAllowedOverRoaming(true)
        .setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS, fileName)
      val dm = context.getSystemService(android.content.Context.DOWNLOAD_SERVICE) as android.app.DownloadManager
      dm.enqueue(request)
      android.widget.Toast.makeText(context, "Downloading image to Downloads", android.widget.Toast.LENGTH_SHORT).show()
    } else if (scheme == "content" || scheme == "file") {
      val inputStream = context.contentResolver.openInputStream(parsed)
        ?: error("Unable to open image stream")
      inputStream.use { input ->
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
          val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(android.provider.MediaStore.Downloads.MIME_TYPE, mimeType)
            put(android.provider.MediaStore.Downloads.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS)
          }
          val resolver = context.contentResolver
          val dest = resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("Unable to create download entry")
          resolver.openOutputStream(dest)?.use { output -> input.copyTo(output) }
        } else {
          val dir = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
          if (!dir.exists()) dir.mkdirs()
          java.io.File(dir, fileName).outputStream().use { output -> input.copyTo(output) }
        }
      }
      android.widget.Toast.makeText(context, "Saved image to Downloads", android.widget.Toast.LENGTH_SHORT).show()
    } else {
      error("Unsupported image URI")
    }
  }.onFailure {
    android.widget.Toast.makeText(context, "Failed to download image", android.widget.Toast.LENGTH_SHORT).show()
  }
}
