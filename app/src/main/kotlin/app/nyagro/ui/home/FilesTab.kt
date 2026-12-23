package app.nyagro.ui.home

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import app.nyagro.ui.components.AlertDialog
import app.nyagro.ui.components.NyagroFieldShape
import app.nyagro.ui.components.nyagroFieldColors
import app.nyagro.ui.components.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.storage.ByteFormat
import app.nyagro.transfer.FileItem
import app.nyagro.transfer.NOTE_MIME
import app.nyagro.transfer.UploadItem
import app.nyagro.transfer.VAULT_FOLDER
import app.nyagro.transfer.inVault
import app.nyagro.transfer.UploadStatus
import app.nyagro.ui.components.DoneDot
import app.nyagro.ui.components.GradientButton
import app.nyagro.ui.components.IconChip
import app.nyagro.ui.components.IconKind
import app.nyagro.ui.components.NIcon
import app.nyagro.ui.components.OutlineButton
import app.nyagro.ui.components.PillChip
import app.nyagro.ui.components.RoundIconButton
import app.nyagro.ui.components.ScreenTitle
import app.nyagro.ui.components.SectionLabel
import app.nyagro.ui.components.typeStyle
import app.nyagro.ui.theme.NyagroColors
import app.nyagro.ui.theme.raised
import app.nyagro.ui.theme.GlassHeader
import app.nyagro.ui.theme.GlassList
import app.nyagro.ui.theme.IbButton
import app.nyagro.ui.theme.LrDivider
import app.nyagro.ui.theme.LrRow
import app.nyagro.ui.theme.SearchShell
import app.nyagro.ui.theme.Tone
import app.nyagro.ui.theme.ToneChip
import app.nyagro.ui.theme.riseIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import java.text.DateFormat
import java.util.Date

private enum class Filter(val label: String) { All("All"), Starred("Starred"), Images("Photos"), Videos("Videos"), Audio("Audio"), Other("Other") }
private enum class Sort(val label: String) { Newest("Newest"), Name("Name"), Size("Largest") }

private fun FileItem.kind(): Filter = when {
    mime.startsWith("image/") -> Filter.Images
    mime.startsWith("video/") -> Filter.Videos
    mime.startsWith("audio/") -> Filter.Audio
    else -> Filter.Other
}

/** Every folder that exists, including the parents of nested ones. */
fun allFolders(files: List<FileItem>, empty: Set<String>): List<String> {
    val out = sortedSetOf<String>()
    for (path in files.map { it.folder } + empty) {
        if (path.isEmpty()) continue
        val parts = path.split('/')
        for (i in 1..parts.size) out += parts.take(i).joinToString("/")
    }
    return out.toList()
}

@Composable
fun NoticeCard(notice: String?, onDismiss: () -> Unit) {
    if (notice == null) return
    Column(Modifier.fillMaxWidth().raised().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(notice, style = MaterialTheme.typography.bodyMedium, color = NyagroColors.Ink)
        Text(
            "Dismiss", color = NyagroColors.Sky600, fontWeight = FontWeight.Bold, fontSize = 13.sp,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onDismiss() }.padding(4.dp),
        )
    }
}

