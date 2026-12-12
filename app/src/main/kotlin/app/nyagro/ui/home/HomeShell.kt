package app.nyagro.ui.home

import android.net.Uri
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import app.nyagro.ui.components.IconKind
import app.nyagro.ui.components.NIcon
import app.nyagro.ui.theme.NyagroColors
import app.nyagro.ui.theme.raised

private enum class Tab(val label: String, val icon: IconKind) {
    Home("Home", IconKind.Home),
    Files("Files", IconKind.Folder),
    Gallery("Gallery", IconKind.Image),
    Transfers("Transfers", IconKind.Transfer),
    Settings("Settings", IconKind.Settings),
}

private val PageBackground = Brush.verticalGradient(listOf(Color(0xFFE3F1FF), Color.White), endY = 1400f)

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
    var tab by rememberSaveable { mutableStateOf(Tab.Home.name) }
    var tool by rememberSaveable { mutableStateOf("") }
    val current = Tab.valueOf(tab)
    val ready = channel == ChannelState.Ready
    Column(Modifier.fillMaxSize().background(PageBackground)) {
        Box(Modifier.weight(1f)) {
            Crossfade(targetState = current, animationSpec = tween(220), label = "tab") { t ->
                when (t) {
                    Tab.Home -> HomeTab(
                        accountName = accountName,
                        channel = channel,
                        files = files,
                        emptyFolders = emptyFolders,
                        storageReady = ready,
                        loadThumb = loadThumb,
                        onPick = onPick,
                        onCreateFolder = onCreateFolder,
                        onOpenTool = { tool = it },
                        onSeeAll = { tab = Tab.Files.name },
                        onOpenImage = onOpenImage,
                        onPlay = onPlay,
                    )
                    Tab.Files -> FilesTab(
                        storageReady = ready,
                        uploads = uploads,
                        files = files,
                        emptyFolders = emptyFolders,
                        notice = notice,
                        loadThumb = loadThumb,
                        onDismissNotice = onDismissNotice,
                        onPick = onPick,
                        onOpenTransfers = { tab = Tab.Transfers.name },
                        onCreateFolder = onCreateFolder,
                        onForgetFolder = onForgetFolder,
                        onMove = onMove,
                        onRename = onRename,
                        onSave = onSave,
                        onDelete = onDelete,
                        onOpenImage = onOpenImage,
                        onPlay = onPlay,
                    )
                    Tab.Gallery -> GalleryTab(files, loadThumb, onOpenImage, onPlay, onDelete)
                    Tab.Transfers -> TransfersTab(uploads, onDismissUpload, onRetryUpload)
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
        NavPill(current) { tab = it.name }
    }
    if (tool.isNotEmpty()) {
        Box(Modifier.fillMaxSize().background(PageBackground)) {
            ToolsTab(
                tool = tool,
                files = files,
                uploads = uploads,
                storageReady = ready,
                onPlay = onPlay,
                onReadNote = onReadNote,
                onSaveNote = onSaveNote,
                onDeleteNote = onDelete,
                onCompress = onCompress,
                onDismissUpload = onDismissUpload,
                onRetryUpload = onRetryUpload,
                onBack = { tool = "" },
            )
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

/** Floating rounded bar. The open tab shows its name, the others show only an icon. */
@Composable
private fun NavPill(current: Tab, onSelect: (Tab) -> Unit) {
    val shape = RoundedCornerShape(35.dp)
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 14.dp, top = 6.dp)) {
        Row(
            Modifier.fillMaxWidth().height(70.dp).raised(shape, 14.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Tab.entries.forEach { t ->
                val selected = t == current
                val weight by animateFloatAsState(if (selected) 2.4f else 1f, tween(220), label = "navWeight")
                val tint = if (selected) NyagroColors.Sky600 else NyagroColors.NavInactive
                Box(
                    Modifier
                        .weight(weight)
                        .height(52.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .background(
                            if (selected) Brush.verticalGradient(listOf(Color.White, Color(0xFFD9EAFD)))
                            else Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent)),
                        )
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(t) },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NIcon(t.icon, tint, Modifier.size(24.dp))
                        if (selected) {
                            Spacer(Modifier.width(6.dp))
                            Text(t.label, color = tint, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
