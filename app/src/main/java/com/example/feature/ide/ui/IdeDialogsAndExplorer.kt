package com.example.feature.ide.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.database.WorkspaceFileEntity
import com.example.core.datastore.EditorThemeChoice
import com.example.core.datastore.IdeEditorSettings
import com.example.core.designsystem.DevSphereCard
import com.example.core.designsystem.DevSphereChip
import com.example.core.designsystem.LucideIcons
import com.example.feature.ide.engine.CodeSymbol
import com.example.feature.ide.engine.IdeLanguage
import com.example.ui.theme.DevSphereTheme
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun IdeFileExplorerPane(
  files: List<WorkspaceFileEntity>,
  activeFileId: String?,
  onOpenFile: (String) -> Unit,
  onNewFile: () -> Unit,
  onNewFolder: () -> Unit,
  onImportFiles: () -> Unit,
  onRenameFile: (WorkspaceFileEntity) -> Unit,
  onDeleteFile: (WorkspaceFileEntity) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = DevSphereTheme.colors
  var collapsedFolders by remember { mutableStateOf(setOf<String>()) }

  // Auto-expand ancestor folders of the active file
  androidx.compose.runtime.LaunchedEffect(activeFileId, files) {
    val active = files.firstOrNull { it.id == activeFileId }
    if (active != null && active.parentPath.isNotBlank()) {
      val ancestors = mutableSetOf<String>()
      var cursor = active.parentPath
      while (cursor.isNotBlank()) {
        ancestors += cursor
        cursor = cursor.substringBeforeLast('/', "")
      }
      if (collapsedFolders.any { it in ancestors }) {
        collapsedFolders = collapsedFolders - ancestors
      }
    }
  }

  val treeItems = remember(files, collapsedFolders) {
    buildExplorerTree(files, collapsedFolders)
  }

  Column(
    modifier = modifier
      .fillMaxHeight()
      .background(colors.colorSurface),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "EXPLORER",
        style = MaterialTheme.typography.labelMedium,
        color = colors.colorTextSecondary,
        modifier = Modifier.weight(1f),
      )
      IconButton(onClick = onNewFile, modifier = Modifier.size(36.dp).testTag("explorer_new_file_btn")) {
        Icon(Icons.Rounded.NoteAdd, contentDescription = "New File", tint = colors.colorTextPrimary, modifier = Modifier.size(18.dp))
      }
      IconButton(onClick = onNewFolder, modifier = Modifier.size(36.dp).testTag("explorer_new_folder_btn")) {
        Icon(Icons.Rounded.CreateNewFolder, contentDescription = "New Folder", tint = colors.colorTextPrimary, modifier = Modifier.size(18.dp))
      }
      IconButton(onClick = onImportFiles, modifier = Modifier.size(36.dp).testTag("explorer_import_files_btn")) {
        Icon(LucideIcons.Paperclip, contentDescription = "Import Files or ZIP", tint = colors.colorAccent, modifier = Modifier.size(18.dp))
      }
    }
    HorizontalDivider(color = colors.colorDivider)

    LazyColumn(
      contentPadding = PaddingValues(vertical = 6.dp),
      modifier = Modifier.weight(1f),
    ) {
      items(treeItems, key = { it.file.id }) { node ->
        val file = node.file
        val isActive = file.id == activeFileId
        val isCollapsed = file.isDirectory && file.path in collapsedFolders
        var menuOpen by remember { mutableStateOf(false) }

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .background(if (isActive) colors.colorAccentContainer else colors.colorSurface)
            .clickable {
              if (file.isDirectory) {
                collapsedFolders = if (isCollapsed) collapsedFolders - file.path else collapsedFolders + file.path
              } else {
                onOpenFile(file.id)
              }
            }
            .padding(start = (10 + node.depth * 14).dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (file.isDirectory) {
            Icon(
              imageVector = if (isCollapsed) LucideIcons.ChevronRight else LucideIcons.ChevronDown,
              contentDescription = null,
              tint = colors.colorTextTertiary,
              modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(3.dp))
          }
          Icon(
            imageVector = if (file.isDirectory) Icons.Rounded.Folder else LucideIcons.FileCode,
            contentDescription = null,
            tint = if (file.isDirectory) colors.colorWarning else if (isActive) colors.colorAccent else colors.colorTextSecondary,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(7.dp))
          Text(
            text = file.name,
            style = MaterialTheme.typography.bodySmall,
            color = if (isActive) colors.colorAccentContainerOn else colors.colorTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          if (!file.isDirectory) {
            Text(
              text = IdeLanguage.byId(file.languageId).shortBadge,
              style = MaterialTheme.typography.labelSmall,
              color = colors.colorTextTertiary,
            )
          }
          IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(28.dp)) {
            Icon(LucideIcons.MoreVertical, contentDescription = "File options", tint = colors.colorTextTertiary, modifier = Modifier.size(15.dp))
          }
          DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            modifier = Modifier.background(colors.colorSurfaceElevated),
          ) {
            DropdownMenuItem(
              text = { Text("Rename") },
              onClick = {
                menuOpen = false
                onRenameFile(file)
              },
            )
            DropdownMenuItem(
              text = { Text("Delete", color = colors.colorError) },
              onClick = {
                menuOpen = false
                onDeleteFile(file)
              },
            )
          }
        }
      }
    }
  }
}

