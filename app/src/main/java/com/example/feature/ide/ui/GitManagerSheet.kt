package com.example.feature.ide.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.database.WorkspaceFileEntity
import com.example.core.database.WorkspaceProjectEntity
import com.example.core.designsystem.DevSphereCard
import com.example.core.designsystem.DevSphereChip
import com.example.core.designsystem.LucideIcons
import com.example.core.designsystem.PrimaryActionButton
import com.example.feature.ide.WorkspaceCloudUiState
import com.example.ui.theme.DevSphereTheme

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GitManagerSheet(
  project: WorkspaceProjectEntity?,
  files: List<WorkspaceFileEntity>,
  cloudState: WorkspaceCloudUiState,
  isGitHubConnected: Boolean,
  onOpenConnectGitHub: () -> Unit,
  onLoadRepos: () -> Unit,
  onBindRepo: (String, String?) -> Unit,
  onCreateRepo: (String, String, Boolean) -> Unit,
  onSwitchBranch: (String) -> Unit,
  onCreateBranch: (String, String) -> Unit,
  onRenameBranch: (String, String) -> Unit,
  onCommitAndPush: (String, String) -> Unit,
  onPullRepo: (String) -> Unit,
  onLoadCommits: (String?) -> Unit,
  onCompareRefs: (String, String) -> Unit,
  onLoadPullRequests: (String) -> Unit,
  onInspectPullRequest: (Int) -> Unit,
  onReviewPullRequest: (Int, String, String) -> Unit,
  onLoadCommunityProjects: () -> Unit,
  onLinkCommunityProject: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = DevSphereTheme.colors
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var selectedTab by remember { mutableIntStateOf(0) }
  val tabTitles = listOf("Commit & Push", "Branches", "History & Compare", "Pull Requests", "Link Project")

  val boundRepo = project?.githubRepoFullName.orEmpty()
  val activeBranch = project?.githubBranch?.takeIf { it.isNotBlank() } ?: "main"
  val dirtyCount = remember(files) { files.count { !it.isDirectory && it.isDirty } }
  val sourceFileCount = remember(files) { files.count { !it.isDirectory && !it.name.equals(".env", true) } }

  var confirmPullDialog by remember { mutableStateOf(false) }

  LaunchedEffect(isGitHubConnected, boundRepo) {
    if (isGitHubConnected && cloudState.githubRepos.isEmpty()) {
      onLoadRepos()
    }
    if (boundRepo.isNotBlank()) {
      if (cloudState.gitCommits.isEmpty()) onLoadCommits(activeBranch)
      if (cloudState.gitPullRequests.isEmpty()) onLoadPullRequests("open")
    }
    onLoadCommunityProjects()
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = colors.colorSurface,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 18.dp, vertical = 4.dp)
        .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(LucideIcons.FolderGit2, contentDescription = null, tint = colors.colorAccent)
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text("Git & GitHub Manager", style = MaterialTheme.typography.titleLarge, color = colors.colorTextPrimary)
          Text(
            text = if (boundRepo.isNotBlank()) "$boundRepo @ $activeBranch" else "No repository linked to this workspace",
            style = MaterialTheme.typography.labelSmall,
            color = colors.colorAccent,
          )
        }
        TextButton(onClick = onDismiss) { Text("Done") }
      }

      if (cloudState.gitBusy || cloudState.actionsBusy) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = colors.colorAccent)
      }

      if (!isGitHubConnected) {
        DevSphereCard {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              "Connect your GitHub account via official OAuth (no manual PAT required) to create repos, push/pull code, switch branches, compare diffs, and review PRs.",
              style = MaterialTheme.typography.bodySmall,
              color = colors.colorTextSecondary,
            )
            PrimaryActionButton(
              text = "Connect GitHub Account",
              onClick = {
                onDismiss()
                onOpenConnectGitHub()
              },
              modifier = Modifier.fillMaxWidth().testTag("git_sheet_connect_github_btn"),
            )
          }
        }
      }

      ScrollableTabRow(
        selectedTabIndex = selectedTab,
        containerColor = colors.colorSurface,
        contentColor = colors.colorAccent,
        edgePadding = 0.dp,
      ) {
        tabTitles.forEachIndexed { idx, title ->
          Tab(
            selected = selectedTab == idx,
            onClick = { selectedTab = idx },
            text = { Text(title, maxLines = 1) },
            modifier = Modifier.testTag("git_manager_tab_$idx"),
          )
        }
      }

      Column(
        modifier = Modifier
          .fillMaxWidth()
          .height(430.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        when (selectedTab) {
          0 -> GitCommitAndPushTab(
            boundRepo = boundRepo,
            activeBranch = activeBranch,
            sourceFileCount = sourceFileCount,
            dirtyCount = dirtyCount,
            repos = cloudState.githubRepos,
            busy = cloudState.gitBusy,
            isConnected = isGitHubConnected,
            onLoadRepos = onLoadRepos,
            onBindRepo = onBindRepo,
            onCreateRepo = onCreateRepo,
            onCommitAndPush = { msg -> onCommitAndPush(activeBranch, msg) },
            onRequestPull = {
              if (dirtyCount > 0) confirmPullDialog = true else onPullRepo(activeBranch)
            },
          )

          1 -> GitBranchesTab(
            boundRepo = boundRepo,
            activeBranch = activeBranch,
            branches = cloudState.githubBranches,
            busy = cloudState.gitBusy,
            onSwitchBranch = onSwitchBranch,
            onCreateBranch = onCreateBranch,
            onRenameBranch = onRenameBranch,
          )

          2 -> GitHistoryAndCompareTab(
            boundRepo = boundRepo,
            activeBranch = activeBranch,
            branches = cloudState.githubBranches,
            commits = cloudState.gitCommits,
            compareResult = cloudState.gitCompareResult,
            busy = cloudState.gitBusy,
            onRefreshCommits = { onLoadCommits(activeBranch) },
            onCompare = onCompareRefs,
          )

          3 -> GitPullRequestsTab(
            boundRepo = boundRepo,
            pullRequests = cloudState.gitPullRequests,
            selectedPrNumber = cloudState.selectedPrNumber,
            selectedPrFiles = cloudState.selectedPrFiles,
            busy = cloudState.gitBusy,
            onRefreshPrs = onLoadPullRequests,
            onInspectPr = onInspectPullRequest,
            onReviewPr = onReviewPullRequest,
          )

          4 -> GitLinkCommunityTab(
            boundRepo = boundRepo,
            linkedRemoteId = project?.linkedRemoteProjectId,
            communityProjects = cloudState.communityProjects,
            busy = cloudState.gitBusy,
            onRefreshProjects = onLoadCommunityProjects,
            onLinkProject = onLinkCommunityProject,
          )
        }
      }
    }
  }

  if (confirmPullDialog) {
    AlertDialog(
      onDismissRequest = { confirmPullDialog = false },
      containerColor = colors.colorSurface,
      title = { Text("Pull & Overwrite Workspace?") },
      text = {
        Text("You have $dirtyCount unsaved local file change(s). Pulling '$boundRepo@$activeBranch' replaces tracked source files while preserving your local .env files.")
      },
      confirmButton = {
        TextButton(
          onClick = {
            confirmPullDialog = false
            onPullRepo(activeBranch)
          },
          modifier = Modifier.testTag("git_confirm_pull_btn"),
        ) {
          Text("Pull Latest", color = colors.colorWarning)
        }
      },
      dismissButton = {
        TextButton(onClick = { confirmPullDialog = false }) { Text("Cancel") }
      },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GitCommitAndPushTab(
  boundRepo: String,
  activeBranch: String,
  sourceFileCount: Int,
  dirtyCount: Int,
  repos: List<com.example.feature.ide.cloud.GitHubRepoItem>,
  busy: Boolean,
  isConnected: Boolean,
  onLoadRepos: () -> Unit,
  onBindRepo: (String, String?) -> Unit,
  onCreateRepo: (String, String, Boolean) -> Unit,
  onCommitAndPush: (String) -> Unit,
  onRequestPull: () -> Unit,
) {
  val colors = DevSphereTheme.colors
  var commitMsg by remember { mutableStateOf("Update workspace from DevSphere") }
  var showCreateRepo by remember { mutableStateOf(false) }
  var newRepoName by remember { mutableStateOf("") }
  var newRepoDesc by remember { mutableStateOf("") }
  var newRepoPrivate by remember { mutableStateOf(false) }

  DevSphereCard {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Repository Binding", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          TextButton(onClick = onLoadRepos, enabled = isConnected && !busy) { Text("Load Repos") }
          TextButton(onClick = { showCreateRepo = !showCreateRepo }, enabled = isConnected) {
            Text(if (showCreateRepo) "Close" else "Create New")
          }
        }
      }
      if (repos.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          repos.take(10).forEach { repo ->
            DevSphereChip(
              label = if (repo.privateRepo) "${repo.fullName} (private)" else repo.fullName,
              selected = repo.fullName == boundRepo,
              onClick = { onBindRepo(repo.fullName, repo.defaultBranch) },
            )
          }
        }
      } else if (boundRepo.isBlank()) {
        Text("Tap Load Repos or Create New to link a GitHub repository.", style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary)
      }

      if (showCreateRepo) {
        HorizontalDivider(color = colors.colorDivider)
        OutlinedTextField(
          value = newRepoName,
          onValueChange = { newRepoName = it },
          label = { Text("New GitHub Repository Name *") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("git_create_repo_name"),
        )
        OutlinedTextField(
          value = newRepoDesc,
          onValueChange = { newRepoDesc = it },
          label = { Text("Description") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          DevSphereChip(label = "Public", selected = !newRepoPrivate, onClick = { newRepoPrivate = false })
          DevSphereChip(label = "Private", selected = newRepoPrivate, onClick = { newRepoPrivate = true })
          Spacer(modifier = Modifier.weight(1f))
          Button(
            onClick = {
              onCreateRepo(newRepoName, newRepoDesc, newRepoPrivate)
              showCreateRepo = false
              newRepoName = ""
            },
            enabled = isConnected && !busy && newRepoName.isNotBlank(),
            modifier = Modifier.testTag("git_create_repo_submit_btn"),
          ) { Text("Create & Bind") }
        }
      }
    }
  }

  DevSphereCard {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text("Changes & Sync", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
      Text(
        text = "$sourceFileCount commitable source files · $dirtyCount unsaved · .env secrets excluded automatically",
        style = MaterialTheme.typography.labelSmall,
        color = colors.colorTextSecondary,
      )
      OutlinedTextField(
        value = commitMsg,
        onValueChange = { commitMsg = it },
        label = { Text("Commit message *") },
        minLines = 2,
        maxLines = 4,
        modifier = Modifier.fillMaxWidth().testTag("git_commit_message_input"),
      )
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Button(
          onClick = { onCommitAndPush(commitMsg) },
          enabled = isConnected && boundRepo.isNotBlank() && commitMsg.isNotBlank() && !busy,
          modifier = Modifier.weight(1f).testTag("git_commit_push_btn"),
        ) {
          Text("Commit & Push ($activeBranch)")
        }
        OutlinedButton(
          onClick = onRequestPull,
          enabled = isConnected && boundRepo.isNotBlank() && !busy,
          modifier = Modifier.testTag("git_pull_btn"),
        ) {
          Text("Pull")
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GitBranchesTab(
  boundRepo: String,
  activeBranch: String,
  branches: List<String>,
  busy: Boolean,
  onSwitchBranch: (String) -> Unit,
  onCreateBranch: (String, String) -> Unit,
  onRenameBranch: (String, String) -> Unit,
) {
  val colors = DevSphereTheme.colors
  var newBranchName by remember { mutableStateOf("") }
  var renameNewName by remember { mutableStateOf("") }

  DevSphereCard {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text("Switch Branch", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
      val list = (branches + activeBranch).distinct()
      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        list.forEach { br ->
          DevSphereChip(
            label = br,
            selected = br == activeBranch,
            onClick = { onSwitchBranch(br) },
          )
        }
      }
    }
  }

  DevSphereCard {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text("Create Branch from '$activeBranch'", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
      OutlinedTextField(
        value = newBranchName,
        onValueChange = { newBranchName = it },
        label = { Text("New branch name") },
        placeholder = { Text("feat/voice-notes") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("git_new_branch_input"),
      )
      Button(
        onClick = {
          onCreateBranch(newBranchName, activeBranch)
          newBranchName = ""
        },
        enabled = boundRepo.isNotBlank() && newBranchName.isNotBlank() && !busy,
        modifier = Modifier.fillMaxWidth().testTag("git_create_branch_btn"),
      ) { Text("Create & Switch Branch") }
    }
  }

  DevSphereCard {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text("Rename Current Branch ('$activeBranch')", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
      OutlinedTextField(
        value = renameNewName,
        onValueChange = { renameNewName = it },
        label = { Text("Renamed branch name") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("git_rename_branch_input"),
      )
      OutlinedButton(
        onClick = {
          onRenameBranch(activeBranch, renameNewName)
          renameNewName = ""
        },
        enabled = boundRepo.isNotBlank() && renameNewName.isNotBlank() && !busy,
        modifier = Modifier.fillMaxWidth().testTag("git_rename_branch_btn"),
      ) { Text("Rename Branch") }
    }
  }
}

@Composable
private fun GitHistoryAndCompareTab(
  boundRepo: String,
  activeBranch: String,
  branches: List<String>,
  commits: List<com.example.feature.ide.cloud.GitCommitSummary>,
  compareResult: com.example.feature.ide.cloud.GitCompareResult?,
  busy: Boolean,
  onRefreshCommits: () -> Unit,
  onCompare: (String, String) -> Unit,
) {
  val colors = DevSphereTheme.colors
  var baseRef by remember(branches) { mutableStateOf(branches.firstOrNull() ?: "main") }
  var headRef by remember(activeBranch) { mutableStateOf(activeBranch) }

  DevSphereCard {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text("Compare Branches or Commit SHAs", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = baseRef,
          onValueChange = { baseRef = it },
          label = { Text("Base ref") },
          singleLine = true,
          modifier = Modifier.weight(1f).testTag("git_compare_base_input"),
        )
        OutlinedTextField(
          value = headRef,
          onValueChange = { headRef = it },
          label = { Text("Head ref") },
          singleLine = true,
          modifier = Modifier.weight(1f).testTag("git_compare_head_input"),
        )
      }
      Button(
        onClick = { onCompare(baseRef, headRef) },
        enabled = boundRepo.isNotBlank() && baseRef.isNotBlank() && headRef.isNotBlank() && !busy,
        modifier = Modifier.fillMaxWidth().testTag("git_compare_btn"),
      ) { Text("Compare Changes") }

      compareResult?.let { cmp ->
        Text(
          text = "Status: ${cmp.status} · +${cmp.aheadBy} ahead / -${cmp.behindBy} behind · ${cmp.files.size} files",
          style = MaterialTheme.typography.labelSmall,
          color = colors.colorAccent,
        )
        cmp.files.take(10).forEach { file ->
          Surface(color = colors.colorSurfaceElevated, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(
                text = "${file.filename} (${file.status}: +${file.additions}/-${file.deletions})",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = colors.colorTextPrimary,
              )
              if (file.patch.isNotBlank()) {
                Text(
                  text = file.patch.lines().take(12).joinToString("\n"),
                  style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                  color = colors.colorTextSecondary,
                )
              }
            }
          }
        }
      }
    }
  }

  DevSphereCard {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Commit History ($activeBranch)", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
        TextButton(onClick = onRefreshCommits, enabled = boundRepo.isNotBlank() && !busy) { Text("Refresh") }
      }
      if (commits.isEmpty()) {
        Text("No commits loaded yet for '$activeBranch'.", style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary)
      } else {
        commits.take(15).forEach { c ->
          Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Text(
              text = "${c.sha.take(7)} · ${c.message.lineSequence().firstOrNull().orEmpty()}",
              style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
              color = colors.colorTextPrimary,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "${c.authorName} · ${c.dateIso.take(16).replace('T', ' ')}",
              style = MaterialTheme.typography.labelSmall,
              color = colors.colorTextTertiary,
            )
          }
          HorizontalDivider(color = colors.colorDivider)
        }
      }
    }
  }
}

