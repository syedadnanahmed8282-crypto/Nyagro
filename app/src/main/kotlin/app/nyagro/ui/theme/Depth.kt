package app.nyagro.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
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
        ambientColor = Color(0x1A0B3A66),
        spotColor = Color(0x330B3A66),
    )
    .background(Brush.verticalGradient(listOf(Color.White, NyagroColors.Mist)), shape)
    .border(1.dp, Brush.verticalGradient(listOf(Color.White, NyagroColors.Line)), shape)
