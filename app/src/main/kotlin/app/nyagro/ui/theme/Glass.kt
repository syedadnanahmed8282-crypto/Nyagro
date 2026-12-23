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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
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
import app.nyagro.ui.components.IconChip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.style.TextOverflow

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

/** The design's chip tones: icon colour, fill and the deeper end of the fill. */
enum class Tone(val fg: Color, val bg: Color, val bg2: Color) {
    Sky(Color(0xFF2A6AA3), Color(0xFFDCEAF8), Color(0xFFC5DBF1)),
    Mint(Color(0xFF2F6A5E), Color(0xFFD7EAE4), Color(0xFFC3DED5)),
    Peach(Color(0xFF86583A), Color(0xFFF0E1D4), Color(0xFFE6D0BE)),
    Lilac(Color(0xFF51499A), Color(0xFFE3E0F0), Color(0xFFD3CEEA)),
    Sand(Color(0xFF6F5E22), Color(0xFFEEE7D1), Color(0xFFE0D6B0)),
    Rose(Color(0xFF7F4655), Color(0xFFEDDDE1), Color(0xFFE0C9CF)),
}

@Composable
fun ToneChip(kind: IconKind, tone: Tone, size: Dp = 40.dp, radius: Dp = 13.dp, iconSize: Dp = 20.dp) {
    IconChip(kind, tone.fg, tone.bg, size = size, iconSize = iconSize, radius = radius, bg2 = tone.bg2, lifted = false)
}

/** The design's ".ib2" header button: a 40dp raised circle with one icon. */
@Composable
fun IbButton(kind: IconKind, label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .raised(CircleShape, 8.dp)
            .clip(CircleShape)
            .clickable(onClickLabel = label) { onClick() },
        contentAlignment = Alignment.Center,
    ) { NIcon(kind, Color(0xFF16324F), Modifier.size(20.dp)) }
}

/** Screen header: 30sp title, optional subtitle, buttons on the right. */
@Composable
fun GlassHeader(title: String, subtitle: String? = null, leading: @Composable () -> Unit = {}, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().height(if (subtitle != null) 56.dp else 48.dp), verticalAlignment = Alignment.CenterVertically) {
        leading()
        Column(Modifier.weight(1f)) {
            Text(title, color = Color(0xFF16324F), fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.9).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, color = Color(0xFF3F5A75), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

/** The design's list card: one raised rounded card holding rows with thin dividers. */
@Composable
fun GlassList(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().raised(RoundedCornerShape(22.dp), 12.dp).clip(RoundedCornerShape(22.dp))) { content() }
}

@Composable
fun LrDivider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFE4EEF8)))
}

/** The design's ".lr" row: chip, name and meta, optional trailing content, min height 60dp. */
@Composable
fun LrRow(
    title: String,
    meta: String?,
    onClick: (() -> Unit)? = null,
    highlighted: Boolean = false,
    chip: @Composable () -> Unit,
    trailing: @Composable () -> Unit = { NIcon(IconKind.Chevron, Color(0xFF9AA9BA), Modifier.size(18.dp)) },
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (highlighted) Modifier.background(Color(0xB3D6E8FA)) else Modifier)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .height(60.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        chip()
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color(0xFF16324F), fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!meta.isNullOrEmpty()) Text(meta, color = Color(0xFF5F748A), fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }
}

/** The design's ".sr" search field shell: 48dp pill with an inset look. Put the text inside. */
@Composable
fun SearchShell(height: Dp = 52.dp, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val shape = RoundedCornerShape(height / 2)
    Row(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0x8CFFFFFF), Color(0xD1FFFFFF))))
            .border(1.dp, Color(0xE6FFFFFF), shape)
            .padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}