@Composable
private fun GitPullRequestsTab(
  boundRepo: String,
  pullRequests: List<com.example.feature.ide.cloud.GitPullRequestItem>,
  selectedPrNumber: Int?,
  selectedPrFiles: List<com.example.feature.ide.cloud.GitPullRequestFile>,
  busy: Boolean,
  onRefreshPrs: (String) -> Unit,
  onInspectPr: (Int) -> Unit,
  onReviewPr: (Int, String, String) -> Unit,
) {
  val colors = DevSphereTheme.colors
  var reviewComment by remember { mutableStateOf("") }
  var filterState by remember { mutableStateOf("open") }

  Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
    DevSphereChip(label = "Open", selected = filterState == "open", onClick = { filterState = "open"; onRefreshPrs("open") })
    DevSphereChip(label = "Closed", selected = filterState == "closed", onClick = { filterState = "closed"; onRefreshPrs("closed") })
    Spacer(modifier = Modifier.weight(1f))
    TextButton(onClick = { onRefreshPrs(filterState) }, enabled = boundRepo.isNotBlank() && !busy) { Text("Refresh") }
  }

  if (pullRequests.isEmpty()) {
    DevSphereCard {
      Text(
        text = "No $filterState pull requests found for ${boundRepo.ifBlank { "this repo" }}.",
        style = MaterialTheme.typography.bodySmall,
        color = colors.colorTextSecondary,
        modifier = Modifier.padding(14.dp),
      )
    }
  } else {
    pullRequests.forEach { pr ->
      val expanded = selectedPrNumber == pr.number
      DevSphereCard(onClick = { onInspectPr(pr.number) }) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "#${pr.number} ${pr.title}",
            style = MaterialTheme.typography.titleSmall,
            color = colors.colorTextPrimary,
          )
          Text(
            text = "@${pr.authorLogin} · ${pr.headBranch} -> ${pr.baseBranch} · ${pr.state}",
            style = MaterialTheme.typography.labelSmall,
            color = colors.colorAccent,
          )
          if (expanded) {
            selectedPrFiles.take(8).forEach { file ->
              Surface(color = colors.colorSurfaceElevated, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    "${file.filename} (+${file.additions}/-${file.deletions})",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.colorTextPrimary,
                  )
                  if (file.patch.isNotBlank()) {
                    Text(
                      file.patch.lines().take(8).joinToString("\n"),
                      style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                      color = colors.colorTextSecondary,
                    )
                  }
                }
              }
            }
            OutlinedTextField(
              value = reviewComment,
              onValueChange = { reviewComment = it },
              label = { Text("Review comment") },
              modifier = Modifier.fillMaxWidth().testTag("pr_review_comment_input"),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              Button(
                onClick = {
                  onReviewPr(pr.number, "APPROVE", reviewComment)
                  reviewComment = ""
                },
                enabled = !busy,
                modifier = Modifier.weight(1f).testTag("pr_approve_btn_${pr.number}"),
              ) { Text("Approve") }
              OutlinedButton(
                onClick = {
                  onReviewPr(pr.number, "COMMENT", reviewComment.ifBlank { "Reviewed via DevSphere Mobile" })
                  reviewComment = ""
                },
                enabled = !busy,
                modifier = Modifier.weight(1f),
              ) { Text("Comment") }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GitLinkCommunityTab(
  boundRepo: String,
  linkedRemoteId: String?,
  communityProjects: List<com.example.core.network.ProjectDto>,
  busy: Boolean,
  onRefreshProjects: () -> Unit,
  onLinkProject: (String) -> Unit,
) {
  val colors = DevSphereTheme.colors
  var selectedProjectId by remember(linkedRemoteId) { mutableStateOf(linkedRemoteId.orEmpty()) }

  DevSphereCard {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Link Repository to Community Project", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
        TextButton(onClick = onRefreshProjects) { Text("Refresh") }
      }
      Text(
        text = "Connect '${boundRepo.ifBlank { "(bind a repo first)" }}' to one of your DevSphere Community Projects so collaborators see the verified repository URL.",
        style = MaterialTheme.typography.bodySmall,
        color = colors.colorTextSecondary,
      )
      if (communityProjects.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          communityProjects.forEach { proj ->
            DevSphereChip(
              label = proj.title,
              selected = selectedProjectId == proj.id,
              onClick = { selectedProjectId = proj.id },
            )
          }
        }
      }
      OutlinedTextField(
        value = selectedProjectId,
        onValueChange = { selectedProjectId = it },
        label = { Text("Community Project ID *") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("link_community_project_id_input"),
      )
      Button(
        onClick = { onLinkProject(selectedProjectId) },
        enabled = boundRepo.isNotBlank() && selectedProjectId.isNotBlank() && !busy,
        modifier = Modifier.fillMaxWidth().testTag("link_community_project_btn"),
      ) {
        Text("Link GitHub Repo to Project")
      }
    }
  }
}
