package app.nyagro.ui.home

import androidx.compose.runtime.mutableIntStateOf
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import app.nyagro.ui.components.AlertDialog
import androidx.compose.material3.TextButton
import app.nyagro.transfer.TrashInfo
import app.nyagro.transfer.inTrash
import app.nyagro.transfer.inVault
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.LaunchedEffect
import app.nyagro.transfer.VAULT_FOLDER
import app.nyagro.ui.components.RoundIconButton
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
    Cloud("Cloud", IconKind.CloudUp),
    Search("Search", IconKind.Search),
    Tools("Tools", IconKind.Compress),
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
    appLock: app.nyagro.security.AppLockSettings = app.nyagro.security.AppLockSettings(),
    onCreateFolder: (String) -> Unit,
    onForgetFolder: (String) -> Unit,
    onMove: (String, String) -> Unit,
    onRename: (String, String) -> Unit,
    onPlay: (String) -> Unit,
    onRegisterDevice: (List<DevMedia>) -> Unit = {},
    peopleEngine: app.nyagro.people.PeopleEngine? = null,
    onScanPeople: (List<app.nyagro.device.PhoneFile>) -> Unit = {},
    onStopPeople: () -> Unit = {},
    syncEngine: app.nyagro.sync.SyncEngine? = null,
    onSyncNow: () -> Unit = {},
    onStopSync: () -> Unit = {},
    syncBackground: Boolean = true,
    onSyncBackground: (Boolean) -> Unit = {},
    onCheckRecoveryKey: suspend (String) -> String? = { "Not available." },
    cacheBytes: suspend () -> Long = { 0L },
    onClearCache: () -> Unit = {},
    onRebuildIndex: () -> Unit = {},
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
    onCancelUpload: (String) -> Unit = {},
    avatar: android.graphics.Bitmap? = null,
    onPauseUpload: (String) -> Unit = {},
    trashInfo: Map<String, TrashInfo> = emptyMap(),
    onRestore: (String) -> Unit = {},
    onDeleteForever: (String) -> Unit = {},
    onEmptyTrash: () -> Unit = {},
    onSave: (String, Uri) -> Unit,
    onDelete: (String) -> Unit,
    onOpenImage: (String) -> Unit,
    onCloseViewer: () -> Unit,
    vaultOpen: Boolean,
    vaultAvailable: Boolean,
    vaultConfigured: Boolean = false,
    onChangeVaultLock: () -> Unit = {},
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
    prefsUi: PrefsUi = PrefsUi(),
) {
    val trashed = remember(files) { files.filter { it.inTrash() } }
    val everything = remember(files, prefsUi.hiddenIds) { files.filter { !it.inTrash() && it.id !in prefsUi.hiddenIds } }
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
    var overlay by rememberSaveable { mutableStateOf("") }
    var cloudPath by rememberSaveable { mutableStateOf("") }
    var cloudStarred by rememberSaveable { mutableStateOf(false) }
    var wantVaultNav by remember { mutableStateOf(false) }
    LaunchedEffect(vaultOpen) {
        if (vaultOpen && wantVaultNav) {
            wantVaultNav = false
            cloudPath = VAULT_FOLDER
            cloudStarred = false
            tab = Tab.Files.name
        }
    }
    val current = Tab.valueOf(tab)
    val ready = channel == ChannelState.Ready
    val openCloud: (String, Boolean) -> Unit = { path, starOnly ->
        cloudPath = path
        cloudStarred = starOnly
        tab = Tab.Files.name
    }
    var deviceQueue by remember { mutableStateOf<List<DevMedia>>(emptyList()) }
    val openDevice: (List<DevMedia>, DevMedia) -> Unit = { list, item ->
        deviceQueue = list
        onRegisterDevice(list)
        if (item.kind == app.nyagro.device.PhoneKind.Images) onOpenImage(item.id) else onPlay(item.id)
    }
    val openFile: (FileItem) -> Unit = { f ->
        when {
            f.mime.startsWith("image/") -> onOpenImage(f.id)
            f.mime.startsWith("video/") || f.mime.startsWith("audio/") -> onPlay(f.id)
            else -> openCloud(f.folder, false)
        }
    }
    Column(Modifier.fillMaxSize().pageBackground(if (current == Tab.Home) PageKind.Blobs else PageKind.Top)) {
        Box(Modifier.weight(1f)) {
            Crossfade(targetState = current, animationSpec = tween(220), label = "tab") { t ->
                when (t) {
                    Tab.Home -> HomeTab(
                        accountName = accountName,
                        avatar = avatar,
                        channel = channel,
                        files = files,
                        allFiles = everything,
                        emptyFolders = emptyFolders,
                        storageReady = ready,
                        vaultAvailable = vaultAvailable,
                        vaultOpen = vaultOpen,
                        starredCount = files.count { it.id in starred },
                        starredFiles = files.filter { it.id in starred }.take(6),
                        loadThumb = loadThumb,
                        onPick = onPick,
                        onCreateFolder = onCreateFolder,
                        onOpenSearch = { tab = Tab.Search.name },
                        onOpenSettings = { overlay = "settings" },
                        onOpenTransfers = { overlay = "transfers" },
                        onOpenFolder = { openCloud(it, false) },
                        onOpenVault = { if (vaultOpen) openCloud(VAULT_FOLDER, false) else { wantVaultNav = true; onToggleVault() } },
                        onOpenGallery = { overlay = "gallery" },
                        onOpenPeople = { overlay = "people" },
                        onOpenSync = { overlay = "sync" },
                        onOpenMusic = { tool = "Music" },
                        onOpenStarred = { openCloud("", true) },
                        onSeeAll = { openCloud("", false) },
                        onOpenPhoneStorage = { tool = "Analyzer" },
                        onOpenFile = openFile,
                    )
                    Tab.Cloud -> CloudTab(
                        channel = channel,
                        files = files,
                        uploads = uploads,
                        storageReady = ready,
                        onPick = onPick,
                        onOpenTransfers = { overlay = "transfers" },
                        onOpenTrash = { overlay = "trash" },
                        onOpenSync = { overlay = "sync" },
                        onOpenSettings = { overlay = "settings" },
                        onOpenGallery = { overlay = "gallery" },
                        onOpenPeople = { overlay = "people" },
                        onOpenMusic = { tool = "Music" },
                        onOpenPhone = { overlay = "phone" },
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
                        onOpenTransfers = { overlay = "transfers" },
                        onOpenTrash = { overlay = "trash" },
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
                        startPath = cloudPath,
                        startStarred = cloudStarred,
                        onOpenGallery = { overlay = "gallery" },
                        onMoveToVault = { if (vaultAvailable) onMoveToVault(it) else noLock = true },
                        onSaveDirect = prefsUi.onSaveDirect,
                        onHide = prefsUi.onHideFile,
                    )
                    Tab.Search -> SearchTab(files = files, loadThumb = loadThumb, onOpenFile = openFile)
                    Tab.Tools -> ToolsHomeTab(
                        onOpenTool = { tool = it },
                        onOpenGallery = { overlay = "gallery" },
                        onOpenTransfers = { overlay = "transfers" },
                        onOpenSettings = { overlay = "settings" },
                    )
                }
            }
        }
        NavPill(current) { t ->
            wantVaultNav = false
            if (t == Tab.Files) { cloudPath = ""; cloudStarred = false }
            tab = t.name
        }
    }
    if (overlay.isNotEmpty()) {
        Overlay(onBack = { overlay = "" }) {
            when (overlay) {
                "settings" -> SettingsTab(
                    prefsUi = prefsUi,
                    accountName = accountName,
                    avatar = avatar,
                    channel = channel,
                    files = files,
                    notice = notice,
                    onDismissNotice = onDismissNotice,
                    onRetry = onRetry,
                    onNewStorage = onNewStorage,
                    onNewRecoveryKey = onNewRecoveryKey,
                    onCheckRecoveryKey = onCheckRecoveryKey,
                    cacheBytes = cacheBytes,
                    onClearCache = onClearCache,
                    onRebuildIndex = onRebuildIndex,
                    lockEnabled = lockEnabled,
                    lockAvailable = lockAvailable,
                    onLockChange = onLockChange,
                    appLock = appLock,
                    vaultOpen = vaultOpen,
                    vaultConfigured = vaultConfigured,
                    onChangeVaultLock = onChangeVaultLock,
                    onToggleVault = onToggleVault,
                    blockScreenshots = blockScreenshots,
                    onBlockChange = onBlockChange,
                    wifiOnly = wifiOnly,
                    onWifiChange = onWifiChange,
                    chargingOnly = chargingOnly,
                    onChargingChange = onChargingChange,
                )
                "gallery" -> {
                    var source by rememberSaveable { mutableIntStateOf(0) }
                    Column(Modifier.fillMaxSize()) {
                        SourceToggle(listOf("Cloud", "This phone"), source, { source = it }, Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
                        Box(Modifier.weight(1f)) {
                            if (source == 1) {
                                PhoneGallery(ready, onPick, openDevice)
                            } else {
                                GalleryTab(
                                    files, loadThumb, onOpenImage, onPlay, onDelete,
                                    onDownload = { list -> if (!prefsUi.onSaveDirect(list)) { pendingDownload = list; treePicker.launch(null) } },
                                    onLock = { if (vaultAvailable) onMoveToVault(it) else noLock = true },
                                )
                            }
                        }
                    }
                }
                "phone" -> DeviceFilesTab(storageReady = ready, onPick = onPick, onOpenDevice = openDevice)
                "people" -> { if (peopleEngine != null) PeopleScreen(peopleEngine, onScanPeople, onStopPeople, openDevice, prefsUi.hiddenPeople, prefsUi.onHidePerson) }
                "sync" -> { if (syncEngine != null) SyncScreen(syncEngine, onSyncNow, onStopSync, syncBackground, onSyncBackground) }
                "transfers" -> TransfersTab(uploads, onDismissUpload, onRetryUpload, onCancelUpload, onPauseUpload)
                "trash" -> TrashTab(trashed, trashInfo, onRestore, onDeleteForever, onEmptyTrash)
            }
        }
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
                onOpenDevice = openDevice,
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
        val fromPhone = (viewer as? ViewerState.Ready)?.hex?.let { isDevId(it) } ?: false
        ImageViewer(
            viewer,
            images = if (fromPhone) deviceQueue.filter { it.kind == app.nyagro.device.PhoneKind.Images }.map { it.toItem() }
            else (if (vaultOpen) everything else files).filter { it.mime.startsWith("image/") }.sortedByDescending { it.createdAtMillis },
            loadThumb = loadThumb,
            onOpen = onOpenImage,
            onClose = onCloseViewer,
            starred = (viewer as? ViewerState.Ready)?.hex?.let { it in starred } ?: false,
            onToggleStar = { (viewer as? ViewerState.Ready)?.hex?.let(onToggleStar) },
            onDownload = { hex -> if (!prefsUi.onSaveDirect(listOf(hex))) { savingOne = hex; oneSaver.launch(viewer.name) } },
            onDelete = onDelete,
        )
    }
    if (player != null) {
        // Music: next and previous move through the stored audio files in name order.
        val onPhone = (player as? PlayState.Ready)?.hex?.let { isDevId(it) } ?: false
        val songs = if (onPhone) deviceQueue.filter { it.kind == app.nyagro.device.PhoneKind.Audio }.map { it.toItem() }
        else everything.filter { it.mime.startsWith("audio/") }.sortedBy { it.name.lowercase() }
        val at = (player as? PlayState.Ready)?.let { r -> songs.indexOfFirst { it.id == r.hex } } ?: -1
        val current = (player as? PlayState.Ready)?.hex?.let { h ->
            if (onPhone) deviceQueue.firstOrNull { it.id == h }?.toItem() else everything.firstOrNull { it.id == h }
        }
        val sameFolder = current?.let { c ->
            if (onPhone) deviceQueue.filter { it.kind == app.nyagro.device.PhoneKind.Videos && it.id != c.id }.map { it.toItem() }
            else everything.filter { it.mime.startsWith("video/") && it.folder == c.folder && it.id != c.id }.sortedBy { it.name.lowercase() }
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

/** A page that opens over the tabs, with a back button above it. */
@Composable
private fun Overlay(onBack: () -> Unit, content: @Composable () -> Unit) {
    BackHandler { onBack() }
    Box(Modifier.fillMaxSize().pageBackground(PageKind.Top)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, top = 8.dp)) { RoundIconButton(IconKind.Back, "Back", onBack) }
            Box(Modifier.weight(1f)) { content() }
        }
    }
}

/**
 * Floating rounded bar. Cloud is the blue circle in the middle. The open tab shows its name,
 * the others show only an icon, and the widths add up on narrow phones too.
 */
@Composable
private fun NavPill(current: Tab, onSelect: (Tab) -> Unit) {
    val shape = RoundedCornerShape(35.dp)
    val noExpanded = current == Tab.Cloud
    Row(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, bottom = 16.dp, top = 6.dp)
            .height(70.dp)
            .shadow(22.dp, shape, clip = false, ambientColor = Color(0x552C6396), spotColor = Color(0x882C6396))
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFEEF5FC))))
            .border(1.dp, Color(0xE6C8DEF4), shape)
            .padding(horizontal = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tab.entries.forEach { t ->
            val selected = t == current
            val isCloud = t == Tab.Cloud
            val click = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(t) }
            if (isCloud) {
                val circle = RoundedCornerShape(28.dp)
                Box(
                    (if (noExpanded) Modifier.weight(1f) else Modifier.width(56.dp)).height(56.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(56.dp)
                            .shadow(12.dp, circle, clip = false, ambientColor = Color(0x662C6396), spotColor = Color(0x992C6396))
                            .clip(circle)
                            .background(Brush.verticalGradient(listOf(Color(0xFF5AA3DE), NyagroColors.Sky600)))
                            .then(click),
                        contentAlignment = Alignment.Center,
                    ) { NIcon(t.icon, Color.White, Modifier.size(26.dp)) }
                }
            } else {
                val tint = if (selected) NyagroColors.Sky600 else Color(0xFF5F748A)
                val itemShape = RoundedCornerShape(26.dp)
                Box(
                    (if (selected) Modifier.weight(1f) else Modifier.width(44.dp))
                        .height(52.dp)
                        .then(if (selected) Modifier.shadow(10.dp, itemShape, clip = false, ambientColor = Color(0x552C6396), spotColor = Color(0x882C6396)) else Modifier)
                        .clip(itemShape)
                        .then(if (selected) Modifier.background(Brush.verticalGradient(listOf(Color.White, Color(0xFFD6E7F9)))).border(1.dp, Color(0xCCBAD6F3), itemShape) else Modifier)
                        .then(click),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NIcon(t.icon, tint, Modifier.size(if (selected) 22.dp else 24.dp))
                        if (selected) {
                            Spacer(Modifier.width(5.dp))
                            Text(app.nyagro.ui.components.Lang.t(t.label), color = tint, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}
