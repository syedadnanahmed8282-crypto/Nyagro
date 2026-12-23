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
import app.nyagro.ui.components.DropdownMenu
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
import app.nyagro.ui.theme.GlassHeader
import app.nyagro.ui.theme.LrDivider
import app.nyagro.ui.theme.Tone
import app.nyagro.ui.theme.ToneChip
import app.nyagro.ui.theme.riseIn
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextOverflow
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
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
        if (PhoneAccess.mediaOnly()) {
            MediaOnlyFiles(storageReady, onPick)
        } else {
            StorageAccessGate(header = { GlassHeader("On this phone", "Photos, videos and folders") }) {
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
    GlassHeader("On this phone", "Photos, videos and folders")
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

    Box(Modifier.riseIn(0)) { GlassHeader("On this phone", "Photos, videos and folders") }
    if (roots.size > 1) {
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color(0x8CFFFFFF)).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            roots.forEach { (label, p) ->
                val on = rootPath == p
                Box(
                    Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(19.dp))
                        .then(if (on) Modifier.background(Color.White) else Modifier)
                        .clickable { rootPath = p; path = p; notice = null },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, color = if (on) Color(0xFF2A6AA3) else Color(0xFF5F748A), fontWeight = if (on) FontWeight.ExtraBold else FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    Column(Modifier.fillMaxWidth().riseIn(100).raised(RoundedCornerShape(22.dp), 12.dp).clip(RoundedCornerShape(22.dp))) {
        roots.forEachIndexed { i, (label, p) ->
            val use = remember(p, reload) {
                try {
                    val st = android.os.StatFs(p)
                    val tot = st.blockCountLong * st.blockSizeLong
                    val free = st.availableBlocksLong * st.blockSizeLong
                    tot to (tot - free).coerceAtLeast(0L)
                } catch (e: Exception) {
                    null
                }
            }
            if (i > 0) LrDivider()
            Column(Modifier.fillMaxWidth().then(if (rootPath == p) Modifier.background(Color(0x8CD6E8FA)) else Modifier).padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    Text(if (label == "Internal storage") "Internal" else label, color = Color(0xFF16324F), fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    if (use != null) Text("${ByteFormat.size(use.second)} of ${ByteFormat.size(use.first)}", color = Color(0xFF5F748A), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                if (use != null && use.first > 0) {
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFFC8DBEC))) {
                        Box(
                            Modifier.fillMaxWidth((use.second.toFloat() / use.first).coerceIn(0.01f, 1f)).height(6.dp).clip(RoundedCornerShape(3.dp))
                                .background(Brush.horizontalGradient(listOf(Color(0xFF8DBBE4), if (rootPath == p) Color(0xFF2F6FAE) else Color(0xFF8DBBE4)))),
                        )
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    val parts = path.removePrefix(rootPath).split('/').filter { it.isNotEmpty() }
    if (parts.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                "Sorted by ${sort.label.lowercase()}", color = NyagroColors.Muted, fontWeight = FontWeight.Bold, fontSize = 13.sp,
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
        else -> LazyColumn(Modifier.fillMaxWidth().fillMaxHeight().raised(RoundedCornerShape(22.dp), 12.dp).clip(RoundedCornerShape(22.dp)), contentPadding = PaddingValues(bottom = 4.dp)) {
            items(list, key = { it.path }) { e ->
                if (e.path != list.first().path) LrDivider()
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
        Modifier.fillMaxWidth().height(60.dp).then(if (e.isDir || kindOf(e.name) in MEDIA_KINDS) Modifier.clickable { onOpen() } else Modifier).padding(start = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (e.isDir) {
            val tones = listOf(Tone.Peach, Tone.Lilac, Tone.Sand, Tone.Mint, Tone.Sky)
            ToneChip(IconKind.Folder, tones[(e.name.hashCode() and 0x7fffffff) % tones.size])
        } else if (kindOf(e.name) == PhoneKind.Audio) {
            val style = typeStyle("audio/x")
            IconChip(style.icon, style.fg, style.bg, size = 40.dp, iconSize = 20.dp, radius = 13.dp, bg2 = style.bg2, lifted = false)
        } else {
            DeviceThumb(e.path, e.name, size = 40.dp, radius = 13.dp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(e.name, color = Color(0xFF16324F), fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                (if (e.isDir) (if (e.items == 1) "1 file" else "${e.items} files") else ByteFormat.size(e.size)) + " · $date",
                color = Color(0xFF5F748A), fontSize = 12.sp, lineHeight = 16.sp,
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
