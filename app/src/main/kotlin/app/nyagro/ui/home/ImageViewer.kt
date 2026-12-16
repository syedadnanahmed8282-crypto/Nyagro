package app.nyagro.ui.home

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import app.nyagro.ui.components.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.Dp
import app.nyagro.storage.ByteFormat
import app.nyagro.transfer.FileItem
import app.nyagro.ui.components.IconKind
import app.nyagro.ui.components.NIcon
import app.nyagro.ui.theme.NyagroColors
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

sealed interface ViewerState {
    val name: String

    data class Loading(override val name: String) : ViewerState
    data class Ready(override val name: String, val bitmap: Bitmap, val hex: String = "", val size: Long = 0L) : ViewerState
    data class Error(override val name: String, val message: String) : ViewerState
}

/** Frosted-glass look used on top of photos and video. */
fun Modifier.glass(shape: androidx.compose.ui.graphics.Shape): Modifier = this
    .clip(shape)
    .background(Color(0x2EFFFFFF))
    .border(1.dp, Color(0x2EFFFFFF), shape)

@Composable
fun GlassRound(kind: IconKind, label: String, size: Dp = 46.dp, onClick: () -> Unit) {
    Box(
        Modifier.size(size).glass(RoundedCornerShape(size / 2)).clickable(onClickLabel = label) { onClick() },
        contentAlignment = Alignment.Center,
    ) { NIcon(kind, Color.White, Modifier.size(22.dp)) }
}

