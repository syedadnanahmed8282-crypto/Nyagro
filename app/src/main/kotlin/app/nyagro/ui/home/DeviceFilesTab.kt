package app.nyagro.ui.home

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import app.nyagro.ui.components.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.device.BIN_DIR
import app.nyagro.device.PhoneAccess
import app.nyagro.device.RecycleBin
import app.nyagro.device.kindOf
import app.nyagro.storage.ByteFormat
import app.nyagro.ui.components.IconChip
import app.nyagro.ui.components.IconKind
import app.nyagro.ui.components.NIcon
import app.nyagro.ui.components.PillChip
import app.nyagro.ui.components.ScreenTitle
import app.nyagro.ui.components.typeStyle
import app.nyagro.ui.theme.NyagroColors
import app.nyagro.ui.theme.raised
import app.nyagro.device.PhoneKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date

private class Entry(val path: String, val name: String, val isDir: Boolean, val size: Long, val modified: Long, val items: Int)

private val MEDIA_KINDS = setOf(PhoneKind.Images, PhoneKind.Videos, PhoneKind.Audio)

private enum class DeviceSort(val label: String) { Modified("Modified"), Name("Name"), Size("Size") }

/**
 * The Files tab: this phone's own storage. Open folders, send a file to your cloud,
 * or move a file to the Recycle bin. Files starting with a dot are in Tools, under Hidden files.
 */
@Composable
fun DeviceFilesTab(storageReady: Boolean, onPick: (Uri, String) -> Unit, onOpenDevice: (List<DevMedia>, DevMedia) -> Unit = { _, _ -> }) {
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
        if (PhoneAccess.mediaOnly()) {
            MediaOnlyFiles(storageReady, onPick)
        } else {
            StorageAccessGate(header = { ScreenTitle("Files") }) {
                Browser(storageReady, onPick, onOpenDevice)
            }
        }
    }
}

