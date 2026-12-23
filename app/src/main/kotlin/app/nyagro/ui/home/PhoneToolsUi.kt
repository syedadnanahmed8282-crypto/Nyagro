package app.nyagro.ui.home

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.StatFs
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import app.nyagro.ui.components.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.device.BinItem
import app.nyagro.device.PhoneAccess
import app.nyagro.device.PhoneFile
import app.nyagro.device.PhoneKind
import app.nyagro.device.PhoneScanner
import app.nyagro.device.RecycleBin
import app.nyagro.device.ScanResult
import app.nyagro.storage.ByteFormat
import app.nyagro.ui.components.GradientButton
import app.nyagro.ui.components.IconChip
import app.nyagro.ui.components.IconKind
import app.nyagro.ui.components.NIcon
import app.nyagro.ui.components.RoundIconButton
import app.nyagro.ui.components.typeStyle
import app.nyagro.ui.theme.NyagroColors
import app.nyagro.ui.theme.raised
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

private const val BIG = 50L * 1024 * 1024

/** The last scan, kept for two minutes so moving between tools does not walk the phone again. */
private object ScanCache {
    var result: ScanResult? = null
    var at: Long = 0L
}

private class ScanState(private val appContext: android.content.Context) {
    var result by mutableStateOf<ScanResult?>(ScanCache.result)
    var running by mutableStateOf(false)
    var count by mutableStateOf(0)
    var scanId by mutableStateOf(0)

    suspend fun load() {
        running = true
        count = 0
        try {
            val r = PhoneScanner.scan(appContext) { c -> count = c }
            ScanCache.result = r
            ScanCache.at = System.currentTimeMillis()
            result = r
            scanId += 1
        } finally {
            running = false
        }
    }

    fun remove(paths: Set<String>) {
        val r = result?.without(paths) ?: return
        result = r
        ScanCache.result = r
    }
}

@Composable
private fun rememberScan(): ScanState {
    val ctx = LocalContext.current.applicationContext
    val st = remember { ScanState(ctx) }
    LaunchedEffect(Unit) {
        if (st.result == null || System.currentTimeMillis() - ScanCache.at > 120_000L) st.load()
    }
    return st
}

private fun mimeFor(kind: PhoneKind): String = when (kind) {
    PhoneKind.Images -> "image/x"
    PhoneKind.Videos -> "video/x"
    PhoneKind.Audio -> "audio/x"
    else -> "application/octet-stream"
}

private fun place(f: PhoneFile): String {
    val internal = PhoneAccess.root.path
    return when {
        f.path.startsWith("$internal/") -> f.parent.removePrefix(internal).trimStart('/').ifEmpty { "Internal storage" }
        f.path.startsWith("/storage/") -> {
            val rest = f.parent.removePrefix("/storage/").substringAfter('/', "")
            if (rest.isEmpty()) "SD card" else "SD card/$rest"
        }
        else -> f.parent.trimStart('/').ifEmpty { "Internal storage" }
    }
}

/** Clears the remembered scan, so the next tool that opens looks through the phone again. */
fun invalidatePhoneScan() {
    ScanCache.result = null
    ScanCache.at = 0L
}

/** Waits for the storage permission and the phone scan, then shows [content] with the files found. */
@Composable
fun PhoneFilesGate(header: @Composable () -> Unit, content: @Composable (ScanResult) -> Unit) {
    StorageAccessGate(header) {
        val st = rememberScan()
        val r = st.result
        if (r == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = NyagroColors.Sky600)
                    Spacer(Modifier.height(12.dp))
                    Text("Looking through your phone… ${st.count}", color = NyagroColors.Muted, fontSize = 13.sp)
                }
            }
        } else {
            content(r)
        }
    }
}

/**
 * Shows [content] once the phone's files can be read, and until then shows [header] with the reason and the way to allow it.
 * Android 9 and older ask for the storage permission, Android 11 and newer for "All files access".
 */
