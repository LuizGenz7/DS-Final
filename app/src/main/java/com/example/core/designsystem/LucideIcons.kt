package com.example.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Complete Lucide icon set (24x24 grid, 2f rounded stroke) for DevSphere.
 */
object LucideIcons {

  private val strokeColor = SolidColor(Color.Black)

  private fun builder(name: String): ImageVector.Builder =
    ImageVector.Builder(
      name = "Lucide$name",
      defaultWidth = 24.dp,
      defaultHeight = 24.dp,
      viewportWidth = 24f,
      viewportHeight = 24f,
    )

  private fun ImageVector.Builder.strokePath(block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit): ImageVector.Builder =
    path(
      stroke = strokeColor,
      strokeLineWidth = 2f,
      strokeLineCap = StrokeCap.Round,
      strokeLineJoin = StrokeJoin.Round,
      pathBuilder = block,
    )

  private fun ImageVector.Builder.filledPath(block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit): ImageVector.Builder =
    path(
      fill = strokeColor,
      stroke = strokeColor,
      strokeLineWidth = 2f,
      strokeLineCap = StrokeCap.Round,
      strokeLineJoin = StrokeJoin.Round,
      pathBuilder = block,
    )

  val Home: ImageVector by lazy {
    builder("Home")
      .strokePath {
        moveTo(15f, 21f)
        verticalLineToRelative(-8f)
        arcToRelative(1f, 1f, 0f, false, false, -1f, -1f)
        horizontalLineToRelative(-4f)
        arcToRelative(1f, 1f, 0f, false, false, -1f, 1f)
        verticalLineToRelative(8f)
      }
      .strokePath {
        moveTo(3f, 10f)
        arcToRelative(2f, 2f, 0f, false, true, 0.709f, -1.528f)
        lineToRelative(7f, -5.999f)
        arcToRelative(2f, 2f, 0f, false, true, 2.582f, 0f)
        lineToRelative(7f, 5.999f)
        arcTo(2f, 2f, 0f, false, true, 21f, 10f)
        verticalLineToRelative(9f)
        arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
        horizontalLineTo(5f)
        arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
        close()
      }.build()
  }

  val Users: ImageVector by lazy {
    builder("Users")
      .strokePath {
        moveTo(16f, 21f)
        verticalLineToRelative(-2f)
        arcToRelative(4f, 4f, 0f, false, false, -4f, -4f)
        horizontalLineTo(6f)
        arcToRelative(4f, 4f, 0f, false, false, -4f, 4f)
        verticalLineToRelative(2f)
      }
      .strokePath {
        moveTo(16f, 3.128f)
        arcToRelative(4f, 4f, 0f, false, true, 0f, 7.744f)
      }
      .strokePath {
        moveTo(22f, 21f)
        verticalLineToRelative(-2f)
        arcToRelative(4f, 4f, 0f, false, false, -3f, -3.87f)
      }
      .strokePath {
        moveTo(9f, 11f)
        arcToRelative(4f, 4f, 0f, true, false, 0f, -8f)
        arcToRelative(4f, 4f, 0f, false, false, 0f, 8f)
        close()
      }.build()
  }

  val PlusCircle: ImageVector by lazy {
    builder("PlusCircle")
      .strokePath {
        moveTo(12f, 22f)
        arcToRelative(10f, 10f, 0f, true, false, 0f, -20f)
        arcToRelative(10f, 10f, 0f, false, false, 0f, 20f)
        close()
      }
      .strokePath {
        moveTo(8f, 12f)
        horizontalLineToRelative(8f)
        moveTo(12f, 8f)
        verticalLineToRelative(8f)
      }.build()
  }

  val MessageCircle: ImageVector by lazy {
    builder("MessageCircle")
      .strokePath {
        moveTo(7.9f, 20f)
        arcTo(9f, 9f, 0f, true, false, 4f, 16.1f)
        lineTo(2f, 22f)
        close()
      }.build()
  }

  val MessageSquareDot: ImageVector by lazy {
    builder("MessageSquareDot")
      .strokePath {
        moveTo(11.7f, 3f)
        horizontalLineTo(5f)
        arcToRelative(2f, 2f, 0f, false, false, -2f, 2f)
        verticalLineToRelative(16f)
        lineToRelative(4f, -4f)
        horizontalLineToRelative(12f)
        arcToRelative(2f, 2f, 0f, false, false, 2f, -2f)
        verticalLineToRelative(-2.7f)
      }
      .strokePath {
        moveTo(18f, 9f)
        arcToRelative(3f, 3f, 0f, true, false, 0f, -6f)
        arcToRelative(3f, 3f, 0f, false, false, 0f, 6f)
        close()
      }.build()
  }

  val MessagesSquare: ImageVector by lazy {
    builder("MessagesSquare")
      .strokePath {
        moveTo(14f, 9f)
        arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
        horizontalLineTo(6f)
        lineToRelative(-4f, 4f)
        verticalLineTo(4f)
        curveToRelative(0f, -1.1f, 0.9f, -2f, 2f, -2f)
        horizontalLineToRelative(8f)
        arcToRelative(2f, 2f, 0f, false, true, 2f, 2f)
        close()
      }
      .strokePath {
        moveTo(18f, 9f)
        horizontalLineToRelative(2f)
        arcToRelative(2f, 2f, 0f, false, true, 2f, 2f)
        verticalLineToRelative(11f)
        lineToRelative(-4f, -4f)
        horizontalLineToRelative(-6f)
        arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
        verticalLineToRelative(-1f)
      }.build()
  }

  val User: ImageVector by lazy {
    builder("User")
      .strokePath {
        moveTo(19f, 21f)
        verticalLineToRelative(-2f)
        arcToRelative(4f, 4f, 0f, false, false, -4f, -4f)
        horizontalLineTo(9f)
        arcToRelative(4f, 4f, 0f, false, false, -4f, 4f)
        verticalLineToRelative(2f)
      }
      .strokePath {
        moveTo(12f, 11f)
        arcToRelative(4f, 4f, 0f, true, false, 0f, -8f)
        arcToRelative(4f, 4f, 0f, false, false, 0f, 8f)
        close()
      }.build()
  }

  val UserPlus: ImageVector by lazy {
    builder("UserPlus")
      .strokePath {
        moveTo(16f, 21f)
        verticalLineToRelative(-2f)
        arcToRelative(4f, 4f, 0f, false, false, -4f, -4f)
        horizontalLineTo(6f)
        arcToRelative(4f, 4f, 0f, false, false, -4f, 4f)
        verticalLineToRelative(2f)
      }
      .strokePath {
        moveTo(9f, 11f)
        arcToRelative(4f, 4f, 0f, true, false, 0f, -8f)
        arcToRelative(4f, 4f, 0f, false, false, 0f, 8f)
        close()
      }
      .strokePath {
        moveTo(19f, 8f)
        verticalLineToRelative(6f)
        moveTo(22f, 11f)
        horizontalLineToRelative(-6f)
      }.build()
  }

  val ArrowLeft: ImageVector by lazy {
    builder("ArrowLeft")
      .strokePath {
        moveTo(12f, 19f)
        lineToRelative(-7f, -7f)
        lineToRelative(7f, -7f)
      }
      .strokePath {
        moveTo(19f, 12f)
        horizontalLineTo(5f)
      }.build()
  }

  val ChevronRight: ImageVector by lazy {
    builder("ChevronRight")
      .strokePath {
        moveTo(9f, 18f)
        lineToRelative(6f, -6f)
        lineToRelative(-6f, -6f)
      }.build()
  }

  val Plus: ImageVector by lazy {
    builder("Plus")
      .strokePath {
        moveTo(5f, 12f)
        horizontalLineToRelative(14f)
        moveTo(12f, 5f)
        verticalLineToRelative(14f)
      }.build()
  }

  val X: ImageVector by lazy {
    builder("X")
      .strokePath {
        moveTo(18f, 6f)
        lineTo(6f, 18f)
        moveTo(6f, 6f)
        lineToRelative(12f, 12f)
      }.build()
  }

  val Check: ImageVector by lazy {
    builder("Check")
      .strokePath {
        moveTo(20f, 6f)
        lineTo(9f, 17f)
        lineToRelative(-5f, -5f)
      }.build()
  }

  val CheckCheck: ImageVector by lazy {
    builder("CheckCheck")
      .strokePath {
        moveTo(18f, 6f)
        lineTo(7f, 17f)
        lineToRelative(-5f, -5f)
      }
      .strokePath {
        moveTo(22f, 10f)
        lineToRelative(-7.5f, 7.5f)
        lineTo(13f, 16f)
      }.build()
  }

  val CheckCircle2: ImageVector by lazy {
    builder("CheckCircle2")
      .strokePath {
        moveTo(12f, 22f)
        arcToRelative(10f, 10f, 0f, true, false, 0f, -20f)
        arcToRelative(10f, 10f, 0f, false, false, 0f, 20f)
        close()
      }
      .strokePath {
        moveTo(9f, 12f)
        lineToRelative(2f, 2f)
        lineToRelative(4f, -4f)
      }.build()
  }

