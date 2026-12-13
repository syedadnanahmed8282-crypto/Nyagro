package app.nyagro.ui.home

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.material3.CircularProgressIndicator
import app.nyagro.storage.ByteFormat
import app.nyagro.ui.components.IconKind
import app.nyagro.ui.components.NIcon
import app.nyagro.ui.components.RoundIconButton
import app.nyagro.ui.theme.NyagroColors
import app.nyagro.ui.theme.PageKind
import app.nyagro.ui.theme.pageBackground
import app.nyagro.ui.theme.raised
import kotlinx.coroutines.delay
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import java.io.File

sealed interface PlayState {
    val name: String

    data class Loading(override val name: String, val percent: Int) : PlayState
    data class Ready(override val name: String, val path: String, val video: Boolean, val hex: String, val size: Long = 0L) : PlayState
    data class Error(override val name: String, val message: String) : PlayState
}

/**
 * Full-screen player for a video or a song. The file was decrypted into a private temporary file that the app
 * removes when this screen closes. [onNext] and [onPrevious] are null when there is nothing to jump to.
 */
@Composable
fun PlayerScreen(state: PlayState, onClose: () -> Unit, onNext: (() -> Unit)?, onPrevious: (() -> Unit)?) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        when (state) {
            is PlayState.Ready -> if (state.video) VideoLayout(state, onClose) else AudioLayout(state, onClose, onNext, onPrevious)
            else -> Box(Modifier.fillMaxSize().pageBackground(PageKind.Top)) {
                Box(Modifier.statusBarsPadding().padding(16.dp)) { RoundIconButton(IconKind.Back, "Back", onClose) }
                when (state) {
                    is PlayState.Loading -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = NyagroColors.Sky600, strokeWidth = 3.dp)
                        Text("Decrypting on this phone… ${state.percent}%", color = NyagroColors.Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 16.dp))
                    }
                    is PlayState.Error -> Text(state.message, color = NyagroColors.Ink, fontSize = 15.sp, modifier = Modifier.align(Alignment.Center).padding(32.dp))
                    else -> {}
                }
            }
        }
    }
}

private class Live(val player: ExoPlayer) {
    var playing by mutableStateOf(true)
    var position by mutableLongStateOf(0L)
    var duration by mutableLongStateOf(0L)
    var speed by mutableFloatStateOf(1f)
}

@Composable
private fun rememberLive(state: PlayState.Ready, onEnded: () -> Unit): Live {
    val context = LocalContext.current
    val endedCb by rememberUpdatedState(onEnded)
    val live = remember(state.path) {
        val p = ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(File(state.path))))
            prepare()
            playWhenReady = true
        }
        Live(p).also { l ->
            p.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) { l.playing = isPlaying }
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED) endedCb()
                }
            })
        }
    }
    DisposableEffect(live) { onDispose { live.player.release() } }
    LaunchedEffect(live) {
        while (true) {
            live.position = live.player.currentPosition.coerceAtLeast(0)
            live.duration = live.player.duration.takeIf { it > 0 } ?: 0L
            delay(250)
        }
    }
    return live
}

private val speeds = floatArrayOf(1f, 1.25f, 1.5f, 2f, 0.75f)
private fun nextSpeed(cur: Float): Float = speeds[(speeds.indexOfFirst { it == cur } + 1) % speeds.size]
private fun speedLabel(s: Float) = (if (s == s.toInt().toFloat()) "${s.toInt()}.0" else s.toString()) + "×"
private fun clock(ms: Long): String {
    val s = (ms / 1000).toInt()
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

@Composable
private fun SeekBar(fraction: Float, dark: Boolean, onSeek: (Float) -> Unit) {
    var width by remember { mutableFloatStateOf(1f) }
    val track = if (dark) Color(0x38FFFFFF) else Color(0xFFDCE9F6)
    Box(
        Modifier
            .fillMaxWidth()
            .height(22.dp)
            .onSizeChanged { width = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) { detectTapGestures { onSeek((it.x / width).coerceIn(0f, 1f)) } }
            .pointerInput(Unit) { detectHorizontalDragGestures { change, _ -> onSeek((change.position.x / width).coerceIn(0f, 1f)) } },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(track))
        Box(
            Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(6.dp).clip(RoundedCornerShape(3.dp))
                .background(Brush.horizontalGradient(listOf(Color(0xFF7CC3FF), Color(0xFF2E90E8)))),
        )
        Box(
            Modifier.fillMaxWidth().height(22.dp).padding(end = 0.dp),
        ) {
            val dot = 16.dp
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .graphicsLayer { translationX = (fraction.coerceIn(0f, 1f) * (width - dot.toPx())) }
                    .size(dot)
                    .shadow(6.dp, RoundedCornerShape(8.dp))
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White),
            )
        }
    }
}

