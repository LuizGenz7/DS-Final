package com.example.feature.splash

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.CodeTextStyle
import com.example.ui.theme.DevSphereTheme
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

/**
 * Branded launch experience matching the native Android 12+ SplashScreen background (#121C26)
 * for a seamless transition into DevSphere.
 */
@Composable
fun DevSphereSplashScreen(
  reduceMotion: Boolean,
  onFinished: () -> Unit,
) {
  val logoScale = remember { Animatable(if (reduceMotion) 1f else 0.82f) }
  val logoAlpha = remember { Animatable(if (reduceMotion) 1f else 0f) }
  val progressAnim = remember { Animatable(if (reduceMotion) 1f else 0f) }
  var showWordmark by remember { mutableStateOf(reduceMotion) }
  var showFooter by remember { mutableStateOf(reduceMotion) }

  LaunchedEffect(reduceMotion) {
    if (reduceMotion) {
      delay(480L)
      onFinished()
      return@LaunchedEffect
    }

    logoAlpha.animateTo(1f, animationSpec = tween(durationMillis = 280))
    logoScale.animateTo(
      targetValue = 1f,
      animationSpec = spring(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMediumLow,
      ),
    )
    showWordmark = true
    delay(140L)
    showFooter = true
    progressAnim.animateTo(
      targetValue = 1f,
      animationSpec = tween(durationMillis = 720, easing = FastOutSlowInEasing),
    )
    delay(160L)
    onFinished()
  }

  val infiniteTransition = rememberInfiniteTransition(label = "splash_orbit")
  val orbitAngle by infiniteTransition.animateFloat(
    initialValue = 0f,
    targetValue = 360f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 9000, easing = LinearEasing),
      repeatMode = RepeatMode.Restart,
    ),
    label = "orbit_rotation",
  )

  val splashBgTop = Color(0xFF121C26)
  val splashBgBottom = Color(0xFF0A0F18)
  val cobaltGlow = Color(0xFF6E8BFF)
  val cyanGlow = Color(0xFF38BDF8)
  val textPrimary = Color(0xFFF1F4F9)
  val textSecondary = Color(0xFFA6B0C2)

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          colors = listOf(splashBgTop, Color(0xFF0E1522), splashBgBottom),
        ),
      )
      .testTag("splash_screen"),
  ) {
    // Subtle technical grid & radial glow atmosphere
    Canvas(modifier = Modifier.fillMaxSize()) {
      val center = Offset(size.width * 0.5f, size.height * 0.44f)
      val minDim = size.minDimension

      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(
            cobaltGlow.copy(alpha = 0.22f),
            cyanGlow.copy(alpha = 0.08f),
            Color.Transparent,
          ),
          center = center,
          radius = minDim * 0.68f,
        ),
        center = center,
        radius = minDim * 0.68f,
      )

      // Subtle architectural blueprint dot matrix
      val step = 36.dp.toPx()
      val dotRadius = 1.dp.toPx()
      var x = step * 0.5f
      while (x < size.width) {
        var y = step * 0.5f
        while (y < size.height) {
          drawCircle(
            color = Color.White.copy(alpha = 0.035f),
            radius = dotRadius,
            center = Offset(x, y),
          )
          y += step
        }
        x += step
      }

      // Faint concentric geometric rings behind emblem
      drawCircle(
        color = cobaltGlow.copy(alpha = 0.12f),
        radius = 128.dp.toPx(),
        center = center,
        style = Stroke(width = 1.dp.toPx()),
      )
      drawCircle(
        color = cyanGlow.copy(alpha = 0.08f),
        radius = 168.dp.toPx(),
        center = center,
        style = Stroke(width = 1.dp.toPx()),
      )
    }

    // Center hero lockup
    Column(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .navigationBarsPadding()
        .padding(horizontal = 32.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Spacer(modifier = Modifier.weight(1f))

      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(164.dp)
          .alpha(logoAlpha.value)
          .scale(logoScale.value),
      ) {
        // Rotating orbital arc + satellite node
        Canvas(modifier = Modifier.fillMaxSize()) {
          val radius = size.minDimension * 0.44f
          val cx = size.width / 2f
          val cy = size.height / 2f
          val rotationDeg = if (reduceMotion) 32f else orbitAngle

          rotate(degrees = rotationDeg, pivot = Offset(cx, cy)) {
            drawArc(
              brush = Brush.sweepGradient(
                colors = listOf(
                  Color.Transparent,
                  cobaltGlow.copy(alpha = 0.75f),
                  cyanGlow.copy(alpha = 0.9f),
                  Color.Transparent,
                ),
              ),
              startAngle = 15f,
              sweepAngle = 140f,
              useCenter = false,
              style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
            )
            drawArc(
              color = cobaltGlow.copy(alpha = 0.35f),
              startAngle = 200f,
              sweepAngle = 95f,
              useCenter = false,
              style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round),
            )
            val rad = Math.toRadians(155.0)
            val nodeX = cx + (radius + 9.dp.toPx()) * cos(rad).toFloat()
            val nodeY = cy + (radius + 9.dp.toPx()) * sin(rad).toFloat()
            drawCircle(
              color = cyanGlow,
              radius = 4.dp.toPx(),
              center = Offset(nodeX, nodeY),
            )
          }
        }

        Box(
          modifier = Modifier
            .size(104.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(Color(0xFF162130))
            .border(
              width = 1.5.dp,
              brush = Brush.linearGradient(
                colors = listOf(
                  cobaltGlow.copy(alpha = 0.65f),
                  cyanGlow.copy(alpha = 0.35f),
                ),
              ),
              shape = RoundedCornerShape(28.dp),
            ),
          contentAlignment = Alignment.Center,
        ) {
          Image(
            painter = painterResource(id = R.drawable.ic_devsphere_foreground_1796345110772),
            contentDescription = stringResource(R.string.app_name),
            contentScale = ContentScale.Crop,
            modifier = Modifier
              .size(96.dp)
              .clip(RoundedCornerShape(24.dp)),
          )
        }
      }

      Spacer(modifier = Modifier.height(26.dp))

      AnimatedVisibility(
        visible = showWordmark,
        enter = fadeIn(tween(320)) + slideInVertically(tween(320)) { it / 3 },
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.displayLarge.copy(
              fontWeight = FontWeight.Bold,
              letterSpacing = (-0.5).sp,
            ),
            color = textPrimary,
            modifier = Modifier.testTag("splash_title"),
          )
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = stringResource(R.string.tagline),
            style = MaterialTheme.typography.bodyLarge,
            color = textSecondary,
            textAlign = TextAlign.Center,
          )
        }
      }

      Spacer(modifier = Modifier.weight(1f))

      AnimatedVisibility(
        visible = showFooter,
        enter = fadeIn(tween(260)),
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.padding(bottom = 28.dp),
        ) {
          Box(
            modifier = Modifier
              .width(136.dp)
              .height(3.dp)
              .clip(CircleShape)
              .background(Color.White.copy(alpha = 0.1f)),
          ) {
            Box(
              modifier = Modifier
                .fillMaxWidth(progressAnim.value.coerceIn(0.08f, 1f))
                .fillMaxHeight()
                .clip(CircleShape)
                .background(
                  Brush.horizontalGradient(
                    colors = listOf(cobaltGlow, cyanGlow),
                  ),
                ),
            )
          }
          Spacer(modifier = Modifier.height(14.dp))
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Box(
              modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(cyanGlow),
            )
            Text(
              text = stringResource(R.string.splash_status_label),
              style = CodeTextStyle.copy(
                fontSize = 11.sp,
                letterSpacing = 1.4.sp,
              ),
              color = textSecondary.copy(alpha = 0.85f),
            )
          }
        }
      }
    }
  }
}
