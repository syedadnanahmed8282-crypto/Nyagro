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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import app.nyagro.transfer.UploadStatus
import app.nyagro.ui.components.DoneDot
import app.nyagro.ui.components.NyagroMark
import app.nyagro.ui.components.PrimaryButton
import app.nyagro.ui.theme.NyagroColors
import app.nyagro.ui.theme.raised
import java.text.DateFormat
import java.util.Date

private enum class Filter(val label: String) { All("All"), Images("Images"), Videos("Videos"), Audio("Audio"), Other("Other") }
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

/** Upload, folders, search, and everything stored. */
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
    onDismissUpload: (String) -> Unit,
    onRetryUpload: (String) -> Unit,
    onCreateFolder: (String) -> Unit,
    onForgetFolder: (String) -> Unit,
    onMove: (String, String) -> Unit,
    onRename: (String, String) -> Unit,
    onSave: (String, Uri) -> Unit,
    onDelete: (String) -> Unit,
    onOpenImage: (String) -> Unit,
    onPlay: (String) -> Unit,
) {
    val context = LocalContext.current
    var path by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) onPick(uri, path)
    }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    var saving by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<FileItem?>(null) }
    var moving by remember { mutableStateOf<FileItem?>(null) }
    var renaming by remember { mutableStateOf<FileItem?>(null) }
    var newFolder by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(Filter.All) }
    var sort by remember { mutableStateOf(Sort.Newest) }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        val which = saving
        saving = null
        if (uri != null && which != null) onSave(which, uri)
    }
    BackHandler(enabled = path.isNotEmpty()) { path = path.substringBeforeLast('/', "") }

    val visibleFiles = remember(files) { files.filter { it.mime != NOTE_MIME } }
    val folders = remember(visibleFiles, emptyFolders) { allFolders(visibleFiles, emptyFolders) }
    val searching = query.isNotBlank()
    val childFolders = remember(folders, path) {
        folders.filter { f ->
            if (path.isEmpty()) !f.contains('/') else f.startsWith("$path/") && !f.removePrefix("$path/").contains('/')
        }
    }
    val shown = remember(visibleFiles, query, filter, sort, path) {
        visibleFiles
            .filter { searching || it.folder == path }
            .filter { filter == Filter.All || it.kind() == filter }
            .filter { !searching || it.name.contains(query.trim(), ignoreCase = true) }
            .let {
                when (sort) {
                    Sort.Newest -> it.sortedByDescending { f -> f.createdAtMillis }
                    Sort.Name -> it.sortedBy { f -> f.name.lowercase() }
                    Sort.Size -> it.sortedByDescending { f -> f.size }
                }
            }
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
    ) {
        NyagroMark(Modifier.size(44.dp))
        Spacer(Modifier.height(20.dp))
        Text("Your files", style = MaterialTheme.typography.headlineLarge, color = NyagroColors.Ink)
        if (notice != null) {
            Spacer(Modifier.height(12.dp))
            NoticeCard(notice, onDismissNotice)
        }
        Spacer(Modifier.height(16.dp))
        PrimaryButton(
            if (path.isEmpty()) "Upload a file" else "Upload to ${path.substringAfterLast('/')}",
            onClick = { picker.launch(arrayOf("*/*")) },
            enabled = storageReady,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            if (storageReady) "Each file is encrypted on this phone first. You can leave the app while a file transfers, but do not swipe it away from recent apps."
            else "Your storage is not ready yet. Open Settings to see why.",
            style = MaterialTheme.typography.bodyMedium,
            color = NyagroColors.Muted,
        )

        if (uploads.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                uploads.forEach { UploadCard(it, onDismissUpload, onRetryUpload) }
            }
        }

        Spacer(Modifier.height(24.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("STORED", style = MaterialTheme.typography.labelSmall, color = NyagroColors.Sky600, modifier = Modifier.weight(1f))
            Text(
                "New folder", color = NyagroColors.Sky600, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { newFolder = true }.padding(6.dp),
            )
        }
        if (visibleFiles.isNotEmpty() || folders.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search all your files") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
            )
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Filter.entries.forEach { f -> Chip(f.label, filter == f) { filter = f } }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Sort", color = NyagroColors.Muted, fontSize = 13.sp)
                Sort.entries.forEach { s -> Chip(s.label, sort == s) { sort = s } }
            }
        }
        if (!searching) {
            Spacer(Modifier.height(12.dp))
            Breadcrumb(path) { path = it }
        }
        Spacer(Modifier.height(10.dp))
        if (!searching && childFolders.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                childFolders.forEach { f ->
                    val isEmptyLocal = f in emptyFolders && visibleFiles.none { it.folder == f || it.folder.startsWith("$f/") }
                    FolderCard(f.substringAfterLast('/'), onOpen = { path = f }, onRemove = if (isEmptyLocal) ({ onForgetFolder(f) }) else null)
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        when {
            visibleFiles.isEmpty() && childFolders.isEmpty() -> Text("Nothing here yet.", style = MaterialTheme.typography.bodyMedium, color = NyagroColors.Muted)
            shown.isEmpty() -> Text(if (searching) "No files match." else "No files in this folder.", style = MaterialTheme.typography.bodyMedium, color = NyagroColors.Muted)
            else -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                shown.forEach { f ->
                    FileCard(
                        f, loadThumb,
                        onOpen = when {
                            f.mime.startsWith("image/") -> ({ onOpenImage(f.id) })
                            f.mime.startsWith("video/") || f.mime.startsWith("audio/") -> ({ onPlay(f.id) })
                            else -> null
                        },
                        onSave = { saving = f.id; saver.launch(f.name) },
                        onMove = { moving = f },
                        onRename = { renaming = f },
                        onDelete = { deleting = f },
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    deleting?.let { f ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete this file?") },
            text = { Text("${f.name} will be removed from your private channel. This cannot be undone.") },
            confirmButton = { TextButton(onClick = { onDelete(f.id); deleting = null }) { Text("Delete", color = NyagroColors.Danger) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
    renaming?.let { f ->
        var text by remember(f.id) { mutableStateOf(f.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Rename") },
            text = { OutlinedTextField(text, { text = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { onRename(f.id, text); renaming = null }, enabled = text.isNotBlank()) { Text("Rename") } },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
        )
    }
    if (newFolder) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { newFolder = false },
            title = { Text(if (path.isEmpty()) "New folder" else "New folder in ${path.substringAfterLast('/')}") },
            text = { OutlinedTextField(text, { text = it }, singleLine = true, placeholder = { Text("Folder name") }) },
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
                    OutlinedTextField(typed, { typed = it }, singleLine = true, placeholder = { Text("Or a new folder, like Trips/2024") })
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
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "Home", color = if (parts.isEmpty()) NyagroColors.Ink else NyagroColors.Sky600, fontWeight = FontWeight.Bold, fontSize = 14.sp,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onGo("") }.padding(4.dp),
        )
        parts.forEachIndexed { i, p ->
            Text(" / ", color = NyagroColors.Muted, fontSize = 14.sp)
            val target = parts.take(i + 1).joinToString("/")
            Text(
                p, color = if (i == parts.lastIndex) NyagroColors.Ink else NyagroColors.Sky600, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onGo(target) }.padding(4.dp),
            )
        }
    }
}

@Composable
private fun FolderCard(name: String, onOpen: () -> Unit, onRemove: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().raised().clip(RoundedCornerShape(22.dp)).clickable { onOpen() }.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(NyagroColors.Sky100), contentAlignment = Alignment.Center) {
            Text("DIR", color = NyagroColors.Sky600, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
        }
        Spacer(Modifier.width(12.dp))
        Text(name, color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, modifier = Modifier.weight(1f))
        if (onRemove != null) {
            Text(
                "Remove", color = NyagroColors.Danger, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onRemove() }.padding(8.dp),
            )
        }
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Text(
        label,
        color = if (selected) Color.White else NyagroColors.Sky600,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        modifier = Modifier
            .clip(shape)
            .then(
                if (selected) Modifier.background(Brush.verticalGradient(listOf(NyagroColors.ButtonTop, NyagroColors.ButtonBottom)), shape)
                else Modifier.background(NyagroColors.Sky100, shape).border(1.dp, NyagroColors.Line, shape),
            )
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 7.dp),
    )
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

@Composable
private fun FileCard(
    file: FileItem,
    loadThumb: suspend (String) -> Bitmap?,
    onOpen: (() -> Unit)?,
    onSave: () -> Unit,
    onMove: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val tag = file.name.substringAfterLast('.', "").uppercase().take(3).ifEmpty { "FILE" }
    val date = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(file.createdAtMillis))
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .raised()
            .clip(RoundedCornerShape(22.dp))
            .then(if (onOpen != null) Modifier.clickable { onOpen() } else Modifier)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ThumbImage(
            file.id, file.hasThumb, tag, loadThumb,
            Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(NyagroColors.Sky100),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(file.name, color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
            Text(
                "${ByteFormat.size(file.size)} · $date" + if (file.mime.startsWith("video/") || file.mime.startsWith("audio/")) " · tap to play" else if (file.mime.startsWith("image/")) " · tap to view" else "",
                color = NyagroColors.Muted,
                fontSize = 12.sp,
            )
        }
        Box {
            Text(
                "⋯", color = NyagroColors.Sky600, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { menu = true }.padding(horizontal = 10.dp, vertical = 2.dp),
            )
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Save to phone") }, onClick = { menu = false; onSave() })
                DropdownMenuItem(text = { Text("Move") }, onClick = { menu = false; onMove() })
                DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; onRename() })
                DropdownMenuItem(text = { Text("Delete", color = NyagroColors.Danger) }, onClick = { menu = false; onDelete() })
            }
        }
    }
}