@Composable
private fun VideoLayout(state: PlayState.Ready, onClose: () -> Unit) {
    val live = rememberLive(state) { }
    val player = live.player
    val frac = if (live.duration > 0) live.position.toFloat() / live.duration else 0f
    Column(Modifier.fillMaxSize().pageBackground(PageKind.Top)) {
        val panel = RoundedCornerShape(bottomStart = 30.dp, bottomEnd = 30.dp)
        Box(
            Modifier
                .fillMaxWidth()
                .height(316.dp)
                .shadow(20.dp, panel, clip = false, ambientColor = Color(0x660B2540), spotColor = Color(0x880B2540))
                .clip(panel)
                .background(Color(0xFF06101C)),
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx -> PlayerView(ctx).apply { this.player = player; useController = false } },
            )
            Box(Modifier.fillMaxWidth().height(120.dp).background(Brush.verticalGradient(listOf(Color(0xB306101C), Color.Transparent))))
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(140.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC06101C)))))
            Box(Modifier.statusBarsPadding().padding(start = 16.dp, top = 8.dp)) { GlassRound(IconKind.Back, "Back", 44.dp, onClose) }
            Row(
                Modifier.align(Alignment.Center).padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(34.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassRound(IconKind.Back, "Back 10 seconds", 52.dp) { player.seekTo((player.currentPosition - 10_000).coerceAtLeast(0)) }
                Box(
                    Modifier
                        .size(72.dp)
                        .shadow(16.dp, RoundedCornerShape(36.dp))
                        .clip(RoundedCornerShape(36.dp))
                        .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFD3E7FB))))
                        .clickable { if (player.isPlaying) player.pause() else player.play() },
                    contentAlignment = Alignment.Center,
                ) { NIcon(if (live.playing) IconKind.Pause else IconKind.PlayTri, NyagroColors.Sky600, Modifier.size(30.dp)) }
                GlassRound(IconKind.Chevron, "Forward 10 seconds", 52.dp) {
                    val end = if (live.duration > 0) live.duration else Long.MAX_VALUE
                    player.seekTo((player.currentPosition + 10_000).coerceAtMost(end))
                }
            }
            Column(Modifier.align(Alignment.BottomCenter).padding(horizontal = 18.dp, vertical = 14.dp)) {
                SeekBar(frac, dark = true) { if (live.duration > 0) player.seekTo((it * live.duration).toLong()) }
                Row(Modifier.fillMaxWidth()) {
                    Text(clock(live.position), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text("-" + clock((live.duration - live.position).coerceAtLeast(0)), color = Color(0xBFFFFFFF), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp)) {
            Text(state.name, color = NyagroColors.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.5).sp, maxLines = 2)
            Text(
                listOfNotNull(state.size.takeIf { it > 0 }?.let { ByteFormat.size(it) }, live.duration.takeIf { it > 0 }?.let { clock(it) }).joinToString(" · "),
                color = NyagroColors.Muted, fontSize = 13.sp,
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SpeedChip(live)
            }
            Spacer(Modifier.height(16.dp))
            val card = RoundedCornerShape(24.dp)
            Column(Modifier.fillMaxWidth().raised(card).padding(horizontal = 16.dp, vertical = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NIcon(IconKind.Lock, NyagroColors.Sky600, Modifier.size(17.dp))
                    Spacer(Modifier.width(7.dp))
                    Text("Decrypted on this phone", color = NyagroColors.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "The whole video was decrypted and checked before it started. The temporary copy is deleted when you close the player.",
                    color = NyagroColors.Muted, fontSize = 12.sp, lineHeight = 16.sp,
                )
            }
        }
    }
}

