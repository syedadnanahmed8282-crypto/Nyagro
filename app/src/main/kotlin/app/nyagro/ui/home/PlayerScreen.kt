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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedVisibility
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
import app.nyagro.ui.components.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import app.nyagro.ui.components.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxHeight
import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.util.Rational
import androidx.media3.common.C
import androidx.media3.common.Tracks
import app.nyagro.transfer.FileItem
import android.graphics.Bitmap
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

/** True while the phone shows Nyagro in the small floating window. Set by MainActivity. */
object FullscreenBridge {
    /** Where the full-screen window stopped, or -1 when nothing is waiting. */
    var resultPos by mutableLongStateOf(-1L)
}

object PipState {
    var active by mutableStateOf(false)
}

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

/**
 * Full-screen player for a video or a song. The file was decrypted into a private temporary file that the app
 * removes when this screen closes. [songs] and [videos] feed the "Up next" lists.
 */
@Composable
fun PlayerScreen(
    state: PlayState,
    onClose: () -> Unit,
    onNext: (() -> Unit)?,
    onPrevious: (() -> Unit)?,
    songs: List<FileItem>,
    videos: List<FileItem>,
    folderLabel: String,
    loadThumb: suspend (String) -> Bitmap?,
    onPlay: (String) -> Unit,
    onFullscreen: (path: String, name: String, positionMs: Long, speed: Float) -> Unit,
) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        when (state) {
            is PlayState.Ready -> {
                var shuffle by remember { mutableStateOf(false) }
                val activity = LocalContext.current.activity()
                val advance: (() -> Unit)? = when {
                    state.video -> null
                    shuffle && songs.size > 1 -> ({ onPlay(songs.filter { it.id != state.hex }.random().id) })
                    else -> onNext
                }
                val live = rememberLive(state.path) { advance?.invoke() }
                // Coming back from the full-screen window: carry on from where it stopped.
                LaunchedEffect(FullscreenBridge.resultPos) {
                    val at = FullscreenBridge.resultPos
                    if (at >= 0) {
                        live.player.seekTo(at)
                        live.player.play()
                        FullscreenBridge.resultPos = -1L
                    }
                }
                val pip = { enterPip(activity) }
                when {
                    state.video && PipState.active -> VideoOnly(live)
                    state.video -> VideoLayout(state, live, onClose, videos, folderLabel, loadThumb, onPlay,
                        onFull = {
                            live.player.pause()
                            onFullscreen(state.path, state.name, live.player.currentPosition, live.speed)
                        },
                        onPip = pip,
                    )
                    else -> AudioLayout(state, live, onClose, advance, onPrevious, songs, shuffle, { shuffle = !shuffle }, onPlay)
                }
            }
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

private fun enterPip(activity: Activity?) {
    try {
        activity?.enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build())
    } catch (_: Exception) {
    }
}

internal class Live(val player: ExoPlayer) {
    var playing by mutableStateOf(true)
    var position by mutableLongStateOf(0L)
    var duration by mutableLongStateOf(0L)
    var speed by mutableFloatStateOf(1f)
    var hasCaptions by mutableStateOf(false)
    var captionsOn by mutableStateOf(false)
    var repeatOne by mutableStateOf(false)

    fun toggleCaptions() {
        captionsOn = !captionsOn
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !captionsOn).build()
    }

    fun toggleRepeat() {
        repeatOne = !repeatOne
        player.repeatMode = if (repeatOne) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }
}

@Composable
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal fun rememberLive(path: String, onEnded: () -> Unit): Live {
    val context = LocalContext.current
    val endedCb by rememberUpdatedState(onEnded)
    val live = remember(path) {
        val streamed = app.nyagro.transfer.StreamBridge.factoryFor(path)
        val builder = ExoPlayer.Builder(context)
        if (streamed != null) builder.setMediaSourceFactory(androidx.media3.exoplayer.source.DefaultMediaSourceFactory(streamed))
        val p = builder.build().apply {
            setMediaItem(
                MediaItem.fromUri(
                    when {
                        streamed != null -> Uri.parse(path)
                        path.startsWith("content://") -> Uri.parse(path)
                        else -> Uri.fromFile(File(path))
                    },
                ),
            )
            trackSelectionParameters = trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
            prepare()
            playWhenReady = true
        }
        Live(p).also { l ->
            p.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) { l.playing = isPlaying }
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED) endedCb()
                }
                override fun onTracksChanged(tracks: Tracks) { l.hasCaptions = tracks.containsType(C.TRACK_TYPE_TEXT) }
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

