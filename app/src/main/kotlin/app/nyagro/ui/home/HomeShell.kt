package app.nyagro.ui.home

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import app.nyagro.transfer.inVault
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.draw.shadow
import app.nyagro.ui.theme.PageKind
import app.nyagro.ui.theme.pageBackground
import app.nyagro.ui.theme.NyagroColors
import app.nyagro.ui.theme.raised

private enum class Tab(val label: String, val icon: IconKind) {
    Home("Home", IconKind.Home),
    Files("Files", IconKind.Folder),
    Gallery("Gallery", IconKind.Image),
    Transfers("Transfers", IconKind.Transfer),
    Settings("Settings", IconKind.Settings),
}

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
    vaultOpen: Boolean,
    vaultAvailable: Boolean,
    onToggleVault: () -> Unit,
    onMoveToVault: (List<String>) -> Unit,
    onSaveMany: (List<String>, Uri) -> Unit,
    blockScreenshots: Boolean,
    onBlockChange: (Boolean) -> Unit,
    wifiOnly: Boolean,
    onWifiChange: (Boolean) -> Unit,
    chargingOnly: Boolean,
    onChargingChange: (Boolean) -> Unit,
    starred: Set<String>,
    onToggleStar: (String) -> Unit,
    onFullscreen: (String, String, Long, Float) -> Unit,
) {
    val everything = files
    val files = remember(everything) { everything.filter { !it.inVault() } }
    var pendingDownload by remember { mutableStateOf<List<String>>(emptyList()) }
    var noLock by remember { mutableStateOf(false) }
    var savingOne by remember { mutableStateOf<String?>(null) }
    val oneSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        val which = savingOne
        savingOne = null
        if (uri != null && which != null) onSave(which, uri)
    }
    val treePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null && pendingDownload.isNotEmpty()) onSaveMany(pendingDownload, uri)
        pendingDownload = emptyList()
    }
    var tab by rememberSaveable { mutableStateOf(Tab.Home.name) }
    var tool by rememberSaveable { mutableStateOf("") }
    val current = Tab.valueOf(tab)
    val ready = channel == ChannelState.Ready
    Column(Modifier.fillMaxSize().pageBackground(if (current == Tab.Home) PageKind.Blobs else PageKind.Top)) {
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
                        files = if (vaultOpen) everything else files,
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
                        vaultOpen = vaultOpen,
                        vaultAvailable = vaultAvailable,
                        onToggleVault = onToggleVault,
                        starred = starred,
                        onToggleStar = onToggleStar,
                    )
                    Tab.Gallery -> GalleryTab(
                        files, loadThumb, onOpenImage, onPlay, onDelete,
                        onDownload = { pendingDownload = it; treePicker.launch(null) },
                        onLock = { if (vaultAvailable) onMoveToVault(it) else noLock = true },
                    )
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
                        vaultOpen = vaultOpen,
                        onToggleVault = onToggleVault,
                        blockScreenshots = blockScreenshots,
                        onBlockChange = onBlockChange,
                        wifiOnly = wifiOnly,
                        onWifiChange = onWifiChange,
                        chargingOnly = chargingOnly,
                        onChargingChange = onChargingChange,
                    )
                }
            }
        }
        NavPill(current) { tab = it.name }
    }
    if (tool.isNotEmpty()) {
        Box(Modifier.fillMaxSize().pageBackground(PageKind.Top)) {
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
    if (noLock) {
        AlertDialog(
            onDismissRequest = { noLock = false },
            title = { Text("Set a screen lock first") },
            text = { Text("The private vault opens with your phone's PIN, pattern or fingerprint. Set one in your phone's settings, then try again.") },
            confirmButton = { TextButton(onClick = { noLock = false }) { Text("OK") } },
        )
    }
    if (viewer != null) {
        ImageViewer(
            viewer,
            images = (if (vaultOpen) everything else files).filter { it.mime.startsWith("image/") }.sortedByDescending { it.createdAtMillis },
            loadThumb = loadThumb,
            onOpen = onOpenImage,
            onClose = onCloseViewer,
            starred = (viewer as? ViewerState.Ready)?.hex?.let { it in starred } ?: false,
            onToggleStar = { (viewer as? ViewerState.Ready)?.hex?.let(onToggleStar) },
            onDownload = { hex -> savingOne = hex; oneSaver.launch(viewer.name) },
            onDelete = onDelete,
        )
    }
    if (player != null) {
        // Music: next and previous move through the stored audio files in name order.
        val songs = everything.filter { it.mime.startsWith("audio/") }.sortedBy { it.name.lowercase() }
        val at = (player as? PlayState.Ready)?.let { r -> songs.indexOfFirst { it.id == r.hex } } ?: -1
        val current = (player as? PlayState.Ready)?.hex?.let { h -> everything.firstOrNull { it.id == h } }
        val sameFolder = current?.let { c ->
            everything.filter { it.mime.startsWith("video/") && it.folder == c.folder && it.id != c.id }.sortedBy { it.name.lowercase() }
        }.orEmpty()
        PlayerScreen(
            player, onClosePlayer,
            onNext = if (at >= 0 && at < songs.lastIndex) ({ onPlay(songs[at + 1].id) }) else null,
            onPrevious = if (at > 0) ({ onPlay(songs[at - 1].id) }) else null,
            songs = songs,
            videos = sameFolder,
            folderLabel = current?.folder?.let { if (it.isEmpty()) "" else if (it.startsWith(".vault")) "Private vault" else it.substringAfterLast('/') } ?: "",
            loadThumb = loadThumb,
            onPlay = onPlay,
            onFullscreen = onFullscreen,
        )
    }
}

/** Floating rounded bar. The open tab shows its name, the others shrink to fit narrow phones. */
@Composable
private fun NavPill(current: Tab, onSelect: (Tab) -> Unit) {
    val shape = RoundedCornerShape(35.dp)
    BoxWithConstraints(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 16.dp, top = 6.dp)) {
        // The open tab needs about 118dp for its icon and "Transfers"; the rest is shared by the other four.
        val other = ((maxWidth - 18.dp - 118.dp - 16.dp) / 4).coerceIn(38.dp, 52.dp)
        Row(
            Modifier
                .fillMaxWidth()
                .height(70.dp)
                .shadow(22.dp, shape, clip = false, ambientColor = Color(0x551573CF), spotColor = Color(0x881573CF))
                .clip(shape)
                .background(Brush.verticalGradient(listOf(Color(0xF5FFFFFF), Color(0xE6F0F7FF))))
                .border(1.dp, Color(0xE6C8DEF4), shape)
                .padding(horizontal = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Tab.entries.forEach { t ->
                val selected = t == current
                val tint = if (selected) NyagroColors.Sky600 else Color(0xFF7C8DA1)
                val itemShape = RoundedCornerShape(26.dp)
                Box(
                    (if (selected) Modifier.weight(1f) else Modifier.width(other))
                        .height(52.dp)
                        .then(if (selected) Modifier.shadow(10.dp, itemShape, clip = false, ambientColor = Color(0x551573CF), spotColor = Color(0x881573CF)) else Modifier)
                        .clip(itemShape)
                        .then(if (selected) Modifier.background(Brush.verticalGradient(listOf(Color.White, Color(0xFFD9EAFD)))).border(1.dp, Color(0xCCBAD6F3), itemShape) else Modifier)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(t) },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NIcon(t.icon, tint, Modifier.size(if (selected) 22.dp else 24.dp))
                        if (selected) {
                            Spacer(Modifier.width(5.dp))
                            Text(t.label, color = tint, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}
