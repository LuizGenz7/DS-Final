package com.example.feature.projects

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.common.AppResult
import com.example.core.common.TimeUtils
import com.example.core.database.JsonCodec
import com.example.core.database.ProjectEntity
import com.example.core.database.ProjectMembershipStatus
import com.example.core.designsystem.DevSphereAvatar
import com.example.core.designsystem.DevSphereCard
import com.example.core.designsystem.DevSphereChip
import com.example.core.designsystem.DevSphereEmptyState
import com.example.core.designsystem.DevSphereInlineError
import com.example.core.designsystem.DevSphereSkeletonCard
import com.example.core.designsystem.DevSphereTopBar
import com.example.core.designsystem.LucideIcons
import com.example.core.designsystem.OfflineStatusBanner
import com.example.core.designsystem.PrimaryActionButton
import com.example.core.designsystem.ReactionBar
import com.example.core.network.ProjectApplicationDto
import com.example.core.security.AuthSessionMetadata
import com.example.ui.theme.DevSphereTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectsDiscoveryScreen(
  viewModel: ProjectsViewModel,
  isOnline: Boolean,
  onBack: () -> Unit,
  onOpenProject: (String) -> Unit,
  onOpenCreateProject: () -> Unit,
  onOpenMyApplications: () -> Unit,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val projects by viewModel.projects.collectAsStateWithLifecycle()
  val colors = DevSphereTheme.colors
  val listState = rememberLazyListState()
  val isScrolled by remember {
    derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(colors.colorBackground)
      .navigationBarsPadding(),
  ) {
    DevSphereTopBar(
      title = "Projects",
      isScrolled = isScrolled,
      onBackClick = onBack,
      actions = {
        IconButton(
          onClick = onOpenMyApplications,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("projects_my_applications_btn"),
        ) {
          Icon(
            imageVector = LucideIcons.ClipboardList,
            contentDescription = "My applications",
            tint = colors.colorTextPrimary,
          )
        }
        IconButton(
          onClick = onOpenCreateProject,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("projects_create_btn"),
        ) {
          Icon(
            imageVector = LucideIcons.Plus,
            contentDescription = "Create project",
            tint = colors.colorTextPrimary,
          )
        }
      },
    )
    OfflineStatusBanner(visible = !isOnline)

    PullToRefreshBox(
      isRefreshing = state.refreshing,
      onRefresh = viewModel::refresh,
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth(),
    ) {
      LazyColumn(
        state = listState,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
      ) {
        item {
          Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth()) {
              OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::updateQuery,
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                placeholder = { Text("Search open projects, stacks, roles") },
                leadingIcon = { Icon(LucideIcons.Search, contentDescription = null) },
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("projects_search_input"),
              )
              Spacer(modifier = Modifier.height(10.dp))
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                listOf(
                  "recommended" to "Recommended",
                  "open" to "Open Roles",
                  "recent" to "Recent",
                  "followed" to "Following",
                ).forEach { (key, label) ->
                  DevSphereChip(
                    label = label,
                    selected = state.selectedFilter == key,
                    onClick = { viewModel.selectFilter(key) },
                    modifier = Modifier.testTag("projects_filter_$key"),
                  )
                }
              }
              Spacer(modifier = Modifier.height(8.dp))
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                listOf(
                  "mobile" to "Mobile",
                  "web" to "Web",
                  "ai_ml" to "AI / ML",
                  "backend" to "Backend",
                  "devtools" to "DevTools",
                  "open_source" to "Open Source",
                ).forEach { (cat, label) ->
                  DevSphereChip(
                    label = label,
                    selected = state.selectedCategory == cat,
                    onClick = { viewModel.selectCategory(cat) },
                    modifier = Modifier.testTag("projects_category_$cat"),
                  )
                }
              }
            }
          }
        }

        state.errorMessage?.let { msg ->
          item {
            DevSphereInlineError(message = msg, onRetry = viewModel::refresh)
          }
        }

        if (state.refreshing && projects.isEmpty()) {
          items(4) {
            DevSphereSkeletonCard()
          }
        } else if (projects.isEmpty()) {
          item {
            DevSphereEmptyState(
              icon = LucideIcons.Rocket,
              title = "No matching projects yet",
              message = "Showcase your software build or invite voluntary contributors to collaborate cleanly.",
              actionLabel = "Launch a Project",
              onAction = onOpenCreateProject,
            )
          }
        } else {
          items(projects, key = { it.localKey }) { project ->
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
              ProjectCard(
                project = project,
                onClick = { onOpenProject(project.id) },
                modifier = Modifier.widthIn(max = 680.dp),
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProjectCard(
  project: ProjectEntity,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = DevSphereTheme.colors
  val techs = remember(project.technologiesJson) { JsonCodec.decodeStrings(project.technologiesJson) }
  val roles = remember(project.requiredRolesJson) { JsonCodec.decodeStrings(project.requiredRolesJson) }

  DevSphereCard(
    onClick = onClick,
    modifier = modifier.testTag("project_card_${project.id}"),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      if (!project.coverUrl.isNullOrBlank()) {
        AsyncImage(
          model = project.coverUrl,
          contentDescription = "${project.title} cover",
          contentScale = ContentScale.Crop,
          modifier = Modifier
            .fillMaxWidth()
            .height(140.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.colorSurfaceElevated),
        )
        Spacer(modifier = Modifier.height(12.dp))
      }

      Row(verticalAlignment = Alignment.CenterVertically) {
        DevSphereAvatar(
          imageUrl = project.ownerAvatarUrl,
          displayName = project.ownerDisplayName,
          size = 34.dp,
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = project.title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.colorTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "by @${project.ownerUsername} · ${project.status.replace('_', ' ')}",
            style = MaterialTheme.typography.labelSmall,
            color = colors.colorTextSecondary,
          )
        }
        ProjectStatusBadge(status = project.membershipStatus, applicationsOpen = project.applicationsOpen)
      }

      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = TimeUtils.formatMentions(project.summary),
        style = MaterialTheme.typography.bodyMedium,
        color = colors.colorTextSecondary,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
      )

      if (techs.isNotEmpty()) {
        Spacer(modifier = Modifier.height(10.dp))
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          techs.take(4).forEach { tech ->
            DevSphereChip(label = tech)
          }
        }
      }

      Spacer(modifier = Modifier.height(10.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "${TimeUtils.formatCompactNumber(project.contributorCount)} contributors · ${TimeUtils.formatCompactNumber(project.followerCount)} followers",
          style = MaterialTheme.typography.labelSmall,
          color = colors.colorTextTertiary,
        )
        if (roles.isNotEmpty() && project.collaborationEnabled && project.applicationsOpen) {
          Text(
            text = "Roles: ${roles.take(2).joinToString(", ")}",
            style = MaterialTheme.typography.labelSmall,
            color = colors.colorAccent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
private fun ProjectStatusBadge(
  status: ProjectMembershipStatus,
  applicationsOpen: Boolean,
) {
  val label = when {
    status == ProjectMembershipStatus.OWNER -> "Owner"
    status == ProjectMembershipStatus.ADMIN -> "Admin"
    status == ProjectMembershipStatus.CONTRIBUTOR -> "Contributor"
    status == ProjectMembershipStatus.VIEWER -> "Member"
    status == ProjectMembershipStatus.INVITED -> "Invited"
    status == ProjectMembershipStatus.APPLICATION_PENDING -> "Pending"
    status == ProjectMembershipStatus.APPLICATION_DECLINED -> "Declined"
    status == ProjectMembershipStatus.PROJECT_PRIVATE_OR_UNAVAILABLE -> "Private"
    applicationsOpen -> "Open"
    else -> "Closed"
  }
  val highlighted = status.isMember() || status == ProjectMembershipStatus.INVITED || (status == ProjectMembershipStatus.NOT_MEMBER && applicationsOpen)
  DevSphereChip(label = label, selected = highlighted)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProjectDetailScreen(
  viewModel: ProjectDetailViewModel,
  repository: ProjectRepository,
  sessionMetadata: AuthSessionMetadata?,
  isOnline: Boolean,
  onBack: () -> Unit,
  onOpenApply: (String) -> Unit,
  onOpenWorkspace: (String) -> Unit,
  onOpenCodeIde: (ProjectEntity) -> Unit = {},
  onOpenProfile: (String) -> Unit,
  onRequireAuth: () -> Unit,
  onShowMessage: (String) -> Unit,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val project by viewModel.project.collectAsStateWithLifecycle()
  val colors = DevSphereTheme.colors
  val context = LocalContext.current
  val uriHandler = LocalUriHandler.current
  val scope = rememberCoroutineScope()
  val listState = rememberLazyListState()
  val isScrolled by remember {
    derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(colors.colorBackground)
      .navigationBarsPadding(),
  ) {
    DevSphereTopBar(
      title = project?.title ?: "Project",
      isScrolled = isScrolled,
      onBackClick = onBack,
      actions = {
        if (project?.visibility == "public") {
          IconButton(
            onClick = {
              val url = "https://devsphereio.netlify.app/projects/${project?.id}"
              val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "Check out ${project?.title} on DevSphere: $url")
              }
              context.startActivity(Intent.createChooser(intent, "Share project"))
            },
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(LucideIcons.Share2, contentDescription = "Share project", tint = colors.colorTextPrimary)
          }
        }
      },
    )
    OfflineStatusBanner(visible = !isOnline)

    val p = project
    if (p == null && state.loading) {
      Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DevSphereSkeletonCard()
        DevSphereSkeletonCard()
      }
    } else if (p == null) {
      DevSphereEmptyState(
        icon = LucideIcons.Lock,
        title = "Project unavailable",
        message = state.errorMessage ?: "This project is private or no longer available.",
        actionLabel = "Retry",
        onAction = viewModel::refresh,
      )
    } else {
      val techs = remember(p.technologiesJson) { JsonCodec.decodeStrings(p.technologiesJson) }
      val roles = remember(p.requiredRolesJson) { JsonCodec.decodeStrings(p.requiredRolesJson) }

      LazyColumn(
        state = listState,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize(),
      ) {
        item {
          Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            DevSphereCard(modifier = Modifier.widthIn(max = 680.dp)) {
              Column(modifier = Modifier.padding(16.dp)) {
                if (!p.coverUrl.isNullOrBlank()) {
                  AsyncImage(
                    model = p.coverUrl,
                    contentDescription = "${p.title} cover",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                      .fillMaxWidth()
                      .height(180.dp)
                      .clip(RoundedCornerShape(16.dp)),
                  )
                  Spacer(modifier = Modifier.height(14.dp))
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                  DevSphereAvatar(
                    imageUrl = p.ownerAvatarUrl,
                    displayName = p.ownerDisplayName,
                    size = 40.dp,
                  )
                  Spacer(modifier = Modifier.width(10.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = p.title,
                      style = MaterialTheme.typography.headlineSmall,
                      color = colors.colorTextPrimary,
                    )
                    TextButton(
                      onClick = { onOpenProfile(p.ownerUsername) },
                      contentPadding = PaddingValues(0.dp),
                    ) {
                      Text(
                        text = "Maintained by @${p.ownerUsername}",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.colorAccent,
                      )
                    }
                  }
                  ProjectStatusBadge(status = p.membershipStatus, applicationsOpen = p.applicationsOpen)
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                  text = p.summary,
                  style = MaterialTheme.typography.titleSmall,
                  color = colors.colorTextPrimary,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text = p.description,
                  style = MaterialTheme.typography.bodyMedium,
                  color = colors.colorTextSecondary,
                )

                if (techs.isNotEmpty()) {
                  Spacer(modifier = Modifier.height(12.dp))
                  Text("Tech Stack", style = MaterialTheme.typography.labelMedium, color = colors.colorTextTertiary)
                  Spacer(modifier = Modifier.height(6.dp))
                  FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    techs.forEach { DevSphereChip(label = it) }
                  }
                }

                if (roles.isNotEmpty()) {
                  Spacer(modifier = Modifier.height(12.dp))
                  Text("Needed Voluntary Roles", style = MaterialTheme.typography.labelMedium, color = colors.colorTextTertiary)
                  Spacer(modifier = Modifier.height(6.dp))
                  FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    roles.forEach { DevSphereChip(label = it, selected = true) }
                  }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                  if (!p.repositoryUrl.isNullOrBlank()) {
                    OutlinedButton(
                      onClick = { runCatching { uriHandler.openUri(p.repositoryUrl) } },
                      modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                      Icon(LucideIcons.Code2, contentDescription = null, modifier = Modifier.size(16.dp))
                      Spacer(modifier = Modifier.width(6.dp))
                      Text("Repository")
                    }
                  }
                  if (!p.demoUrl.isNullOrBlank()) {
                    OutlinedButton(
                      onClick = { runCatching { uriHandler.openUri(p.demoUrl) } },
                      modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                      Icon(LucideIcons.ExternalLink, contentDescription = null, modifier = Modifier.size(16.dp))
                      Spacer(modifier = Modifier.width(6.dp))
                      Text("Live Demo")
                    }
                  }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = colors.colorDivider)
                Spacer(modifier = Modifier.height(14.dp))

                // Authoritative Membership & Action Gate
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  when (p.membershipStatus) {
                    ProjectMembershipStatus.OWNER,
                    ProjectMembershipStatus.ADMIN,
                    ProjectMembershipStatus.CONTRIBUTOR,
                    ProjectMembershipStatus.VIEWER,
                    -> {
                      PrimaryActionButton(
                        text = "Open Workspace",
                        onClick = { onOpenWorkspace(p.id) },
                        modifier = Modifier
                          .weight(1f)
                          .testTag("project_open_workspace_btn"),
                      )
                      OutlinedButton(
                        onClick = { onOpenCodeIde(p) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                          .minimumInteractiveComponentSize()
                          .testTag("project_open_code_ide_btn"),
                      ) {
                        Icon(LucideIcons.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Code IDE")
                      }
                    }
                    ProjectMembershipStatus.INVITED -> {
                      PrimaryActionButton(
                        text = "Accept Invitation",
                        loading = state.actionLoading,
                        onClick = {
                          val invId = p.viewerInvitationId
                          if (invId.isNullOrBlank()) {
                            onShowMessage("Invitation details missing; refreshing project.")
                            viewModel.refresh()
                          } else {
                            viewModel.acceptInvitation(invId, onShowMessage)
                          }
                        },
                        modifier = Modifier
                          .weight(1f)
                          .testTag("project_accept_invite_btn"),
                      )
                      OutlinedButton(
                        onClick = {
                          p.viewerInvitationId?.let { viewModel.declineInvitation(it, onShowMessage) }
                        },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                      ) {
                        Text("Decline")
                      }
                    }
                    ProjectMembershipStatus.APPLICATION_PENDING -> {
                      OutlinedButton(
                        onClick = {
                          val appId = p.viewerApplicationId
                          if (!appId.isNullOrBlank()) {
                            scope.launch {
                              when (val res = repository.withdrawApplication(appId, p.id)) {
                                is AppResult.Success -> onShowMessage("Application withdrawn")
                                is AppResult.Error -> onShowMessage(res.message)
                              }
                            }
                          }
                        },
                        modifier = Modifier
                          .weight(1f)
                          .minimumInteractiveComponentSize()
                          .testTag("project_withdraw_app_btn"),
                      ) {
                        Text("Application Pending · Withdraw")
                      }
                    }
                    ProjectMembershipStatus.APPLICATION_DECLINED -> {
                      OutlinedButton(
                        onClick = {},
                        enabled = false,
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                      ) {
                        Text("Application Declined")
                      }
                    }
                    ProjectMembershipStatus.NOT_MEMBER -> {
                      if (p.collaborationEnabled && p.applicationsOpen) {
                        PrimaryActionButton(
                          text = "Apply to Contribute",
                          onClick = {
                            if (sessionMetadata == null) onRequireAuth() else onOpenApply(p.id)
                          },
                          modifier = Modifier
                            .weight(1f)
                            .testTag("project_apply_btn"),
                        )
                      } else {
                        OutlinedButton(
                          onClick = {},
                          enabled = false,
                          modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                        ) {
                          Text("Collaboration Closed")
                        }
                      }
                    }
                    ProjectMembershipStatus.COLLABORATION_CLOSED -> {
                      OutlinedButton(
                        onClick = {},
                        enabled = false,
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                      ) {
                        Text("Collaboration Closed")
                      }
                    }
                    ProjectMembershipStatus.PROJECT_PRIVATE_OR_UNAVAILABLE -> {
                      OutlinedButton(
                        onClick = {},
                        enabled = false,
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                      ) {
                        Text("Private Project")
                      }
                    }
                  }

                  OutlinedButton(
                    onClick = { viewModel.toggleFollow(onRequireAuth, onShowMessage) },
                    enabled = !state.actionLoading,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                      .minimumInteractiveComponentSize()
                      .testTag("project_follow_btn"),
                  ) {
                    Text(if (p.following) "Following" else "Follow")
                  }
                }
              }
            }
          }
        }

        if (state.members.isNotEmpty()) {
          item {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
              DevSphereCard(modifier = Modifier.widthIn(max = 680.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(LucideIcons.Users, contentDescription = null, tint = colors.colorAccent)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                      text = "Contributors (${state.members.size})",
                      style = MaterialTheme.typography.titleMedium,
                      color = colors.colorTextPrimary,
                    )
                  }
                  state.members.forEach { member ->
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      DevSphereAvatar(member.avatarUrl, member.displayName.ifBlank { member.username }, size = 34.dp)
                      Spacer(modifier = Modifier.width(10.dp))
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = member.displayName.ifBlank { member.username },
                          style = MaterialTheme.typography.titleSmall,
                          color = colors.colorTextPrimary,
                        )
                        Text(
                          text = "@${member.username}",
                          style = MaterialTheme.typography.labelSmall,
                          color = colors.colorTextSecondary,
                        )
                      }
                      DevSphereChip(label = member.role.replaceFirstChar { it.uppercase() })
                    }
                  }
                }
              }
            }
          }
        }

        if (state.activity.isNotEmpty()) {
          item {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
              Column(modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth()) {
                Text(
                  text = "Recent Public Updates",
                  style = MaterialTheme.typography.titleMedium,
                  color = colors.colorTextPrimary,
                )
              }
            }
          }
          items(state.activity, key = { it.id }) { update ->
            var showReactionPicker by remember { mutableStateOf(false) }
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
              DevSphereCard(modifier = Modifier.widthIn(max = 680.dp)) {
                Column(modifier = Modifier.padding(14.dp)) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                      text = "@${update.author.username}",
                      style = MaterialTheme.typography.labelLarge,
                      color = colors.colorAccent,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                      text = TimeUtils.relativeShort(update.createdAt),
                      style = MaterialTheme.typography.labelSmall,
                      color = colors.colorTextTertiary,
                    )
                  }
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(
                    text = update.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.colorTextPrimary,
                  )
                  Spacer(modifier = Modifier.height(8.dp))
                  ReactionBar(
                    reactions = update.reactions,
                    pickerVisible = showReactionPicker,
                    onTogglePicker = { showReactionPicker = !showReactionPicker },
                    onSelectEmoji = { emoji ->
                      viewModel.toggleActivityReaction(update.id, emoji, onRequireAuth, onShowMessage)
                    },
                    testTagPrefix = "proj_activity_reaction_${update.id}",
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProjectApplicationScreen(
  projectId: String,
  repository: ProjectRepository,
  onBack: () -> Unit,
  onSubmitted: () -> Unit,
  onShowMessage: (String) -> Unit,
) {
  val project by repository.observeProject(projectId).collectAsStateWithLifecycle(initialValue = null)
  val colors = DevSphereTheme.colors
  val scope = rememberCoroutineScope()

  val roleChoices = remember(project) {
    val roles = JsonCodec.decodeStrings(project?.requiredRolesJson)
    if (roles.isNotEmpty()) roles else listOf("Android", "Backend", "UI/UX", "QA", "Docs")
  }

  var selectedRole by remember(roleChoices) { mutableStateOf(roleChoices.first()) }
  var introduction by remember { mutableStateOf("") }
  var contributionPlan by remember { mutableStateOf("") }
  var skillsText by remember { mutableStateOf("") }
  var availability by remember { mutableStateOf("5-10 hrs/week") }
  var githubUrl by remember { mutableStateOf("") }
  var portfolioUrl by remember { mutableStateOf("") }
  var submitting by remember { mutableStateOf(false) }
  var errorText by remember { mutableStateOf<String?>(null) }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(colors.colorBackground)
      .navigationBarsPadding()
      .imePadding(),
  ) {
    DevSphereTopBar(title = "Apply to Contribute", onBackClick = onBack)

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      Column(
        modifier = Modifier
          .widthIn(max = 620.dp)
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        project?.let {
          DevSphereCard {
            Column(modifier = Modifier.padding(14.dp)) {
              Text(it.title, style = MaterialTheme.typography.titleMedium, color = colors.colorTextPrimary)
              Text(
                text = "Voluntary open collaboration with @${it.ownerUsername}",
                style = MaterialTheme.typography.bodySmall,
                color = colors.colorTextSecondary,
              )
            }
          }
        }

        Text("Role you want to contribute in", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          roleChoices.forEach { role ->
            DevSphereChip(
              label = role,
              selected = selectedRole == role,
              onClick = { selectedRole = role },
            )
          }
        }

        OutlinedTextField(
          value = introduction,
          onValueChange = { introduction = it },
          label = { Text("Introduction *") },
          placeholder = { Text("Tell the project owner about your background and relevant builds") },
          minLines = 3,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().testTag("apply_intro_input"),
        )

        OutlinedTextField(
          value = contributionPlan,
          onValueChange = { contributionPlan = it },
          label = { Text("Contribution Plan *") },
          placeholder = { Text("What concrete milestone or feature do you plan to help build?") },
          minLines = 3,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().testTag("apply_plan_input"),
        )

        OutlinedTextField(
          value = skillsText,
          onValueChange = { skillsText = it },
          label = { Text("Key Skills (comma-separated) *") },
          placeholder = { Text("Kotlin, Jetpack Compose, Room, GraphQL") },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().testTag("apply_skills_input"),
        )

        Text("Weekly Availability", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
          listOf("Flexible", "2-5 hrs/week", "5-10 hrs/week", "10+ hrs/week").forEach { opt ->
            DevSphereChip(
              label = opt,
              selected = availability == opt,
              onClick = { availability = opt },
            )
          }
        }

        OutlinedTextField(
          value = githubUrl,
          onValueChange = { githubUrl = it },
          label = { Text("GitHub URL (optional)") },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
          value = portfolioUrl,
          onValueChange = { portfolioUrl = it },
          label = { Text("Portfolio URL (optional)") },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth(),
        )

        errorText?.let {
          Text(text = it, style = MaterialTheme.typography.bodySmall, color = colors.colorError)
        }

        Spacer(modifier = Modifier.height(4.dp))
        PrimaryActionButton(
          text = "Submit Application",
          loading = submitting,
          enabled = introduction.trim().length >= 10 && contributionPlan.trim().length >= 10,
          onClick = {
            if (submitting) return@PrimaryActionButton
            scope.launch {
              submitting = true
              errorText = null
              try {
                val skills = skillsText.split(",").map { it.trim() }.filter { it.isNotBlank() }
                  .ifEmpty { listOf(selectedRole) }
                when (
                  val res = repository.applyToProject(
                    projectId = projectId,
                    role = selectedRole,
                    introduction = introduction,
                    contributionPlan = contributionPlan,
                    skills = skills,
                    availability = availability,
                    githubUrl = githubUrl,
                    portfolioUrl = portfolioUrl,
                    message = null,
                  )
                ) {
                  is AppResult.Success -> {
                    onShowMessage("Application sent to project owner!")
                    onSubmitted()
                  }
                  is AppResult.Error -> {
                    if (res.httpStatus == 409) {
                      onShowMessage("Application already active — synced status.")
                      onSubmitted()
                    } else {
                      errorText = res.message
                    }
                  }
                }
              } catch (ce: CancellationException) {
                throw ce
              } catch (t: Throwable) {
                errorText = t.localizedMessage ?: "Failed to submit application."
              } finally {
                submitting = false
              }
            }
          },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("apply_submit_btn"),
        )
        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }
}

@Composable
fun MyApplicationsScreen(
  repository: ProjectRepository,
  onBack: () -> Unit,
  onOpenProject: (String) -> Unit,
  onShowMessage: (String) -> Unit,
) {
  val colors = DevSphereTheme.colors
  val scope = rememberCoroutineScope()
  var loading by remember { mutableStateOf(true) }
  var apps by remember { mutableStateOf<List<ProjectApplicationDto>>(emptyList()) }
  var errorText by remember { mutableStateOf<String?>(null) }

  fun reload() {
    scope.launch {
      loading = true
      errorText = null
      try {
        when (val res = repository.getMyApplications()) {
          is AppResult.Success -> {
            apps = res.data
          }
          is AppResult.Error -> {
            errorText = res.message
          }
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        errorText = t.localizedMessage ?: "Failed to load applications."
      } finally {
        loading = false
      }
    }
  }

  LaunchedEffect(Unit) { reload() }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(colors.colorBackground)
      .navigationBarsPadding(),
  ) {
    DevSphereTopBar(title = "My Applications", onBackClick = onBack)

    LazyColumn(
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier.fillMaxSize(),
    ) {
      errorText?.let { msg ->
        item { DevSphereInlineError(message = msg, onRetry = ::reload) }
      }

      if (loading && apps.isEmpty()) {
        items(3) { DevSphereSkeletonCard() }
      } else if (apps.isEmpty()) {
        item {
          DevSphereEmptyState(
            icon = LucideIcons.FolderGit2,
            title = "No project applications yet",
            message = "Explore open projects and apply to collaborate with other developers.",
          )
        }
      } else {
        items(apps, key = { it.id.ifBlank { it.applicationId ?: it.projectId } }) { app ->
          val appId = app.id.ifBlank { app.applicationId.orEmpty() }
          DevSphereCard(onClick = { onOpenProject(app.projectId) }) {
            Column(modifier = Modifier.padding(16.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = app.projectTitle ?: "Project #${app.projectId.take(6)}",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.colorTextPrimary,
                  )
                  Text(
                    text = "Role: ${app.role} · ${app.availability}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.colorTextSecondary,
                  )
                }
                DevSphereChip(
                  label = app.status.replaceFirstChar { it.uppercase() },
                  selected = app.status.equals("accepted", true) || app.status.equals("pending", true),
                )
              }
              Spacer(modifier = Modifier.height(8.dp))
              Text(
                text = app.contributionPlan,
                style = MaterialTheme.typography.bodySmall,
                color = colors.colorTextSecondary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
              )
              if (app.status.equals("pending", true) && appId.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                  onClick = {
                    scope.launch {
                      when (val res = repository.withdrawApplication(appId, app.projectId)) {
                        is AppResult.Success -> {
                          onShowMessage("Application withdrawn")
                          reload()
                        }
                        is AppResult.Error -> onShowMessage(res.message)
                      }
                    }
                  },
                  modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                  Text("Withdraw Application")
                }
              } else if (app.status.equals("accepted", true)) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Icon(LucideIcons.CheckCircle2, contentDescription = null, tint = colors.colorSuccess, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Tap card to enter project workspace", style = MaterialTheme.typography.labelMedium, color = colors.colorSuccess)
                }
              }
            }
          }
        }
      }
    }
  }
}