  val BadgeCheck: ImageVector by lazy {
    builder("BadgeCheck")
      .strokePath {
        moveTo(3.85f, 8.62f)
        arcToRelative(4f, 4f, 0f, false, true, 4.78f, -4.77f)
        arcToRelative(4f, 4f, 0f, false, true, 6.74f, 0f)
        arcToRelative(4f, 4f, 0f, false, true, 4.78f, 4.78f)
        arcToRelative(4f, 4f, 0f, false, true, 0f, 6.74f)
        arcToRelative(4f, 4f, 0f, false, true, -4.77f, 4.78f)
        arcToRelative(4f, 4f, 0f, false, true, -6.75f, 0f)
        arcToRelative(4f, 4f, 0f, false, true, -4.78f, -4.77f)
        arcToRelative(4f, 4f, 0f, false, true, 0f, -6.76f)
        close()
      }
      .strokePath {
        moveTo(9f, 12f)
        lineToRelative(2f, 2f)
        lineToRelative(4f, -4f)
      }.build()
  }

  val Heart: ImageVector by lazy {
    builder("Heart")
      .strokePath {
        moveTo(19f, 14f)
        curveToRelative(1.49f, -1.46f, 3f, -3.21f, 3f, -5.5f)
        arcTo(5.5f, 5.5f, 0f, false, false, 16.5f, 3f)
        curveToRelative(-1.76f, 0f, -3f, 0.5f, -4.5f, 2f)
        curveToRelative(-1.5f, -1.5f, -2.74f, -2f, -4.5f, -2f)
        arcTo(5.5f, 5.5f, 0f, false, false, 2f, 8.5f)
        curveToRelative(0f, 2.3f, 1.5f, 4.05f, 3f, 5.5f)
        lineToRelative(7f, 7f)
        close()
      }.build()
  }

  val HeartFilled: ImageVector by lazy {
    builder("HeartFilled")
      .filledPath {
        moveTo(19f, 14f)
        curveToRelative(1.49f, -1.46f, 3f, -3.21f, 3f, -5.5f)
        arcTo(5.5f, 5.5f, 0f, false, false, 16.5f, 3f)
        curveToRelative(-1.76f, 0f, -3f, 0.5f, -4.5f, 2f)
        curveToRelative(-1.5f, -1.5f, -2.74f, -2f, -4.5f, -2f)
        arcTo(5.5f, 5.5f, 0f, false, false, 2f, 8.5f)
        curveToRelative(0f, 2.3f, 1.5f, 4.05f, 3f, 5.5f)
        lineToRelative(7f, 7f)
        close()
      }.build()
  }

  val Bookmark: ImageVector by lazy {
    builder("Bookmark")
      .strokePath {
        moveTo(19f, 21f)
        lineToRelative(-7f, -4f)
        lineToRelative(-7f, 4f)
        verticalLineTo(5f)
        arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
        horizontalLineToRelative(10f)
        arcToRelative(2f, 2f, 0f, false, true, 2f, 2f)
        close()
      }.build()
  }

  val BookmarkFilled: ImageVector by lazy {
    builder("BookmarkFilled")
      .filledPath {
        moveTo(19f, 21f)
        lineToRelative(-7f, -4f)
        lineToRelative(-7f, 4f)
        verticalLineTo(5f)
        arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
        horizontalLineToRelative(10f)
        arcToRelative(2f, 2f, 0f, false, true, 2f, 2f)
        close()
      }.build()
  }

  val Repeat2: ImageVector by lazy {
    builder("Repeat2")
      .strokePath {
        moveTo(2f, 9f)
        lineToRelative(3f, -3f)
        lineToRelative(3f, 3f)
      }
      .strokePath {
        moveTo(13f, 18f)
        horizontalLineTo(7f)
        arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
        verticalLineTo(6f)
      }
      .strokePath {
        moveTo(22f, 15f)
        lineToRelative(-3f, 3f)
        lineToRelative(-3f, -3f)
      }
      .strokePath {
        moveTo(11f, 6f)
        horizontalLineToRelative(6f)
        arcToRelative(2f, 2f, 0f, false, true, 2f, 2f)
        verticalLineToRelative(10f)
      }.build()
  }

  val Share2: ImageVector by lazy {
    builder("Share2")
      .strokePath {
        moveTo(18f, 8f)
        arcToRelative(3f, 3f, 0f, true, false, 0f, -6f)
        arcToRelative(3f, 3f, 0f, false, false, 0f, 6f)
        close()
      }
      .strokePath {
        moveTo(6f, 15f)
        arcToRelative(3f, 3f, 0f, true, false, 0f, -6f)
        arcToRelative(3f, 3f, 0f, false, false, 0f, 6f)
        close()
      }
      .strokePath {
        moveTo(18f, 22f)
        arcToRelative(3f, 3f, 0f, true, false, 0f, -6f)
        arcToRelative(3f, 3f, 0f, false, false, 0f, 6f)
        close()
      }
      .strokePath {
        moveTo(8.59f, 13.51f)
        lineToRelative(6.83f, 3.98f)
        moveTo(15.41f, 6.51f)
        lineToRelative(-6.82f, 3.98f)
      }.build()
  }

  val Send: ImageVector by lazy {
    builder("Send")
      .strokePath {
        moveTo(14.536f, 21.686f)
        arcToRelative(0.5f, 0.5f, 0f, false, false, 0.937f, -0.024f)
        lineToRelative(6.5f, -19f)
        arcToRelative(0.496f, 0.496f, 0f, false, false, -0.635f, -0.635f)
        lineToRelative(-19f, 6.5f)
        arcToRelative(0.5f, 0.5f, 0f, false, false, -0.024f, 0.937f)
        lineToRelative(7.93f, 3.18f)
        arcToRelative(2f, 2f, 0f, false, true, 1.112f, 1.11f)
        close()
      }
      .strokePath {
        moveTo(21.854f, 2.147f)
        lineToRelative(-10.94f, 10.939f)
      }.build()
  }

  val Search: ImageVector by lazy {
    builder("Search")
      .strokePath {
        moveTo(11f, 19f)
        arcToRelative(8f, 8f, 0f, true, false, 0f, -16f)
        arcToRelative(8f, 8f, 0f, false, false, 0f, 16f)
        close()
      }
      .strokePath {
        moveTo(21f, 21f)
        lineToRelative(-4.35f, -4.35f)
      }.build()
  }

  val Bell: ImageVector by lazy {
    builder("Bell")
      .strokePath {
        moveTo(10.268f, 21f)
        arcToRelative(2f, 2f, 0f, false, false, 3.464f, 0f)
      }
      .strokePath {
        moveTo(3.262f, 15.326f)
        arcTo(1f, 1f, 0f, false, false, 4f, 17f)
        horizontalLineToRelative(16f)
        arcToRelative(1f, 1f, 0f, false, false, 0.74f, -1.673f)
        curveTo(19.41f, 13.956f, 18f, 12.499f, 18f, 8f)
        arcTo(6f, 6f, 0f, false, false, 6f, 8f)
        curveToRelative(0f, 4.499f, -1.411f, 5.956f, -2.738f, 7.326f)
        close()
      }.build()
  }

  val Settings: ImageVector by lazy {
    builder("Settings")
      .strokePath {
        moveTo(12.22f, 2f)
        horizontalLineToRelative(-0.44f)
        arcToRelative(2f, 2f, 0f, false, false, -2f, 2f)
        verticalLineToRelative(0.18f)
        arcToRelative(2f, 2f, 0f, false, true, -1f, 1.73f)
        lineToRelative(-0.43f, 0.25f)
        arcToRelative(2f, 2f, 0f, false, true, -2f, 0f)
        lineToRelative(-0.15f, -0.08f)
        arcToRelative(2f, 2f, 0f, false, false, -2.73f, 0.73f)
        lineToRelative(-0.22f, 0.38f)
        arcToRelative(2f, 2f, 0f, false, false, 0.73f, 2.73f)
        lineToRelative(0.15f, 0.1f)
        arcToRelative(2f, 2f, 0f, false, true, 1f, 1.72f)
        verticalLineToRelative(0.51f)
        arcToRelative(2f, 2f, 0f, false, true, -1f, 1.74f)
        lineToRelative(-0.15f, 0.09f)
        arcToRelative(2f, 2f, 0f, false, false, -0.73f, 2.73f)
        lineToRelative(0.22f, 0.38f)
        arcToRelative(2f, 2f, 0f, false, false, 2.73f, 0.73f)
        lineToRelative(0.15f, -0.08f)
        arcToRelative(2f, 2f, 0f, false, true, 2f, 0f)
        lineToRelative(0.43f, 0.25f)
        arcToRelative(2f, 2f, 0f, false, true, 1f, 1.73f)
        verticalLineTo(20f)
        arcToRelative(2f, 2f, 0f, false, false, 2f, 2f)
        horizontalLineToRelative(0.44f)
        arcToRelative(2f, 2f, 0f, false, false, 2f, -2f)
        verticalLineToRelative(-0.18f)
        arcToRelative(2f, 2f, 0f, false, true, 1f, -1.73f)
        lineToRelative(0.43f, -0.25f)
        arcToRelative(2f, 2f, 0f, false, true, 2f, 0f)
        lineToRelative(0.15f, 0.08f)
        arcToRelative(2f, 2f, 0f, false, false, 2.73f, -0.73f)
        lineToRelative(0.22f, -0.39f)
        arcToRelative(2f, 2f, 0f, false, false, -0.73f, -2.73f)
        lineToRelative(-0.15f, -0.08f)
        arcToRelative(2f, 2f, 0f, false, true, -1f, -1.74f)
        verticalLineToRelative(-0.5f)
        arcToRelative(2f, 2f, 0f, false, true, 1f, -1.74f)
        lineToRelative(0.15f, -0.09f)
        arcToRelative(2f, 2f, 0f, false, false, 0.73f, -2.73f)
        lineToRelative(-0.22f, -0.38f)
        arcToRelative(2f, 2f, 0f, false, false, -2.73f, -0.73f)
        lineToRelative(-0.15f, 0.08f)
        arcToRelative(2f, 2f, 0f, false, true, -2f, 0f)
        lineToRelative(-0.43f, -0.25f)
        arcToRelative(2f, 2f, 0f, false, true, -1f, -1.73f)
        verticalLineTo(4f)
        arcToRelative(2f, 2f, 0f, false, false, -2f, -2f)
        close()
      }
      .strokePath {
        moveTo(12f, 15f)
        arcToRelative(3f, 3f, 0f, true, false, 0f, -6f)
        arcToRelative(3f, 3f, 0f, false, false, 0f, 6f)
        close()
      }.build()
  }