@Composable
fun StorageAccessGate(header: @Composable () -> Unit, content: @Composable () -> Unit) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(PhoneAccess.granted(context)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { granted = PhoneAccess.granted(context) }
    val storageAsk = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted = PhoneAccess.granted(context) }
    val media = PhoneAccess.mediaOnly()
    when {
        !granted -> {
            header()
            Spacer(Modifier.height(16.dp))
            GateCard(
                title = if (media) "Allow access to photos, videos and music" else if (PhoneAccess.needsAllFilesAccess()) "Allow access to all files" else "Allow access to your files",
                body = if (media) {
                    "Android 10 lets Nyagro see photos, videos and music only. It reads their names, sizes and dates to find large files and duplicates. " +
                        "Nothing is uploaded. Deleting is not possible on Android 10."
                } else {
                    "To find large files, duplicates and hidden files, Nyagro reads the names, sizes and dates of files on this phone, including an SD card. " +
                        "Nothing is uploaded unless you choose it. Anything you delete here goes to the Recycle bin first, and stays there for 30 days."
                },
                button = if (PhoneAccess.needsAllFilesAccess()) "Open settings to allow" else "Allow",
            ) {
                if (PhoneAccess.needsAllFilesAccess()) {
                    val pkg = Uri.parse("package:" + context.packageName)
                    try {
                        launcher.launch(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, pkg))
                    } catch (e: ActivityNotFoundException) {
                        launcher.launch(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                    }
                } else {
                    storageAsk.launch(
                        if (media) arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE)
                        else arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE, android.Manifest.permission.WRITE_EXTERNAL_STORAGE),
                    )
                }
            }
        }
        else -> content()
    }
}

/**
 * The phone tools: "Analyzer", "Large", "Duplicates", "Bin" and "Hidden".
 * They read file names, sizes and dates on this phone only. Nothing is uploaded or logged.
 */
@Composable
fun PhoneTool(tool: String, onBack: () -> Unit) {
    var screen by remember(tool) { mutableStateOf(tool) }
    BackHandler(enabled = screen != tool) { screen = tool }
    val back: () -> Unit = { if (screen != tool) screen = tool else onBack() }
    val title = when (screen) {
        "Analyzer" -> "Storage analyzer"
        "Large" -> "Large files"
        "Duplicates" -> "Duplicates"
        "Bin" -> "Recycle bin"
        else -> "Hidden files"
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
        StorageAccessGate(header = { Header(title, "", back) }) {
            if (PhoneAccess.mediaOnly() && (screen == "Bin" || screen == "Hidden")) {
                Header(title, "", back)
                Spacer(Modifier.height(16.dp))
                Text(
                    "This is not available on Android 10, which hides files other than photos, videos and music from apps like this one.",
                    color = NyagroColors.Muted, fontSize = 14.sp, lineHeight = 21.sp,
                )
            } else when (screen) {
                "Analyzer" -> AnalyzerScreen(back) { screen = it }
                "Large" -> LargeScreen(back)
                "Duplicates" -> DuplicatesScreen(back)
                "Bin" -> BinScreen(back)
                else -> HiddenScreen(back)
            }
        }
    }
}

@Composable
private fun Header(title: String, sub: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundIconButton(IconKind.Back, "Back", onBack)
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
    }
    Spacer(Modifier.height(8.dp))
    Text(title, style = MaterialTheme.typography.headlineLarge, color = NyagroColors.Ink)
    if (sub.isNotEmpty()) Text(sub, color = NyagroColors.Muted, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
}

