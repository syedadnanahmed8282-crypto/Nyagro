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
 * Glass card: a bright translucent white-to-mist surface, a white top edge and a soft blue shadow.
 * A translucent layered look (no real blur) so it stays smooth on low-end phones.
 */
fun Modifier.raised(
    shape: Shape = RoundedCornerShape(22.dp),
    elevation: Dp = 8.dp,
): Modifier = this
    .shadow(
        elevation = elevation,
        shape = shape,
        clip = false,
        ambientColor = Color(0x242C6396),
        spotColor = Color(0x3D2C6396),
    )
    .background(Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFEDF5FD))), shape)
    .border(1.dp, Brush.verticalGradient(listOf(Color(0xF2FFFFFF), Color(0x80FFFFFF))), shape)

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

/** The sky page wash behind every screen: a blue-to-white sky with soft muted orbs (sky, lilac, mint, sand). */
fun Modifier.pageBackground(kind: PageKind = PageKind.Blobs): Modifier = this.drawBehind {
    val w = size.width
    val h = size.height
    drawRect(Brush.verticalGradient(0f to Color(0xFFBFDDF6), 0.5f to Color(0xFFE3F0FB), 1f to Color(0xFFF6FAFE)))
    when (kind) {
        PageKind.Blobs -> {
            blob(Color(0x8C7FB6E6), w * 0.05f, h * 0.02f, w * 0.65f, h * 0.20f)
            blob(Color(0x73C4BDE6), w * 0.95f, h * 0.12f, w * 0.55f, h * 0.17f)
            blob(Color(0x66A8D2CA), w * 0.10f, h * 0.62f, w * 0.60f, h * 0.18f)
            blob(Color(0x66EAD6BE), w * 0.95f, h * 0.90f, w * 0.55f, h * 0.16f)
        }
        PageKind.Top -> {
            blob(Color(0x8C7FB6E6), w * 0.2f, 0f, w * 0.8f, h * 0.22f)
            blob(Color(0x66C4BDE6), w * 1.0f, h * 0.10f, w * 0.55f, h * 0.15f)
        }
    }
}
