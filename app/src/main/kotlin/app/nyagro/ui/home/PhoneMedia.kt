package app.nyagro.ui.home

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.nyagro.device.PhoneAccess
import app.nyagro.device.PhoneFile
import app.nyagro.device.PhoneKind
import app.nyagro.storage.ByteFormat
import app.nyagro.ui.components.IconKind
import app.nyagro.ui.components.NIcon
import app.nyagro.ui.theme.NyagroColors
import app.nyagro.ui.theme.raised
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** A small two or three way switch, used above the Cloud and phone lists. */
@Composable
fun SourceToggle(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(21.dp)).background(Color(0xFFE8F2FC)).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        labels.forEachIndexed { i, label ->
            Box(
                Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(18.dp))
                    .background(if (i == selected) Color.White else Color.Transparent).clickable { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = if (i == selected) NyagroColors.Sky600 else NyagroColors.Muted, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
            }
        }
    }
}

private fun mediaUri(f: PhoneFile): Uri = f.uri?.let { Uri.parse(it) } ?: Uri.fromFile(File(f.path))
private fun playSource(f: PhoneFile): String = f.uri ?: f.path

// ---------------------------------------------------------------------------------------------
// Photos and videos on this phone
// ---------------------------------------------------------------------------------------------

/** Photos and videos on this phone, from the internal storage and an SD card. Pick some to upload them. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PhoneGallery(storageReady: Boolean, onPick: (Uri, String) -> Unit) {
    PhoneFilesGate(header = {
        Text("Photos and videos on this phone", color = NyagroColors.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 20.dp))
    }) { result ->
        val context = LocalContext.current
        val all = remember(result) { result.files.filter { it.kind == PhoneKind.Images || it.kind == PhoneKind.Videos }.sortedByDescending { it.modified } }
        val internal = PhoneAccess.root.path
        fun isSd(f: PhoneFile) = f.uri == null && f.path.startsWith("/storage/") && !f.path.startsWith("$internal/")
        val hasSd = remember(all) { all.any { isSd(it) } }
        var seg by remember { mutableIntStateOf(0) }
        var vol by remember { mutableIntStateOf(0) }
        var picked by remember { mutableStateOf<Set<String>>(emptySet()) }
        var viewer by remember { mutableStateOf<Int?>(null) }
        var added by remember { mutableStateOf(false) }
        val byVolume = remember(all, vol) { when (vol) { 1 -> all.filter { !isSd(it) }; 2 -> all.filter { isSd(it) }; else -> all } }
        val photos = byVolume.count { it.kind == PhoneKind.Images }
        val videos = byVolume.count { it.kind == PhoneKind.Videos }
        val shown = remember(byVolume, seg) {
            when (seg) { 1 -> byVolume.filter { it.kind == PhoneKind.Images }; 2 -> byVolume.filter { it.kind == PhoneKind.Videos }; else -> byVolume }
        }
        Box(Modifier.fillMaxSize()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = if (picked.isNotEmpty()) 96.dp else 24.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        Text(
                            "${count(photos, "photo")} · ${count(videos, "video")}",
                            color = NyagroColors.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(10.dp))
                        SourceToggle(listOf("All ${photos + videos}", "Photos $photos", "Videos $videos"), seg, { seg = it })
                        if (hasSd) {
                            Spacer(Modifier.height(8.dp))
                            SourceToggle(listOf("Everywhere", "Internal storage", "SD card"), vol, { vol = it })
                        }
                        if (shown.isEmpty()) {
                            Spacer(Modifier.height(16.dp))
                            Text("No photos or videos found here.", color = NyagroColors.Muted, fontSize = 14.sp)
                        }
                    }
                }
                gridItems(shown, key = { it.path }) { f ->
                    val on = f.path in picked
                    Box(
                        Modifier.aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(Color(0xFFDCE9F6))
                            .combinedClickable(
                                onClick = {
                                    if (picked.isNotEmpty()) picked = if (on) picked - f.path else picked + f.path
                                    else viewer = shown.indexOf(f)
                                },
                                onLongClick = { picked = if (on) picked - f.path else picked + f.path },
                            ),
                    ) {
                        val bmp by produceState<Bitmap?>(null, f.path) { value = DeviceThumbs.load(context, f.path, 220, f.uri) }
                        bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                        if (f.kind == PhoneKind.Videos) {
                            Box(
                                Modifier.align(Alignment.BottomStart).padding(6.dp).size(24.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x99000000)),
                                contentAlignment = Alignment.Center,
                            ) { NIcon(IconKind.PlayTri, Color.White, Modifier.size(12.dp)) }
                        }
                        if (on) {
                            Box(Modifier.fillMaxSize().background(Color(0x663CA0F0)))
                            Box(
                                Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp).clip(RoundedCornerShape(11.dp)).background(NyagroColors.Sky600),
                                contentAlignment = Alignment.Center,
                            ) { Text("✓", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp) }
                        }
                    }
                }
            }
            if (picked.isNotEmpty()) {
                Row(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp)
                        .raised(RoundedCornerShape(26.dp), 14.dp).clip(RoundedCornerShape(26.dp)).background(Color.White).padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${picked.size} selected", color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Text(
                        "Clear", color = NyagroColors.Muted, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                        modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable { picked = emptySet() }.padding(10.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (storageReady) "Upload" else "Storage not ready", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                        modifier = Modifier.clip(RoundedCornerShape(18.dp)).background(if (storageReady) NyagroColors.Sky600 else NyagroColors.Muted)
                            .clickable(enabled = storageReady) {
                                shown.filter { it.path in picked }.forEach { onPick(mediaUri(it), "") }
                                picked = emptySet()
                                added = true
                            }
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                    )
                }
            }
        }
        if (added) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { added = false },
                title = { Text("Upload started") },
                text = { Text("Your files are being encrypted and uploaded. Follow them in Transfers.") },
                confirmButton = { androidx.compose.material3.TextButton(onClick = { added = false }) { Text("OK", color = NyagroColors.Sky600) } },
            )
        }
        viewer?.let { start -> PhoneMediaViewer(shown, start) { viewer = null } }
    }
}

private fun count(n: Int, word: String) = if (n == 1) "1 $word" else "$n ${word}s"

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhoneMediaViewer(items: List<PhoneFile>, start: Int, onClose: () -> Unit) {
    var playing by remember { mutableStateOf<PhoneFile?>(null) }
    val pager = rememberPagerState(initialPage = start.coerceIn(0, (items.size - 1).coerceAtLeast(0))) { items.size }
    Dialog(
        onDismissRequest = { if (playing != null) playing = null else onClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            val vid = playing
            if (vid != null) {
                val live = rememberLive(playSource(vid)) { playing = null }
                VideoFull(vid.name, live) { playing = null }
            } else {
                HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                    val f = items[page]
                    val context = LocalContext.current
                    val bmp by produceState<Bitmap?>(null, f.path) { value = decodeLarge(context, f) }
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                        if (f.kind == PhoneKind.Videos) {
                            Box(
                                Modifier.size(72.dp).clip(RoundedCornerShape(36.dp)).background(Color(0x99000000)).clickable { playing = f },
                                contentAlignment = Alignment.Center,
                            ) { NIcon(IconKind.PlayTri, Color.White, Modifier.size(32.dp)) }
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassRound(IconKind.Back, "Back", 44.dp, onClose)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        val cur = items.getOrNull(pager.currentPage)
                        Text(cur?.name ?: "", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${pager.currentPage + 1} of ${items.size}" + (cur?.let { " · " + ByteFormat.size(it.size) } ?: ""), color = Color(0xCCFFFFFF), fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

private suspend fun decodeLarge(context: Context, f: PhoneFile): Bitmap? = withContext(Dispatchers.IO) {
    try {
        fun open() = if (f.uri != null) context.contentResolver.openInputStream(Uri.parse(f.uri)) else File(f.path).inputStream()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0) return@withContext DeviceThumbs.load(context, f.path, 1024, f.uri)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 1600 || bounds.outHeight / (sample * 2) >= 1600) sample *= 2
        if (f.kind == PhoneKind.Videos) return@withContext DeviceThumbs.load(context, f.path, 1024, f.uri)
        open()?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
    } catch (_: Throwable) {
        null
    }
}

// ---------------------------------------------------------------------------------------------
// Music on this phone
// ---------------------------------------------------------------------------------------------

data class Song(
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val path: String,
    val uri: String,
    val size: Long,
) {
    val folder: String get() = path.substringBeforeLast('/', "").substringAfterLast('/').ifEmpty { "Music" }
    val source: String get() = if (path.startsWith("/") && File(path).isFile) path else uri
}

/** Reads the song list from the phone's media library: title, artist, album and length are already there. */
object PhoneAudio {
    suspend fun load(context: Context): List<Song> = withContext(Dispatchers.IO) {
        val out = ArrayList<Song>()
        val cols = arrayOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.SIZE,
        )
        try {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cols,
                "${MediaStore.Audio.Media.IS_MUSIC} != 0", null, MediaStore.Audio.Media.TITLE + " COLLATE NOCASE",
            )?.use { c ->
                val iId = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val iTitle = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val iArtist = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val iAlbum = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val iDur = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val iData = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                val iSize = c.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                while (c.moveToNext()) {
                    val uri = android.content.ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, c.getLong(iId)).toString()
                    fun clean(s: String?, fallback: String) = s?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: fallback
                    out += Song(
                        clean(c.getString(iTitle), "Unknown title"), clean(c.getString(iArtist), "Unknown artist"),
                        clean(c.getString(iAlbum), "Unknown album"), c.getLong(iDur), c.getString(iData) ?: "", uri, c.getLong(iSize),
                    )
                }
            }
        } catch (_: Exception) {
            // No access to the library: the list stays empty and the screen says so.
        }
        out
    }
}