@Composable
private fun GateCard(title: String, body: String, button: String, onAllow: () -> Unit) {
    Column(Modifier.fillMaxWidth().raised(RoundedCornerShape(26.dp), 14.dp).padding(22.dp)) {
        NIcon(IconKind.Shield, NyagroColors.Sky600, Modifier.size(34.dp))
        Spacer(Modifier.height(12.dp))
        Text(title, color = NyagroColors.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
        Spacer(Modifier.height(6.dp))
        Text(body, color = NyagroColors.Muted, fontSize = 14.sp, lineHeight = 21.sp)
        Spacer(Modifier.height(16.dp))
        GradientButton(button, onClick = onAllow, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun Scanning(count: Int) {
    Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(color = NyagroColors.Sky600)
        Spacer(Modifier.height(14.dp))
        Text("Looking through your phone", color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text("$count files seen", color = NyagroColors.Muted, fontSize = 13.sp)
    }
}

@Composable
private fun RefreshButton(running: Boolean, onClick: () -> Unit) {
    if (!running) RoundIconButton(IconKind.Replay, "Scan again", onClick)
}

@Composable
private fun PhoneRow(f: PhoneFile, sub: String, trailing: @Composable () -> Unit) {
    val style = typeStyle(mimeFor(f.kind))
    Row(
        Modifier.fillMaxWidth().height(68.dp).raised(RoundedCornerShape(20.dp), 8.dp).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (f.isDir) {
            IconChip(IconKind.Folder, NyagroColors.Sky600, Color(0xFFF3F9FF), size = 42.dp, iconSize = 20.dp, radius = 13.dp, bg2 = Color(0xFFCBE3FB))
        } else {
            IconChip(style.icon, style.fg, style.bg, size = 42.dp, iconSize = 20.dp, radius = 13.dp, bg2 = style.bg2)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(f.name, color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
            Text(sub, color = NyagroColors.Muted, fontSize = 12.sp, maxLines = 1)
        }
        trailing()
    }
}

@Composable
private fun TrashButton(onClick: () -> Unit) {
    Box(Modifier.size(40.dp).clip(RoundedCornerShape(20.dp)).clickable(onClickLabel = "Move to recycle bin") { onClick() }, contentAlignment = Alignment.Center) {
        NIcon(IconKind.Trash, NyagroColors.Danger, Modifier.size(20.dp))
    }
}

@Composable
private fun ConfirmTrash(title: String, text: String, onYes: () -> Unit, onNo: () -> Unit) {
    AlertDialog(
        onDismissRequest = onNo,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onYes) { Text("Move to bin", color = NyagroColors.Danger) } },
        dismissButton = { TextButton(onClick = onNo) { Text("Cancel") } },
    )
}

private fun when30(): String = "It stays in the Recycle bin for ${RecycleBin.KEEP_DAYS} days, then it is removed for good."

// ------------------------------------------------------------------ Storage analyzer

@Composable
private fun AnalyzerScreen(onBack: () -> Unit, open: (String) -> Unit) {
    val st = rememberScan()
    val scope = rememberCoroutineScope()
    val stat = remember(st.scanId) { StatFs(PhoneAccess.root.path) }
    val total = stat.blockCountLong * stat.blockSizeLong
    val free = stat.availableBlocksLong * stat.blockSizeLong
    val used = (total - free).coerceAtLeast(0L)
    val pct = if (total > 0) (used * 100 / total).toInt() else 0
    val r = st.result
    Header("Storage analyzer", "What is using your phone's space", onBack) { RefreshButton(st.running) { scope.launch { st.load() } } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(16.dp))
        Column(Modifier.fillMaxWidth().raised(RoundedCornerShape(26.dp), 14.dp).padding(18.dp)) {
            Text(
                "${ByteFormat.size(used)} of ${ByteFormat.size(total)} used",
                color = NyagroColors.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, letterSpacing = (-0.5).sp,
            )
            Spacer(Modifier.height(12.dp))
            Bar(pct / 100f, if (pct >= 90) listOf(Color(0xFFF27A72), Color(0xFFD6453D)) else listOf(Color(0xFF5AA3DE), NyagroColors.Sky600))
            Spacer(Modifier.height(8.dp))
            Text(
                "${ByteFormat.size(free)} free" + if (pct >= 90) " · almost full" else "",
                color = if (pct >= 90) NyagroColors.Danger else NyagroColors.Muted, fontWeight = FontWeight.Bold, fontSize = 13.sp,
            )
        }
        Spacer(Modifier.height(18.dp))
        Label("By type")
        if (r == null) {
            Scanning(st.count)
        } else {
            val sums = PhoneKind.entries.associateWith { k -> r.files.filter { it.kind == k }.sumOf { it.size } }
            val hiddenSize = r.hidden.sumOf { it.size }
            Column(Modifier.fillMaxWidth().raised(RoundedCornerShape(22.dp), 12.dp).padding(horizontal = 16.dp, vertical = 6.dp)) {
                TypeRow("Images", sums[PhoneKind.Images] ?: 0L, total, Color(0xFF2A6AA3))
                TypeRow("Videos", sums[PhoneKind.Videos] ?: 0L, total, Color(0xFF5AA3DE))
                TypeRow("Audio", sums[PhoneKind.Audio] ?: 0L, total, Color(0xFFF08A3E))
                if (!PhoneAccess.mediaOnly()) {
                    TypeRow("Docs", sums[PhoneKind.Docs] ?: 0L, total, Color(0xFF5C98CC))
                    TypeRow("Apps (APK files)", sums[PhoneKind.Apps] ?: 0L, total, Color(0xFF8E7CE8))
                    TypeRow("Archives", sums[PhoneKind.Archives] ?: 0L, total, Color(0xFFE0A82E))
                    TypeRow("Other", sums[PhoneKind.Other] ?: 0L, total, Color(0xFF5F748A))
                    TypeRow("Hidden", hiddenSize, total, Color(0xFF5F748A))
                }
            }
            Text(
                if (PhoneAccess.mediaOnly()) "On Android 10 only photos, videos and music can be counted. Everything else is out of reach for apps like this one."
                else "Installed apps and their private data are not counted, so the types add up to less than the space used.",
                color = NyagroColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp, top = 8.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Label("Clean up")
        Column(Modifier.fillMaxWidth().raised(RoundedCornerShape(22.dp), 12.dp).clip(RoundedCornerShape(22.dp))) {
            NavRow(IconKind.File, "Large files", "Files over 50 MB, biggest first") { open("Large") }
            NavRow(IconKind.Compress, "Duplicates", "Identical copies taking extra space") { open("Duplicates") }
            if (!PhoneAccess.mediaOnly()) {
                NavRow(IconKind.Trash, "Recycle bin", "Restore or permanently delete") { open("Bin") }
                NavRow(IconKind.Lock, "Hidden files", "Files and folders starting with a dot") { open("Hidden") }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun Label(text: String) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, color = NyagroColors.Muted, modifier = Modifier.padding(start = 2.dp, bottom = 8.dp))
}

@Composable
private fun Bar(fraction: Float, colors: List<Color>) {
    Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFFD5E5F5)).padding(1.dp)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0.01f, 1f)).height(8.dp).clip(RoundedCornerShape(4.dp)).background(Brush.verticalGradient(colors)))
    }
}