internal val speeds = floatArrayOf(1f, 1.25f, 1.5f, 2f, 0.75f)
internal fun nextSpeed(cur: Float): Float = speeds[(speeds.indexOfFirst { it == cur } + 1) % speeds.size]
internal fun speedLabel(s: Float) = (if (s == s.toInt().toFloat()) "${s.toInt()}.0" else s.toString()) + "×"
internal fun clock(ms: Long): String {
    val s = (ms / 1000).toInt()
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

@Composable
internal fun SeekBar(fraction: Float, dark: Boolean, onSeek: (Float) -> Unit) {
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
internal fun playerSurface(live: Live, modifier: Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { ctx -> PlayerView(ctx).apply { player = live.player; useController = false } },
    )
}

@Composable
private fun VideoOnly(live: Live) {
    Box(Modifier.fillMaxSize().background(Color.Black)) { playerSurface(live, Modifier.fillMaxSize()) }
}

@Composable
private fun TenSeconds(kind: IconKind, label: String, size: Dp, onClick: () -> Unit) {
    Box(
        Modifier.size(size).glass(RoundedCornerShape(size / 2)).clickable(onClickLabel = label) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        NIcon(kind, Color.White, Modifier.size(26.dp))
        Text("10", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 7.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
internal fun CenterControls(live: Live, big: Dp, small: Dp, gap: Dp, modifier: Modifier = Modifier) {
    val player = live.player
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
        TenSeconds(IconKind.Replay, "Back 10 seconds", small) { player.seekTo((player.currentPosition - 10_000).coerceAtLeast(0)) }
        Box(
            Modifier
                .size(big)
                .shadow(16.dp, RoundedCornerShape(big / 2))
                .clip(RoundedCornerShape(big / 2))
                .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFD3E7FB))))
                .clickable { if (player.isPlaying) player.pause() else player.play() },
            contentAlignment = Alignment.Center,
        ) { NIcon(if (live.playing) IconKind.Pause else IconKind.PlayTri, NyagroColors.Sky600, Modifier.size(30.dp)) }
        TenSeconds(IconKind.Forward, "Forward 10 seconds", small) {
            val end = if (live.duration > 0) live.duration else Long.MAX_VALUE
            player.seekTo((player.currentPosition + 10_000).coerceAtMost(end))
        }
    }
}