/** The Cloud tab: folders, search, and everything stored. */
@Composable
fun FilesTab(
    storageReady: Boolean,
    uploads: List<UploadItem>,
    files: List<FileItem>,
    emptyFolders: Set<String>,
    notice: String?,
    loadThumb: suspend (String) -> Bitmap?,
    onDismissNotice: () -> Unit,
    onPick: (Uri, String) -> Unit,
    onOpenTransfers: () -> Unit,
    onOpenTrash: () -> Unit = {},
    onCreateFolder: (String) -> Unit,
    onForgetFolder: (String) -> Unit,
    onMove: (String, String) -> Unit,
    onRename: (String, String) -> Unit,
    onSave: (String, Uri) -> Unit,
    onDelete: (String) -> Unit,
    onOpenImage: (String) -> Unit,
    onPlay: (String) -> Unit,
    vaultOpen: Boolean,
    vaultAvailable: Boolean,
    onToggleVault: () -> Unit,
    starred: Set<String>,
    onToggleStar: (String) -> Unit,
    startPath: String = "",
    startStarred: Boolean = false,
    onOpenGallery: () -> Unit = {},
    onMoveToVault: (List<String>) -> Unit = {},
    onSaveDirect: (List<String>) -> Boolean = { false },
    onHide: (String) -> Unit = {},
) {
    val context = LocalContext.current
    var path by remember { mutableStateOf(startPath) }
    // The system picker stops the app, which relocks the vault and resets "path".
    // So the folder is remembered before the picker opens and used when it returns.
    var pickFolder by rememberSaveable { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) onPick(uri, pickFolder)
    }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    var details by remember { mutableStateOf<FileItem?>(null) }
    var sheet by remember { mutableStateOf<FileItem?>(null) }
    var fabMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var grid by rememberSaveable { mutableStateOf(false) }
    var wantVault by remember { mutableStateOf(false) }
    LaunchedEffect(vaultOpen) {
        if (vaultOpen && wantVault) { path = VAULT_FOLDER; wantVault = false }
        if (!vaultOpen && path.startsWith(VAULT_FOLDER)) path = ""
    }
    var saving by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<FileItem?>(null) }
    var moving by remember { mutableStateOf<FileItem?>(null) }
    var renaming by remember { mutableStateOf<FileItem?>(null) }
    var newFolder by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(if (startStarred) Filter.Starred else Filter.All) }
    var sort by remember { mutableStateOf(Sort.Newest) }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        val which = saving
        saving = null
        if (uri != null && which != null) onSave(which, uri)
    }
    BackHandler(enabled = path.isNotEmpty()) { path = path.substringBeforeLast('/', "") }

    val visibleFiles = remember(files) { files.filter { it.mime != NOTE_MIME } }
    val folders = remember(visibleFiles, emptyFolders) { allFolders(visibleFiles, emptyFolders).filter { it != VAULT_FOLDER && !it.startsWith("$VAULT_FOLDER/") } }
    val searching = query.isNotBlank()
    val childFolders = remember(folders, path) {
        folders.filter { f ->
            if (path.isEmpty()) !f.contains('/') else f.startsWith("$path/") && !f.removePrefix("$path/").contains('/')
        }
    }
    val shown = remember(visibleFiles, query, filter, sort, path, starred) {
        visibleFiles
            .filter { if (searching) (path.startsWith(VAULT_FOLDER) || !it.inVault()) else it.folder == path }
            .filter { filter == Filter.All || (filter == Filter.Starred && it.id in starred) || it.kind() == filter }
            .filter { !searching || it.name.contains(query.trim(), ignoreCase = true) }
            .let {
                when (sort) {
                    Sort.Newest -> it.sortedByDescending { f -> f.createdAtMillis }
                    Sort.Name -> it.sortedBy { f -> f.name.lowercase() }
                    Sort.Size -> it.sortedByDescending { f -> f.size }
                }
            }
    }
    val active = uploads.filter { it.status == UploadStatus.Queued || it.status == UploadStatus.Encrypting || it.status == UploadStatus.Uploading }

    Box(Modifier.fillMaxSize()) {
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Box(Modifier.riseIn(0)) {
            GlassHeader("Files") {
                IbButton(IconKind.Search, "Search") { searchOpen = !searchOpen; if (!searchOpen) query = "" }
                IbButton(if (grid) IconKind.Rows else IconKind.Grid, if (grid) "Show as list" else "Show as grid") { grid = !grid }
                Box {
                    IbButton(IconKind.More, "More") { moreMenu = true }
                    DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                        DropdownMenuItem(text = { Text("New folder") }, onClick = { moreMenu = false; newFolder = true })
                        DropdownMenuItem(text = { Text("Photos & videos") }, onClick = { moreMenu = false; onOpenGallery() })
                        DropdownMenuItem(text = { Text("Transfers") }, onClick = { moreMenu = false; onOpenTransfers() })
                        DropdownMenuItem(text = { Text("Trash") }, onClick = { moreMenu = false; onOpenTrash() })
                    }
                }
            }
        }
        if (notice != null) {
            Spacer(Modifier.height(10.dp))
            NoticeCard(notice, onDismissNotice)
        }
        if (searchOpen) {
            Spacer(Modifier.height(10.dp))
            SearchShell(height = 48.dp) {
                NIcon(IconKind.Search, Color(0xFF5F748A), Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text("Search all your files", color = Color(0xFF5F748A), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color(0xFF16324F), fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                        cursorBrush = SolidColor(Color(0xFF2A6AA3)),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        if (!searching) Breadcrumb(path) { path = it }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box {
                Text(
                    "Sorted by ${sort.label.lowercase()}", color = Color(0xFF5F748A), fontWeight = FontWeight.Bold, fontSize = 13.sp,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { sortMenu = true }.padding(vertical = 4.dp, horizontal = 2.dp),
                )
                DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                    Sort.entries.forEach { sm ->
                        DropdownMenuItem(
                            text = { Text(sm.label, fontWeight = if (sm == sort) FontWeight.Bold else FontWeight.Normal) },
                            onClick = { sort = sm; sortMenu = false },
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            val n = (if (searching) 0 else childFolders.size) + shown.size
            Text(if (n == 1) "1 item" else "$n items", color = Color(0xFF5F748A), fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Spacer(Modifier.width(4.dp))
            NIcon(IconKind.Sort, Color(0xFF5F748A), Modifier.size(16.dp))
        }
        Spacer(Modifier.height(10.dp))
        if (!storageReady) {
            Spacer(Modifier.height(8.dp))
            Text("Your storage is not ready yet. Open Settings to see why.", style = MaterialTheme.typography.bodyMedium, color = NyagroColors.Muted)
        }
        if (active.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            val total = active.sumOf { it.totalBytes }
            val done = active.sumOf { it.doneBytes }
            val pct = if (total > 0) (done * 100 / total).toInt().coerceIn(0, 100) else 0
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(NyagroColors.Sky100).clickable { onOpenTransfers() }.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        (if (active.size == 1) "1 transfer" else "${active.size} transfers") + " · $pct%",
                        color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                    )
                    Spacer(Modifier.height(7.dp))
                    Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFFCFE4F8))) {
                        Box(
                            Modifier.fillMaxWidth(pct / 100f).height(5.dp).clip(RoundedCornerShape(3.dp))
                                .background(Brush.horizontalGradient(listOf(NyagroColors.Sky400, NyagroColors.Sky600))),
                        )
                    }
                }
                NIcon(IconKind.Chevron, NyagroColors.Sky600, Modifier.size(20.dp))
            }
        }
        if (visibleFiles.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Filter.entries.forEach { f -> PillChip(f.label, filter == f) { filter = f } }
            }
        }
        if (!searching && path.isEmpty() && vaultAvailable) {
            Spacer(Modifier.height(12.dp))
            VaultCard(vaultOpen, visibleFiles.count { it.inVault() }) {
                if (vaultOpen) path = VAULT_FOLDER else { wantVault = true; onToggleVault() }
            }
        }
        val showFolders = !searching && childFolders.isNotEmpty()
        when {
            visibleFiles.isEmpty() && childFolders.isEmpty() -> Text("Nothing here yet. Tap + to add your first file.", color = Color(0xFF5F748A), fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(start = 4.dp))
            shown.isEmpty() && !showFolders -> Text(if (searching) "No files match." else "No files in this folder.", color = Color(0xFF5F748A), fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(start = 4.dp))
            grid -> Column(Modifier.riseIn(120), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val cells = (if (showFolders) childFolders.map { it as Any } else emptyList<Any>()) + shown.map { it as Any }
                cells.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        pair.forEach { cell ->
                            if (cell is String) {
                                val count = visibleFiles.count { it.folder == cell || it.folder.startsWith("$cell/") }
                                GridCard(
                                    cell.substringAfterLast('/'), if (count == 1) "1 file" else "$count files", Tone.Sky, IconKind.Folder,
                                    null, null, false, Modifier.weight(1f), onOpen = { path = cell }, onMenu = null,
                                )
                            } else if (cell is FileItem) {
                                val st = typeStyle(cell.mime)
                                val tone = when {
                                    cell.mime.startsWith("image/") -> Tone.Mint
                                    cell.mime.startsWith("video/") -> Tone.Lilac
                                    cell.mime.startsWith("audio/") -> Tone.Peach
                                    cell.mime.contains("zip") || cell.mime.contains("compressed") -> Tone.Sand
                                    else -> Tone.Sky
                                }
                                GridCard(
                                    cell.name, ByteFormat.size(cell.size), tone, st.icon,
                                    if (cell.hasThumb) cell.id else null, loadThumb, cell.id in starred, Modifier.weight(1f),
                                    onOpen = { details = cell }, onMenu = { sheet = cell },
                                )
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            else -> GlassList(Modifier.riseIn(120)) {
                var first = true
                if (showFolders) {
                    childFolders.forEach { f ->
                        if (!first) LrDivider()
                        first = false
                        val count = visibleFiles.count { it.folder == f || it.folder.startsWith("$f/") }
                        LrRow(
                            f.substringAfterLast('/'), if (count == 1) "1 file" else "$count files",
                            onClick = { path = f },
                            chip = { ToneChip(IconKind.Folder, Tone.Sky) },
                            trailing = {
                                if (count == 0 && f in emptyFolders) {
                                    Text(
                                        "Remove", color = NyagroColors.Danger, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onForgetFolder(f) }.padding(8.dp),
                                    )
                                } else {
                                    NIcon(IconKind.Chevron, Color(0xFF9AA9BA), Modifier.size(18.dp))
                                }
                            },
                        )
                    }
                }
                shown.forEach { f ->
                    if (!first) LrDivider()
                    first = false
                    FileRow(f, loadThumb, starred = f.id in starred, onOpen = { details = f }, onMenu = { sheet = f })
                }
            }
        }
        Spacer(Modifier.height(88.dp))
    }
    Box(Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 16.dp)) {
        val fabShape = RoundedCornerShape(29.dp)
        Box(
            Modifier
                .size(58.dp)
                .shadow(14.dp, fabShape, clip = false, ambientColor = Color(0x662C6396), spotColor = Color(0x992C6396))
                .clip(fabShape)
                .background(Brush.verticalGradient(listOf(Color(0xFF5AA3DE), NyagroColors.Sky600)))
                .clickable(onClickLabel = "Add") { fabMenu = true },
            contentAlignment = Alignment.Center,
        ) { Text("+", color = Color.White, fontWeight = FontWeight.Medium, fontSize = 32.sp) }
        DropdownMenu(expanded = fabMenu, onDismissRequest = { fabMenu = false }) {
            DropdownMenuItem(
                leadingIcon = { NIcon(IconKind.Upload, NyagroColors.Sky600, Modifier.size(20.dp)) },
                text = { Text(if (path.isEmpty()) "Upload a file" else "Upload here", fontWeight = FontWeight.SemiBold) },
                enabled = storageReady,
                onClick = { fabMenu = false; pickFolder = path; picker.launch(arrayOf("*/*")) },
            )
            DropdownMenuItem(
                leadingIcon = { NIcon(IconKind.FolderPlus, NyagroColors.Sky600, Modifier.size(20.dp)) },
                text = { Text("New folder", fontWeight = FontWeight.SemiBold) },
                onClick = { fabMenu = false; newFolder = true },
            )
        }
    }
    }

    sheet?.let { f ->
        val openable = f.mime.startsWith("image/") || f.mime.startsWith("video/") || f.mime.startsWith("audio/")
        FileActionSheet(
            file = f,
            starred = f.id in starred,
            canVault = vaultAvailable && !f.inVault(),
            canOpen = openable,
            onDismiss = { sheet = null },
            onOpen = { sheet = null; if (f.mime.startsWith("image/")) onOpenImage(f.id) else onPlay(f.id) },
            onSave = { sheet = null; if (!onSaveDirect(listOf(f.id))) { saving = f.id; saver.launch(f.name) } },
            onMove = { sheet = null; moving = f },
            onRename = { sheet = null; renaming = f },
            onStar = { sheet = null; onToggleStar(f.id) },
            onVault = { sheet = null; onMoveToVault(listOf(f.id)) },
            onHide = { sheet = null; onHide(f.id) },
            onProps = { sheet = null; details = f },
            onDelete = { sheet = null; deleting = f },
        )
    }

    details?.let { f ->
        FileDetails(
            file = f,
            loadThumb = loadThumb,
            starred = f.id in starred,
            onToggleStar = { onToggleStar(f.id) },
            onClose = { details = null },
            onOpen = when {
                f.mime.startsWith("image/") -> ({ details = null; onOpenImage(f.id) })
                f.mime.startsWith("video/") || f.mime.startsWith("audio/") -> ({ details = null; onPlay(f.id) })
                else -> null
            },
            onSave = { details = null; if (!onSaveDirect(listOf(f.id))) { saving = f.id; saver.launch(f.name) } },
            onMove = { details = null; moving = f },
            onRename = { details = null; renaming = f },
            onDelete = { details = null; deleting = f },
        )
    }
    deleting?.let { f ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Move to Trash?") },
            text = { Text("${f.name} stays in the Trash for 30 days. You can restore it from More > Trash.") },
            confirmButton = { TextButton(onClick = { onDelete(f.id); deleting = null }) { Text("Move to Trash", color = NyagroColors.Danger) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
    renaming?.let { f ->
        var text by remember(f.id) { mutableStateOf(f.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Rename") },
            text = { OutlinedTextField(text, { text = it }, singleLine = true, shape = NyagroFieldShape, colors = nyagroFieldColors()) },
            confirmButton = { TextButton(onClick = { onRename(f.id, text); renaming = null }, enabled = text.isNotBlank()) { Text("Rename") } },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
        )
    }
    if (newFolder) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { newFolder = false },
            title = { Text(if (path.isEmpty()) "New folder" else "New folder in ${path.substringAfterLast('/')}") },
            text = { OutlinedTextField(text, { text = it }, singleLine = true, shape = NyagroFieldShape, colors = nyagroFieldColors(), placeholder = { Text("Folder name") }) },
            confirmButton = {
                TextButton(
                    onClick = { onCreateFolder(if (path.isEmpty()) text else "$path/$text"); newFolder = false },
                    enabled = text.isNotBlank(),
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { newFolder = false }) { Text("Cancel") } },
        )
    }
    moving?.let { f ->
        var typed by remember(f.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { moving = null },
            title = { Text("Move to") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    (listOf("") + folders).forEach { target ->
                        Text(
                            if (target.isEmpty()) "Home (top level)" else target,
                            color = if (target == f.folder) NyagroColors.Muted else NyagroColors.Ink,
                            fontWeight = if (target == f.folder) FontWeight.Normal else FontWeight.Bold,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = target != f.folder) { onMove(f.id, target); moving = null }
                                .padding(vertical = 12.dp, horizontal = 4.dp),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(typed, { typed = it }, singleLine = true, shape = NyagroFieldShape, colors = nyagroFieldColors(), placeholder = { Text("Or a new folder, like Trips/2024") })
                }
            },
            confirmButton = { TextButton(onClick = { onMove(f.id, typed); moving = null }, enabled = typed.isNotBlank()) { Text("Move to new") } },
            dismissButton = { TextButton(onClick = { moving = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Breadcrumb(path: String, onGo: (String) -> Unit) {
    val parts = if (path.isEmpty()) emptyList() else path.split('/')
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PillChip("Cloud storage", parts.isEmpty()) { onGo("") }
        parts.forEachIndexed { i, p ->
            NIcon(IconKind.Chevron, NyagroColors.NavInactive, Modifier.size(16.dp))
            val target = parts.take(i + 1).joinToString("/")
            PillChip(if (p == VAULT_FOLDER) "Private vault" else p, i == parts.lastIndex) { onGo(target) }
        }
    }
}

@Composable
private fun FolderCard(name: String, count: Int, onOpen: () -> Unit, onRemove: (() -> Unit)?, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier
            .height(104.dp)
            .raised(shape, 12.dp)
            .clip(shape)
            .clickable { onOpen() }
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconChip(IconKind.Folder, NyagroColors.Sky600, NyagroColors.Sky100, size = 32.dp, iconSize = 19.dp, radius = 11.dp, lifted = false)
            Spacer(Modifier.weight(1f))
            if (onRemove != null) {
                Text(
                    "Remove", color = NyagroColors.Danger, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onRemove() }.padding(4.dp),
                )
            }
        }
        Column {
            Text(name, color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
            Text(if (count == 1) "1 file" else "$count files", color = NyagroColors.Muted, fontSize = 12.sp)
        }
    }
}

@Composable
fun UploadCard(item: UploadItem, onDismiss: (String) -> Unit, onRetry: (String) -> Unit) {
    val fraction = if (item.totalBytes > 0) (item.doneBytes.toFloat() / item.totalBytes).coerceIn(0f, 1f) else 0f
    val active = item.status == UploadStatus.Encrypting || item.status == UploadStatus.Uploading
    Column(Modifier.fillMaxWidth().raised().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(item.name, color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
                Text(
                    when (item.status) {
                        UploadStatus.Queued -> "Waiting"
                        UploadStatus.Encrypting -> "Encrypting · ${(fraction * 100).toInt()}%"
                        UploadStatus.Uploading -> (if (item.download) "Downloading and decrypting" else "Uploading") + " · ${(fraction * 100).toInt()}%"
                        UploadStatus.Done -> (if (item.download) "Saved · " else "Stored · ") + ByteFormat.size(item.totalBytes) +
                            (item.note?.let { " · $it" } ?: "")
                        UploadStatus.Failed -> item.note ?: "Failed"
                    },
                    color = if (item.status == UploadStatus.Failed) NyagroColors.Danger else NyagroColors.Muted,
                    fontSize = 12.sp,
                )
            }
            if (item.status == UploadStatus.Done) DoneDot()
            if (item.status == UploadStatus.Failed && !item.download && item.name != "Delete failed") {
                Text(
                    "Retry", color = NyagroColors.Sky600, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onRetry(item.id) }.padding(4.dp),
                )
            }
            if (item.status == UploadStatus.Done || item.status == UploadStatus.Failed) {
                Spacer(Modifier.width(8.dp))
                Text(
                    "Dismiss", color = NyagroColors.Sky600, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onDismiss(item.id) }.padding(4.dp),
                )
            }
        }
        if (active) {
            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(NyagroColors.Line)) {
                Box(
                    Modifier
                        .fillMaxWidth(fraction)
                        .height(6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Brush.horizontalGradient(listOf(NyagroColors.ButtonTop, NyagroColors.ButtonBottom))),
                )
            }
        }
    }
}

