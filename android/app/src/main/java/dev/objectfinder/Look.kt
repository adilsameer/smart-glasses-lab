package dev.objectfinder

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

val Shell = Color(0xFF0B0B0C)
val Raised = Color(0xFF1F1F22)
val Ink = Color(0xFF111113)
val InkSoft = Color(0xFF62626A)
val Mist = Color(0xFFF1F1F3)
val OnShellSoft = Color(0xFFB0B0B7)
val Online = Color(0xFF5FE0A5)
val Dot = Color(0xFF2F6BFF)
val Alert = Color(0xFFFFB4A9)

@OptIn(ExperimentalTextApi::class)
private fun hanken(weight: FontWeight) =
    Font(R.font.hanken_grotesk, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

private val Hanken = FontFamily(hanken(FontWeight.Normal), hanken(FontWeight.Medium), hanken(FontWeight.SemiBold))

private val type = Typography(
    displayLarge = TextStyle(fontFamily = Hanken, fontWeight = FontWeight.SemiBold, fontSize = 84.sp, lineHeight = 84.sp, letterSpacing = (-0.045).em, fontFeatureSettings = "tnum"),
    titleLarge = TextStyle(fontFamily = Hanken, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.015).em),
    titleMedium = TextStyle(fontFamily = Hanken, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontFamily = Hanken, fontSize = 17.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = Hanken, fontSize = 15.sp, lineHeight = 21.sp),
    labelLarge = TextStyle(fontFamily = Hanken, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 20.sp),
)

/** Black shell, white cards, one look in light and dark mode. */
@Composable
fun PeopleCounterTheme(content: @Composable () -> Unit) =
    MaterialTheme(
        lightColorScheme(
            primary = Ink, onPrimary = Color.White, surface = Color.White, onSurface = Ink, onSurfaceVariant = InkSoft,
            secondaryContainer = Ink, onSecondaryContainer = Color.White, outline = Color(0xFF8A8A92),
        ),
        typography = type,
        content = content,
    )

private val band = arrayOf(
    0.24f to Color(0xFF09090B), 0.35f to Color(0xFF7A2A0A), 0.43f to Color(0xFFFF8A2A), 0.48f to Color(0xFFFFF1C9),
    0.53f to Color(0xFFBFE9FF), 0.60f to Color(0xFF2F6BFF), 0.70f to Color(0xFF0A0F2A), 0.82f to Color(0xFF09090B),
)

/** A ball of dark glass with light turning through it. */
@Composable
fun Orb(modifier: Modifier = Modifier, turning: Boolean = true) {
  val angle = if (turning) {
    val turn by rememberInfiniteTransition(label = "orb")
        .animateFloat(0f, 360f, infiniteRepeatable(tween(14_000, easing = LinearEasing)), label = "turn")
    turn
  } else 0f
  Canvas(modifier) {
    val radius = size.minDimension / 2
    val rim = radius * 0.02f + 1.dp.toPx()
    val ball = Path().apply { addOval(Rect(center, radius)) }
    clipPath(ball) {
      rotate(28f + angle) {
        drawCircle(Brush.linearGradient(*band, start = Offset(0f, center.y), end = Offset(size.width, center.y)), radius)
        // A second, off-centre lens makes the light bend as it turns.
        val lens = Offset(center.x + radius * 0.62f, center.y - radius * 0.2f)
        drawCircle(
            Brush.linearGradient(*band, start = Offset(lens.x, 0f), end = Offset(lens.x - radius, size.height)),
            radius * 0.7f, lens, alpha = 0.85f,
        )
        drawCircle(Color.White.copy(alpha = 0.7f), radius * 0.7f, lens, style = Stroke(rim * 0.4f))
      }
      drawCircle(Brush.radialGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.75f), center = center, radius = radius), radius)
      drawCircle(
          Brush.radialGradient(listOf(Color.White.copy(alpha = 0.45f), Color.Transparent), Offset(center.x - radius * 0.35f, center.y - radius * 0.5f), radius * 0.55f),
          radius,
      )
    }
    drawCircle(Color.White, radius - rim / 2, style = Stroke(rim))
  }
}