@Composable
private fun SpeedChip(live: Live) {
    val shape = RoundedCornerShape(19.dp)
    Row(
        Modifier.height(38.dp).raised(shape, 6.dp).clip(shape).clickable {
            live.speed = nextSpeed(live.speed)
            live.player.setPlaybackSpeed(live.speed)
        }.padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NIcon(IconKind.Arrow, NyagroColors.Sky600, Modifier.size(17.dp))
        Spacer(Modifier.width(7.dp))
        Text(speedLabel(live.speed), color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

@Composable
private fun AudioLayout(state: PlayState.Ready, onClose: () -> Unit, onNext: (() -> Unit)?, onPrevious: (() -> Unit)?) {
    val live = rememberLive(state) { onNext?.invoke() }
    val player = live.player
    val frac = if (live.duration > 0) live.position.toFloat() / live.duration else 0f
    val title = state.name.substringBeforeLast('.')
    Column(
        Modifier.fillMaxSize().pageBackground(PageKind.Blobs).statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth().height(50.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(IconKind.Back, "Close player", onClose)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("NOW PLAYING", color = NyagroColors.Muted, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 0.9.sp)
                Text("Music", color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
            Spacer(Modifier.size(44.dp))
        }
        Spacer(Modifier.height(24.dp))
        Box(Modifier.size(300.dp)) {
            Box(
                Modifier.align(Alignment.BottomCenter).padding(horizontal = 26.dp).offset(y = 26.dp).fillMaxWidth().height(60.dp)
                    .clip(RoundedCornerShape(30.dp)).background(Brush.verticalGradient(listOf(Color(0xFFCFE3F7), Color(0xFFBBD6F0)))),
            )
            Box(
                Modifier.align(Alignment.BottomCenter).padding(horizontal = 13.dp).offset(y = 13.dp).fillMaxWidth().height(60.dp)
                    .clip(RoundedCornerShape(32.dp)).background(Brush.verticalGradient(listOf(Color(0xFFE1EEFB), Color(0xFFCFE3F7)))),
            )
            val cover = RoundedCornerShape(44.dp)
            Box(
                Modifier
                    .fillMaxSize()
                    .shadow(30.dp, cover, clip = false, ambientColor = Color(0x660B3A66), spotColor = Color(0xAA0B3A66))
                    .clip(cover)
                    .background(Brush.linearGradient(listOf(Color(0xFF8FD0FF), Color(0xFF2E90E8), Color(0xFF0B3A66)), start = Offset(0f, 0f), end = Offset(300f, 900f)))
                    .drawBehind {
                        listOf(60f, 90f, 120f, 150f).forEach { r ->
                            drawCircle(Color(0x38FFFFFF), radius = r.dp.toPx(), style = Stroke(1.5.dp.toPx()))
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(104.dp).shadow(14.dp, RoundedCornerShape(52.dp)).clip(RoundedCornerShape(52.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xF2FFFFFF), Color(0xD9D6EAFF)))),
                    contentAlignment = Alignment.Center,
                ) { NIcon(IconKind.Music, NyagroColors.Sky600, Modifier.size(46.dp)) }
            }
        }
        Spacer(Modifier.height(52.dp))
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            Text(title, color = NyagroColors.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, lineHeight = 32.sp, letterSpacing = (-0.8).sp, maxLines = 2)
            Text(
                "Decrypted on this phone" + (state.size.takeIf { it > 0 }?.let { " · ${ByteFormat.size(it)}" } ?: ""),
                color = NyagroColors.Muted, fontWeight = FontWeight.Medium, fontSize = 14.sp,
            )
        }
        Spacer(Modifier.height(18.dp))
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            SeekBar(frac, dark = false) { if (live.duration > 0) player.seekTo((it * live.duration).toLong()) }
            Row(Modifier.fillMaxWidth()) {
                Text(clock(live.position), color = NyagroColors.Sky600, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text(clock(live.duration), color = NyagroColors.Muted, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            SpeedChip(live)
            Box(
                Modifier.size(52.dp).clip(RoundedCornerShape(26.dp)).then(if (onPrevious != null) Modifier.clickable { onPrevious() } else Modifier),
                contentAlignment = Alignment.Center,
            ) { NIcon(IconKind.Back, if (onPrevious != null) NyagroColors.Ink else NyagroColors.NavInactive, Modifier.size(28.dp)) }
            Box(
                Modifier
                    .size(80.dp)
                    .shadow(22.dp, RoundedCornerShape(40.dp), clip = false, ambientColor = Color(0x881573CF), spotColor = Color(0xAA1573CF))
                    .clip(RoundedCornerShape(40.dp))
                    .background(Brush.verticalGradient(listOf(NyagroColors.ButtonTop, NyagroColors.ButtonBottom)))
                    .clickable { if (player.isPlaying) player.pause() else player.play() },
                contentAlignment = Alignment.Center,
            ) { NIcon(if (live.playing) IconKind.Pause else IconKind.PlayTri, Color.White, Modifier.size(32.dp)) }
            Box(
                Modifier.size(52.dp).clip(RoundedCornerShape(26.dp)).then(if (onNext != null) Modifier.clickable { onNext() } else Modifier),
                contentAlignment = Alignment.Center,
            ) { NIcon(IconKind.Chevron, if (onNext != null) NyagroColors.Ink else NyagroColors.NavInactive, Modifier.size(28.dp)) }
            Spacer(Modifier.size(52.dp))
        }
        Spacer(Modifier.height(24.dp))
    }
}
