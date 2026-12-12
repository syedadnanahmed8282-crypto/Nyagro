package app.nyagro.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.ui.theme.NyagroColors

/** Gradient button with a springy press. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && enabled && !loading) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
        label = "press",
    )
    val fade by animateFloatAsState(if (enabled || loading) 1f else 0.45f, tween(250), label = "enabled")
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
                alpha = fade
            }
            .shadow(14.dp, shape, clip = false, ambientColor = Color(0x331573CF), spotColor = Color(0x661573CF))
            .clip(shape)
            .background(Brush.verticalGradient(listOf(NyagroColors.ButtonTop, NyagroColors.ButtonBottom)))
            .border(1.dp, Brush.verticalGradient(listOf(Color(0x66FFFFFF), Color.Transparent)), shape)
            .clickable(interactionSource = source, indication = null, enabled = enabled && !loading, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(24.dp))
        } else {
            Text(text, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
    }
}

/** Round check box that fills with sky blue. */
@Composable
fun CheckDot(checked: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val fill by animateColorAsState(
        if (checked) NyagroColors.Sky600 else Color.White,
        tween(220),
        label = "checkFill",
    )
    val tickAlpha by animateFloatAsState(if (checked) 1f else 0f, tween(180), label = "tick")
    Box(
        modifier = modifier
            .size(26.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(fill)
            .border(1.5.dp, if (checked) NyagroColors.Sky600 else NyagroColors.NavInactive, RoundedCornerShape(9.dp))
            .clickable(onClick = onToggle),
        contentAlignment = Alignment.Center,
    ) {
        Text("✓", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, modifier = Modifier.graphicsLayer { alpha = tickAlpha })
    }
}