  val RefreshCw: ImageVector by lazy {
    builder("RefreshCw")
      .strokePath {
        moveTo(3f, 12f)
        arcToRelative(9f, 9f, 0f, false, true, 9f, -9f)
        arcToRelative(9.75f, 9.75f, 0f, false, true, 6.74f, 2.74f)
        lineTo(21f, 8f)
      }
      .strokePath {
        moveTo(21f, 3f)
        verticalLineToRelative(5f)
        horizontalLineToRelative(-5f)
      }
      .strokePath {
        moveTo(21f, 12f)
        arcToRelative(9f, 9f, 0f, false, true, -9f, 9f)
        arcToRelative(9.75f, 9.75f, 0f, false, true, -6.74f, -2.74f)
        lineTo(3f, 16f)
      }
      .strokePath {
        moveTo(8f, 16f)
        horizontalLineTo(3f)
        verticalLineToRelative(5f)
      }.build()
  }

  val Trash2: ImageVector by lazy {
    builder("Trash2")
      .strokePath {
        moveTo(3f, 6f)
        horizontalLineToRelative(18f)
        moveTo(19f, 6f)
        verticalLineToRelative(14f)
        curveToRelative(0f, 1f, -1f, 2f, -2f, 2f)
        horizontalLineTo(7f)
        curveToRelative(-1f, 0f, -2f, -1f, -2f, -2f)
        verticalLineTo(6f)
        moveTo(8f, 6f)
        verticalLineTo(4f)
        curveToRelative(0f, -1f, 1f, -2f, 2f, -2f)
        horizontalLineToRelative(4f)
        curveToRelative(1f, 0f, 2f, 1f, 2f, 2f)
        verticalLineToRelative(2f)
      }
      .strokePath {
        moveTo(10f, 11f)
        verticalLineToRelative(6f)
        moveTo(14f, 11f)
        verticalLineToRelative(6f)
      }.build()
  }

  val Eraser: ImageVector by lazy {
    builder("Eraser")
      .strokePath {
        moveTo(7f, 21f)
        lineToRelative(-4.3f, -4.3f)
        curveToRelative(-1f, -1f, -1f, -2.5f, 0f, -3.4f)
        lineToRelative(9.6f, -9.6f)
        curveToRelative(1f, -1f, 2.5f, -1f, 3.4f, 0f)
        lineToRelative(5.6f, 5.6f)
        curveToRelative(1f, 1f, 1f, 2.5f, 0f, 3.4f)
        lineTo(13f, 21f)
      }
      .strokePath {
        moveTo(22f, 21f)
        horizontalLineTo(7f)
        moveTo(5f, 11f)
        lineToRelative(9f, 9f)
      }.build()
  }

  val Copy: ImageVector by lazy {
    builder("Copy")
      .strokePath {
        moveTo(10f, 8f)
        horizontalLineToRelative(10f)
        arcToRelative(2f, 2f, 0f, false, true, 2f, 2f)
        verticalLineToRelative(10f)
        arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
        horizontalLineTo(10f)
        arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
        verticalLineTo(10f)
        arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
        close()
      }
      .strokePath {
        moveTo(4f, 16f)
        curveToRelative(-1.1f, 0f, -2f, -0.9f, -2f, -2f)
        verticalLineTo(4f)
        curveToRelative(0f, -1.1f, 0.9f, -2f, 2f, -2f)
        horizontalLineToRelative(10f)
        curveToRelative(1.1f, 0f, 2f, 0.9f, 2f, 2f)
      }.build()
  }

  val CloudOff: ImageVector by lazy {
    builder("CloudOff")
      .strokePath {
        moveTo(2f, 2f)
        lineToRelative(20f, 20f)
      }
      .strokePath {
        moveTo(5.782f, 5.782f)
        arcTo(7f, 7f, 0f, false, false, 9f, 19f)
        horizontalLineToRelative(8.5f)
        arcToRelative(4.5f, 4.5f, 0f, false, false, 1.307f, -0.193f)
      }
      .strokePath {
        moveTo(21.532f, 16.5f)
        arcTo(4.5f, 4.5f, 0f, false, false, 17.5f, 10f)
        horizontalLineToRelative(-1.79f)
        arcTo(7.008f, 7.008f, 0f, false, false, 10f, 5.07f)
      }.build()
  }

  val Sparkles: ImageVector by lazy {
    builder("Sparkles")
      .strokePath {
        moveTo(9.937f, 15.5f)
        arcTo(2f, 2f, 0f, false, false, 8.5f, 14.063f)
        lineToRelative(-6.135f, -1.582f)
        arcToRelative(0.5f, 0.5f, 0f, false, true, 0f, -0.962f)
        lineTo(8.5f, 9.936f)
        arcTo(2f, 2f, 0f, false, false, 9.937f, 8.5f)
        lineToRelative(1.582f, -6.135f)
        arcToRelative(0.5f, 0.5f, 0f, false, true, 0.963f, 0f)
        lineTo(14.063f, 8.5f)
        arcTo(2f, 2f, 0f, false, false, 15.5f, 9.937f)
        lineToRelative(6.135f, 1.581f)
        arcToRelative(0.5f, 0.5f, 0f, false, true, 0f, 0.964f)
        lineTo(15.5f, 14.063f)
        arcToRelative(2f, 2f, 0f, false, false, -1.437f, 1.437f)
        lineToRelative(-1.582f, 6.135f)
        arcToRelative(0.5f, 0.5f, 0f, false, true, -0.963f, 0f)
        close()
      }
      .strokePath {
        moveTo(20f, 3f)
        verticalLineToRelative(4f)
        moveTo(22f, 5f)
        horizontalLineToRelative(-4f)
      }.build()
  }

  val Rocket: ImageVector by lazy {
    builder("Rocket")
      .strokePath {
        moveTo(4.5f, 16.5f)
        curveToRelative(-1.5f, 1.26f, -2f, 5f, -2f, 5f)
        reflectiveCurveToRelative(3.74f, -0.5f, 5f, -2f)
        curveToRelative(0.71f, -0.84f, 0.7f, -2.13f, -0.09f, -2.91f)
        arcToRelative(2.18f, 2.18f, 0f, false, false, -2.91f, -0.09f)
        close()
      }
      .strokePath {
        moveTo(12f, 15f)
        lineToRelative(-3f, -3f)
        arcToRelative(22f, 22f, 0f, false, true, 2f, -3.95f)
        arcTo(12.88f, 12.88f, 0f, false, true, 22f, 2f)
        curveToRelative(0f, 2.72f, -0.78f, 7.5f, -6f, 11f)
        arcToRelative(22.35f, 22.35f, 0f, false, true, -4f, 2f)
        close()
      }
      .strokePath {
        moveTo(9f, 12f)
        horizontalLineTo(4f)
        reflectiveCurveToRelative(0.55f, -3.03f, 2f, -4f)
        curveToRelative(1.62f, -1.08f, 5f, 0f, 5f, 0f)
        moveTo(12f, 15f)
        verticalLineToRelative(5f)
        reflectiveCurveToRelative(3.03f, -0.55f, 4f, -2f)
        curveToRelative(1.08f, -1.62f, 0f, -5f, 0f, -5f)
      }.build()
  }