@Composable
private fun TypeRow(name: String, size: Long, total: Long, color: Color) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name, color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Text(ByteFormat.size(size), color = NyagroColors.Muted, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Spacer(Modifier.height(6.dp))
        Bar(if (total > 0) size.toFloat() / total else 0f, listOf(color, color))
    }
}

@Composable
private fun NavRow(icon: IconKind, title: String, sub: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(64.dp).clickable { onClick() }.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(38.dp).clip(RoundedCornerShape(19.dp)).background(Brush.verticalGradient(listOf(Color(0xFFF3F9FF), Color(0xFFC9E2FB)))),
            contentAlignment = Alignment.Center,
        ) { NIcon(icon, NyagroColors.Sky600, Modifier.size(20.dp)) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(sub, color = NyagroColors.Muted, fontSize = 12.sp)
        }
        NIcon(IconKind.Chevron, Color(0xFF9AA9BA), Modifier.size(18.dp))
    }
}

// ------------------------------------------------------------------ Large files

@Composable
private fun LargeScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val st = rememberScan()
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf<PhoneFile?>(null) }
    var failed by remember { mutableStateOf(false) }
    val r = st.result
    val big = remember(r) { r?.files.orEmpty().filter { it.size >= BIG }.sortedByDescending { it.size } }
    Header("Large files", if (r == null) "" else "${big.size} items · ${ByteFormat.size(big.sumOf { it.size })}", onBack) {
        RefreshButton(st.running) { scope.launch { st.load() } }
    }
    Spacer(Modifier.height(14.dp))
    if (failed) Text("Could not move that file.", color = NyagroColors.Danger, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp))
    when {
        r == null -> Scanning(st.count)
        big.isEmpty() -> Text("No files over 50 MB.", color = NyagroColors.Muted, fontSize = 14.sp)
        else -> LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(big, key = { it.path }) { f ->
                PhoneRow(f, "${ByteFormat.size(f.size)} · ${place(f)}") { if (!PhoneAccess.mediaOnly()) TrashButton { confirm = f } }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
    confirm?.let { f ->
        ConfirmTrash("Move to Recycle bin?", "${f.name}\n\n${when30()}", onYes = {
            confirm = null
            scope.launch {
                val ok = withContext(Dispatchers.IO) { RecycleBin.trash(context, f.path) }
                failed = !ok
                if (ok) st.remove(setOf(f.path))
            }
        }, onNo = { confirm = null })
    }
}

// ------------------------------------------------------------------ Duplicates

@Composable
private fun DuplicatesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val st = rememberScan()
    val scope = rememberCoroutineScope()
    var groups by remember { mutableStateOf<List<List<PhoneFile>>?>(null) }
    var progress by remember { mutableStateOf(0 to 0) }
    var confirmOne by remember { mutableStateOf<PhoneFile?>(null) }
    var confirmKeep by remember { mutableStateOf<List<PhoneFile>?>(null) }
    var failed by remember { mutableStateOf(false) }
    val r = st.result
    LaunchedEffect(st.scanId, r != null) {
        val files = st.result?.files
        if (files != null) {
            groups = null
            progress = 0 to 0
            groups = PhoneScanner.findDuplicates(context, files) { d, t -> progress = d to t }
        }
    }
    fun dropFromGroups(paths: Set<String>) {
        groups = groups?.map { g -> g.filter { it.path !in paths } }?.filter { it.size > 1 }
        st.remove(paths)
    }
    val g = groups
    val reclaim = g?.sumOf { (it.size - 1) * it[0].size } ?: 0L
    Header("Duplicates", if (g == null) "" else "${g.size} sets · ${ByteFormat.size(reclaim)} reclaimable", onBack) {
        RefreshButton(st.running || g == null) { scope.launch { st.load() } }
    }
    Spacer(Modifier.height(14.dp))
    if (failed) Text("Could not move one of those files.", color = NyagroColors.Danger, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp))
    when {
        r == null -> Scanning(st.count)
        g == null -> Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = NyagroColors.Sky600)
            Spacer(Modifier.height(14.dp))
            Text("Comparing files", color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            if (progress.second > 0) Text("${progress.first} of ${progress.second}", color = NyagroColors.Muted, fontSize = 13.sp)
        }
        g.isEmpty() -> Text("No identical copies found.", color = NyagroColors.Muted, fontSize = 14.sp)
        else -> LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(g, key = { it.first().path }) { set ->
                Column(Modifier.fillMaxWidth().raised(RoundedCornerShape(22.dp), 10.dp).padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${set.size} copies · ${ByteFormat.size(set[0].size)} each", color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        if (!PhoneAccess.mediaOnly()) Text(
                            "Keep one", color = NyagroColors.Sky600, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(NyagroColors.Sky100).clickable { confirmKeep = set }.padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                    set.forEachIndexed { i, f ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(f.name, color = NyagroColors.Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1)
                                Text((if (i == 0) "Oldest · " else "") + place(f), color = NyagroColors.Muted, fontSize = 12.sp, maxLines = 1)
                            }
                            if (!PhoneAccess.mediaOnly()) TrashButton { confirmOne = f }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
    confirmOne?.let { f ->
        ConfirmTrash("Move to Recycle bin?", "${f.name}\n\n${when30()}", onYes = {
            confirmOne = null
            scope.launch {
                val ok = withContext(Dispatchers.IO) { RecycleBin.trash(context, f.path) }
                failed = !ok
                if (ok) dropFromGroups(setOf(f.path))
            }
        }, onNo = { confirmOne = null })
    }
    confirmKeep?.let { set ->
        ConfirmTrash(
            "Keep one copy?",
            "Keeps the oldest copy (${set[0].name}) and moves the other ${set.size - 1} to the Recycle bin. ${when30()}",
            onYes = {
                confirmKeep = null
                scope.launch {
                    val moved = withContext(Dispatchers.IO) { set.drop(1).filter { RecycleBin.trash(context, it.path) }.map { it.path }.toSet() }
                    failed = moved.size != set.size - 1
                    dropFromGroups(moved)
                }
            },
            onNo = { confirmKeep = null },
        )
    }
}

// ------------------------------------------------------------------ Recycle bin

@Composable
private fun BinScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<BinItem>?>(null) }
    var confirmEmpty by remember { mutableStateOf(false) }
    var confirmForever by remember { mutableStateOf<BinItem?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { items = withContext(Dispatchers.IO) { RecycleBin.list(context) } }
    val list = items
    Header(
        "Recycle bin",
        "Deleted files are kept for ${RecycleBin.KEEP_DAYS} days", onBack,
    ) { if (!list.isNullOrEmpty()) RoundIconButton(IconKind.Trash, "Empty the bin", { confirmEmpty = true }, tint = NyagroColors.Danger) }
    Spacer(Modifier.height(14.dp))
    if (failed) Text("Could not restore that file.", color = NyagroColors.Danger, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp))
    when {
        list == null -> Box(Modifier.fillMaxWidth().padding(top = 48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = NyagroColors.Sky600) }
        list.isEmpty() -> Text("The bin is empty.", color = NyagroColors.Muted, fontSize = 14.sp)
        else -> LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list, key = { it.id }) { b ->
                val f = PhoneFile(b.originalPath, b.size, b.deletedAt, app.nyagro.device.kindOf(b.name), b.isDir)
                PhoneRow(f, "${ByteFormat.size(b.size)} · ${RecycleBin.daysLeft(b)} days left") {
                    Text(
                        "Restore", color = NyagroColors.Sky600, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(NyagroColors.Sky100).clickable {
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) { RecycleBin.restore(b) }
                                failed = !ok
                                if (ok) { invalidatePhoneScan(); items = items?.filter { it.id != b.id } }
                            }
                        }.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    TrashButton { confirmForever = b }
                }
            }
            item {
                Text(
                    "Files in the bin still use space. They are removed for good after ${RecycleBin.KEEP_DAYS} days, or when you empty the bin.",
                    color = NyagroColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 16.dp),
                )
            }
        }
    }
    if (confirmEmpty) {
        AlertDialog(
            onDismissRequest = { confirmEmpty = false },
            title = { Text("Empty the bin?") },
            text = { Text("Everything in the bin is deleted for good. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmEmpty = false
                    scope.launch {
                        withContext(Dispatchers.IO) { RecycleBin.emptyAll(context) }
                        items = emptyList()
                    }
                }) { Text("Delete for good", color = NyagroColors.Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmEmpty = false }) { Text("Cancel") } },
        )
    }
    confirmForever?.let { b ->
        AlertDialog(
            onDismissRequest = { confirmForever = null },
            title = { Text("Delete for good?") },
            text = { Text("${b.name}\n\nThis cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmForever = null
                    scope.launch {
                        withContext(Dispatchers.IO) { RecycleBin.deleteForever(b) }
                        items = items?.filter { it.id != b.id }
                    }
                }) { Text("Delete for good", color = NyagroColors.Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmForever = null }) { Text("Cancel") } },
        )
    }
}