private data class ExplorerNode(
  val file: WorkspaceFileEntity,
  val depth: Int,
)

private fun buildExplorerTree(
  files: List<WorkspaceFileEntity>,
  collapsedFolders: Set<String>,
): List<ExplorerNode> {
  val byParent = files.groupBy { it.parentPath }
  val out = mutableListOf<ExplorerNode>()

  fun visit(parentPath: String, depth: Int) {
    val children = byParent[parentPath].orEmpty()
      .sortedWith(compareByDescending<WorkspaceFileEntity> { it.isDirectory }.thenBy { it.name.lowercase() })
    for (child in children) {
      out += ExplorerNode(child, depth)
      if (child.isDirectory && child.path !in collapsedFolders) {
        visit(child.path, depth + 1)
      }
    }
  }

  visit("", 0)
  return out
}

@Composable
fun CreatePathDialog(
  isDirectory: Boolean,
  onDismiss: () -> Unit,
  onConfirm: (String) -> Unit,
) {
  val colors = DevSphereTheme.colors
  var path by remember { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = colors.colorSurface,
    title = { Text(if (isDirectory) "New Folder" else "New File") },
    text = {
      OutlinedTextField(
        value = path,
        onValueChange = { path = it },
        label = { Text(if (isDirectory) "Folder path (e.g. src/utils)" else "File path (e.g. src/main.py)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("ide_create_path_input"),
      )
    },
    confirmButton = {
      TextButton(
        onClick = { onConfirm(path) },
        enabled = path.isNotBlank(),
        modifier = Modifier.testTag("ide_create_path_confirm"),
      ) { Text("Create") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}

@Composable
fun GoToLineDialog(
  onDismiss: () -> Unit,
  onGo: (Int) -> Unit,
) {
  val colors = DevSphereTheme.colors
  var lineText by remember { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = colors.colorSurface,
    title = { Text("Go to Line") },
    text = {
      OutlinedTextField(
        value = lineText,
        onValueChange = { lineText = it.filter { ch -> ch.isDigit() } },
        label = { Text("Line number") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
    },
    confirmButton = {
      TextButton(
        onClick = {
          lineText.toIntOrNull()?.let(onGo)
          onDismiss()
        },
        enabled = lineText.isNotBlank(),
      ) { Text("Jump") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@Composable
fun RenameSymbolDialog(
  initialSymbol: String,
  onDismiss: () -> Unit,
  onRename: (String, String) -> Unit,
) {
  val colors = DevSphereTheme.colors
  var oldName by remember { mutableStateOf(initialSymbol) }
  var newName by remember { mutableStateOf(initialSymbol) }
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = colors.colorSurface,
    title = { Text("Rename Symbol Across Workspace") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(value = oldName, onValueChange = { oldName = it }, label = { Text("Current Symbol") }, singleLine = true)
        OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("New Symbol Name") }, singleLine = true)
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          onRename(oldName.trim(), newName.trim())
          onDismiss()
        },
        enabled = oldName.isNotBlank() && newName.isNotBlank() && oldName != newName,
      ) { Text("Rename") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkspaceSymbolsSheet(
  symbols: List<CodeSymbol>,
  onDismiss: () -> Unit,
  onSelectSymbol: (CodeSymbol) -> Unit,
) {
  val colors = DevSphereTheme.colors
  var query by remember { mutableStateOf("") }
  val filtered = remember(symbols, query) {
    val q = query.trim()
    if (q.isEmpty()) symbols.take(60) else symbols.filter { it.name.contains(q, true) || it.filePath.contains(q, true) }.take(60)
  }

  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.colorSurface) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 8.dp)
        .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text("Workspace Symbols (${symbols.size})", style = MaterialTheme.typography.titleMedium, color = colors.colorTextPrimary)
      OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        placeholder = { Text("Filter functions, classes, components, tables...") },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
      )
      LazyColumn(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.height(340.dp),
      ) {
        items(filtered) { sym ->
          DevSphereCard(
            onClick = {
              onDismiss()
              onSelectSymbol(sym)
            },
          ) {
            Row(
              modifier = Modifier.padding(10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              DevSphereChip(label = sym.kind.shortLabel.uppercase(), selected = true)
              Column(modifier = Modifier.weight(1f)) {
                Text(sym.name, style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily), color = colors.colorTextPrimary)
                Text("${sym.filePath}:${sym.line}", style = MaterialTheme.typography.labelSmall, color = colors.colorTextSecondary)
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun IdeSettingsSheet(
  settings: IdeEditorSettings,
  onDismiss: () -> Unit,
  onUpdate: ((IdeEditorSettings) -> IdeEditorSettings) -> Unit,
  onOrganizeImports: () -> Unit,
  onRemoveUnusedImports: () -> Unit,
  onFormatSelection: () -> Unit,
) {
  val colors = DevSphereTheme.colors
  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.colorSurface) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 8.dp)
        .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text("Editor & Intelligence Settings", style = MaterialTheme.typography.titleLarge, color = colors.colorTextPrimary)

      Text("Font Size: ${settings.fontSizeSp.toInt()} sp", style = MaterialTheme.typography.labelLarge, color = colors.colorTextSecondary)
      Slider(
        value = settings.fontSizeSp,
        onValueChange = { v -> onUpdate { it.copy(fontSizeSp = v) } },
        valueRange = 10f..22f,
      )

      Text("Editor Theme", style = MaterialTheme.typography.labelLarge, color = colors.colorTextSecondary)
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        EditorThemeChoice.entries.forEach { choice ->
          DevSphereChip(
            label = choice.label,
            selected = settings.editorTheme == choice,
            onClick = { onUpdate { it.copy(editorTheme = choice) } },
          )
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DevSphereChip(label = "2 Spaces", selected = settings.tabSize == 2, onClick = { onUpdate { it.copy(tabSize = 2) } })
        DevSphereChip(label = "4 Spaces", selected = settings.tabSize == 4, onClick = { onUpdate { it.copy(tabSize = 4) } })
      }

      SettingSwitchRow("Word Wrap", settings.wordWrap) { v -> onUpdate { it.copy(wordWrap = v) } }
      SettingSwitchRow("Line Numbers", settings.showLineNumbers) { v -> onUpdate { it.copy(showLineNumbers = v) } }
      SettingSwitchRow("Auto-Close Brackets & Quotes", settings.autoCloseBrackets) { v -> onUpdate { it.copy(autoCloseBrackets = v) } }
      SettingSwitchRow("Auto-Close HTML / JSX Tags", settings.autoCloseHtmlTags) { v -> onUpdate { it.copy(autoCloseHtmlTags = v) } }
      SettingSwitchRow("Auto-Indentation", settings.autoIndent) { v -> onUpdate { it.copy(autoIndent = v) } }
      SettingSwitchRow("Automatic Saving", settings.autoSave) { v -> onUpdate { it.copy(autoSave = v) } }
      SettingSwitchRow("Live Error Diagnostics", settings.liveDiagnostics) { v -> onUpdate { it.copy(liveDiagnostics = v) } }
      SettingSwitchRow("Intelligent Autocomplete", settings.autocompleteEnabled) { v -> onUpdate { it.copy(autocompleteEnabled = v) } }
      SettingSwitchRow("Code Folding", settings.codeFoldingEnabled) { v -> onUpdate { it.copy(codeFoldingEnabled = v) } }

      HorizontalDivider(color = colors.colorDivider)
      Text("Code Actions", style = MaterialTheme.typography.labelLarge, color = colors.colorTextSecondary)
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { onDismiss(); onOrganizeImports() }, modifier = Modifier.weight(1f)) {
          Text("Sort Imports")
        }
        OutlinedButton(onClick = { onDismiss(); onRemoveUnusedImports() }, modifier = Modifier.weight(1f)) {
          Text("Clean Imports")
        }
      }
      OutlinedButton(onClick = { onDismiss(); onFormatSelection() }, modifier = Modifier.fillMaxWidth()) {
        Text("Format Current Selection")
      }
      Spacer(modifier = Modifier.height(12.dp))
    }
  }
}

@Composable
private fun SettingSwitchRow(
  label: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Text(label, style = MaterialTheme.typography.bodyMedium, color = DevSphereTheme.colors.colorTextPrimary, modifier = Modifier.weight(1f))
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguagePickerSheet(
  currentLanguage: IdeLanguage,
  onDismiss: () -> Unit,
  onSelectLanguage: (IdeLanguage) -> Unit,
) {
  val colors = DevSphereTheme.colors
  var query by remember { mutableStateOf("") }
  val filtered = remember(query) {
    val q = query.trim()
    val all = IdeLanguage.entries.sortedBy { it.displayName.lowercase() }
    if (q.isEmpty()) all else all.filter {
      it.displayName.contains(q, true) ||
        it.id.contains(q, true) ||
        it.extensions.any { ext -> ext.contains(q, true) }
    }
  }

  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.colorSurface) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 8.dp)
        .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text("Select Language Mode (${IdeLanguage.entries.size} supported)", style = MaterialTheme.typography.titleMedium, color = colors.colorTextPrimary)
      OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        placeholder = { Text("Filter Python, Rust, React, Swift, Go, Lua...") },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
      )
      LazyColumn(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.height(360.dp),
      ) {
        items(filtered, key = { it.id }) { lang ->
          val selected = lang == currentLanguage
          DevSphereCard(
            onClick = {
              onSelectLanguage(lang)
              onDismiss()
            },
          ) {
            Row(
              modifier = Modifier.padding(10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              DevSphereChip(label = lang.shortBadge, selected = selected)
              Column(modifier = Modifier.weight(1f)) {
                Text(lang.displayName, style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
                val exts = lang.extensions.joinToString(", ") { ".$it" }
                if (exts.isNotBlank()) {
                  Text(exts, style = MaterialTheme.typography.labelSmall, color = colors.colorTextSecondary)
                }
              }
              val modeLabel = when (lang.executionCapability) {
                com.example.feature.ide.engine.ExecutionCapability.WEB_PREVIEW -> "Preview"
                com.example.feature.ide.engine.ExecutionCapability.ON_DEVICE_JS -> "Offline V8"
                com.example.feature.ide.engine.ExecutionCapability.ON_DEVICE_SQLITE -> "Offline SQL"
                com.example.feature.ide.engine.ExecutionCapability.ONLINE_RUNNER -> "Online Run"
                com.example.feature.ide.engine.ExecutionCapability.STRUCTURED_PREVIEW -> "Preview & Lint"
                com.example.feature.ide.engine.ExecutionCapability.STATIC_ONLY -> "Syntax + AI"
              }
              Text(modeLabel, style = MaterialTheme.typography.labelSmall, color = colors.colorAccent)
            }
          }
        }
      }
    }
  }
}
