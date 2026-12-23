package app.nyagro.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.ui.theme.NyagroColors

enum class IconKind {
    Home, Folder, FolderPlus, Image, Transfer, Settings, Upload, Download, File, Play, Music, Note,
    Lock, Key, Shield, Search, Compress, More, Check, Back, Chevron, Sort, Trash, Close, CloudUp, Arrow,
    CircleCheck, CircleX, CircleClock, CircleDown, Phone, Wifi, Bolt, PlayTri, Pause, Star, StarFill, Shuffle, Repeat, Timer, List, Captions, Fullscreen, Pip, Replay, Forward, Grid, Rows,
}

/** Line icons drawn with shapes, so no icon library is needed. The grid is 24 by 24. */
@Composable
fun NIcon(kind: IconKind, tint: Color, modifier: Modifier = Modifier.size(24.dp)) {
    Canvas(modifier) {
        val k = size.width / 24f
        val sw = Stroke(width = 1.7f * k, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun line(a: Float, b: Float, c: Float, d: Float) {
            drawLine(tint, Offset(a * k, b * k), Offset(c * k, d * k), strokeWidth = 1.7f * k, cap = StrokeCap.Round)
        }
        fun poly(vararg v: Float, close: Boolean = false) {
            val p = Path()
            p.moveTo(v[0] * k, v[1] * k)
            var i = 2
            while (i < v.size) {
                p.lineTo(v[i] * k, v[i + 1] * k)
                i += 2
            }
            if (close) p.close()
            drawPath(p, tint, style = sw)
        }
        fun box(x: Float, y: Float, w: Float, h: Float, r: Float) {
            drawRoundRect(tint, Offset(x * k, y * k), Size(w * k, h * k), CornerRadius(r * k), style = sw)
        }
        fun ring(cx: Float, cy: Float, r: Float) {
            drawCircle(tint, r * k, Offset(cx * k, cy * k), style = sw)
        }
        fun dot(cx: Float, cy: Float, r: Float) {
            drawCircle(tint, r * k, Offset(cx * k, cy * k), style = Fill)
        }
        fun folderShape() {
            poly(3.5f, 8f, 3.5f, 18f, 5.5f, 19.5f, 18.5f, 19.5f, 20.5f, 18f, 20.5f, 9.5f, 19f, 8f, 11.5f, 8f, 9.5f, 5.5f, 5.5f, 5.5f, 3.5f, 7f, 3.5f, 8f)
        }
        when (kind) {
            IconKind.Home -> {
                poly(4f, 11.5f, 12f, 4.5f, 20f, 11.5f)
                poly(6f, 10f, 6f, 19f, 18f, 19f, 18f, 10f)
                poly(10f, 19f, 10f, 15f, 14f, 15f, 14f, 19f)
            }
            IconKind.Folder -> folderShape()
            IconKind.FolderPlus -> {
                folderShape()
                line(12f, 11.5f, 12f, 16f)
                line(9.8f, 13.8f, 14.2f, 13.8f)
            }
            IconKind.Image -> {
                box(3.5f, 4.5f, 17f, 15f, 4f)
                ring(9f, 10f, 1.6f)
                poly(4.5f, 17f, 9f, 13f, 13f, 16.5f, 15.5f, 14f, 20f, 17.5f)
            }
            IconKind.Transfer -> {
                ring(12f, 12f, 8.5f)
                line(9f, 16f, 9f, 8f)
                poly(6.5f, 10.5f, 9f, 8f, 11.5f, 10.5f)
                line(15f, 8f, 15f, 16f)
                poly(12.5f, 13.5f, 15f, 16f, 17.5f, 13.5f)
            }
            IconKind.Settings -> {
                line(4f, 8f, 12.9f, 8f)
                line(18.1f, 8f, 20f, 8f)
                line(4f, 16f, 6f, 16f)
                line(11.1f, 16f, 20f, 16f)
                ring(15.5f, 8f, 2.6f)
                ring(8.5f, 16f, 2.6f)
            }
            IconKind.Upload -> {
                line(12f, 16.5f, 12f, 6f)
                poly(8f, 10f, 12f, 6f, 16f, 10f)
                line(5f, 19.5f, 19f, 19.5f)
            }
            IconKind.Download -> {
                line(12f, 4f, 12f, 15f)
                poly(8f, 11f, 12f, 15f, 16f, 11f)
                line(5f, 19.5f, 19f, 19.5f)
            }
            IconKind.File -> {
                poly(6f, 3.5f, 13.5f, 3.5f, 18f, 8f, 18f, 20.5f, 6f, 20.5f, close = true)
                poly(13.5f, 3.5f, 13.5f, 8f, 18f, 8f)
                line(9f, 13f, 15f, 13f)
                line(9f, 16.5f, 13f, 16.5f)
            }
            IconKind.Play -> {
                box(3.5f, 5f, 17f, 14f, 4f)
                poly(10.5f, 9.2f, 15f, 12f, 10.5f, 14.8f, close = true)
            }
            IconKind.Star, IconKind.StarFill -> {
                val st = Path().apply {
                    moveTo(12f * k, 4.2f * k); lineTo(14.4f * k, 9.1f * k); lineTo(19.8f * k, 9.9f * k); lineTo(15.9f * k, 13.7f * k)
                    lineTo(16.8f * k, 19.1f * k); lineTo(12f * k, 16.6f * k); lineTo(7.2f * k, 19.1f * k); lineTo(8.1f * k, 13.7f * k)
                    lineTo(4.2f * k, 9.9f * k); lineTo(9.6f * k, 9.1f * k); close()
                }
                if (kind == IconKind.StarFill) drawPath(st, tint, style = Fill)
                drawPath(st, tint, style = sw)
            }
            IconKind.Shuffle -> {
                poly(4f, 7f, 7.5f, 7f, 16.5f, 17f, 20f, 17f)
                poly(4f, 17f, 7.5f, 17f, 10f, 14.5f)
                poly(14f, 9.5f, 16.5f, 7f, 20f, 7f)
                poly(17.5f, 14.5f, 20f, 17f, 17.5f, 19.5f)
                poly(17.5f, 4.5f, 20f, 7f, 17.5f, 9.5f)
            }
            IconKind.Repeat -> {
                poly(4f, 11f, 4f, 9f, 7f, 6f, 19f, 6f)
                poly(16.5f, 3.5f, 19f, 6f, 16.5f, 8.5f)
                poly(20f, 13f, 20f, 15f, 17f, 18f, 5f, 18f)
                poly(7.5f, 15.5f, 5f, 18f, 7.5f, 20.5f)
            }
            IconKind.Timer -> {
                ring(12f, 13.5f, 7f)
                poly(12f, 10f, 12f, 13.5f, 14.2f, 14.8f)
                line(9.5f, 3.5f, 14.5f, 3.5f)
            }
            IconKind.List -> {
                line(4f, 7f, 16f, 7f); line(4f, 12f, 16f, 12f); line(4f, 17f, 11f, 17f)
                poly(17f, 14.5f, 17f, 19.5f, 21f, 17f, close = true)
            }
            IconKind.Grid -> {
                box(4f, 4f, 6.5f, 6.5f, 1.8f); box(13.5f, 4f, 6.5f, 6.5f, 1.8f)
                box(4f, 13.5f, 6.5f, 6.5f, 1.8f); box(13.5f, 13.5f, 6.5f, 6.5f, 1.8f)
            }
            IconKind.Rows -> {
                line(4f, 7f, 20f, 7f); line(4f, 12f, 20f, 12f); line(4f, 17f, 20f, 17f)
            }
            IconKind.Captions -> {
                box(3f, 5.5f, 18f, 13f, 3.5f)
                line(7f, 11f, 10.5f, 11f); line(13.5f, 11f, 17f, 11f); line(7f, 14.5f, 12f, 14.5f)
            }
            IconKind.Fullscreen -> {
                poly(4f, 9f, 4f, 6f, 6f, 4f, 9f, 4f); poly(20f, 9f, 20f, 6f, 18f, 4f, 15f, 4f)
                poly(4f, 15f, 4f, 18f, 6f, 20f, 9f, 20f); poly(20f, 15f, 20f, 18f, 18f, 20f, 15f, 20f)
            }
            IconKind.Replay -> {
                drawArc(tint, 180f, -295f, false, Offset(4.5f * k, 4.5f * k), Size(15f * k, 15f * k), style = sw)
                poly(4.5f, 4.5f, 4.5f, 8.5f, 8.5f, 8.5f)
            }
            IconKind.Forward -> {
                drawArc(tint, 0f, 295f, false, Offset(4.5f * k, 4.5f * k), Size(15f * k, 15f * k), style = sw)
                poly(19.5f, 4.5f, 19.5f, 8.5f, 15.5f, 8.5f)
            }
            IconKind.Pip -> {
                box(3f, 5.5f, 18f, 13f, 3.5f)
                box(12f, 11.5f, 6.5f, 4.5f, 1.5f)
            }
            IconKind.PlayTri -> {
                val tri = Path().apply {
                    moveTo(8f * k, 5.5f * k); lineTo(18.5f * k, 12f * k); lineTo(8f * k, 18.5f * k); close()
                }
                drawPath(tri, tint, style = Fill)
                drawPath(tri, tint, style = sw)
            }
            IconKind.Pause -> {
                drawRoundRect(tint, Offset(6.5f * k, 5f * k), Size(3.8f * k, 14f * k), CornerRadius(1.2f * k), style = Fill)
                drawRoundRect(tint, Offset(13.7f * k, 5f * k), Size(3.8f * k, 14f * k), CornerRadius(1.2f * k), style = Fill)
            }
            IconKind.Music -> {
                poly(9f, 17f, 9f, 6.5f, 18f, 4.5f, 18f, 15f)
                ring(7f, 17f, 2f)
                ring(16f, 15f, 2f)
            }
            IconKind.Note -> {
                box(5f, 3.5f, 14f, 17f, 3f)
                line(9f, 9f, 15f, 9f)
                line(9f, 12.5f, 15f, 12.5f)
                line(9f, 16f, 12.5f, 16f)
            }
            IconKind.Lock -> {
                box(5f, 11f, 14f, 9f, 2.5f)
                val p = Path()
                p.moveTo(8f * k, 11f * k)
                p.lineTo(8f * k, 8f * k)
                p.cubicTo(8f * k, 3.5f * k, 16f * k, 3.5f * k, 16f * k, 8f * k)
                p.lineTo(16f * k, 11f * k)
                drawPath(p, tint, style = sw)
            }
            IconKind.Key -> {
                ring(8f, 14f, 4f)
                line(11f, 11f, 19f, 3f)
                line(16f, 6f, 19f, 9f)
            }
            IconKind.Shield -> {
                val p = Path()
                p.moveTo(12f * k, 3.5f * k)
                p.lineTo(19f * k, 6.3f * k)
                p.lineTo(19f * k, 11.5f * k)
                p.cubicTo(19f * k, 15.9f * k, 16.1f * k, 18.9f * k, 12f * k, 20.5f * k)
                p.cubicTo(7.9f * k, 18.9f * k, 5f * k, 15.9f * k, 5f * k, 11.5f * k)
                p.lineTo(5f * k, 6.3f * k)
                p.close()
                drawPath(p, tint, style = sw)
            }
            IconKind.Search -> {
                ring(11f, 11f, 6.5f)
                line(20f, 20f, 15.8f, 15.8f)
            }
            IconKind.Compress -> {
                poly(5f, 9f, 9f, 9f, 9f, 5f)
                poly(19f, 9f, 15f, 9f, 15f, 5f)
                poly(5f, 15f, 9f, 15f, 9f, 19f)
                poly(19f, 15f, 15f, 15f, 15f, 19f)
            }
            IconKind.More -> {
                dot(12f, 5.5f, 1.5f)
                dot(12f, 12f, 1.5f)
                dot(12f, 18.5f, 1.5f)
            }
            IconKind.Check -> poly(5f, 12.5f, 9.5f, 17f, 19f, 7.5f)
            IconKind.Back -> poly(14.5f, 6f, 8.5f, 12f, 14.5f, 18f)
            IconKind.Chevron -> poly(9.5f, 6f, 15.5f, 12f, 9.5f, 18f)
            IconKind.Sort -> {
                line(4f, 7f, 20f, 7f)
                line(7f, 12f, 17f, 12f)
                line(10f, 17f, 14f, 17f)
            }
            IconKind.Trash -> {
                line(5f, 7.5f, 19f, 7.5f)
                poly(10f, 7.5f, 10f, 5.5f, 14f, 5.5f, 14f, 7.5f)
                poly(7f, 8f, 7.8f, 19f, 9.3f, 20.4f, 14.7f, 20.4f, 16.2f, 19f, 17f, 8f)
            }
            IconKind.CloudUp -> {
                val p = Path()
                p.moveTo(7f * k, 18.5f * k)
                p.cubicTo(4.5f * k, 18.5f * k, 2.8f * k, 16.7f * k, 2.8f * k, 14.4f * k)
                p.cubicTo(2.8f * k, 12.3f * k, 4.3f * k, 10.6f * k, 6.4f * k, 10.2f * k)
                p.cubicTo(7f * k, 7.5f * k, 9.3f * k, 5.5f * k, 12f * k, 5.5f * k)
                p.cubicTo(14.9f * k, 5.5f * k, 17.2f * k, 7.6f * k, 17.9f * k, 10.5f * k)
                p.cubicTo(20f * k, 10.8f * k, 21.6f * k, 12.5f * k, 21.6f * k, 14.6f * k)
                p.cubicTo(21.6f * k, 16.8f * k, 19.9f * k, 18.5f * k, 17.5f * k, 18.5f * k)
                p.close()
                drawPath(p, tint.copy(alpha = 0.16f), style = Fill)
                drawPath(p, tint, style = sw)
                line(12f, 16.5f, 12f, 11.5f)
                poly(10f, 13.5f, 12f, 11.5f, 14f, 13.5f)
            }
            IconKind.Arrow -> {
                line(5f, 12f, 19f, 12f)
                poly(14f, 7f, 19f, 12f, 14f, 17f)
            }
            IconKind.CircleCheck -> {
                ring(12f, 12f, 8.5f)
                poly(8.5f, 12.2f, 10.9f, 14.6f, 15.5f, 9.8f)
            }
            IconKind.CircleX -> {
                ring(12f, 12f, 8.5f)
                line(9.5f, 9.5f, 14.5f, 14.5f)
                line(14.5f, 9.5f, 9.5f, 14.5f)
            }
            IconKind.CircleClock -> {
                ring(12f, 12f, 8.5f)
                poly(12f, 7.5f, 12f, 12f, 15f, 14f)
            }
            IconKind.CircleDown -> {
                ring(12f, 12f, 8.5f)
                line(12f, 8f, 12f, 14.5f)
                poly(9.2f, 11.7f, 12f, 14.5f, 14.8f, 11.7f)
            }
            IconKind.Phone -> {
                box(6f, 3.5f, 12f, 17f, 3f)
                line(10.5f, 17.5f, 13.5f, 17.5f)
            }
            IconKind.Wifi -> {
                drawArc(tint, 225f, 90f, false, Offset(0f, 6.5f * k), Size(24f * k, 24f * k), style = sw)
                drawArc(tint, 225f, 90f, false, Offset(4.5f * k, 11f * k), Size(15f * k, 15f * k), style = sw)
                dot(12f, 18.5f, 1.3f)
            }
            IconKind.Bolt -> poly(13f, 3.5f, 6f, 13.5f, 11f, 13.5f, 10f, 20.5f, 17f, 10.5f, 12f, 10.5f, 13f, 3.5f)
            IconKind.Close -> {
                line(6f, 6f, 18f, 18f)
                line(18f, 6f, 6f, 18f)
            }
        }
    }
}

/** Colours for a kind of file. */
data class TypeStyle(val icon: IconKind, val fg: Color, val bg: Color, val bg2: Color)

fun typeStyle(mime: String): TypeStyle = when {
    mime.startsWith("image/") -> TypeStyle(IconKind.Image, Color(0xFF2F6A5E), Color(0xFFD7EAE4), Color(0xFFB5D4CC))
    mime.startsWith("video/") -> TypeStyle(IconKind.Play, Color(0xFF51499A), Color(0xFFE3E0F0), Color(0xFFCBC6E3))
    mime.startsWith("audio/") -> TypeStyle(IconKind.Music, Color(0xFF86583A), Color(0xFFF0E1D4), Color(0xFFE0CAB6))
    else -> TypeStyle(IconKind.File, NyagroColors.Sky600, Color(0xFFDCEAF8), Color(0xFFBCD5EE))
}

/** A lifted rounded square holding one icon: soft gradient, blue shadow. */
@Composable
fun IconChip(kind: IconKind, fg: Color, bg: Color, size: Dp = 44.dp, iconSize: Dp = 22.dp, radius: Dp = 14.dp, bg2: Color = bg, lifted: Boolean = true) {
    val shape = RoundedCornerShape(radius)
    Box(
        Modifier
            .size(size)
            .then(if (lifted) Modifier.shadow(6.dp, shape, clip = false, ambientColor = Color(0x332C6396), spotColor = Color(0x662C6396)) else Modifier)
            .clip(shape)
            .background(Brush.linearGradient(listOf(bg, bg2))),
        contentAlignment = Alignment.Center,
    ) {
        NIcon(kind, fg, Modifier.size(iconSize))
    }
}

/** The big page title with optional buttons on the right. */
@Composable
fun ScreenTitle(text: String, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(Lang.t(text), style = MaterialTheme.typography.headlineLarge, color = NyagroColors.Ink, modifier = Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = trailing)
    }
}