/** One stored file: preview or type icon, name, size and date, and a menu. */
@Composable
fun FileRow(
    file: FileItem,
    loadThumb: suspend (String) -> Bitmap?,
    starred: Boolean = false,
    onOpen: () -> Unit,
    onMenu: () -> Unit,
) {
    val style = typeStyle(file.mime)
    val date = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(file.createdAtMillis))
    Row(
        Modifier
            .fillMaxWidth()
            .height(60.dp)
            .clickable { onOpen() }
            .padding(start = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (file.hasThumb) {
            ThumbImage(
                file.id, true, "", loadThumb,
                Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(style.bg),
            )
        } else if (isPlainFile(file.mime)) {
            FileBadge(file.name, size = 40.dp, radius = 13.dp)
        } else {
            IconChip(style.icon, style.fg, style.bg, size = 40.dp, iconSize = 20.dp, radius = 13.dp, bg2 = style.bg2, lifted = false)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(file.name, color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (starred) {
                    Spacer(Modifier.width(6.dp))
                    NIcon(IconKind.StarFill, Color(0xFFF2B01E), Modifier.size(14.dp))
                }
            }
            Text("${ByteFormat.size(file.size)} · $date", color = Color(0xFF5F748A), fontSize = 12.sp, lineHeight = 16.sp)
        }
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(20.dp)).clickable(onClickLabel = "More") { onMenu() },
            contentAlignment = Alignment.Center,
        ) { NIcon(IconKind.More, Color(0xFF9AA9BA), Modifier.size(20.dp)) }
    }
}

