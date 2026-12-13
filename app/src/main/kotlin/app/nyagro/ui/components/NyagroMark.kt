package app.nyagro.ui.components

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.graphics.drawscope.translate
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
            // soft shadow under the canopy, then the canopy with a light top and a deeper bottom
            translate(top = 2.5f) { drawPath(canopy, Color(0x442E90E8)) }
            drawPath(
                canopy,
                Brush.verticalGradient(
                    listOf(Color(0xFFC4E8FF), Color(0xFF2E90E8)),
                    startY = 7f,
                    endY = 38f,
                ),
            )
            // a thin highlight along the top of the cloud gives it a little depth
            drawPath(canopy, Color(0x55FFFFFF), style = Stroke(width = 0.8f))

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