// ------------------------------------------------------------------ Hidden files

@Composable
private fun HiddenScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val st = rememberScan()
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf<PhoneFile?>(null) }
    var failed by remember { mutableStateOf(false) }
    val r = st.result
    val hidden = remember(r) { r?.hidden.orEmpty().sortedByDescending { it.size } }
    Header("Hidden files", "Files and folders starting with a dot", onBack) { RefreshButton(st.running) { scope.launch { st.load() } } }
    Spacer(Modifier.height(14.dp))
    if (failed) Text("Could not move that item.", color = NyagroColors.Danger, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp))
    when {
        r == null -> Scanning(st.count)
        hidden.isEmpty() -> Text("No hidden files found.", color = NyagroColors.Muted, fontSize = 14.sp)
        else -> LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(hidden, key = { it.path }) { f ->
                PhoneRow(f, "${ByteFormat.size(f.size)} · ${place(f)}") { TrashButton { confirm = f } }
            }
            item {
                Text(
                    "Apps keep caches and settings in hidden folders. Deleting them can make an app start over, so only remove what you recognise.",
                    color = NyagroColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 16.dp),
                )
            }
        }
    }
    confirm?.let { f ->
        ConfirmTrash("Move to Recycle bin?", "${f.name}\n\n${when30()}", onYes = {
            confirm = null
            scope.launch {
                val ok = withContext(Dispatchers.IO) { RecycleBin.trash(context, f.path) }
                failed = !ok
                if (ok) st.remove(setOf(f.path))
            }
        }, onNo = { confirm = null })
    }
}