/** A grid card of the design: raised, 74dp tinted tile with preview or icon, name and meta. */
@Composable
private fun GridCard(
    title: String,
    meta: String,
    tone: Tone,
    icon: IconKind,
    thumbId: String?,
    loadThumb: (suspend (String) -> Bitmap?)?,
    starred: Boolean,
    modifier: Modifier,
    onOpen: () -> Unit,
    onMenu: (() -> Unit)?,
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier.raised(shape, 12.dp).clip(shape).clickable { onOpen() }.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.fillMaxWidth().height(74.dp).clip(RoundedCornerShape(14.dp)).background(tone.bg),
            contentAlignment = Alignment.Center,
        ) {
            if (thumbId != null && loadThumb != null) {
                ThumbImage(thumbId, true, "", loadThumb, Modifier.fillMaxSize())
            } else {
                NIcon(icon, tone.fg, Modifier.size(30.dp))
            }
            if (starred) {
                Box(Modifier.align(Alignment.TopStart).padding(6.dp)) { NIcon(IconKind.StarFill, Color(0xFFE0A82E), Modifier.size(14.dp)) }
            }
            if (onMenu != null) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(2.dp).size(30.dp).clip(RoundedCornerShape(15.dp)).background(Color(0x99FFFFFF)).clickable(onClickLabel = "More") { onMenu() },
                    contentAlignment = Alignment.Center,
                ) { NIcon(IconKind.More, Color(0xFF16324F), Modifier.size(16.dp)) }
            }
        }
        Column {
            Text(title, color = Color(0xFF16324F), fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(meta, color = Color(0xFF5F748A), fontSize = 12.sp, lineHeight = 16.sp)
        }
    }
}