  val Code2: ImageVector by lazy {
    builder("Code2")
      .strokePath {
        moveTo(18f, 16f)
        lineToRelative(4f, -4f)
        lineToRelative(-4f, -4f)
        moveTo(6f, 8f)
        lineToRelative(-4f, 4f)
        lineToRelative(4f, 4f)
        moveTo(14.5f, 4f)
        lineToRelative(-5f, 16f)
      }.build()
  }

  val FolderGit2: ImageVector by lazy {
    builder("FolderGit2")
      .strokePath {
        moveTo(9f, 20f)
        horizontalLineTo(4f)
        arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
        verticalLineTo(5f)
        arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
        horizontalLineToRelative(3.9f)
        arcToRelative(2f, 2f, 0f, false, true, 1.69f, 0.9f)
        lineToRelative(0.81f, 1.2f)
        arcToRelative(2f, 2f, 0f, false, false, 1.67f, 0.9f)
        horizontalLineTo(20f)
        arcToRelative(2f, 2f, 0f, false, true, 2f, 2f)
        verticalLineToRelative(5f)
      }
      .strokePath {
        moveTo(13f, 14f)
        arcToRelative(2f, 2f, 0f, true, false, 0f, -4f)
        arcToRelative(2f, 2f, 0f, false, false, 0f, 4f)
        close()
      }
      .strokePath {
        moveTo(15f, 12f)
        horizontalLineToRelative(2f)
        arcToRelative(2f, 2f, 0f, false, true, 2f, 2f)
        verticalLineToRelative(2f)
      }
      .strokePath {
        moveTo(19f, 20f)
        arcToRelative(2f, 2f, 0f, true, false, 0f, -4f)
        arcToRelative(2f, 2f, 0f, false, false, 0f, 4f)
        close()
      }.build()
  }

  val Lock: ImageVector by lazy {
    builder("Lock")
      .strokePath {
        moveTo(5f, 11f)
        horizontalLineToRelative(14f)
        arcToRelative(2f, 2f, 0f, false, true, 2f, 2f)
        verticalLineToRelative(7f)
        arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
        horizontalLineTo(5f)
        arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
        verticalLineToRelative(-7f)
        arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
        close()
      }
      .strokePath {
        moveTo(7f, 11f)
        verticalLineTo(7f)
        arcToRelative(5f, 5f, 0f, false, true, 10f, 0f)
        verticalLineToRelative(4f)
      }.build()
  }

  val Eye: ImageVector by lazy {
    builder("Eye")
      .strokePath {
        moveTo(2.062f, 12.348f)
        arcToRelative(1f, 1f, 0f, false, true, 0f, -0.696f)
        arcToRelative(10.75f, 10.75f, 0f, false, true, 19.876f, 0f)
        arcToRelative(1f, 1f, 0f, false, true, 0f, 0.696f)
        arcToRelative(10.75f, 10.75f, 0f, false, true, -19.876f, 0f)
      }
      .strokePath {
        moveTo(12f, 15f)
        arcToRelative(3f, 3f, 0f, true, false, 0f, -6f)
        arcToRelative(3f, 3f, 0f, false, false, 0f, 6f)
        close()
      }.build()
  }

  val EyeOff: ImageVector by lazy {
    builder("EyeOff")
      .strokePath {
        moveTo(10.733f, 5.076f)
        arcToRelative(10.744f, 10.744f, 0f, false, true, 11.205f, 6.575f)
        arcToRelative(1f, 1f, 0f, false, true, 0f, 0.696f)
        arcToRelative(10.747f, 10.747f, 0f, false, true, -1.444f, 2.49f)
      }
      .strokePath {
        moveTo(14.084f, 14.158f)
        arcToRelative(3f, 3f, 0f, false, true, -4.242f, -4.242f)
      }
      .strokePath {
        moveTo(17.479f, 17.499f)
        arcToRelative(10.75f, 10.75f, 0f, false, true, -15.417f, -5.151f)
        arcToRelative(1f, 1f, 0f, false, true, 0f, -0.696f)
        arcToRelative(10.75f, 10.75f, 0f, false, true, 4.446f, -5.143f)
      }
      .strokePath {
        moveTo(2f, 2f)
        lineToRelative(20f, 20f)
      }.build()
  }

  val MoreVertical: ImageVector by lazy {
    builder("MoreVertical")
      .strokePath {
        moveTo(12f, 13f)
        arcToRelative(1f, 1f, 0f, true, false, 0f, -2f)
        arcToRelative(1f, 1f, 0f, false, false, 0f, 2f)
        close()
        moveTo(12f, 6f)
        arcToRelative(1f, 1f, 0f, true, false, 0f, -2f)
        arcToRelative(1f, 1f, 0f, false, false, 0f, 2f)
        close()
        moveTo(12f, 20f)
        arcToRelative(1f, 1f, 0f, true, false, 0f, -2f)
        arcToRelative(1f, 1f, 0f, false, false, 0f, 2f)
        close()
      }.build()
  }

  val MoreHorizontal: ImageVector by lazy {
    builder("MoreHorizontal")
      .strokePath {
        moveTo(12f, 13f)
        arcToRelative(1f, 1f, 0f, true, false, 0f, -2f)
        arcToRelative(1f, 1f, 0f, false, false, 0f, 2f)
        close()
        moveTo(19f, 13f)
        arcToRelative(1f, 1f, 0f, true, false, 0f, -2f)
        arcToRelative(1f, 1f, 0f, false, false, 0f, 2f)
        close()
        moveTo(5f, 13f)
        arcToRelative(1f, 1f, 0f, true, false, 0f, -2f)
        arcToRelative(1f, 1f, 0f, false, false, 0f, 2f)
        close()
      }.build()
  }

  val Clock: ImageVector by lazy {
    builder("Clock")
      .strokePath {
        moveTo(12f, 22f)
        arcToRelative(10f, 10f, 0f, true, false, 0f, -20f)
        arcToRelative(10f, 10f, 0f, false, false, 0f, 20f)
        close()
      }
      .strokePath {
        moveTo(12f, 6f)
        verticalLineToRelative(6f)
        lineToRelative(4f, 2f)
      }.build()
  }

  val AlertCircle: ImageVector by lazy {
    builder("AlertCircle")
      .strokePath {
        moveTo(12f, 22f)
        arcToRelative(10f, 10f, 0f, true, false, 0f, -20f)
        arcToRelative(10f, 10f, 0f, false, false, 0f, 20f)
        close()
      }
      .strokePath {
        moveTo(12f, 8f)
        verticalLineToRelative(4f)
        moveTo(12f, 16f)
        horizontalLineToRelative(0.01f)
      }.build()
  }

  val Ban: ImageVector by lazy {
    builder("Ban")
      .strokePath {
        moveTo(12f, 22f)
        arcToRelative(10f, 10f, 0f, true, false, 0f, -20f)
        arcToRelative(10f, 10f, 0f, false, false, 0f, 20f)
        close()
      }
      .strokePath {
        moveTo(4.9f, 4.9f)
        lineToRelative(14.2f, 14.2f)
      }.build()
  }

  val Pencil: ImageVector by lazy {
    builder("Pencil")
      .strokePath {
        moveTo(21.174f, 6.812f)
        arcToRelative(1f, 1f, 0f, false, false, -3.986f, -3.987f)
        lineTo(3.842f, 16.174f)
        arcToRelative(2f, 2f, 0f, false, false, -0.5f, 0.83f)
        lineToRelative(-1.321f, 4.352f)
        arcToRelative(0.5f, 0.5f, 0f, false, false, 0.623f, 0.622f)
        lineToRelative(4.353f, -1.32f)
        arcToRelative(2f, 2f, 0f, false, false, 0.83f, -0.497f)
        close()
      }
      .strokePath {
        moveTo(15f, 5f)
        lineToRelative(4f, 4f)
      }.build()
  }

  val SquarePen: ImageVector by lazy {
    builder("SquarePen")
      .strokePath {
        moveTo(12f, 3f)
        horizontalLineTo(5f)
        arcToRelative(2f, 2f, 0f, false, false, -2f, 2f)
        verticalLineToRelative(14f)
        arcToRelative(2f, 2f, 0f, false, false, 2f, 2f)
        horizontalLineToRelative(14f)
        arcToRelative(2f, 2f, 0f, false, false, 2f, -2f)
        verticalLineToRelative(-7f)
      }
      .strokePath {
        moveTo(18.375f, 2.625f)
        arcToRelative(1f, 1f, 0f, false, true, 3f, 3f)
        lineToRelative(-9.013f, 9.014f)
        arcToRelative(2f, 2f, 0f, false, true, -0.853f, 0.505f)
        lineToRelative(-2.873f, 0.84f)
        arcToRelative(0.5f, 0.5f, 0f, false, true, -0.62f, -0.62f)
        lineToRelative(0.84f, -2.873f)
        arcToRelative(2f, 2f, 0f, false, true, 0.506f, -0.852f)
        close()
      }.build()
  }

