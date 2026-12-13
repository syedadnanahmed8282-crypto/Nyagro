package app.nyagro.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import app.nyagro.ui.theme.NyagroColors

/** The banyan mark: a cloud canopy with aerial roots hanging down and roots below. Drawn on a 64 unit grid. */
@Composable
fun NyagroMark(modifier: Modifier = Modifier) {
    Canvas(modifier.aspectRatio(1f)) {
        val s = size.minDimension / 64f
        scale(scale = s, pivot = Offset.Zero) {
            val canopy = Path().apply {
                addOval(Rect(center = Offset(19f, 26f), radius = 9f))
                addOval(Rect(center = Offset(31f, 19f), radius = 12f))
                addOval(Rect(center = Offset(44f, 23f), radius = 10f))
                addOval(Rect(center = Offset(14f, 32f), radius = 6f))
                addOval(Rect(center = Offset(50f, 31f), radius = 6.5f))
                addRoundRect(RoundRect(left = 12f, top = 28f, right = 55f, bottom = 38f, cornerRadius = CornerRadius(5f)))
            }
            drawPath(
                canopy,
                Brush.verticalGradient(
                    listOf(Color(0xFF9AD6FF), Color(0xFF2E90E8)),
                    startY = 0f,
                    endY = 64f,
                ),
            )

            val stroke = Stroke(width = 1.7f, cap = StrokeCap.Round)
            val root = NyagroColors.Navy

            val hanging = Path().apply {
                moveTo(18f, 38.5f); relativeLineTo(0f, 7f)
                moveTo(23f, 38.5f); relativeLineTo(0f, 4.5f)
                moveTo(42f, 38.5f); relativeLineTo(0f, 4.5f)
                moveTo(47f, 38.5f); relativeLineTo(0f, 8f)
            }
            drawPath(hanging, root, style = stroke)

            val ground = Path().apply {
                moveTo(32f, 49f); relativeCubicTo(-2f, 4f, -7f, 6f, -13f, 7.5f)
                moveTo(32f, 49f); relativeCubicTo(2f, 4f, 7f, 6f, 13f, 7.5f)
                moveTo(32f, 49f); relativeLineTo(0f, 10f)
                moveTo(32f, 49f); relativeCubicTo(-1f, 3f, -3.5f, 5f, -6.5f, 8f)
                moveTo(32f, 49f); relativeCubicTo(1f, 3f, 3.5f, 5f, 6.5f, 8f)
            }
            drawPath(ground, root, style = stroke)

            val trunk = Path().apply {
                moveTo(27.5f, 37.5f)
                relativeCubicTo(0.2f, 5f, -0.8f, 8f, -3.5f, 11.5f)
                relativeLineTo(16f, 0f)
                relativeCubicTo(-2.7f, -3.5f, -3.7f, -6.5f, -3.5f, -11.5f)
                close()
            }
            drawPath(trunk, root)
        }
    }
}

/** The mark on its raised white tile, exactly as the brand board shows it. Use this wherever the logo stands alone. */
@Composable
fun NyagroLogoTile(size: Dp, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(size * 0.285f)
    Box(
        modifier
            .size(size)
            .shadow(size * 0.18f, shape, clip = false, ambientColor = Color(0x331573CF), spotColor = Color(0x661573CF))
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFF1F8FF))))
            .border(1.dp, Color(0xFFE3EEF9), shape),
        contentAlignment = Alignment.Center,
    ) { NyagroMark(Modifier.size(size * 0.71f)) }
}
