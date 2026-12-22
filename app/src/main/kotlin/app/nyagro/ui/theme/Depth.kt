package app.nyagro.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Subtle 2D to 3D lift: soft blue shadow, a white-to-mist surface and a bright top edge.
 * Use for cards and tiles. Keep elevation small so it stays calm.
 */
fun Modifier.raised(
    shape: Shape = RoundedCornerShape(22.dp),
    elevation: Dp = 12.dp,
): Modifier = this
    .shadow(
        elevation = elevation,
        shape = shape,
        clip = false,
        ambientColor = Color(0x331573CF),
        spotColor = Color(0x661573CF),
    )
    .background(Brush.verticalGradient(listOf(Color.White, NyagroColors.Mist)), shape)
    .border(1.dp, Color(0xFFE1EDF8), shape)

enum class PageKind { Blobs, Top }

private fun DrawScope.blob(color: Color, cx: Float, cy: Float, rx: Float, ry: Float) {
    withTransform({ scale(1f, ry / rx, Offset(cx, cy)) }) {
        drawCircle(
            brush = Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), center = Offset(cx, cy), radius = rx),
            radius = rx,
            center = Offset(cx, cy),
        )
    }
}

/** The soft blue page wash used behind every screen. Blobs: two cloudy corners. Top: one glow from the top edge. */
fun Modifier.pageBackground(kind: PageKind = PageKind.Blobs): Modifier = this.drawBehind {
    val w = size.width
    val h = size.height
    when (kind) {
        PageKind.Blobs -> {
            drawRect(Brush.verticalGradient(0f to Color(0xFFF1F8FF), 0.55f to Color.White, 1f to Color.White))
            blob(Color(0xFFCFE7FF), w * 0.15f, 0f, w * 0.70f, h * 0.28f)
            blob(Color(0xFFE2EEFF), w, h * 0.26f, w * 0.60f, h * 0.30f)
        }
        PageKind.Top -> {
            drawRect(Color.White)
            blob(Color(0xFFE3F1FF), w * 0.5f, 0f, w * 1.2f, h * 0.40f)
        }
    }
}