  val ImagePlus: ImageVector by lazy {
    builder("ImagePlus")
      .strokePath {
        moveTo(16f, 5f)
        horizontalLineToRelative(6f)
        moveTo(19f, 2f)
        verticalLineToRelative(6f)
      }
      .strokePath {
        moveTo(21f, 11.5f)
        verticalLineTo(19f)
        arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
        horizontalLineTo(5f)
        arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
        verticalLineTo(5f)
        arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
        horizontalLineToRelative(7.5f)
      }
      .strokePath {
        moveTo(21f, 15f)
        lineToRelative(-3.086f, -3.086f)
        arcToRelative(2f, 2f, 0f, false, false, -2.828f, 0f)
        lineTo(6f, 21f)
      }
      .strokePath {
        moveTo(9f, 11f)
        arcToRelative(2f, 2f, 0f, true, false, 0f, -4f)
        arcToRelative(2f, 2f, 0f, false, false, 0f, 4f)
        close()
      }.build()
  }

  val Link: ImageVector by lazy {
    builder("Link")
      .strokePath {
        moveTo(10f, 13f)
        arcToRelative(5f, 5f, 0f, false, false, 7.54f, 0.54f)
        lineToRelative(3f, -3f)
        arcToRelative(5f, 5f, 0f, false, false, -7.07f, -7.07f)
        lineToRelative(-1.72f, 1.71f)
      }
      .strokePath {
        moveTo(14f, 11f)
        arcToRelative(5f, 5f, 0f, false, false, -7.54f, -0.54f)
        lineToRelative(-3f, 3f)
        arcToRelative(5f, 5f, 0f, false, false, 7.07f, 7.07f)
        lineToRelative(1.71f, -1.71f)
      }.build()
  }

  val ExternalLink: ImageVector by lazy {
    builder("ExternalLink")
      .strokePath {
        moveTo(15f, 3f)
        horizontalLineToRelative(6f)
        verticalLineToRelative(6f)
        moveTo(10f, 14f)
        lineTo(21f, 3f)
      }
      .strokePath {
        moveTo(18f, 13f)
        verticalLineToRelative(6f)
        arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
        horizontalLineTo(5f)
        arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
        verticalLineTo(8f)
        arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
        horizontalLineToRelative(6f)
      }.build()
  }

  val Compass: ImageVector by lazy {
    builder("Compass")
      .strokePath {
        moveTo(12f, 22f)
        arcToRelative(10f, 10f, 0f, true, false, 0f, -20f)
        arcToRelative(10f, 10f, 0f, false, false, 0f, 20f)
        close()
      }
      .strokePath {
        moveTo(16.24f, 7.76f)
        lineToRelative(-1.804f, 5.411f)
        arcToRelative(2f, 2f, 0f, false, true, -1.265f, 1.265f)
        lineTo(7.76f, 16.24f)
        lineToRelative(1.804f, -5.411f)
        arcToRelative(2f, 2f, 0f, false, true, 1.265f, -1.265f)
        close()
      }.build()
  }

  val History: ImageVector by lazy {
    builder("History")
      .strokePath {
        moveTo(3f, 12f)
        arcToRelative(9f, 9f, 0f, true, false, 9f, -9f)
        arcToRelative(9.75f, 9.75f, 0f, false, false, -6.74f, 2.74f)
        lineTo(3f, 8f)
      }
      .strokePath {
        moveTo(3f, 3f)
        verticalLineToRelative(5f)
        horizontalLineToRelative(5f)
        moveTo(12f, 7f)
        verticalLineToRelative(5f)
        lineToRelative(4f, 2f)
      }.build()
  }

  val Square: ImageVector by lazy {
    builder("Square")
      .strokePath {
        moveTo(5f, 3f)
        horizontalLineToRelative(14f)
        arcToRelative(2f, 2f, 0f, false, true, 2f, 2f)
        verticalLineToRelative(14f)
        arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
        horizontalLineTo(5f)
        arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
        verticalLineTo(5f)
        arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
        close()
      }.build()
  }

  val ThumbsUp: ImageVector by lazy {
    builder("ThumbsUp")
      .strokePath {
        moveTo(7f, 10f)
        verticalLineToRelative(12f)
      }
      .strokePath {
        moveTo(15f, 5.88f)
        lineTo(14f, 10f)
        horizontalLineToRelative(5.83f)
        arcToRelative(2f, 2f, 0f, false, true, 1.92f, 2.56f)
        lineToRelative(-2.33f, 8f)
        arcTo(2f, 2f, 0f, false, true, 17.5f, 22f)
        horizontalLineTo(4f)
        arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
        verticalLineToRelative(-8f)
        arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
        horizontalLineToRelative(2.76f)
        arcToRelative(2f, 2f, 0f, false, false, 1.79f, -1.11f)
        lineTo(12f, 2f)
        arcToRelative(3.13f, 3.13f, 0f, false, true, 3f, 3.88f)
        close()
      }.build()
  }

  val ThumbsDown: ImageVector by lazy {
    builder("ThumbsDown")
      .strokePath {
        moveTo(17f, 14f)
        verticalLineTo(2f)
      }
      .strokePath {
        moveTo(9f, 18.12f)
        lineTo(10f, 14f)
        horizontalLineTo(4.17f)
        arcToRelative(2f, 2f, 0f, false, true, -1.92f, -2.56f)
        lineToRelative(2.33f, -8f)
        arcTo(2f, 2f, 0f, false, true, 6.5f, 2f)
        horizontalLineTo(20f)
        arcToRelative(2f, 2f, 0f, false, true, 2f, 2f)
        verticalLineToRelative(8f)
        arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
        horizontalLineToRelative(-2.76f)
        arcToRelative(2f, 2f, 0f, false, false, -1.79f, 1.11f)
        lineTo(12f, 22f)
        arcToRelative(3.13f, 3.13f, 0f, false, true, -3f, -3.88f)
        close()
      }.build()
  }

  val Smartphone: ImageVector by lazy {
    builder("Smartphone")
      .strokePath {
        moveTo(7f, 2f)
        horizontalLineToRelative(10f)
        arcToRelative(2f, 2f, 0f, false, true, 2f, 2f)
        verticalLineToRelative(16f)
        arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
        horizontalLineTo(7f)
        arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
        verticalLineTo(4f)
        arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
        close()
      }
      .strokePath {
        moveTo(12f, 18f)
        horizontalLineToRelative(0.01f)
      }.build()
  }

  val Scale: ImageVector by lazy {
    builder("Scale")
      .strokePath {
        moveTo(16f, 16f)
        lineToRelative(3f, -8f)
        lineToRelative(3f, 8f)
        curveToRelative(-0.87f, 0.65f, -1.92f, 1f, -3f, 1f)
        reflectiveCurveToRelative(-2.13f, -0.35f, -3f, -1f)
        close()
      }
      .strokePath {
        moveTo(2f, 16f)
        lineToRelative(3f, -8f)
        lineToRelative(3f, 8f)
        curveToRelative(-0.87f, 0.65f, -1.92f, 1f, -3f, 1f)
        reflectiveCurveToRelative(-2.13f, -0.35f, -3f, -1f)
        close()
      }
      .strokePath {
        moveTo(7f, 21f)
        horizontalLineToRelative(10f)
        moveTo(12f, 3f)
        verticalLineToRelative(18f)
        moveTo(3f, 7f)
        horizontalLineToRelative(2f)
        curveToRelative(2f, 0f, 5f, -1f, 7f, -2f)
        curveToRelative(2f, 1f, 5f, 2f, 7f, 2f)
        horizontalLineToRelative(2f)
      }.build()
  }

  val LogOut: ImageVector by lazy {
    builder("LogOut")
      .strokePath {
        moveTo(9f, 21f)
        horizontalLineTo(5f)
        arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
        verticalLineTo(5f)
        arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
        horizontalLineToRelative(4f)
      }
      .strokePath {
        moveTo(16f, 17f)
        lineToRelative(5f, -5f)
        lineToRelative(-5f, -5f)
        moveTo(21f, 12f)
        horizontalLineTo(9f)
      }.build()
  }

  val SlidersHorizontal: ImageVector by lazy {
    builder("SlidersHorizontal")
      .strokePath {
        moveTo(21f, 4f)
        horizontalLineToRelative(-7f)
        moveTo(10f, 4f)
        horizontalLineTo(3f)
        moveTo(21f, 12f)
        horizontalLineToRelative(-9f)
        moveTo(8f, 12f)
        horizontalLineTo(3f)
        moveTo(21f, 20f)
        horizontalLineToRelative(-5f)
        moveTo(12f, 20f)
        horizontalLineTo(3f)
        moveTo(14f, 2f)
        verticalLineToRelative(4f)
        moveTo(8f, 10f)
        verticalLineToRelative(4f)
        moveTo(16f, 18f)
        verticalLineToRelative(4f)
      }.build()
  }

