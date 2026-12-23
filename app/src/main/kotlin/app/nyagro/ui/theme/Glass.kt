package app.nyagro.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.ui.components.IconKind
import app.nyagro.ui.components.NIcon

/** The design's ".g" glass card: translucent white gradient, 1dp white border. No elevation shadow, so nothing ghosts through. */
fun Modifier.glass(radius: Dp = 22.dp): Modifier {
    val shape = RoundedCornerShape(radius)
    return this
        .clip(shape)
        .background(Brush.verticalGradient(listOf(Color(0xE0FFFFFF), Color(0x9EEEF6FF))))
        .border(1.dp, Color(0xF2FFFFFF), shape)
}

/** The design's ".btn": 54dp, radius 16, blue gradient, label with an arrow. */
@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    arrow: Boolean = true,
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(shape)
            .background(
                if (enabled || loading) Brush.verticalGradient(listOf(Color(0xFF3578B5), Color(0xFF285C8F)))
                else Brush.verticalGradient(listOf(Color(0xFFA9C3DA), Color(0xFF93AFC8))),
            )
            .border(1.dp, Color(0x66FFFFFF), shape)
            .clickable(enabled = enabled && !loading) { onClick() },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp))
        } else {
            Text(text, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            if (arrow) {
                Spacer(Modifier.width(10.dp))
                NIcon(IconKind.Arrow, Color.White, Modifier.size(18.dp))
            }
        }
    }
}
