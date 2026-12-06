package com.example.core.designsystem

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.DevSphereTheme

enum class MainNavTab(
  val routeKey: String,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
) {
  HOME("home", "Home", LucideIcons.Home, LucideIcons.Home),
  COMMUNITIES("communities", "Groups", LucideIcons.Users, LucideIcons.Users),
  CREATE("create", "Create", LucideIcons.PlusCircle, LucideIcons.PlusCircle),
  MESSAGES("messages", "Messages", LucideIcons.MessageCircle, LucideIcons.MessageCircle),
  PROFILE("profile", "Profile", LucideIcons.User, LucideIcons.User),
}

/**
 * The ONLY Liquid Glass component in DevSphere Mobile.
 * Centered floating translucent capsule above the system navigation inset.
 * Honors Settings -> Reduce Transparency / Performance mode.
 */
@Composable
fun LiquidGlassBottomNav(
  selectedTab: MainNavTab,
  unreadMessagesCount: Int,
  onSelectTab: (MainNavTab) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = DevSphereTheme.colors
  val reduceTransparency = DevSphereTheme.reduceTransparency
  val shape = RoundedCornerShape(32.dp)

  Box(
    modifier = modifier
      .fillMaxWidth()
      .windowInsetsPadding(WindowInsets.navigationBars)
      .padding(horizontal = 16.dp, vertical = 10.dp),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier = Modifier
        .widthIn(max = 520.dp)
        .fillMaxWidth()
        .shadow(
          elevation = if (reduceTransparency) 4.dp else 10.dp,
          shape = shape,
          ambientColor = colors.colorScrim,
          spotColor = colors.colorScrim,
        )
        .clip(shape),
    ) {
      // Dedicated glass material backdrop layer (blurred only when API >= 31 and transparency allowed)
      val glassBackgroundColor = if (reduceTransparency) {
        colors.colorSurface
      } else {
        colors.colorBottomNavGlass
      }

      Box(
        modifier = Modifier
          .matchParentSize()
          .then(
            if (!reduceTransparency && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
              Modifier.graphicsLayer {
                renderEffect = RenderEffect.createBlurEffect(24f, 24f, Shader.TileMode.CLAMP)
                  .asComposeRenderEffect()
              }
            } else {
              Modifier
            },
          )
          .background(glassBackgroundColor),
      )

      // Crisp specular highlight rim & border overlay (never blurred)
      Box(
        modifier = Modifier
          .matchParentSize()
          .background(
            Brush.verticalGradient(
              colors = listOf(
                if (reduceTransparency) Color.Transparent else colors.colorBottomNavGlassSheen,
                Color.Transparent,
              ),
            ),
          )
          .border(
            width = 1.dp,
            color = if (reduceTransparency) colors.colorDivider else colors.colorBottomNavGlassBorder,
            shape = shape,
          ),
      )

      // Crisp foreground navigation items
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        MainNavTab.entries.forEach { tab ->
          val isSelected = tab == selectedTab
          val isCreate = tab == MainNavTab.CREATE
          val pillColor by animateColorAsState(
            targetValue = when {
              isCreate -> colors.colorAccentContainer
              isSelected -> colors.colorAccentContainer
              else -> Color.Transparent
            },
            label = "nav_pill_${tab.routeKey}",
          )
          val contentTint by animateColorAsState(
            targetValue = when {
              isCreate -> colors.colorAccent
              isSelected -> colors.colorAccent
              else -> colors.colorTextSecondary
            },
            label = "nav_tint_${tab.routeKey}",
          )

          val interactionSource = remember { MutableInteractionSource() }
          Box(
            modifier = Modifier
              .weight(1f)
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(24.dp))
              .background(pillColor)
              .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                role = Role.Tab,
                onClick = { onSelectTab(tab) },
              )
              .padding(vertical = 6.dp, horizontal = 4.dp)
              .testTag("bottom_nav_${tab.routeKey}"),
            contentAlignment = Alignment.Center,
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Center,
            ) {
              Box(contentAlignment = Alignment.TopEnd) {
                Icon(
                  imageVector = if (isSelected || isCreate) tab.selectedIcon else tab.unselectedIcon,
                  contentDescription = tab.label,
                  tint = contentTint,
                  modifier = Modifier.size(if (isCreate) 24.dp else 22.dp),
                )
                if (tab == MainNavTab.MESSAGES && unreadMessagesCount > 0) {
                  Box(
                    modifier = Modifier
                      .offset(x = 6.dp, y = (-4).dp)
                      .size(if (unreadMessagesCount > 9) 18.dp else 16.dp)
                      .clip(CircleShape)
                      .background(colors.colorError),
                    contentAlignment = Alignment.Center,
                  ) {
                    Text(
                      text = if (unreadMessagesCount > 99) "99+" else unreadMessagesCount.toString(),
                      style = MaterialTheme.typography.labelSmall,
                      color = Color.White,
                      maxLines = 1,
                    )
                  }
                }
              }
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text = tab.label,
                style = MaterialTheme.typography.labelSmall,
                color = contentTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }
    }
  }
}