private fun isPlainFile(mime: String) = !(mime.startsWith("image/") || mime.startsWith("video/") || mime.startsWith("audio/"))

/** The hidden folder. Locked until the phone's own screen lock says yes. */
@Composable
internal fun VaultCard(open: Boolean, count: Int, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .height(72.dp)
            .clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xFF16385C), Color(0xFF16324F))))
            .clickable { onClick() }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(Color(0x26FFFFFF)), contentAlignment = Alignment.Center) {
            NIcon(IconKind.Lock, Color.White, Modifier.size(21.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Private Vault", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF7CC8A8)))
                Spacer(Modifier.width(6.dp))
                Text(if (open) "Unlocked · $count files" else "Encrypted · PIN or password", color = Color(0xFFBFDDF6), fontSize = 12.sp)
            }
        }
        NIcon(IconKind.Chevron, Color(0xFFB9D6F2), Modifier.size(18.dp))
    }
}

@Composable
private fun NewFolderTile(modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier.height(104.dp).clip(shape).background(Color(0x99EDF6FF)).border(1.5.dp, Color(0xFFB9D6F2), shape).clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        NIcon(IconKind.FolderPlus, NyagroColors.Sky600, Modifier.size(22.dp))
        Spacer(Modifier.height(6.dp))
        Text("New folder", color = NyagroColors.Sky600, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}

/** Bottom sheet with everything you can do to one stored file. */
@Composable
private fun FileActionSheet(
    file: FileItem,
    starred: Boolean,
    canVault: Boolean,
    canOpen: Boolean,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onSave: () -> Unit,
    onMove: () -> Unit,
    onRename: () -> Unit,
    onStar: () -> Unit,
    onVault: () -> Unit,
    onHide: () -> Unit,
    onProps: () -> Unit,
    onDelete: () -> Unit,
) {
    val style = typeStyle(file.mime)
    val date = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(file.createdAtMillis))
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 620.dp)
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFF3F8FE))))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 12.dp),
            ) {
                Box(Modifier.align(Alignment.CenterHorizontally).width(40.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFFD4E6F8)))
                Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconChip(style.icon, style.fg, style.bg, size = 44.dp, iconSize = 22.dp, radius = 14.dp, bg2 = style.bg2)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(file.name, color = NyagroColors.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, maxLines = 1)
                        Text("${ByteFormat.size(file.size)} · $date", color = NyagroColors.Muted, fontSize = 12.sp)
                    }
                }
                if (canOpen) SheetRow(IconKind.Play, "Open", false, onOpen)
                SheetRow(IconKind.Download, "Save to phone", false, onSave)
                SheetRow(IconKind.Folder, "Move", false, onMove)
                SheetRow(IconKind.Note, "Rename", false, onRename)
                SheetRow(if (starred) IconKind.StarFill else IconKind.Star, if (starred) "Remove from Starred" else "Add to Starred", false, onStar)
                if (canVault) SheetRow(IconKind.Lock, "Move to private vault", false, onVault)
                SheetRow(IconKind.Shield, "Hide", false, onHide)
                SheetRow(IconKind.List, "Properties", false, onProps)
                SheetRow(IconKind.Trash, "Move to Trash", true, onDelete)
            }
        }
    }
}

