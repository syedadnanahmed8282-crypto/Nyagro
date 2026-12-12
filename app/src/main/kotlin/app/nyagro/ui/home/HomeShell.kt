package app.nyagro.ui.home

import android.net.Uri
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.telegram.ChannelState
import app.nyagro.transfer.FileItem
import app.nyagro.transfer.UploadItem
import app.nyagro.ui.theme.NyagroColors

private enum class Tab(val label: String) { Files("Files"), Gallery("Gallery"), Tools("Tools"), Settings("Settings") }

/** The signed-in app: a bottom bar over the Files and Settings tabs. */
@Composable
fun HomeShell(
    accountName: String,
    channel: ChannelState,
    uploads: List<UploadItem>,
    files: List<FileItem>,
    notice: String?,
    viewer: ViewerState?,
    player: PlayState?,
    emptyFolders: Set<String>,
    lockEnabled: Boolean,
    lockAvailable: Boolean,
    loadThumb: suspend (String) -> android.graphics.Bitmap?,
    onLockChange: (Boolean) -> Unit,
    onCreateFolder: (String) -> Unit,
    onForgetFolder: (String) -> Unit,
    onMove: (String, String) -> Unit,
    onRename: (String, String) -> Unit,
    onPlay: (String) -> Unit,
    onClosePlayer: () -> Unit,
    onReadNote: suspend (String) -> String?,
    onSaveNote: (String?, String, String) -> Unit,
    onCompress: (List<Uri>, Int, Int) -> Unit,
    onDismissNotice: () -> Unit,
    onRetry: () -> Unit,
    onNewStorage: () -> Unit,
    onNewRecoveryKey: () -> Unit,
    onPick: (Uri, String) -> Unit,
    onDismissUpload: (String) -> Unit,
    onRetryUpload: (String) -> Unit,
    onSave: (String, Uri) -> Unit,
    onDelete: (String) -> Unit,
    onOpenImage: (String) -> Unit,
    onCloseViewer: () -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(Tab.Files.name) }
    val current = Tab.valueOf(tab)
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            Crossfade(targetState = current, animationSpec = tween(220), label = "tab") { t ->
                when (t) {
                    Tab.Files -> FilesTab(
                        storageReady = channel == ChannelState.Ready,
                        uploads = uploads,
                        files = files,
                        emptyFolders = emptyFolders,
                        notice = notice,
                        loadThumb = loadThumb,
                        onDismissNotice = onDismissNotice,
                        onCreateFolder = onCreateFolder,
                        onForgetFolder = onForgetFolder,
                        onMove = onMove,
                        onRename = onRename,
                        onPlay = onPlay,
                        onPick = onPick,
                        onDismissUpload = onDismissUpload,
                        onRetryUpload = onRetryUpload,
                        onSave = onSave,
                        onDelete = onDelete,
                        onOpenImage = onOpenImage,
                    )
                    Tab.Gallery -> GalleryTab(files, loadThumb, onOpenImage, onPlay)
                    Tab.Tools -> ToolsTab(
                        files = files,
                        uploads = uploads,
                        storageReady = channel == ChannelState.Ready,
                        onPlay = onPlay,
                        onReadNote = onReadNote,
                        onSaveNote = onSaveNote,
                        onDeleteNote = onDelete,
                        onCompress = onCompress,
                        onDismissUpload = onDismissUpload,
                        onRetryUpload = onRetryUpload,
                    )
                    Tab.Settings -> SettingsTab(
                        accountName = accountName,
                        channel = channel,
                        files = files,
                        notice = notice,
                        onDismissNotice = onDismissNotice,
                        onRetry = onRetry,
                        onNewStorage = onNewStorage,
                        onNewRecoveryKey = onNewRecoveryKey,
                        lockEnabled = lockEnabled,
                        lockAvailable = lockAvailable,
                        onLockChange = onLockChange,
                    )
                }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .background(Color.White)
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Tab.entries.forEach { t ->
                val selected = t == current
                val color by animateColorAsState(if (selected) NyagroColors.Sky600 else NyagroColors.NavInactive, tween(200), label = "navColor")
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { tab = t.name }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .width(if (selected) 28.dp else 8.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (selected) Brush.horizontalGradient(listOf(NyagroColors.ButtonTop, NyagroColors.ButtonBottom))
                                else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent)),
                            ),
                    )
                    Text(t.label, color = color, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
    }
    if (viewer != null) ImageViewer(viewer, onCloseViewer)
    if (player != null) {
        // Music: next and previous move through the stored audio files in name order.
        val songs = files.filter { it.mime.startsWith("audio/") }.sortedBy { it.name.lowercase() }
        val at = (player as? PlayState.Ready)?.let { r -> songs.indexOfFirst { it.id == r.hex } } ?: -1
        PlayerScreen(
            player, onClosePlayer,
            onNext = if (at >= 0 && at < songs.lastIndex) ({ onPlay(songs[at + 1].id) }) else null,
            onPrevious = if (at > 0) ({ onPlay(songs[at - 1].id) }) else null,
        )
    }
}
