package com.example.feature.search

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.designsystem.DevSphereAvatar
import com.example.core.designsystem.DevSphereCard
import com.example.core.designsystem.DevSphereChip
import com.example.core.designsystem.DevSphereEmptyState
import com.example.core.designsystem.DevSphereInlineError
import com.example.core.designsystem.DevSphereSkeletonCard
import com.example.core.designsystem.DevSphereTopBar
import com.example.core.designsystem.LucideIcons
import com.example.core.designsystem.OfflineStatusBanner
import com.example.ui.theme.DevSphereTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
  viewModel: SearchViewModel,
  initialQuery: String = "",
  isOnline: Boolean,
  onBack: () -> Unit,
  onOpenProfile: (String) -> Unit,
  onOpenProject: (String) -> Unit,
  onOpenCommunity: (String) -> Unit,
  onOpenPost: (String) -> Unit,
  onShowMessage: (String) -> Unit,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val history by viewModel.history.collectAsStateWithLifecycle()
  val colors = DevSphereTheme.colors

  LaunchedEffect(initialQuery) {
    if (initialQuery.isNotBlank() && state.query.isBlank()) {
      viewModel.submitImmediateSearch(initialQuery)
    }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(colors.colorBackground)
      .navigationBarsPadding()
      .imePadding(),
  ) {
    DevSphereTopBar(
      title = "Explore & Search",
      onBackClick = onBack,
      actions = {
        IconButton(
          onClick = { viewModel.resetRecommendations(onShowMessage) },
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Icon(LucideIcons.RefreshCw, contentDescription = "Reset recommendations", tint = colors.colorTextPrimary)
        }
      },
    )
    OfflineStatusBanner(visible = !isOnline)

    LazyColumn(
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier.fillMaxSize(),
    ) {
      item {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
          Column(modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth()) {
            OutlinedTextField(
              value = state.query,
              onValueChange = viewModel::onQueryChange,
              singleLine = true,
              shape = RoundedCornerShape(16.dp),
              placeholder = { Text("Search developers, projects, communities, tags...") },
              leadingIcon = { Icon(LucideIcons.Search, contentDescription = null) },
              trailingIcon = {
                if (state.query.isNotBlank()) {
                  IconButton(onClick = { viewModel.onQueryChange("") }) {
                    Icon(LucideIcons.X, contentDescription = "Clear search")
                  }
                }
              },
              modifier = Modifier
                .fillMaxWidth()
                .testTag("search_main_input"),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
              modifier = Modifier.horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              listOf(
                null to "All",
                "developer" to "Developers",
                "project" to "Projects",
                "community" to "Communities",
                "post" to "Posts",
              ).forEach { (key, label) ->
                DevSphereChip(
                  label = label,
                  selected = state.selectedType == key,
                  onClick = { viewModel.selectType(key) },
                  modifier = Modifier.testTag("search_filter_${key ?: "all"}"),
                )
              }
            }
          }
        }
      }

      state.errorMessage?.let { msg ->
        item { DevSphereInlineError(message = msg, onRetry = { viewModel.submitImmediateSearch() }) }
      }

      if (state.query.isBlank()) {
        val activeType = state.selectedType
        val showHistoryAndTopics = activeType == null
        val visibleDevs = if (activeType == null || activeType == "developer") state.discoverDevelopers else emptyList()
        val visibleProjs = if (activeType == null || activeType == "project") state.discoverProjects else emptyList()
        val visibleComms = if (activeType == null || activeType == "community") state.discoverCommunities else emptyList()
        val visiblePosts = if (activeType == "post" || activeType == null) state.discoverPosts else emptyList()

        if (showHistoryAndTopics && history.isNotEmpty()) {
          item {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
              Column(modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth()) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(LucideIcons.History, contentDescription = null, tint = colors.colorTextSecondary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Recent Searches", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
                  }
                  TextButton(onClick = viewModel::clearHistory) {
                    Text("Clear")
                  }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  history.take(8).forEach { entry ->
                    DevSphereChip(
                      label = entry.query,
                      onClick = { viewModel.submitImmediateSearch(entry.query) },
                    )
                  }
                }
              }
            }
          }
        }

        if (showHistoryAndTopics && state.discoverTopics.isNotEmpty()) {
          item {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
              Column(modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth()) {
                Text("Trending Topics", style = MaterialTheme.typography.titleMedium, color = colors.colorTextPrimary)
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  state.discoverTopics.take(12).forEach { topic ->
                    DevSphereChip(
                      label = "#${topic.label}",
                      onClick = { viewModel.submitImmediateSearch(topic.label) },
                    )
                  }
                }
              }
            }
          }
        }

        if (visibleDevs.isNotEmpty()) {
          item {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
              Text(
                text = "Suggested Developers",
                style = MaterialTheme.typography.titleMedium,
                color = colors.colorTextPrimary,
                modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
              )
            }
          }
          items(visibleDevs.take(if (activeType == "developer") 20 else 6), key = { "dev_${it.id}" }) { dev ->
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
              DevSphereCard(
                onClick = { onOpenProfile(dev.username) },
                modifier = Modifier.widthIn(max = 680.dp),
              ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                  DevSphereAvatar(dev.avatarUrl, dev.displayName.ifBlank { dev.username }, size = 42.dp)
                  Spacer(modifier = Modifier.width(12.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(dev.displayName.ifBlank { dev.username }, style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
                    Text("@${dev.username}", style = MaterialTheme.typography.labelSmall, color = colors.colorAccent)
                    dev.bio?.takeIf { it.isNotBlank() }?.let {
                      Text(it, style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary, maxLines = 1)
                    }
                  }
                  IconButton(
                    onClick = { viewModel.hideRecommendation("developer", dev.id, onShowMessage) },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                  ) {
                    Icon(LucideIcons.X, contentDescription = "Not interested", tint = colors.colorTextTertiary, modifier = Modifier.size(18.dp))
                  }
                }
              }
            }
          }
        }

        if (visibleProjs.isNotEmpty()) {
          item {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
              Text(
                text = "Recommended Projects",
                style = MaterialTheme.typography.titleMedium,
                color = colors.colorTextPrimary,
                modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
              )
            }
          }
          items(visibleProjs.take(if (activeType == "project") 20 else 5), key = { "proj_${it.id}" }) { proj ->
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
              DevSphereCard(
                onClick = { onOpenProject(proj.id) },
                modifier = Modifier.widthIn(max = 680.dp),
              ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(proj.title, style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
                    Text(proj.summary, style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary, maxLines = 2)
                  }
                  IconButton(
                    onClick = { viewModel.hideRecommendation("project", proj.id, onShowMessage) },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                  ) {
                    Icon(LucideIcons.X, contentDescription = "Not interested", tint = colors.colorTextTertiary, modifier = Modifier.size(18.dp))
                  }
                }
              }
            }
          }
        }

        if (visibleComms.isNotEmpty()) {
          item {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
              Text(
                text = "Recommended Communities",
                style = MaterialTheme.typography.titleMedium,
                color = colors.colorTextPrimary,
                modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
              )
            }
          }
          items(visibleComms.take(if (activeType == "community") 20 else 5), key = { "comm_${it.id}" }) { comm ->
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
              DevSphereCard(
                onClick = { onOpenCommunity(comm.id) },
                modifier = Modifier.widthIn(max = 680.dp),
              ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(comm.name, style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
                    Text("${com.example.core.common.TimeUtils.formatCompactNumber(comm.memberCount)} members · ${comm.description}", style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary, maxLines = 1)
                  }
                }
              }
            }
          }
        }

        if (visiblePosts.isNotEmpty() && (activeType == "post" || (visibleDevs.isEmpty() && visibleProjs.isEmpty() && visibleComms.isEmpty()))) {
          item {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
              Text(
                text = "Recent Posts",
                style = MaterialTheme.typography.titleMedium,
                color = colors.colorTextPrimary,
                modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
              )
            }
          }
          items(visiblePosts.take(20), key = { "disc_post_${it.id}" }) { post ->
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
              DevSphereCard(onClick = { onOpenPost(post.id) }, modifier = Modifier.widthIn(max = 680.dp)) {
                Column(modifier = Modifier.padding(14.dp)) {
                  val authorLabel = when {
                    post.author.username.isNotBlank() -> "@${post.author.username}"
                    post.author.displayName.isNotBlank() -> post.author.displayName
                    else -> "DevSphere Member"
                  }
                  Text(authorLabel, style = MaterialTheme.typography.labelLarge, color = colors.colorAccent)
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(post.text, style = MaterialTheme.typography.bodyMedium, color = colors.colorTextPrimary, maxLines = 3)
                }
              }
            }
          }
        }

        val hasDiscoveryItems = visibleDevs.isNotEmpty() ||
          visibleProjs.isNotEmpty() ||
          visibleComms.isNotEmpty() ||
          (activeType == "post" && visiblePosts.isNotEmpty()) ||
          (showHistoryAndTopics && (history.isNotEmpty() || state.discoverTopics.isNotEmpty()))
        if (!state.discovering && !hasDiscoveryItems) {
          item {
            DevSphereEmptyState(
              icon = LucideIcons.Compass,
              title = "No items in this category yet",
              message = "Try entering a search term above or switch to another filter.",
            )
          }
        } else if (state.discovering && !hasDiscoveryItems) {
          items(3) { DevSphereSkeletonCard() }
        }
      } else if (state.searching) {
        items(3) { DevSphereSkeletonCard() }
      } else {
        val filtered = filterSearchResponseByType(state.searchResponse, state.selectedType)
        if (!filtered.hasAny) {
          item {
            DevSphereEmptyState(
              icon = LucideIcons.Compass,
              title = "No results found",
              message = "Try a different keyword, technology tag, or switch search filters.",
            )
          }
        } else {
          items(filtered.developers, key = { "res_dev_${it.id}" }) { dev ->
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
              DevSphereCard(onClick = { onOpenProfile(dev.username) }, modifier = Modifier.widthIn(max = 680.dp)) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                  DevSphereAvatar(dev.avatarUrl, dev.displayName.ifBlank { dev.username }, size = 40.dp)
                  Spacer(modifier = Modifier.width(12.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(dev.displayName.ifBlank { dev.username }, style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
                    Text("@${dev.username}", style = MaterialTheme.typography.labelSmall, color = colors.colorAccent)
                  }
                  DevSphereChip(label = "Developer")
                }
              }
            }
          }
          items(filtered.projects, key = { "res_proj_${it.id}" }) { proj ->
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
              DevSphereCard(onClick = { onOpenProject(proj.id) }, modifier = Modifier.widthIn(max = 680.dp)) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(proj.title, style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
                    Text(proj.summary, style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary, maxLines = 2)
                  }
                  DevSphereChip(label = "Project")
                }
              }
            }
          }
          items(filtered.communities, key = { "res_comm_${it.id}" }) { comm ->
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
              DevSphereCard(onClick = { onOpenCommunity(comm.id) }, modifier = Modifier.widthIn(max = 680.dp)) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(comm.name, style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
                    Text(comm.description, style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary, maxLines = 2)
                  }
                  DevSphereChip(label = "Community")
                }
              }
            }
          }
          items(filtered.posts, key = { "res_post_${it.id}" }) { post ->
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
              DevSphereCard(onClick = { onOpenPost(post.id) }, modifier = Modifier.widthIn(max = 680.dp)) {
                Column(modifier = Modifier.padding(14.dp)) {
                  val authorLabel = when {
                    post.author.username.isNotBlank() -> "@${post.author.username}"
                    post.author.displayName.isNotBlank() -> post.author.displayName
                    else -> "DevSphere Member"
                  }
                  Text(authorLabel, style = MaterialTheme.typography.labelLarge, color = colors.colorAccent)
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(post.text, style = MaterialTheme.typography.bodyMedium, color = colors.colorTextPrimary, maxLines = 3)
                }
              }
            }
          }
          items(filtered.unified, key = { "res_uni_${it.type}_${it.id}" }) { item ->
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
              DevSphereCard(
                onClick = {
                  when (normalizeSearchFilterType(item.type)) {
                    "developer" -> onOpenProfile(item.metadata["username"] ?: item.id)
                    "project" -> onOpenProject(item.id)
                    "community" -> onOpenCommunity(item.id)
                    "post" -> onOpenPost(item.id)
                    else -> viewModel.submitImmediateSearch(item.title)
                  }
                },
                modifier = Modifier.widthIn(max = 680.dp),
              ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                  DevSphereAvatar(item.avatarUrl, item.title, size = 38.dp)
                  Spacer(modifier = Modifier.width(12.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
                    item.subtitle?.let {
                      Text(it, style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary, maxLines = 1)
                    }
                  }
                  DevSphereChip(label = item.type.replaceFirstChar { it.uppercase() })
                }
              }
            }
          }
        }
      }
    }
  }
}