  val Receipt: ImageVector by lazy {
    builder("Receipt")
      .strokePath {
        moveTo(4f, 2f)
        verticalLineToRelative(20f)
        lineToRelative(2f, -1f)
        lineToRelative(2f, 1f)
        lineToRelative(2f, -1f)
        lineToRelative(2f, 1f)
        lineToRelative(2f, -1f)
        lineToRelative(2f, 1f)
        lineToRelative(2f, -1f)
        lineToRelative(2f, 1f)
        verticalLineTo(2f)
        lineToRelative(-2f, 1f)
        lineToRelative(-2f, -1f)
        lineToRelative(-2f, 1f)
        lineToRelative(-2f, -1f)
        lineToRelative(-2f, 1f)
        lineToRelative(-2f, -1f)
        lineToRelative(-2f, 1f)
        close()
      }
      .strokePath {
        moveTo(16f, 8f)
        horizontalLineToRelative(-6f)
        arcToRelative(2f, 2f, 0f, true, false, 0f, 4f)
        horizontalLineToRelative(4f)
        arcToRelative(2f, 2f, 0f, true, true, 0f, 4f)
        horizontalLineTo(8f)
        moveTo(12f, 17.5f)
        verticalLineToRelative(-11f)
      }.build()
  }

  val ClipboardList: ImageVector by lazy {
    builder("ClipboardList")
      .strokePath {
        moveTo(9f, 2f)
        horizontalLineToRelative(6f)
        arcToRelative(1f, 1f, 0f, false, true, 1f, 1f)
        verticalLineToRelative(2f)
        arcToRelative(1f, 1f, 0f, false, true, -1f, 1f)
        horizontalLineTo(9f)
        arcToRelative(1f, 1f, 0f, false, true, -1f, -1f)
        verticalLineTo(3f)
        arcToRelative(1f, 1f, 0f, false, true, 1f, -1f)
        close()
      }
      .strokePath {
        moveTo(16f, 4f)
        horizontalLineToRelative(2f)
        arcToRelative(2f, 2f, 0f, false, true, 2f, 2f)
        verticalLineToRelative(14f)
        arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
        horizontalLineTo(6f)
        arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
        verticalLineTo(6f)
        arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
        horizontalLineToRelative(2f)
      }
      .strokePath {
        moveTo(12f, 11f)
        horizontalLineToRelative(4f)
        moveTo(12f, 16f)
        horizontalLineToRelative(4f)
        moveTo(8f, 11f)
        horizontalLineToRelative(0.01f)
        moveTo(8f, 16f)
        horizontalLineToRelative(0.01f)
      }.build()
  }

  val MailCheck: ImageVector by lazy {
    builder("MailCheck")
      .strokePath {
        moveTo(22f, 13f)
        verticalLineTo(6f)
        arcToRelative(2f, 2f, 0f, false, false, -2f, -2f)
        horizontalLineTo(4f)
        arcToRelative(2f, 2f, 0f, false, false, -2f, 2f)
        verticalLineToRelative(12f)
        curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
        horizontalLineToRelative(8f)
      }
      .strokePath {
        moveTo(22f, 7f)
        lineToRelative(-8.97f, 5.7f)
        arcToRelative(1.94f, 1.94f, 0f, false, true, -2.06f, 0f)
        lineTo(2f, 7f)
      }
      .strokePath {
        moveTo(16f, 19f)
        lineToRelative(2f, 2f)
        lineToRelative(4f, -4f)
      }.build()
  }

  val FlaskConical: ImageVector by lazy {
    builder("FlaskConical")
      .strokePath {
        moveTo(14f, 2f)
        verticalLineToRelative(6f)
        arcToRelative(2f, 2f, 0f, false, false, 0.245f, 0.96f)
        lineToRelative(5.51f, 10.08f)
        arcTo(2f, 2f, 0f, false, true, 18f, 22f)
        horizontalLineTo(6f)
        arcToRelative(2f, 2f, 0f, false, true, -1.755f, -2.96f)
        lineToRelative(5.51f, -10.08f)
        arcTo(2f, 2f, 0f, false, false, 10f, 8f)
        verticalLineTo(2f)
      }
      .strokePath {
        moveTo(6.453f, 15f)
        horizontalLineToRelative(11.094f)
        moveTo(8.5f, 2f)
        horizontalLineToRelative(7f)
      }.build()
  }

  val Newspaper: ImageVector by lazy {
    builder("Newspaper")
      .strokePath {
        moveTo(4f, 22f)
        horizontalLineToRelative(16f)
        arcToRelative(2f, 2f, 0f, false, false, 2f, -2f)
        verticalLineTo(4f)
        arcToRelative(2f, 2f, 0f, false, false, -2f, -2f)
        horizontalLineTo(8f)
        arcToRelative(2f, 2f, 0f, false, false, -2f, 2f)
        verticalLineToRelative(16f)
        arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
        close()
      }
      .strokePath {
        moveTo(6f, 14f)
        horizontalLineTo(4f)
        arcToRelative(2f, 2f, 0f, false, false, -2f, 2f)
        verticalLineToRelative(4f)
        arcToRelative(2f, 2f, 0f, false, false, 2f, 2f)
      }
      .strokePath {
        moveTo(10f, 6f)
        horizontalLineToRelative(8f)
        moveTo(10f, 10f)
        horizontalLineToRelative(8f)
        moveTo(10f, 14f)
        horizontalLineToRelative(8f)
        moveTo(10f, 18f)
        horizontalLineToRelative(4f)
      }.build()
  }

  val SmilePlus: ImageVector by lazy {
    builder("SmilePlus")
      .strokePath {
        moveTo(22f, 11f)
        verticalLineToRelative(1f)
        arcToRelative(10f, 10f, 0f, true, true, -9f, -10f)
      }
      .strokePath {
        moveTo(8f, 14f)
        reflectiveCurveToRelative(1.5f, 2f, 4f, 2f)
        reflectiveCurveToRelative(4f, -2f, 4f, -2f)
      }
      .strokePath {
        moveTo(9f, 9f)
        horizontalLineToRelative(0.01f)
        moveTo(15f, 9f)
        horizontalLineToRelative(0.01f)
        moveTo(16f, 5f)
        horizontalLineToRelative(6f)
        moveTo(19f, 2f)
        verticalLineToRelative(6f)
      }.build()
  }
  val Download: ImageVector by lazy {
    builder("Download")
      .strokePath {
        moveTo(21f, 15f)
        verticalLineToRelative(4f)
        arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
        horizontalLineTo(5f)
        arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
        verticalLineToRelative(-4f)
        moveTo(7f, 10f)
        lineToRelative(5f, 5f)
        lineToRelative(5f, -5f)
        moveTo(12f, 15f)
        verticalLineTo(3f)
      }.build()
  }

  val Paperclip: ImageVector by lazy {
    builder("Paperclip")
      .strokePath {
        moveTo(13.234f, 20.252f)
        lineTo(21f, 12.3f)
        arcToRelative(4.95f, 4.95f, 0f, false, false, -7f, -7f)
        lineTo(4.78f, 14.52f)
        arcToRelative(3.25f, 3.25f, 0f, false, false, 4.6f, 4.6f)
        lineToRelative(7.72f, -7.72f)
        arcToRelative(1.5f, 1.5f, 0f, false, false, -2.12f, -2.12f)
        lineToRelative(-7.1f, 7.1f)
      }.build()
  }

  val FileText: ImageVector by lazy {
    builder("FileText")
      .strokePath {
        moveTo(15f, 2f)
        horizontalLineTo(6f)
        arcToRelative(2f, 2f, 0f, false, false, -2f, 2f)
        verticalLineToRelative(16f)
        arcToRelative(2f, 2f, 0f, false, false, 2f, 2f)
        horizontalLineToRelative(12f)
        arcToRelative(2f, 2f, 0f, false, false, 2f, -2f)
        verticalLineTo(7f)
        close()
      }
      .strokePath {
        moveTo(14f, 2f)
        verticalLineToRelative(4f)
        arcToRelative(2f, 2f, 0f, false, false, 2f, 2f)
        horizontalLineToRelative(4f)
        moveTo(10f, 9f)
        horizontalLineTo(8f)
        moveTo(16f, 13f)
        horizontalLineTo(8f)
        moveTo(16f, 17f)
        horizontalLineTo(8f)
      }.build()
  }

  val Film: ImageVector by lazy {
    builder("Film")
      .strokePath {
        moveTo(4f, 2f)
        horizontalLineToRelative(16f)
        arcToRelative(2f, 2f, 0f, false, true, 2f, 2f)
        verticalLineToRelative(16f)
        arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
        horizontalLineTo(4f)
        arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
        verticalLineTo(4f)
        arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
        close()
      }
      .strokePath {
        moveTo(7f, 2f)
        verticalLineToRelative(20f)
        moveTo(17f, 2f)
        verticalLineToRelative(20f)
        moveTo(2f, 12f)
        horizontalLineToRelative(20f)
        moveTo(2f, 7f)
        horizontalLineToRelative(5f)
        moveTo(2f, 17f)
        horizontalLineToRelative(5f)
        moveTo(17f, 17f)
        horizontalLineToRelative(5f)
        moveTo(17f, 7f)
        horizontalLineToRelative(5f)
      }.build()
  }

