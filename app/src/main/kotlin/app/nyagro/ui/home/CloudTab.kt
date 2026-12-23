package app.nyagro.ui.home

import android.net.Uri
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
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.nyagro.storage.ByteFormat
import app.nyagro.telegram.ChannelState
import app.nyagro.transfer.FileItem
import app.nyagro.transfer.NOTE_MIME
import app.nyagro.transfer.UploadItem
import app.nyagro.transfer.UploadStatus
import app.nyagro.ui.components.DropdownMenu
import app.nyagro.ui.components.IconKind
import app.nyagro.ui.components.NIcon
import app.nyagro.ui.components.NyagroLogoTile
import app.nyagro.ui.theme.GlassHeader
import app.nyagro.ui.theme.GlassList
import app.nyagro.ui.theme.IbButton
import app.nyagro.ui.theme.LrDivider
import app.nyagro.ui.theme.LrRow
import app.nyagro.ui.theme.Tone
import app.nyagro.ui.theme.ToneChip
import app.nyagro.ui.theme.raised
import app.nyagro.ui.theme.riseIn

/** Cloud tab of the design: the private channel, how much is stored, quick actions, running uploads and the library. */
@Composable
fun CloudTab(
    channel: ChannelState,
    files: List<FileItem>,
    uploads: List<UploadItem>,
    storageReady: Boolean,
    onPick: (Uri, String) -> Unit,
    onOpenTransfers: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenSync: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenGallery: () -> Unit,
    onOpenPeople: () -> Unit,
    onOpenMusic: () -> Unit,
    onOpenPhone: () -> Unit,
) {
    val visible = remember(files) { files.filter { it.mime != NOTE_MIME } }
    val total = remember(visible) { visible.sumOf { it.size } }
    val photos = remember(visible) { visible.filter { it.mime.startsWith("image/") }.sumOf { it.size } }
    val videos = remember(visible) { visible.filter { it.mime.startsWith("video/") }.sumOf { it.size } }
    val docs = total - photos - videos
    val mediaCount = remember(visible) { visible.count { it.mime.startsWith("image/") || it.mime.startsWith("video/") } }
    val tracks = remember(visible) { visible.count { it.mime.startsWith("audio/") } }
    val active = uploads.filter { it.status == UploadStatus.Queued || it.status == UploadStatus.Encrypting || it.status == UploadStatus.Uploading }
    var moreMenu by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) onPick(uri, "")
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 120.dp),
    ) {
        Box(Modifier.riseIn(0)) {
            GlassHeader("Cloud", "Your private Telegram drive") {
                Box {
                    IbButton(IconKind.More, "More") { moreMenu = true }
                    DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                        DropdownMenuItem(text = { Text("Folder sync") }, onClick = { moreMenu = false; onOpenSync() })
                        DropdownMenuItem(text = { Text("Transfers") }, onClick = { moreMenu = false; onOpenTransfers() })
                        DropdownMenuItem(text = { Text("Cloud trash") }, onClick = { moreMenu = false; onOpenTrash() })
                        DropdownMenuItem(text = { Text("Settings") }, onClick = { moreMenu = false; onOpenSettings() })
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        // channel card
        GlassList(Modifier.riseIn(140)) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NyagroLogoTile(40.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Nyagro channel", color = Color(0xFF16324F), fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 19.sp)
                        Text(
                            when (channel) {
                                ChannelState.Ready -> "Encrypted · connected"
                                ChannelState.Working -> "Checking your private channel"
                                ChannelState.Idle -> "Getting ready"
                                is ChannelState.Failed -> "Storage needs attention"
                            },
                            color = Color(0xFF5F748A), fontSize = 12.sp, lineHeight = 16.sp,
                        )
                    }
                    val (tagText, tagBg, tagFg) = when (channel) {
                        ChannelState.Ready -> Triple("Online", Color(0xFFD7EAE4), Color(0xFF2F6A5E))
                        is ChannelState.Failed -> Triple("Attention", Color(0xFFEDDDE1), Color(0xFF7F4655))
                        else -> Triple("Syncing", Color(0xFFEEE7D1), Color(0xFF6F5E22))
                    }
                    Text(
                        tagText, color = tagFg, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                        modifier = Modifier.clip(RoundedCornerShape(13.dp)).background(tagBg).padding(horizontal = 11.dp, vertical = 5.dp),
                    )
                }
                Spacer(Modifier.height(14.dp))
                val sizeText = ByteFormat.size(total)
                Text(
                    buildAnnotatedString {
                        append(sizeText.substringBefore(' '))
                        append(" ")
                        withStyle(SpanStyle(fontSize = 18.sp, color = Color(0xFF3F5A75), fontWeight = FontWeight.Bold, letterSpacing = 0.sp)) {
                            append(sizeText.substringAfter(' ', "B") + " stored")
                        }
                    },
                    color = Color(0xFF16324F), fontWeight = FontWeight.ExtraBold, fontSize = 38.sp, lineHeight = 42.sp, letterSpacing = (-1.3).sp,
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFFD5E5F5)).padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (total > 0) {
                        if (photos > 0) Box(Modifier.weight(photos.toFloat()).fillMaxSize().clip(RoundedCornerShape(3.dp)).background(Color(0xFF2A6AA3)))
                        if (videos > 0) Box(Modifier.weight(videos.toFloat()).fillMaxSize().clip(RoundedCornerShape(3.dp)).background(Color(0xFF6FA6D8)))
                        if (docs > 0) Box(Modifier.weight(docs.toFloat()).fillMaxSize().clip(RoundedCornerShape(3.dp)).background(Color(0xFFB3CFEA)))
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CloudAction("Upload", IconKind.Upload, Modifier.weight(1f), enabled = storageReady) { picker.launch(arrayOf("*/*")) }
                    CloudAction("Restore", IconKind.Trash, Modifier.weight(1f)) { onOpenTrash() }
                    CloudAction("Sync", IconKind.Transfer, Modifier.weight(1f)) { onOpenSync() }
                }
            }
        }

        // running uploads
        if (active.isNotEmpty()) {
            val totalB = active.sumOf { it.totalBytes }
            val doneB = active.sumOf { it.doneBytes }
            val pct = if (totalB > 0) (doneB * 100 / totalB).toInt().coerceIn(0, 100) else 0
            Spacer(Modifier.height(12.dp))
            GlassList(Modifier.riseIn(210)) {
                Column(Modifier.clickable { onOpenTransfers() }.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ToneChip(IconKind.Upload, Tone.Sky, size = 38.dp, radius = 12.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (active.size == 1) "Uploading 1 file" else "Uploading ${active.size} files",
                                color = Color(0xFF16324F), fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 19.sp,
                            )
                            Text(active.first().name, color = Color(0xFF5F748A), fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1)
                        }
                        Text("$pct%", color = Color(0xFF2A6AA3), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFFC8DBEC))) {
                        Box(
                            Modifier.fillMaxWidth(pct / 100f).height(8.dp).clip(RoundedCornerShape(4.dp))
                                .background(Brush.horizontalGradient(listOf(Color(0xFF8DBBE4), Color(0xFF2F6FAE)))),
                        )
                    }
                }
            }
        }

        // library
        Text(
            "LIBRARY", color = Color(0xFF5F748A), fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.8.sp,
            modifier = Modifier.padding(top = 16.dp, bottom = 10.dp, start = 4.dp),
        )
        GlassList(Modifier.riseIn(280)) {
            LrRow("Photos & videos", if (mediaCount == 1) "1 item" else "$mediaCount items", onClick = onOpenGallery, chip = { ToneChip(IconKind.Image, Tone.Peach) })
            LrDivider()
            LrRow("People", "Grouped by face", onClick = onOpenPeople, chip = { ToneChip(IconKind.Shield, Tone.Lilac) })
            LrDivider()
            LrRow("Music", if (tracks == 1) "1 track" else "$tracks tracks", onClick = onOpenMusic, chip = { ToneChip(IconKind.Music, Tone.Mint) })
            LrDivider()
            LrRow("On this phone", "Photos, videos and folders", onClick = onOpenPhone, chip = { ToneChip(IconKind.Phone, Tone.Sky) })
        }
    }
}

@Composable
private fun CloudAction(label: String, icon: IconKind, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier
            .height(58.dp)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFEAF3FC))))
            .border(1.dp, Color(0xFFDCE9F6), shape)
            .clickable(enabled = enabled) { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        NIcon(icon, if (enabled) Color(0xFF2A6AA3) else Color(0xFF9AA9BA), Modifier.size(20.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, color = Color(0xFF16324F), fontWeight = FontWeight.Bold, fontSize = 12.sp)
    }
}