// ------------------------------------------------------------------ Home: "On this device"

private fun count(n: Int): String = if (n >= 10_000) "${n / 1000}k" else if (n >= 1000) "%.1fk".format(n / 1000.0) else "$n"

/**
 * The "On this device" part of Home: how many images, videos and so on are on the phone, and how full the phone is.
 * The file counts appear once access is allowed and the phone has been looked through (done in the background, once a while).
 */
@Composable
fun PhoneStorageSection(onOpen: () -> Unit) {
    val context = LocalContext.current
    val st = remember { ScanState(context.applicationContext) }
    val granted = remember { PhoneAccess.granted(context) }
    LaunchedEffect(granted) {
        if (granted && (st.result == null || System.currentTimeMillis() - ScanCache.at > 600_000L)) {
            try {
                st.load()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                // The tools screens show the problem; Home just stays without counts.
            }
        }
    }
    val stat = remember(st.scanId) { StatFs(PhoneAccess.root.path) }
    val total = stat.blockCountLong * stat.blockSizeLong
    val free = stat.availableBlocksLong * stat.blockSizeLong
    val used = (total - free).coerceAtLeast(0L)
    val pct = if (total > 0) (used * 100 / total).toInt() else 0
    val r = st.result
    Label("Phone storage")
    if (r != null) {
        val kinds = if (PhoneAccess.mediaOnly()) listOf(PhoneKind.Images, PhoneKind.Videos, PhoneKind.Audio)
        else listOf(PhoneKind.Images, PhoneKind.Videos, PhoneKind.Audio, PhoneKind.Docs, PhoneKind.Apps, PhoneKind.Archives)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            kinds.forEach { k ->
                val n = r.files.count { it.kind == k }
                Row(
                    Modifier.height(40.dp).raised(RoundedCornerShape(20.dp), 8.dp).clip(RoundedCornerShape(20.dp)).clickable { onOpen() }.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(k.name, color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(Modifier.width(6.dp))
                    Text(count(n), color = NyagroColors.Sky600, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    } else if (granted) {
        Text("Looking through your phone…", color = NyagroColors.Muted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 10.dp))
    }
    Column(Modifier.fillMaxWidth().raised(RoundedCornerShape(22.dp), 12.dp).clip(RoundedCornerShape(22.dp)).clickable { onOpen() }.padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${ByteFormat.size(used)} used", color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Text("of ${ByteFormat.size(total)}", color = NyagroColors.Muted, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        }
        Spacer(Modifier.height(12.dp))
        Bar(pct / 100f, if (pct >= 97) listOf(Color(0xFFF27A72), Color(0xFFD6453D)) else listOf(Color(0xFF6FA6D8), Color(0xFF6FA6D8)))
        Spacer(Modifier.height(8.dp))
        Text(
            if (granted) "${ByteFormat.size(free)} free on this phone" else "Tap to see what fills it. This asks for access to your files.",
            color = NyagroColors.Muted, fontSize = 12.sp,
        )
    }
}