/** Full-screen image view. The picture is decrypted in memory only and never written to a file. */
@Composable
fun ImageViewer(
    state: ViewerState,
    images: List<FileItem>,
    loadThumb: suspend (String) -> Bitmap?,
    onOpen: (String) -> Unit,
    onClose: () -> Unit,
    starred: Boolean, onToggleStar: () -> Unit, onDownload: (String) -> Unit,
    onDelete: (String) -> Unit,
) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var confirm by remember { mutableStateOf(false) }
    var controls by remember { mutableStateOf(true) }
    val ready = state as? ViewerState.Ready
    // The buttons fade away after a few seconds. A tap on the picture brings them back.
    LaunchedEffect(controls, ready?.hex) {
        if (controls && ready != null) {
            kotlinx.coroutines.delay(3000)
            controls = false
        }
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color(0xFF06101C))) {
            when (state) {
                is ViewerState.Loading -> Column(
                    Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp)
                    Text("Decrypting…", color = Color(0xFFB8C7D9), fontSize = 14.sp, modifier = Modifier.padding(top = 16.dp))
                }
                is ViewerState.Error -> Text(
                    state.message,
                    color = Color.White,
                    fontSize = 15.sp,
                    modifier = Modifier.align(Alignment.Center).padding(32.dp),
                )
                is ViewerState.Ready -> Zoomable(
                    state.bitmap,
                    onTap = { controls = !controls },
                    onSwipe = { dir ->
                        val at = images.indexOfFirst { it.id == state.hex }
                        if (at >= 0) images.getOrNull(at + dir)?.let { onOpen(it.id) }
                    },
                    onZoom = { zoom = it },
                )
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = controls || ready == null,
                enter = androidx.compose.animation.fadeIn(),
                exit = androidx.compose.animation.fadeOut(),
            ) {
            Box(Modifier.fillMaxSize()) {
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(330.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xDB06101C)))))
            Box(Modifier.fillMaxWidth().height(170.dp).background(Brush.verticalGradient(listOf(Color(0xB806101C), Color.Transparent))))
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassRound(IconKind.Back, "Back", onClick = onClose)
                Column(Modifier.weight(1f).padding(horizontal = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(state.name, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, maxLines = 1)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NIcon(IconKind.Lock, Color(0xCCFFFFFF), Modifier.size(11.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            (if (ready != null && isDevId(ready.hex)) "On this phone" else "Decrypted on this phone") + (ready?.size?.takeIf { it > 0 }?.let { " · ${ByteFormat.size(it)}" } ?: ""),
                            color = Color(0xCCFFFFFF), fontWeight = FontWeight.SemiBold, fontSize = 11.sp, maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.size(46.dp))
            }
            if (ready != null) {
                Text(
                    String.format(java.util.Locale.US, "%.1f×", zoom),
                    color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 64.dp)
                        .glass(RoundedCornerShape(13.dp)).padding(horizontal = 14.dp, vertical = 5.dp),
                )
                val at = images.indexOfFirst { it.id == ready.hex }
                if (at >= 0 && images.size > 1) {
                    Column(
                        Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 112.dp).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            "${at + 1} / ${images.size}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                            modifier = Modifier.glass(RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                        val from = (at - 3).coerceAtLeast(0)
                        val to = (from + 7).coerceAtMost(images.size)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            images.subList(from, to).forEach { im ->
                                val on = im.id == ready.hex
                                val s = if (on) 56.dp else 44.dp
                                ThumbImage(
                                    im.id, im.hasThumb, "", loadThumb,
                                    Modifier.size(s)
                                        .graphicsLayer { alpha = if (on) 1f else 0.7f }
                                        .clip(RoundedCornerShape(if (on) 16.dp else 13.dp))
                                        .border(if (on) 2.dp else 1.dp, if (on) Color.White else Color(0x40FFFFFF), RoundedCornerShape(if (on) 16.dp else 13.dp))
                                        .background(Color(0xFF1B2E57))
                                        .clickable(enabled = !on) { onOpen(im.id) },
                                )
                            }
                        }
                    }
                }
                if (!isDevId(ready.hex)) Row(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(start = 20.dp, end = 20.dp, bottom = 30.dp)
                        .fillMaxWidth()
                        .height(68.dp)
                        .glass(RoundedCornerShape(34.dp))
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ViewerAction(IconKind.Download, "Download", Modifier.weight(1f)) { if (ready.hex.isNotEmpty()) onDownload(ready.hex) }
                    ViewerAction(if (starred) IconKind.StarFill else IconKind.Star, if (starred) "Starred" else "Star", Modifier.weight(1f), onToggleStar)
                    ViewerAction(IconKind.Trash, "Delete", Modifier.weight(1f)) { if (ready.hex.isNotEmpty()) confirm = true }
                }
            }
            }
            }
        }
    }
    if (confirm && ready != null) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Move to Trash?") },
            text = { Text("${ready.name} stays in the Trash for 30 days and can be restored from Cloud > More > Trash.") },
            confirmButton = { TextButton(onClick = { confirm = false; onDelete(ready.hex); onClose() }) { Text("Move to Trash", color = NyagroColors.Danger) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ViewerAction(icon: IconKind, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.height(60.dp).clip(RoundedCornerShape(30.dp)).clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        NIcon(icon, Color.White, Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
    }
}

@Composable
private fun Zoomable(bitmap: Bitmap, onTap: () -> Unit, onSwipe: (Int) -> Unit, onZoom: (Float) -> Unit) {
    var scale by remember(bitmap) { mutableFloatStateOf(1f) }
    var offset by remember(bitmap) { mutableStateOf(Offset.Zero) }
    Image(
        bitmap = bitmap.asImageBitmap(),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(bitmap) {
                // Pinch and drag when zoomed in; one finger sliding sideways at normal size moves to the next or previous photo.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var slide = 0f
                    var multi = false
                    do {
                        val event = awaitPointerEvent()
                        val zoomBy = event.calculateZoom()
                        val pan = event.calculatePan()
                        if (event.changes.size > 1) multi = true
                        if (multi || scale > 1f) {
                            scale = (scale * zoomBy).coerceIn(1f, 6f)
                            offset = if (scale <= 1f) Offset.Zero else offset + pan
                            onZoom(scale)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        } else {
                            slide += pan.x
                        }
                    } while (event.changes.any { it.pressed })
                    if (!multi && scale <= 1f && kotlin.math.abs(slide) > 140f) onSwipe(if (slide < 0) 1 else -1)
                }
            }
            .pointerInput(bitmap) {
                detectTapGestures(onTap = { onTap() }, onDoubleTap = {
                    scale = if (scale > 1f) 1f else 2.5f
                    offset = Offset.Zero
                    onZoom(scale)
                })
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            },
    )
}
