package com.example.feature.drive.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.common.AppResult
import com.example.core.designsystem.LucideIcons
import com.example.core.designsystem.PrimaryActionButton
import com.example.core.network.DriveFileDto
import com.example.feature.drive.GoogleDriveRepository
import com.example.ui.theme.DevSphereTheme
import kotlinx.coroutines.launch

@Composable
fun DriveAttachmentPickerDialog(
  driveRepository: GoogleDriveRepository,
  title: String = "Attach from Google Drive",
  onDismiss: () -> Unit,
  onSelected: (file: DriveFileDto, shareUrl: String) -> Unit,
  onShowMessage: (String) -> Unit,
) {
  val status by driveRepository.observeDriveStatus().collectAsStateWithLifecycle(
    initialValue = com.example.core.network.GoogleDriveIntegrationStatusDto(connected = false),
  )
  val colors = DevSphereTheme.colors
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var query by remember { mutableStateOf("") }
  var currentFolderId by remember { mutableStateOf<String?>(null) }
  var files by remember { mutableStateOf<List<DriveFileDto>>(emptyList()) }
  var loading by remember { mutableStateOf(false) }
  var error by remember { mutableStateOf<String?>(null) }
  var makeShareableIfAllowed by remember { mutableStateOf(true) }

  fun load(folderId: String? = currentFolderId) {
    scope.launch {
      loading = true
      error = null
      when (val res = driveRepository.listFiles(folderId = folderId, query = query, limit = 40)) {
        is AppResult.Success -> files = res.data.items
        is AppResult.Error -> error = res.message
      }
      loading = false
    }
  }

  LaunchedEffect(status.connected, status.authExpired) {
    if (status.connected && !status.authExpired) {
      driveRepository.refreshDriveStatus()
      load(null)
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = colors.colorSurfaceElevated,
    title = { Text(title, color = colors.colorTextPrimary) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        if (!status.connected || status.authExpired) {
          Text(
            text = if (status.authExpired) {
              "Your Google Drive authorization expired. Reconnect to select Drive or Workspace documents."
            } else {
              "Connect Google Drive via Google's official OAuth screen to browse and attach Docs, Sheets, Slides, and files."
            },
            style = MaterialTheme.typography.bodySmall,
            color = colors.colorTextSecondary,
          )
          PrimaryActionButton(
            text = if (status.authExpired) "Reconnect Google Drive" else "Connect Google Drive",
            onClick = {
              scope.launch {
                when (val res = driveRepository.startGoogleDriveOAuth()) {
                  is AppResult.Success -> {
                    val url = res.data.authorizeUrl.trim()
                    runCatching {
                      context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }.onFailure {
                      onShowMessage("Could not open browser for Google authorization.")
                    }
                  }
                  is AppResult.Error -> error = res.message
                }
              }
            },
            modifier = Modifier.fillMaxWidth().testTag("drive_picker_connect_btn"),
          )
        } else {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = query,
              onValueChange = { query = it },
              label = { Text("Search Drive") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("drive_picker_search"),
            )
            OutlinedButton(
              onClick = { load(currentFolderId) },
              modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
              Text("Find")
            }
          }

          Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
              checked = makeShareableIfAllowed,
              onCheckedChange = { makeShareableIfAllowed = it },
            )
            Text(
              text = "Enable link viewing for teammates if allowed",
              style = MaterialTheme.typography.bodySmall,
              color = colors.colorTextSecondary,
            )
          }

          if (loading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = colors.colorAccent)
          }

          error?.let { err ->
            Text(err, style = MaterialTheme.typography.bodySmall, color = colors.colorError)
          }

          if (currentFolderId != null) {
            TextButton(onClick = { currentFolderId = null; load(null) }) {
              Text("← Back to My Drive")
            }
          }

          LazyColumn(
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(max = 280.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            items(files, key = { it.id }) { item ->
              Surface(
                color = colors.colorSurface,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable {
                    if (item.isFolder) {
                      currentFolderId = item.id
                      load(item.id)
                    } else {
                      scope.launch {
                        loading = true
                        var finalUrl = item.webViewLink ?: "https://drive.google.com/file/d/${item.id}/view"
                        if (makeShareableIfAllowed && item.capabilities.canShare && !item.shared) {
                          val shareRes = driveRepository.shareFile(item, null, "reader", "anyone")
                          if (shareRes is AppResult.Success && !shareRes.data.webViewLink.isNullOrBlank()) {
                            finalUrl = shareRes.data.webViewLink!!
                          }
                        }
                        loading = false
                        onSelected(item, finalUrl)
                      }
                    }
                  },
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Icon(
                    imageVector = if (item.isFolder) Icons.Rounded.FolderOpen else LucideIcons.FileText,
                    contentDescription = null,
                    tint = colors.colorAccent,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.width(10.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = item.name,
                      style = MaterialTheme.typography.bodyMedium,
                      color = colors.colorTextPrimary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = if (item.isFolder) "Folder" else if (item.shared) "Shared" else if (item.capabilities.canShare) "Private (can share)" else "Restricted permissions",
                      style = MaterialTheme.typography.labelSmall,
                      color = colors.colorTextTertiary,
                    )
                  }
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {},
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Close") }
    },
  )
}