/** Android 10 hides other apps' folders, so there is nothing to browse. The system file picker still works. */
@Composable
private fun MediaOnlyFiles(storageReady: Boolean, onPick: (Uri, String) -> Unit) {
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) onPick(uri, "")
    }
    ScreenTitle("Files")
    Spacer(Modifier.height(16.dp))
    Column(Modifier.fillMaxWidth().raised(RoundedCornerShape(26.dp), 14.dp).padding(24.dp)) {
        Text("Folders are hidden on Android 10", color = NyagroColors.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
        Spacer(Modifier.height(6.dp))
        Text(
            "Android 10 does not let apps like this one browse your folders. Pick a file with the system file picker and Nyagro will encrypt it and store it in your cloud. In Tools you can still find large files and duplicates among photos, videos and music.",
            color = NyagroColors.Muted, fontSize = 14.sp, lineHeight = 21.sp,
        )
        Spacer(Modifier.height(16.dp))
        app.nyagro.ui.components.GradientButton("Pick a file to upload", onClick = { picker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth(), icon = IconKind.Upload, enabled = storageReady)
    }
}

@Composable
private fun Browser(storageReady: Boolean, onPick: (Uri, String) -> Unit, onOpenDevice: (List<DevMedia>, DevMedia) -> Unit) {
    val context = LocalContext.current
    val roots = remember {
        listOf("Internal storage" to PhoneAccess.root.path) +
            PhoneAccess.removableRoots(context).mapIndexed { i, f -> (if (i == 0) "SD card" else "SD card ${i + 1}") to f.path }
    }
    var rootPath by remember { mutableStateOf(roots[0].second) }
    var path by remember { mutableStateOf(roots[0].second) }
    val canDelete = rootPath == PhoneAccess.root.path || android.os.Build.VERSION.SDK_INT >= 30
    var sort by remember { mutableStateOf(DeviceSort.Modified) }
    var sortMenu by remember { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }
    var entries by remember { mutableStateOf<List<Entry>?>(null) }
    var confirm by remember { mutableStateOf<Entry?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    BackHandler(enabled = path != rootPath) { path = path.substringBeforeLast('/', rootPath).let { if (it.length < rootPath.length) rootPath else it } }

    LaunchedEffect(path, sort, reload) {
        entries = null
        entries = withContext(Dispatchers.IO) {
            val list = File(path).listFiles().orEmpty()
                .filter { !it.name.startsWith(".") && it.name != BIN_DIR }
                .map { f ->
                    Entry(
                        f.path, f.name, f.isDirectory,
                        if (f.isDirectory) 0L else f.length(), f.lastModified(),
                        if (f.isDirectory) f.list()?.count { n -> !n.startsWith(".") } ?: 0 else 0,
                    )
                }
            val order: Comparator<Entry> = when (sort) {
                DeviceSort.Modified -> compareByDescending { it.modified }
                DeviceSort.Name -> compareBy { it.name.lowercase() }
                DeviceSort.Size -> compareByDescending { it.size }
            }
            list.sortedWith(compareByDescending<Entry> { it.isDir }.then(order))
        }
    }

    ScreenTitle("Files")
    if (roots.size > 1) {
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            roots.forEach { (label, p) -> PillChip(label, rootPath == p) { rootPath = p; path = p; notice = null } }
        }
    }
    Spacer(Modifier.height(8.dp))
    val parts = path.removePrefix(rootPath).split('/').filter { it.isNotEmpty() }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PillChip(roots.first { it.second == rootPath }.first, parts.isEmpty()) { path = rootPath }
        parts.forEachIndexed { i, p ->
            NIcon(IconKind.Chevron, NyagroColors.NavInactive, Modifier.size(16.dp))
            val target = rootPath + "/" + parts.take(i + 1).joinToString("/")
            PillChip(p, i == parts.lastIndex) { path = target }
        }
    }
    Spacer(Modifier.height(10.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box {
            Text(
                "Sorted by ${sort.label}", color = NyagroColors.Muted, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { sortMenu = true }.padding(vertical = 4.dp, horizontal = 2.dp),
            )
            DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                DeviceSort.entries.forEach { s ->
                    DropdownMenuItem(
                        text = { Text(s.label, fontWeight = if (s == sort) FontWeight.Bold else FontWeight.Normal) },
                        onClick = { sort = s; sortMenu = false },
                    )
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Text(entries?.let { if (it.size == 1) "1 item" else "${it.size} items" } ?: "", color = NyagroColors.Muted, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
    notice?.let {
        Spacer(Modifier.height(8.dp))
        Text(it, color = NyagroColors.Sky600, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    }
    Spacer(Modifier.height(6.dp))
    val list = entries
    when {
        list == null -> Unit
        list.isEmpty() -> Text("This folder is empty.", color = NyagroColors.Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp))
        else -> LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            items(list, key = { it.path }) { e ->
                EntryRow(
                    e, storageReady, canDelete,
                    onOpen = {
                        if (e.isDir) {
                            path = e.path
                        } else if (kindOf(e.name) in MEDIA_KINDS) {
                            val queue = list.filter { !it.isDir && kindOf(it.name) in MEDIA_KINDS }
                                .map { DevMedia(it.path, null, it.name, it.size, it.modified, kindOf(it.name)) }
                            queue.firstOrNull { it.path == e.path }?.let { onOpenDevice(queue, it) }
                        }
                    },
                    onUpload = {
                        onPick(Uri.fromFile(File(e.path)), "")
                        notice = "Added to uploads. Follow it in Transfers."
                    },
                    onDelete = { confirm = e },
                )
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
    confirm?.let { e ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Move to Recycle bin?") },
            text = { Text("${e.name}\n\nIt stays in the Recycle bin for ${RecycleBin.KEEP_DAYS} days, then it is removed for good.") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) { RecycleBin.trash(context, e.path) }
                        notice = if (ok) null else "Could not move that item."
                        if (ok) { invalidatePhoneScan(); reload += 1 }
                    }
                }) { Text("Move to bin", color = NyagroColors.Danger) }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun EntryRow(e: Entry, storageReady: Boolean, canDelete: Boolean, onOpen: () -> Unit, onUpload: () -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val date = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(e.modified))
    Row(
        Modifier.fillMaxWidth().height(60.dp).clip(RoundedCornerShape(16.dp)).then(if (e.isDir || kindOf(e.name) in MEDIA_KINDS) Modifier.clickable { onOpen() } else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (e.isDir) {
            IconChip(IconKind.Folder, NyagroColors.Sky600, Color(0xFFF3F9FF), size = 44.dp, iconSize = 22.dp, radius = 14.dp, bg2 = Color(0xFFCBE3FB))
        } else if (kindOf(e.name) == PhoneKind.Audio) {
            val style = typeStyle("audio/x")
            IconChip(style.icon, style.fg, style.bg, size = 44.dp, iconSize = 22.dp, radius = 14.dp, bg2 = style.bg2)
        } else {
            DeviceThumb(e.path, e.name)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(e.name, color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
            Text(
                (if (e.isDir) (if (e.items == 1) "1 item" else "${e.items} items") else ByteFormat.size(e.size)) + " · $date",
                color = NyagroColors.Muted, fontSize = 12.sp,
            )
        }
        Box {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(20.dp)).clickable(onClickLabel = "More") { menu = true }, contentAlignment = Alignment.Center) {
                NIcon(IconKind.More, NyagroColors.NavInactive, Modifier.size(20.dp))
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                if (!e.isDir) {
                    DropdownMenuItem(text = { Text("Upload to cloud") }, enabled = storageReady, onClick = { menu = false; onUpload() })
                }
                if (canDelete) {
                    DropdownMenuItem(text = { Text("Move to Recycle bin", color = NyagroColors.Danger) }, onClick = { menu = false; onDelete() })
                }
            }
        }
    }
}