@Composable
internal fun GlassChip(icon: IconKind, label: String, onClick: () -> Unit) {
    Row(
        Modifier.height(38.dp).glass(RoundedCornerShape(19.dp)).clickable { onClick() }.padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NIcon(icon, Color.White, Modifier.size(17.dp))
        Spacer(Modifier.width(7.dp))
        Text(label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

@Composable
private fun RaisedChip(icon: IconKind, label: String, active: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(19.dp)
    Row(
        Modifier.height(38.dp).raised(shape, 6.dp).clip(shape).clickable { onClick() }.padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NIcon(icon, NyagroColors.Sky600, Modifier.size(17.dp))
        Spacer(Modifier.width(7.dp))
        Text(label, color = if (active) NyagroColors.Sky600 else NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

@Composable
private fun VideoLayout(
    state: PlayState.Ready,
    live: Live,
    onClose: () -> Unit,
    videos: List<FileItem>,
    folderLabel: String,
    loadThumb: suspend (String) -> Bitmap?,
    onPlay: (String) -> Unit,
    onFull: () -> Unit,
    onPip: () -> Unit,
) {
    val player = live.player
    val frac = if (live.duration > 0) live.position.toFloat() / live.duration else 0f
    Column(Modifier.fillMaxSize().pageBackground(PageKind.Top).verticalScroll(rememberScrollState())) {
        val panel = RoundedCornerShape(bottomStart = 30.dp, bottomEnd = 30.dp)
        Box(
            Modifier
                .fillMaxWidth()
                .height(316.dp)
                .shadow(20.dp, panel, clip = false, ambientColor = Color(0x660B2540), spotColor = Color(0x880B2540))
                .clip(panel)
                .background(Color(0xFF06101C)),
        ) {
            playerSurface(live, Modifier.fillMaxSize())
            AutoHideControls(live) {
            Box(Modifier.fillMaxWidth().height(120.dp).background(Brush.verticalGradient(listOf(Color(0xB306101C), Color.Transparent))))
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(140.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC06101C)))))
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassRound(IconKind.Back, "Back", 44.dp, onClose)
                Spacer(Modifier.weight(1f))
                if (live.hasCaptions) {
                    GlassRound(IconKind.Captions, if (live.captionsOn) "Hide captions" else "Show captions", 44.dp) { live.toggleCaptions() }
                }
            }
            CenterControls(live, 72.dp, 52.dp, 34.dp, Modifier.align(Alignment.Center).padding(top = 8.dp))
            Column(Modifier.align(Alignment.BottomCenter).padding(horizontal = 18.dp, vertical = 14.dp)) {
                SeekBar(frac, dark = true) { if (live.duration > 0) player.seekTo((it * live.duration).toLong()) }
                Row(Modifier.fillMaxWidth()) {
                    Text(clock(live.position), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text("-" + clock((live.duration - live.position).coerceAtLeast(0)), color = Color(0xBFFFFFFF), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
            }
        }
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 24.dp)) {
            Text(state.name, color = NyagroColors.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.5).sp, maxLines = 2)
            Text(
                listOfNotNull(state.size.takeIf { it > 0 }?.let { ByteFormat.size(it) }, live.duration.takeIf { it > 0 }?.let { clock(it) }, folderLabel.takeIf { it.isNotEmpty() }).joinToString(" · "),
                color = NyagroColors.Muted, fontSize = 13.sp,
            )
            Spacer(Modifier.height(14.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SpeedChip(live)
                RaisedChip(IconKind.Pip, "Pop-out", onClick = onPip)
                RaisedChip(IconKind.Fullscreen, "Full screen", onClick = onFull)
            }
            Spacer(Modifier.height(16.dp))
            val card = RoundedCornerShape(24.dp)
            Column(Modifier.fillMaxWidth().raised(card).padding(horizontal = 16.dp, vertical = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NIcon(IconKind.Lock, NyagroColors.Sky600, Modifier.size(17.dp))
                    Spacer(Modifier.width(7.dp))
                    Text(if (isDevId(state.hex)) "On this phone" else "Decrypted on this phone", color = NyagroColors.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "The whole video was decrypted and checked before it started. The temporary copy is deleted when you close the player.",
                    color = NyagroColors.Muted, fontSize = 12.sp, lineHeight = 16.sp,
                )
            }
            if (videos.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Text(if (folderLabel.isEmpty()) "Up next" else "Up next in $folderLabel", color = NyagroColors.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                Spacer(Modifier.height(4.dp))
                videos.take(8).forEach { v ->
                    Row(
                        Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(14.dp)).clickable { onPlay(v.id) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ThumbImage(
                            v.id, v.hasThumb, "",
                            loadThumb,
                            Modifier.size(width = 92.dp, height = 52.dp).clip(RoundedCornerShape(14.dp))
                                .background(Brush.linearGradient(listOf(Color(0xFF9AB4F4), Color(0xFF3446B8)))),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(v.name, color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
                            Text(ByteFormat.size(v.size), color = NyagroColors.Muted, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun VideoFull(name: String, live: Live, onExit: () -> Unit) {
    val player = live.player
    val frac = if (live.duration > 0) live.position.toFloat() / live.duration else 0f
    Box(Modifier.fillMaxSize().background(Color(0xFF06101C))) {
        playerSurface(live, Modifier.fillMaxSize())
        AutoHideControls(live) {
        Box(Modifier.fillMaxWidth().height(110.dp).background(Brush.verticalGradient(listOf(Color(0xB806101C), Color.Transparent))))
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(150.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xD106101C)))))
        Row(Modifier.fillMaxWidth().padding(horizontal = 44.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassRound(IconKind.Back, "Exit full screen", 42.dp, onExit)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(name, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, maxLines = 1)
                Text("Playing in Nyagro", color = Color(0xCCFFFFFF), fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
            }
            if (live.hasCaptions) GlassRound(IconKind.Captions, if (live.captionsOn) "Hide captions" else "Show captions", 42.dp) { live.toggleCaptions() }
        }
        CenterControls(live, 78.dp, 56.dp, 48.dp, Modifier.align(Alignment.Center))
        Column(Modifier.align(Alignment.BottomCenter).padding(horizontal = 44.dp, vertical = 16.dp)) {
            SeekBar(frac, dark = true) { if (live.duration > 0) player.seekTo((it * live.duration).toLong()) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("${clock(live.position)} / ${clock(live.duration)}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassChip(IconKind.Arrow, speedLabel(live.speed)) {
                        live.speed = nextSpeed(live.speed)
                        player.setPlaybackSpeed(live.speed)
                    }
                    GlassChip(IconKind.Fullscreen, "Exit", onExit)
                }
            }
        }
        }
    }
}

/**
 * Everything drawn over the video. While the video plays it fades away after a few seconds; a tap on the
 * picture brings it back, and any touch on a button keeps it a little longer. It stays while paused.
 */
@Composable
internal fun AutoHideControls(live: Live, content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
    var shown by remember { mutableStateOf(true) }
    var touches by remember { mutableIntStateOf(0) }
    LaunchedEffect(shown, live.playing, touches) {
        if (shown && live.playing) {
            delay(3000)
            shown = false
        }
    }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures(onTap = { shown = !shown }) })
        AnimatedVisibility(visible = shown || !live.playing, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        touches++
                    }
                },
                content = content,
            )
        }
    }
}

@Composable
private fun AudioLayout(
    state: PlayState.Ready,
    live: Live,
    onClose: () -> Unit,
    onNext: (() -> Unit)?,
    onPrevious: (() -> Unit)?,
    songs: List<FileItem>,
    shuffle: Boolean,
    onShuffle: () -> Unit,
    onPlay: (String) -> Unit,
) {
    val player = live.player
    val frac = if (live.duration > 0) live.position.toFloat() / live.duration else 0f
    val title = state.name.substringBeforeLast('.')
    var showQueue by remember { mutableStateOf(false) }
    var timerMenu by remember { mutableStateOf(false) }
    var sleepMinutes by remember { mutableIntStateOf(0) }
    LaunchedEffect(sleepMinutes, state.path) {
        if (sleepMinutes > 0) {
            delay(sleepMinutes * 60_000L)
            player.pause()
            sleepMinutes = 0
        }
    }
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
                (if (isDevId(state.hex)) "On this phone" else "Decrypted on this phone") + (state.size.takeIf { it > 0 }?.let { " · ${ByteFormat.size(it)}" } ?: ""),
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
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(52.dp).clip(RoundedCornerShape(26.dp)).clickable { onShuffle() }, contentAlignment = Alignment.Center) {
                NIcon(IconKind.Shuffle, if (shuffle) NyagroColors.Sky600 else NyagroColors.Muted, Modifier.size(24.dp))
            }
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
            Box(Modifier.size(52.dp).clip(RoundedCornerShape(26.dp)).clickable { live.toggleRepeat() }, contentAlignment = Alignment.Center) {
                NIcon(IconKind.Repeat, if (live.repeatOne) NyagroColors.Sky600 else NyagroColors.Muted, Modifier.size(24.dp))
            }
        }
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
            RaisedChip(IconKind.List, "Up next") { showQueue = true }
            Box {
                RaisedChip(IconKind.Timer, if (sleepMinutes > 0) "Sleep in ${sleepMinutes}m" else "Sleep timer", active = sleepMinutes > 0) { timerMenu = true }
                DropdownMenu(expanded = timerMenu, onDismissRequest = { timerMenu = false }) {
                    listOf(0, 15, 30, 60).forEach { m ->
                        DropdownMenuItem(
                            text = { Text(if (m == 0) "Off" else "$m minutes") },
                            onClick = { sleepMinutes = m; timerMenu = false },
                        )
                    }
                }
            }
            SpeedChip(live)
        }
        Spacer(Modifier.height(24.dp))
    }
    if (showQueue) {
        AlertDialog(
            onDismissRequest = { showQueue = false },
            title = { Text("Up next") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    songs.forEach { s ->
                        Text(
                            s.name.substringBeforeLast('.'),
                            color = if (s.id == state.hex) NyagroColors.Sky600 else NyagroColors.Ink,
                            fontWeight = if (s.id == state.hex) FontWeight.ExtraBold else FontWeight.Medium,
                            maxLines = 1,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                .clickable { showQueue = false; if (s.id != state.hex) onPlay(s.id) }
                                .padding(vertical = 12.dp, horizontal = 4.dp),
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showQueue = false }) { Text("Close") } },
        )
    }
}
