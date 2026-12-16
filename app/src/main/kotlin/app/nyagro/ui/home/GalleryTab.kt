package app.nyagro.ui.home

import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.transfer.FileItem
import app.nyagro.ui.components.IconKind
import app.nyagro.ui.components.NIcon
import app.nyagro.ui.components.ScreenTitle
import app.nyagro.ui.theme.NyagroColors
import java.text.DateFormat
import java.util.Date

private enum class Seg(val label: String) { All("All"), Photos("Photos"), Videos("Videos") }

/** Photos and videos, grouped by day, as a grid of previews. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GalleryTab(
    files: List<FileItem>,
    loadThumb: suspend (String) -> Bitmap?,
    onOpenImage: (String) -> Unit,
    onPlay: (String) -> Unit,
    onDelete: (String) -> Unit,
    onDownload: (List<String>) -> Unit,
    onLock: (List<String>) -> Unit,
) {
    var seg by remember { mutableStateOf(Seg.All) }
    var picked by remember { mutableStateOf<Set<String>>(emptySet()) }
    var confirm by remember { mutableStateOf(false) }
    val selecting = picked.isNotEmpty()

    val photoCount = remember(files) { files.count { it.mime.startsWith("image/") } }
    val videoCount = remember(files) { files.count { it.mime.startsWith("video/") } }
    val media = remember(files, seg) {
        files
            .filter {
                when (seg) {
                    Seg.All -> it.mime.startsWith("image/") || it.mime.startsWith("video/")
                    Seg.Photos -> it.mime.startsWith("image/")
                    Seg.Videos -> it.mime.startsWith("video/")
                }
            }
            .sortedByDescending { it.createdAtMillis }
    }
    val fmt = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
    val today = remember { fmt.format(Date()) }
    val groups = remember(media) { media.groupBy { fmt.format(Date(it.createdAtMillis)) } }

    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = if (selecting) 96.dp else 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                androidx.compose.foundation.layout.Column {
                    ScreenTitle("Gallery")
                    Spacer(Modifier.height(12.dp))
                    Row(
                        Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(21.dp)).background(Color(0xFFE8F2FC)).padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Seg.entries.forEach { s ->
                            Box(
                                Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(if (s == seg) Color.White else Color.Transparent)
                                    .clickable { seg = s },
                                contentAlignment = Alignment.Center,
                            ) {
                                val n = when (s) { Seg.All -> photoCount + videoCount; Seg.Photos -> photoCount; Seg.Videos -> videoCount }
                                Text("${s.label} $n", color = if (s == seg) NyagroColors.Sky600 else NyagroColors.Muted, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                    }
                    if (media.isEmpty()) {
                        Spacer(Modifier.height(16.dp))
                        Text("Photos and videos you upload will show up here.", color = NyagroColors.Muted, fontSize = 14.sp)
                    }
                }
            }
            groups.forEach { (day, dayItems) ->
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (day == today) "Today" else day, color = NyagroColors.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        NIcon(IconKind.Lock, NyagroColors.Muted, Modifier.size(13.dp))
                        Text("  Decrypted on this phone", color = NyagroColors.Muted, fontSize = 12.sp)
                    }
                }
                items(dayItems.size, key = { dayItems[it].id }) { i ->
                    val f = dayItems[i]
                    val video = f.mime.startsWith("video/")
                    val on = f.id in picked
                    Box(
                        Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(NyagroColors.Sky100)
                            .combinedClickable(
                                onClick = {
                                    if (selecting) picked = if (on) picked - f.id else picked + f.id
                                    else if (video) onPlay(f.id) else onOpenImage(f.id)
                                },
                                onLongClick = { if (!on) picked = picked + f.id },
                            ),
                    ) {
                        ThumbImage(f.id, f.hasThumb, if (video) "VIDEO" else "IMG", loadThumb, Modifier.fillMaxSize())
                        if (video) {
                            Box(
                                Modifier.align(Alignment.BottomEnd).padding(6.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xA00B2540)).padding(horizontal = 6.dp, vertical = 2.dp),
                            ) { Text("VIDEO", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                        }
                        if (selecting) {
                            Box(
                                Modifier
                                    .padding(7.dp)
                                    .size(22.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(if (on) NyagroColors.Sky600 else Color(0x380B2540))
                                    .border(2.dp, Color.White, RoundedCornerShape(11.dp)),
                                contentAlignment = Alignment.Center,
                            ) { if (on) NIcon(IconKind.Check, Color.White, Modifier.size(13.dp)) }
                        }
                    }
                }
            }
        }
        if (selecting) {
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 20.dp, vertical = 14.dp)
                    .fillMaxWidth()
                    .height(58.dp)
                    .clip(RoundedCornerShape(29.dp))
                    .background(Color.White)
                    .border(1.dp, NyagroColors.Line, RoundedCornerShape(29.dp))
                    .padding(start = 20.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${picked.size} selected", color = NyagroColors.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Row(
                    Modifier
                        .height(42.dp)
                        .clip(RoundedCornerShape(21.dp))
                        .background(Brush.verticalGradient(listOf(NyagroColors.ButtonTop, NyagroColors.ButtonBottom)))
                        .clickable { onDownload(picked.toList()); picked = emptySet() }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NIcon(IconKind.Download, Color.White, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Download", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.size(42.dp).clip(RoundedCornerShape(21.dp)).background(NyagroColors.Sky100)
                        .clickable { onLock(picked.toList()); picked = emptySet() },
                    contentAlignment = Alignment.Center,
                ) { NIcon(IconKind.Lock, NyagroColors.Sky600, Modifier.size(20.dp)) }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.size(42.dp).clip(RoundedCornerShape(21.dp)).background(Color(0xFFFDECEA))
                        .clickable { confirm = true },
                    contentAlignment = Alignment.Center,
                ) { NIcon(IconKind.Trash, NyagroColors.Danger, Modifier.size(20.dp)) }
            }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Move ${picked.size} item${if (picked.size == 1) "" else "s"} to Trash?") },
            text = { Text("They stay in the Trash for 30 days and can be restored from Cloud > More > Trash.") },
            confirmButton = {
                TextButton(onClick = {
                    picked.forEach { onDelete(it) }
                    picked = emptySet()
                    confirm = false
                }) { Text("Move to Trash", color = NyagroColors.Danger) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}
