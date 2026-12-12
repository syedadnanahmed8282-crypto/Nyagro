package app.nyagro.ui.home

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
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
    data class Ready(override val name: String, val path: String, val video: Boolean, val hex: String) : PlayState
    data class Error(override val name: String, val message: String) : PlayState
}

/**
 * Full-screen player for a video or a song. The file was decrypted into a private temporary file that the app
 * removes when this screen closes. [onNext] and [onPrevious] are null when there is nothing to jump to.
 */
@Composable
fun PlayerScreen(state: PlayState, onClose: () -> Unit, onNext: (() -> Unit)?, onPrevious: (() -> Unit)?) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            when (state) {
                is PlayState.Loading -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp)
                    Text("Decrypting… ${state.percent}%", color = Color(0xFFB8C7D9), fontSize = 14.sp, modifier = Modifier.padding(top = 16.dp))
                }
                is PlayState.Error -> Text(
                    state.message, color = Color.White, fontSize = 15.sp,
                    modifier = Modifier.align(Alignment.Center).padding(32.dp),
                )
                is PlayState.Ready -> Playback(state, onNext)
            }
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(16.dp), verticalAlignment = Alignment.Top) {
                Text(
                    state.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1,
                    modifier = Modifier.weight(1f).padding(top = 8.dp),
                )
                Text(
                    "Close", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0x33FFFFFF)).clickable { onClose() }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            if (state is PlayState.Ready && (onNext != null || onPrevious != null)) {
                Row(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = 96.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    if (onPrevious != null) SkipButton("Previous", onPrevious)
                    if (onNext != null) SkipButton("Next", onNext)
                }
            }
        }
    }
}

@Composable
private fun SkipButton(label: String, onClick: () -> Unit) {
    Text(
        label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp,
        modifier = Modifier.padding(horizontal = 8.dp).clip(RoundedCornerShape(50)).background(Color(0x33FFFFFF))
            .clickable { onClick() }.padding(horizontal = 20.dp, vertical = 10.dp),
    )
}

@Composable
private fun Playback(state: PlayState.Ready, onNext: (() -> Unit)?) {
    val context = LocalContext.current
    val player = remember(state.path) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(File(state.path))))
            prepare()
            playWhenReady = true
            addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED && !state.video) onNext?.invoke()
                }
            })
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    Box(Modifier.fillMaxSize()) {
        if (!state.video) {
            Text("♪", color = Color(0xFF4AA8F0), fontSize = 96.sp, modifier = Modifier.align(Alignment.Center))
        }
        AndroidView(
            modifier = if (state.video) Modifier.fillMaxSize()
            else Modifier.fillMaxWidth().height(120.dp).align(Alignment.BottomCenter).navigationBarsPadding(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = true
                    if (!state.video) controllerShowTimeoutMs = 0
                }
            },
        )
    }
}