  val CornerUpLeft: ImageVector by lazy {
    builder("CornerUpLeft")
      .strokePath {
        moveTo(9f, 14f)
        lineTo(4f, 9f)
        lineToRelative(5f, -5f)
      }
      .strokePath {
        moveTo(4f, 9f)
        horizontalLineToRelative(10.5f)
        arcToRelative(5.5f, 5.5f, 0f, false, true, 5.5f, 5.5f)
        arcToRelative(5.5f, 5.5f, 0f, false, true, -5.5f, 5.5f)
        horizontalLineTo(11f)
      }.build()
  }

  val Info: ImageVector by lazy {
    builder("Info")
      .strokePath {
        moveTo(12f, 22f)
        arcToRelative(10f, 10f, 0f, true, false, 0f, -20f)
        arcToRelative(10f, 10f, 0f, false, false, 0f, 20f)
        close()
      }
      .strokePath {
        moveTo(12f, 16f)
        verticalLineToRelative(-4f)
        moveTo(12f, 8f)
        horizontalLineToRelative(0.01f)
      }.build()
  }

  val Terminal: ImageVector by lazy {
    builder("Terminal")
      .strokePath {
        moveTo(4f, 17f)
        lineToRelative(6f, -6f)
        lineToRelative(-6f, -6f)
        moveTo(12f, 19f)
        horizontalLineToRelative(8f)
      }.build()
  }

  val Bug: ImageVector by lazy {
    builder("Bug")
      .strokePath {
        moveTo(8f, 2f)
        lineToRelative(1.88f, 1.88f)
        moveTo(14.12f, 3.88f)
        lineTo(16f, 2f)
        moveTo(9f, 7.13f)
        verticalLineToRelative(-1f)
        arcToRelative(3f, 3f, 0f, true, true, 6f, 0f)
        verticalLineToRelative(1f)
      }
      .strokePath {
        moveTo(12f, 20f)
        curveToRelative(-3.3f, 0f, -6f, -2.7f, -6f, -6f)
        verticalLineToRelative(-3f)
        arcToRelative(4f, 4f, 0f, false, true, 4f, -4f)
        horizontalLineToRelative(4f)
        arcToRelative(4f, 4f, 0f, false, true, 4f, 4f)
        verticalLineToRelative(3f)
        curveToRelative(0f, 3.3f, -2.7f, 6f, -6f, 6f)
        close()
      }
      .strokePath {
        moveTo(12f, 20f)
        verticalLineToRelative(-9f)
        moveTo(6.53f, 9f)
        curveTo(4.6f, 8.8f, 3f, 7.1f, 3f, 5f)
        moveTo(6f, 13f)
        horizontalLineTo(2f)
        moveTo(3f, 21f)
        curveToRelative(0f, -2.1f, 1.7f, -3.9f, 3.8f, -4f)
        moveTo(20.97f, 5f)
        curveToRelative(0f, 2.1f, -1.6f, 3.8f, -3.5f, 4f)
        moveTo(22f, 13f)
        horizontalLineToRelative(-4f)
        moveTo(17.2f, 17f)
        curveToRelative(2.1f, 0.1f, 3.8f, 1.9f, 3.8f, 4f)
      }.build()
  }

  val ShieldCheck: ImageVector by lazy {
    builder("ShieldCheck")
      .strokePath {
        moveTo(20f, 13f)
        curveToRelative(0f, 5f, -3.5f, 7.5f, -7.66f, 8.95f)
        arcToRelative(1f, 1f, 0f, false, true, -0.67f, -0.01f)
        curveTo(7.5f, 20.5f, 4f, 18f, 4f, 13f)
        verticalLineTo(6f)
        arcToRelative(1f, 1f, 0f, false, true, 1f, -1f)
        curveToRelative(2f, 0f, 4.5f, -1.2f, 6.24f, -2.72f)
        arcToRelative(1.17f, 1.17f, 0f, false, true, 1.52f, 0f)
        curveTo(14.51f, 3.81f, 17f, 5f, 19f, 5f)
        arcToRelative(1f, 1f, 0f, false, true, 1f, 1f)
        close()
      }
      .strokePath {
        moveTo(9f, 12f)
        lineToRelative(2f, 2f)
        lineToRelative(4f, -4f)
      }.build()
  }

  val Network: ImageVector by lazy {
    builder("Network")
      .strokePath {
        moveTo(16f, 16f)
        horizontalLineToRelative(6f)
        verticalLineToRelative(6f)
        horizontalLineToRelative(-6f)
        close()
        moveTo(2f, 16f)
        horizontalLineToRelative(6f)
        verticalLineToRelative(6f)
        horizontalLineTo(2f)
        close()
        moveTo(9f, 2f)
        horizontalLineToRelative(6f)
        verticalLineToRelative(6f)
        horizontalLineTo(9f)
        close()
      }
      .strokePath {
        moveTo(5f, 16f)
        verticalLineToRelative(-3f)
        arcToRelative(1f, 1f, 0f, false, true, 1f, -1f)
        horizontalLineToRelative(12f)
        arcToRelative(1f, 1f, 0f, false, true, 1f, 1f)
        verticalLineToRelative(3f)
        moveTo(12f, 12f)
        verticalLineTo(8f)
      }.build()
  }

  val Route: ImageVector by lazy {
    builder("Route")
      .strokePath {
        moveTo(6f, 22f)
        arcToRelative(3f, 3f, 0f, true, false, 0f, -6f)
        arcToRelative(3f, 3f, 0f, false, false, 0f, 6f)
        close()
        moveTo(18f, 8f)
        arcToRelative(3f, 3f, 0f, true, false, 0f, -6f)
        arcToRelative(3f, 3f, 0f, false, false, 0f, 6f)
        close()
      }
      .strokePath {
        moveTo(9f, 19f)
        horizontalLineToRelative(8.5f)
        arcToRelative(3.5f, 3.5f, 0f, false, false, 0f, -7f)
        horizontalLineToRelative(-11f)
        arcToRelative(3.5f, 3.5f, 0f, false, true, 0f, -7f)
        horizontalLineTo(15f)
      }.build()
  }

  val Database: ImageVector by lazy {
    builder("Database")
      .strokePath {
        moveTo(12f, 8f)
        curveToRelative(4.97f, 0f, 9f, -1.34f, 9f, -3f)
        reflectiveCurveToRelative(-4.03f, -3f, -9f, -3f)
        reflectiveCurveToRelative(-9f, 1.34f, -9f, 3f)
        reflectiveCurveToRelative(4.03f, 3f, 9f, 3f)
        close()
      }
      .strokePath {
        moveTo(3f, 5f)
        verticalLineTo(19f)
        curveToRelative(0f, 1.66f, 4f, 3f, 9f, 3f)
        reflectiveCurveToRelative(9f, -1.34f, 9f, -3f)
        verticalLineTo(5f)
      }
      .strokePath {
        moveTo(3f, 12f)
        curveToRelative(0f, 1.66f, 4f, 3f, 9f, 3f)
        reflectiveCurveToRelative(9f, -1.34f, 9f, -3f)
      }.build()
  }

  val GraduationCap: ImageVector by lazy {
    builder("GraduationCap")
      .strokePath {
        moveTo(21.42f, 10.922f)
        arcToRelative(1f, 1f, 0f, false, false, -0.019f, -1.838f)
        lineTo(12.83f, 5.18f)
        arcToRelative(2f, 2f, 0f, false, false, -1.66f, 0f)
        lineTo(2.6f, 9.08f)
        arcToRelative(1f, 1f, 0f, false, false, 0f, 1.832f)
        lineToRelative(8.57f, 3.908f)
        arcToRelative(2f, 2f, 0f, false, false, 1.66f, 0f)
        close()
      }
      .strokePath {
        moveTo(22f, 10f)
        verticalLineToRelative(6f)
        moveTo(6f, 12.5f)
        verticalLineTo(16f)
        curveToRelative(0f, 1.66f, 2.69f, 3f, 6f, 3f)
        reflectiveCurveToRelative(6f, -1.34f, 6f, -3f)
        verticalLineToRelative(-3.5f)
      }.build()
  }

  val BookOpen: ImageVector by lazy {
    builder("BookOpen")
      .strokePath {
        moveTo(12f, 7f)
        verticalLineToRelative(14f)
      }
      .strokePath {
        moveTo(3f, 18f)
        arcToRelative(1f, 1f, 0f, false, true, -1f, -1f)
        verticalLineTo(4f)
        arcToRelative(1f, 1f, 0f, false, true, 1f, -1f)
        horizontalLineToRelative(5f)
        arcToRelative(4f, 4f, 0f, false, true, 4f, 4f)
        arcToRelative(4f, 4f, 0f, false, true, 4f, -4f)
        horizontalLineToRelative(5f)
        arcToRelative(1f, 1f, 0f, false, true, 1f, 1f)
        verticalLineToRelative(13f)
        arcToRelative(1f, 1f, 0f, false, true, -1f, 1f)
        horizontalLineToRelative(-6f)
        arcToRelative(3f, 3f, 0f, false, false, -3f, 3f)
        arcToRelative(3f, 3f, 0f, false, false, -3f, -3f)
        close()
      }.build()
  }