@Composable
fun RoundIconButton(kind: IconKind, label: String, onClick: () -> Unit, tint: Color = NyagroColors.Ink) {
    Box(
        Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.verticalGradient(listOf(Color(0xF2FFFFFF), Color(0xB3ECF5FE))))
            .border(1.dp, Color(0xF2FFFFFF), RoundedCornerShape(22.dp))
            .clickable(onClickLabel = label) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        NIcon(kind, tint, Modifier.size(22.dp))
    }
}

/** Blue gradient button with an optional icon. */
@Composable
fun GradientButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: IconKind? = null, enabled: Boolean = true) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier
            .height(50.dp)
            .clip(shape)
            .background(
                if (enabled) Brush.verticalGradient(listOf(Color(0xFF3578B5), Color(0xFF285C8F)))
                else Brush.verticalGradient(listOf(Color(0xFFBFD0E1), Color(0xFFA5B4C5))),
            )
            .clickable(enabled = enabled) { onClick() },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            NIcon(icon, Color.White, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(Lang.t(text), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}

/** White button with a blue outline. */
@Composable
fun OutlineButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: IconKind? = null, enabled: Boolean = true) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier
            .height(50.dp)
            .clip(shape)
            .background(Color.White)
            .border(1.dp, Color(0xFFD4E6F8), shape)
            .clickable(enabled = enabled) { onClick() },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tint = if (enabled) NyagroColors.Sky600 else NyagroColors.NavInactive
        if (icon != null) {
            NIcon(icon, tint, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(Lang.t(text), color = tint, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}

/** Small pill used for filters and tabs. */
@Composable
fun PillChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Text(
        Lang.t(label),
        color = if (selected) Color.White else NyagroColors.Sky600,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        modifier = Modifier
            .clip(shape)
            .background(if (selected) Brush.verticalGradient(listOf(Color(0xFF4A88C2), Color(0xFF285C8F))) else Brush.verticalGradient(listOf(Color.White, Color(0xFFEAF3FC))), shape)
            .border(1.dp, if (selected) Color(0x66FFFFFF) else Color(0xFFDCE9F6), shape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

@Composable
fun SectionLabel(text: String) {
    Text(
        Lang.t(text).uppercase(),
        color = NyagroColors.Muted,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(top = 16.dp, bottom = 10.dp, start = 4.dp),
    )
}

/** On and off switch in the app's blue. */
@Composable
fun NSwitch(checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    val shape = RoundedCornerShape(15.dp)
    Box(
        Modifier
            .width(48.dp)
            .height(29.dp)
            .clip(shape)
            .background(
                if (checked && enabled) Brush.verticalGradient(listOf(Color(0xFF5C98CC), Color(0xFF2F6FAE)))
                else Brush.verticalGradient(listOf(Color(0xFFBFD0E1), Color(0xFFBFD0E1))),
            )
            .clickable(enabled = enabled) { onChange(!checked) }
            .padding(3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(Modifier.size(23.dp).clip(RoundedCornerShape(12.dp)).background(Color.White))
    }
}