/** Songs on this phone as Songs, Albums, Artists and Folders. */
@Composable
fun PhoneMusic() {
    StorageAccessGate(header = { Text("Music on this phone", color = NyagroColors.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp) }) {
        val context = LocalContext.current
        val songs by produceState<List<Song>?>(null) { value = PhoneAudio.load(context) }
        var tab by remember { mutableIntStateOf(0) }
        var group by remember { mutableStateOf<String?>(null) }
        var now by remember { mutableStateOf<Pair<List<Song>, Int>?>(null) }
        val list = songs
        if (list == null) {
            Text("Looking for music…", color = NyagroColors.Muted, fontSize = 14.sp)
            return@StorageAccessGate
        }
        if (list.isEmpty()) {
            Text("No music found on this phone.", color = NyagroColors.Muted, fontSize = 14.sp)
            return@StorageAccessGate
        }
        Column(Modifier.fillMaxSize()) {
            SourceToggle(listOf("Songs", "Albums", "Artists", "Folders"), tab, { tab = it; group = null })
            Spacer(Modifier.height(10.dp))
            val keyOf: (Song) -> String = when (tab) {
                1 -> ({ s: Song -> s.album })
                2 -> ({ s: Song -> s.artist })
                else -> ({ s: Song -> s.folder })
            }
            val open = group
            if (tab == 0 || open != null) {
                val shown = if (tab == 0) list else list.filter { keyOf(it) == open }
                if (open != null) {
                    Text(
                        "‹ $open", color = NyagroColors.Sky600, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { group = null }.padding(vertical = 6.dp, horizontal = 4.dp),
                    )
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(shown.size) { i -> SongRow(shown[i]) { now = shown to i } }
                }
            } else {
                val groups = list.groupBy(keyOf).toSortedMap(compareBy { it.lowercase() })
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(groups.keys.toList()) { k ->
                        val g = groups.getValue(k)
                        Row(
                            Modifier.fillMaxWidth().raised(RoundedCornerShape(20.dp), 8.dp).clip(RoundedCornerShape(20.dp)).clickable { group = k }.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(NyagroColors.Sky100), contentAlignment = Alignment.Center) {
                                NIcon(if (tab == 3) IconKind.Folder else IconKind.Music, NyagroColors.Sky600, Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(k, color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    count(g.size, "song") + if (tab == 1) " · " + g.first().artist else "",
                                    color = NyagroColors.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
        now?.let { (queue, at) -> PhoneAudioPlayer(queue, at) { now = null } }
    }
}

@Composable
private fun SongRow(s: Song, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().raised(RoundedCornerShape(20.dp), 8.dp).clip(RoundedCornerShape(20.dp)).clickable { onClick() }.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(NyagroColors.Sky100), contentAlignment = Alignment.Center) {
            NIcon(IconKind.Music, NyagroColors.Sky600, Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(s.title, color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${s.artist} · ${s.album}", color = NyagroColors.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (s.durationMs > 0) Text(clock(s.durationMs), color = NyagroColors.Muted, fontSize = 12.sp)
    }
}

@Composable
private fun PhoneAudioPlayer(queue: List<Song>, start: Int, onClose: () -> Unit) {
    var idx by remember { mutableIntStateOf(start) }
    val song = queue[idx]
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color(0xFFF3F9FF)).statusBarsPadding().padding(24.dp)) {
            val live = rememberLive(song.source) { if (idx < queue.size - 1) idx += 1 else onClose() }
            val frac = if (live.duration > 0) live.position.toFloat() / live.duration else 0f
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(180.dp).raised(RoundedCornerShape(40.dp), 18.dp).clip(RoundedCornerShape(40.dp)).background(NyagroColors.Sky100), contentAlignment = Alignment.Center) {
                    NIcon(IconKind.Music, NyagroColors.Sky600, Modifier.size(72.dp))
                }
                Spacer(Modifier.height(24.dp))
                Text(song.title, color = NyagroColors.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${song.artist} · ${song.album}", color = NyagroColors.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(20.dp))
                SeekBar(frac, dark = false) { if (live.duration > 0) live.player.seekTo((it * live.duration).toLong()) }
                Row(Modifier.fillMaxWidth()) {
                    Text(clock(live.position), color = NyagroColors.Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text(clock(live.duration), color = NyagroColors.Muted, fontSize = 12.sp)
                }
                Spacer(Modifier.height(16.dp))
                CenterControls(live, 72.dp, 52.dp, 22.dp)
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Text("Previous", color = if (idx > 0) NyagroColors.Sky600 else NyagroColors.Muted, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(enabled = idx > 0) { idx -= 1 }.padding(10.dp))
                    Text("Next", color = if (idx < queue.size - 1) NyagroColors.Sky600 else NyagroColors.Muted, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(enabled = idx < queue.size - 1) { idx += 1 }.padding(10.dp))
                }
            }
            Text(
                "Close", color = NyagroColors.Sky600, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                modifier = Modifier.align(Alignment.TopStart).clip(RoundedCornerShape(10.dp)).clickable { onClose() }.padding(10.dp),
            )
        }
    }
}