  val Gauge: ImageVector by lazy {
    builder("Gauge")
      .strokePath {
        moveTo(12f, 14f)
        lineToRelative(4f, -4f)
      }
      .strokePath {
        moveTo(3.34f, 19f)
        arcToRelative(10f, 10f, 0f, true, true, 17.32f, 0f)
      }.build()
  }

  val CloudUpload: ImageVector by lazy {
    builder("CloudUpload")
      .strokePath {
        moveTo(12f, 13f)
        verticalLineToRelative(8f)
        moveTo(4f, 14.899f)
        arcTo(7f, 7f, 0f, true, true, 15.71f, 8f)
        horizontalLineToRelative(1.79f)
        arcToRelative(4.5f, 4.5f, 0f, false, true, 2.5f, 8.242f)
      }
      .strokePath {
        moveTo(8f, 17f)
        lineToRelative(4f, -4f)
        lineToRelative(4f, 4f)
      }.build()
  }

  val ChevronDown: ImageVector by lazy {
    builder("ChevronDown")
      .strokePath {
        moveTo(6f, 9f)
        lineToRelative(6f, 6f)
        lineToRelative(6f, -6f)
      }.build()
  }

  val FileCode: ImageVector by lazy {
    builder("FileCode")
      .strokePath {
        moveTo(10f, 12.5f)
        lineTo(8f, 15f)
        lineToRelative(2f, 2.5f)
        moveTo(14f, 12.5f)
        lineToRelative(2f, 2.5f)
        lineToRelative(-2f, 2.5f)
      }
      .strokePath {
        moveTo(14f, 2f)
        verticalLineToRelative(4f)
        arcToRelative(2f, 2f, 0f, false, false, 2f, 2f)
        horizontalLineToRelative(4f)
      }
      .strokePath {
        moveTo(15f, 2f)
        horizontalLineTo(6f)
        arcToRelative(2f, 2f, 0f, false, false, -2f, 2f)
        verticalLineToRelative(16f)
        arcToRelative(2f, 2f, 0f, false, false, 2f, 2f)
        horizontalLineToRelative(12f)
        arcToRelative(2f, 2f, 0f, false, false, 2f, -2f)
        verticalLineTo(7f)
        close()
      }.build()
  }

  val WrapText: ImageVector by lazy {
    builder("WrapText")
      .strokePath {
        moveTo(3f, 6f)
        horizontalLineToRelative(18f)
        moveTo(3f, 12f)
        horizontalLineToRelative(15f)
        arcToRelative(3f, 3f, 0f, true, true, 0f, 6f)
        horizontalLineToRelative(-4f)
      }
      .strokePath {
        moveTo(16f, 16f)
        lineToRelative(-2f, 2f)
        lineToRelative(2f, 2f)
        moveTo(3f, 18f)
        horizontalLineToRelative(7f)
      }.build()
  }

  val ListOrdered: ImageVector by lazy {
    builder("ListOrdered")
      .strokePath {
        moveTo(10f, 6f)
        horizontalLineToRelative(11f)
        moveTo(10f, 12f)
        horizontalLineToRelative(11f)
        moveTo(10f, 18f)
        horizontalLineToRelative(11f)
        moveTo(4f, 6f)
        horizontalLineToRelative(1f)
        verticalLineToRelative(4f)
        moveTo(4f, 10f)
        horizontalLineToRelative(2f)
        moveTo(6f, 18f)
        horizontalLineTo(4f)
        curveToRelative(0f, -1f, 2f, -2f, 2f, -3f)
        reflectiveCurveToRelative(-1f, -1.5f, -2f, -1f)
      }.build()
  }

  val AlertTriangle: ImageVector by lazy {
    builder("AlertTriangle")
      .strokePath {
        moveTo(21.73f, 18f)
        lineToRelative(-8f, -14f)
        arcToRelative(2f, 2f, 0f, false, false, -3.48f, 0f)
        lineToRelative(-8f, 14f)
        arcTo(2f, 2f, 0f, false, false, 4f, 21f)
        horizontalLineToRelative(16f)
        arcToRelative(2f, 2f, 0f, false, false, 1.73f, -3f)
        close()
      }
      .strokePath {
        moveTo(12f, 9f)
        verticalLineToRelative(4f)
        moveTo(12f, 17f)
        horizontalLineToRelative(0.01f)
      }.build()
  }

  val MessageSquarePlus: ImageVector by lazy {
    builder("MessageSquarePlus")
      .strokePath {
        moveTo(21f, 15f)
        arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
        horizontalLineTo(7f)
        lineToRelative(-4f, 4f)
        verticalLineTo(5f)
        arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
        horizontalLineToRelative(14f)
        arcToRelative(2f, 2f, 0f, false, true, 2f, 2f)
        close()
      }
      .strokePath {
        moveTo(12f, 7f)
        verticalLineToRelative(6f)
        moveTo(9f, 10f)
        horizontalLineToRelative(6f)
      }.build()
  }

  val GitBranch: ImageVector by lazy {
    builder("GitBranch")
      .strokePath {
        moveTo(6f, 3f)
        verticalLineToRelative(12f)
      }
      .strokePath {
        moveTo(18f, 6f)
        moveToRelative(-3f, 0f)
        arcToRelative(3f, 3f, 0f, true, true, 6f, 0f)
        arcToRelative(3f, 3f, 0f, true, true, -6f, 0f)
      }
      .strokePath {
        moveTo(6f, 18f)
        moveToRelative(-3f, 0f)
        arcToRelative(3f, 3f, 0f, true, true, 6f, 0f)
        arcToRelative(3f, 3f, 0f, true, true, -6f, 0f)
      }
      .strokePath {
        moveTo(18f, 9f)
        arcToRelative(9f, 9f, 0f, false, true, -9f, 9f)
      }.build()
  }

  val Layers: ImageVector by lazy {
    builder("Layers")
      .strokePath {
        moveTo(12f, 2f)
        lineTo(2f, 7f)
        lineToRelative(10f, 5f)
        lineToRelative(10f, -5f)
        close()
      }
      .strokePath {
        moveTo(2f, 17f)
        lineToRelative(10f, 5f)
        lineToRelative(10f, -5f)
      }
      .strokePath {
        moveTo(2f, 12f)
        lineToRelative(10f, 5f)
        lineToRelative(10f, -5f)
      }.build()
  }

  val Maximize2: ImageVector by lazy {
    builder("Maximize2")
      .strokePath {
        moveTo(15f, 3f)
        horizontalLineToRelative(6f)
        verticalLineToRelative(6f)
      }
      .strokePath {
        moveTo(9f, 21f)
        horizontalLineTo(3f)
        verticalLineToRelative(-6f)
      }
      .strokePath {
        moveTo(21f, 3f)
        lineToRelative(-7f, 7f)
      }
      .strokePath {
        moveTo(3f, 21f)
        lineToRelative(7f, -7f)
      }.build()
  }

  val Mic: ImageVector by lazy {
    builder("Mic")
      .strokePath {
        moveTo(12f, 2f)
        arcToRelative(3f, 3f, 0f, false, false, -3f, 3f)
        verticalLineToRelative(7f)
        arcToRelative(3f, 3f, 0f, false, false, 6f, 0f)
        verticalLineTo(5f)
        arcToRelative(3f, 3f, 0f, false, false, -3f, -3f)
        close()
      }
      .strokePath {
        moveTo(19f, 10f)
        verticalLineToRelative(2f)
        arcToRelative(7f, 7f, 0f, false, true, -14f, 0f)
        verticalLineToRelative(-2f)
      }
      .strokePath {
        moveTo(12f, 19f)
        verticalLineToRelative(3f)
      }.build()
  }

  val Play: ImageVector by lazy {
    builder("Play")
      .strokePath {
        moveTo(6f, 3f)
        lineToRelative(14f, 9f)
        lineToRelative(-14f, 9f)
        close()
      }.build()
  }

  val Pause: ImageVector by lazy {
    builder("Pause")
      .strokePath {
        moveTo(14f, 4f)
        horizontalLineToRelative(4f)
        verticalLineToRelative(16f)
        horizontalLineToRelative(-4f)
        close()
      }
      .strokePath {
        moveTo(6f, 4f)
        horizontalLineToRelative(4f)
        verticalLineToRelative(16f)
        horizontalLineToRelative(-4f)
        close()
      }.build()
  }

  val Volume2: ImageVector by lazy {
    builder("Volume2")
      .strokePath {
        moveTo(11f, 5f)
        lineTo(6f, 9f)
        horizontalLineTo(2f)
        verticalLineToRelative(6f)
        horizontalLineToRelative(4f)
        lineToRelative(5f, 4f)
        close()
      }
      .strokePath {
        moveTo(15.54f, 8.46f)
        arcToRelative(5f, 5f, 0f, false, true, 0f, 7.07f)
      }
      .strokePath {
        moveTo(19.07f, 4.93f)
        arcToRelative(10f, 10f, 0f, false, true, 0f, 14.14f)
      }.build()
  }
}
