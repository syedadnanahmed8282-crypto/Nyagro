package app.nyagro.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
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
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        if (pressed && enabled && !loading) 0.96f else 1f,
        spring(dampingRatio = 0.6f, stiffness = 500f),
        label = "press",
    )
    Row(
        modifier
            .fillMaxWidth()
            .height(54.dp)
            .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
            .clip(shape)
            .background(
                if (enabled || loading) Brush.verticalGradient(listOf(Color(0xFF3578B5), Color(0xFF285C8F)))
                else Brush.verticalGradient(listOf(Color(0xFFA9C3DA), Color(0xFF93AFC8))),
            )
            .border(1.dp, Color(0x66FFFFFF), shape)
            .clickable(interactionSource = source, indication = null, enabled = enabled && !loading) { onClick() },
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

private val RiseEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/** The design's ".rs": fades in and rises a little, once, after [delayMs]. */
fun Modifier.riseIn(delayMs: Int = 0, distance: Dp = 14.dp): Modifier = composed {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(delayMs.toLong())
        a.animateTo(1f, tween(700, easing = RiseEase))
    }
    this.graphicsLayer {
        alpha = a.value
        translationY = (1f - a.value) * distance.toPx()
    }
}

/** The design's ".fl": a slow float up and down, forever. */
fun Modifier.floating(amount: Dp = 8.dp): Modifier = composed {
    val t = rememberInfiniteTransition(label = "float")
    val y by t.animateFloat(
        initialValue = 0f,
        targetValue = -1f,
        animationSpec = infiniteRepeatable(tween(2750, easing = CubicBezierEasing(0.45f, 0f, 0.55f, 1f)), RepeatMode.Reverse),
        label = "floatY",
    )
    this.graphicsLayer { translationY = y * amount.toPx() }
}

/** The design's ".pp" pop: scales in with a small overshoot. */
fun Modifier.popIn(delayMs: Int = 0): Modifier = composed {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(delayMs.toLong())
        a.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow))
    }
    this.graphicsLayer {
        alpha = a.value.coerceIn(0f, 1f)
        scaleX = 0.6f + 0.4f * a.value
        scaleY = 0.6f + 0.4f * a.value
    }
}