@Composable
private fun SheetRow(icon: IconKind, label: String, danger: Boolean, onClick: () -> Unit) {
    val tint = if (danger) NyagroColors.Danger else NyagroColors.Sky600
    Row(
        Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp)).clickable { onClick() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(36.dp).clip(RoundedCornerShape(18.dp))
                .background(Brush.verticalGradient(listOf(if (danger) Color(0xFFFDF3F2) else Color(0xFFF3F9FF), if (danger) Color(0xFFFAD5D1) else Color(0xFFC9E2FB)))),
            contentAlignment = Alignment.Center,
        ) { NIcon(icon, tint, Modifier.size(19.dp)) }
        Spacer(Modifier.width(14.dp))
        Text(app.nyagro.ui.components.Lang.t(label), color = if (danger) NyagroColors.Danger else NyagroColors.Ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    }
}

/** One stored file in grid view: a square preview or type icon, with its name below and a small menu button. */
@Composable
private fun FileTile(
    file: FileItem,
    loadThumb: suspend (String) -> Bitmap?,
    starred: Boolean,
    modifier: Modifier,
    onOpen: () -> Unit,
    onMenu: () -> Unit,
) {
    val style = typeStyle(file.mime)
    val shape = RoundedCornerShape(18.dp)
    Column(modifier.clip(shape).clickable { onOpen() }) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(shape).background(style.bg)) {
            if (file.hasThumb) {
                ThumbImage(file.id, true, "", loadThumb, Modifier.fillMaxSize())
            } else if (isPlainFile(file.mime)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { FileBadge(file.name, size = 56.dp, radius = 16.dp) }
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    NIcon(style.icon, style.fg, Modifier.size(34.dp))
                }
            }
            if (starred) {
                Box(Modifier.align(Alignment.TopStart).padding(6.dp)) { NIcon(IconKind.StarFill, Color(0xFFE0A82E), Modifier.size(16.dp)) }
            }
            Box(
                Modifier.align(Alignment.TopEnd).padding(4.dp).size(32.dp).clip(RoundedCornerShape(16.dp)).background(Color(0x99FFFFFF)).clickable(onClickLabel = "More") { onMenu() },
                contentAlignment = Alignment.Center,
            ) { NIcon(IconKind.More, NyagroColors.Ink, Modifier.size(18.dp)) }
        }
        Text(file.name, color = NyagroColors.Ink, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1, modifier = Modifier.padding(top = 6.dp, start = 2.dp))
        Text(ByteFormat.size(file.size), color = NyagroColors.Muted, fontSize = 11.sp, modifier = Modifier.padding(start = 2.dp, bottom = 2.dp))
    }
}
