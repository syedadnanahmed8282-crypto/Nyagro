package app.nyagro.ui.home

import android.graphics.Bitmap
import android.net.Uri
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.sp
import app.nyagro.storage.ByteFormat
import app.nyagro.telegram.ChannelState
import app.nyagro.transfer.FileItem
import app.nyagro.transfer.NOTE_MIME
import app.nyagro.ui.components.IconChip
import app.nyagro.ui.components.IconKind
import app.nyagro.ui.components.NIcon
import app.nyagro.ui.components.NyagroLogoTile
import app.nyagro.ui.components.NyagroMark
import app.nyagro.ui.components.typeStyle
import app.nyagro.ui.theme.NyagroColors
import app.nyagro.ui.theme.raised
import java.text.DateFormat
import java.util.Date

private fun initials(name: String): String {
    val parts = name.trim().split(' ', '@').filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> "N"
        parts.size == 1 -> parts[0].take(2).uppercase()
        else -> (parts[0].take(1) + parts[1].take(1)).uppercase()
    }
}

/** Overview: how much is stored, quick actions, and the latest files. */
@Composable
fun HomeTab(
    accountName: String,
    channel: ChannelState,
    files: List<FileItem>,
    emptyFolders: Set<String>,
    storageReady: Boolean,
    loadThumb: suspend (String) -> Bitmap?,
    onPick: (Uri, String) -> Unit,
    onCreateFolder: (String) -> Unit,
    onOpenTool: (String) -> Unit,
    onSeeAll: () -> Unit,
    onOpenImage: (String) -> Unit,
    onPlay: (String) -> Unit,
) {
    val visible = remember(files) { files.filter { it.mime != NOTE_MIME } }
    val total = remember(visible) { visible.sumOf { it.size } }
    val photos = remember(visible) { visible.filter { it.mime.startsWith("image/") }.sumOf { it.size } }
    val videos = remember(visible) { visible.filter { it.mime.startsWith("video/") }.sumOf { it.size } }
    val docs = total - photos - videos
    val folderCount = remember(visible, emptyFolders) { allFolders(visible, emptyFolders).size }
    val recent = remember(visible) { visible.sortedByDescending { it.createdAtMillis }.take(4) }
    var newFolder by remember { mutableStateOf(false) }
    var toolsOpen by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) onPick(uri, "")
    }
    val status = when (channel) {
        ChannelState.Ready -> if (accountName.isBlank()) "Connected" else "Connected as $accountName"
        ChannelState.Working -> "Checking your private channel"
        ChannelState.Idle -> "Getting ready"
        is ChannelState.Failed -> "Storage needs attention"
    }
    val dot = if (channel is ChannelState.Failed) NyagroColors.Danger else NyagroColors.Sky600

    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth().height(46.dp), verticalAlignment = Alignment.CenterVertically) {
            NyagroLogoTile(40.dp)
            Spacer(Modifier.width(10.dp))
            Text("Nyagro", color = NyagroColors.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, letterSpacing = (-0.5).sp, modifier = Modifier.weight(1f))
            Box(
                Modifier.size(46.dp).raised(RoundedCornerShape(23.dp), 8.dp),
                contentAlignment = Alignment.Center,
            ) { Text(initials(accountName), color = NyagroColors.Sky600, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp) }
        }
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFFE3F0FD), Color(0xFFEEF6FF))))
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(9.dp).clip(RoundedCornerShape(5.dp)).background(Brush.radialGradient(listOf(Color(0xFF7CC3FF), dot))))
            Spacer(Modifier.width(10.dp))
            Text(status, color = NyagroColors.Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f))
            NIcon(IconKind.Lock, NyagroColors.Sky600, Modifier.size(14.dp))
            Text(" Private", color = NyagroColors.Sky600, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
            Box(
                Modifier.align(Alignment.BottomCenter).offset(y = 20.dp).fillMaxWidth().padding(horizontal = 30.dp).height(60.dp)
                    .shadow(10.dp, RoundedCornerShape(26.dp), clip = false, ambientColor = Color(0x331573CF), spotColor = Color(0x4D1573CF))
                    .clip(RoundedCornerShape(26.dp)).background(Brush.verticalGradient(listOf(Color(0xFFDCEBFA), Color(0xFFCFE3F7)))),
            )
            Box(
                Modifier.align(Alignment.BottomCenter).offset(y = 10.dp).fillMaxWidth().padding(horizontal = 15.dp).height(60.dp)
                    .shadow(10.dp, RoundedCornerShape(26.dp), clip = false, ambientColor = Color(0x331573CF), spotColor = Color(0x4D1573CF))
                    .clip(RoundedCornerShape(26.dp)).background(Brush.verticalGradient(listOf(Color(0xFFEAF4FE), Color(0xFFDDEBFA)))),
            )
            val heroShape = RoundedCornerShape(28.dp)
            Box(
                Modifier
                    .fillMaxWidth()
                    .shadow(26.dp, heroShape, clip = false, ambientColor = Color(0x551573CF), spotColor = Color(0x881573CF))
                    .clip(heroShape)
                    .background(Brush.linearGradient(0f to Color.White, 0.55f to Color(0xFFEEF6FF), 1f to Color(0xFFDDEDFD), start = Offset(0f, 0f), end = Offset(300f, 900f)))
                    .border(1.dp, Color(0xFFDCEAF7), heroShape),
            ) {
                NyagroMark(Modifier.align(Alignment.TopEnd).offset(x = 14.dp, y = (-10).dp).size(136.dp).graphicsLayer { alpha = 0.16f })
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Text("Encrypted in your channel", color = NyagroColors.Muted, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Spacer(Modifier.height(6.dp))
                    val sizeText = ByteFormat.size(total)
                    val num = sizeText.substringBefore(' ')
                    val unit = sizeText.substringAfter(' ', "B")
                    Text(
                        buildAnnotatedString {
                            append(num)
                            append(" ")
                            withStyle(SpanStyle(fontSize = 20.sp, color = NyagroColors.Muted, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp)) { append(unit) }
                        },
                        color = NyagroColors.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 40.sp, lineHeight = 46.sp, letterSpacing = (-1.6).sp,
                    )
                    Text(
                        (if (visible.size == 1) "1 file" else "${visible.size} files") + " · " + (if (folderCount == 1) "1 folder" else "$folderCount folders"),
                        color = NyagroColors.Muted, fontSize = 13.sp,
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(
                        Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFFD5E5F5)).padding(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (total > 0) {
                            if (photos > 0) Box(Modifier.weight(photos.toFloat()).fillMaxSize().clip(RoundedCornerShape(4.dp)).background(Brush.verticalGradient(listOf(Color(0xFF4AA8F0), NyagroColors.Sky600))))
                            if (videos > 0) Box(Modifier.weight(videos.toFloat()).fillMaxSize().clip(RoundedCornerShape(4.dp)).background(Brush.verticalGradient(listOf(Color(0xFF8CC8F8), Color(0xFF4AA8F0)))))
                            if (docs > 0) Box(Modifier.weight(docs.toFloat()).fillMaxSize().clip(RoundedCornerShape(4.dp)).background(Brush.verticalGradient(listOf(Color(0xFFC2E1FA), Color(0xFF9CD0F7)))))
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Legend("Photos", NyagroColors.Sky600)
                        Legend("Videos", NyagroColors.Sky400)
                        Legend("Docs", Color(0xFF9CD0F7))
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            QuickAction("Upload", IconKind.Upload, Modifier.weight(1f), enabled = storageReady) { picker.launch(arrayOf("*/*")) }
            QuickAction("New folder", IconKind.FolderPlus, Modifier.weight(1f)) { newFolder = true }
            QuickAction("Tools", IconKind.Compress, Modifier.weight(1f)) { toolsOpen = true }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth().height(22.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Recent", color = NyagroColors.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, letterSpacing = (-0.3).sp, modifier = Modifier.weight(1f))
            Text(
                "See all", color = NyagroColors.Sky600, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                modifier = Modifier.clickable { onSeeAll() },
            )
        }
        Spacer(Modifier.height(6.dp))
        if (recent.isEmpty()) {
            Text("Nothing stored yet. Tap Upload to add your first file.", color = NyagroColors.Muted, fontSize = 14.sp)
        }
        recent.forEach { f ->
            val style = typeStyle(f.mime)
            val open: (() -> Unit)? = when {
                f.mime.startsWith("image/") -> ({ onOpenImage(f.id) })
                f.mime.startsWith("video/") || f.mime.startsWith("audio/") -> ({ onPlay(f.id) })
                else -> null
            }
            Row(
                Modifier.fillMaxWidth().height(58.dp).then(if (open != null) Modifier.clickable { open() } else Modifier),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (f.hasThumb) {
                    ThumbImage(f.id, true, "", loadThumb, Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(style.bg))
                } else {
                    IconChip(style.icon, style.fg, style.bg, size = 46.dp, iconSize = 22.dp, radius = 15.dp, bg2 = style.bg2)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(f.name, color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 20.sp, maxLines = 1)
                    Text(
                        "${ByteFormat.size(f.size)} · ${DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(f.createdAtMillis))}",
                        color = NyagroColors.Muted, fontSize = 12.sp, lineHeight = 16.sp,
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    if (toolsOpen) {
        AlertDialog(
            onDismissRequest = { toolsOpen = false },
            title = { Text("Tools") },
            text = {
                Column {
                    listOf(
                        Triple("Notes", IconKind.Note, "Private notes, encrypted like every file"),
                        Triple("Music", IconKind.Music, "Play the audio files you have stored"),
                        Triple("Compress", IconKind.Compress, "Shrink photos, then store the smaller copies"),
                    ).forEach { (name, icon, hint) ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { toolsOpen = false; onOpenTool(name) }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconChip(icon, NyagroColors.Sky600, Color(0xFFF3F9FF), size = 40.dp, iconSize = 20.dp, radius = 13.dp, bg2 = Color(0xFFCBE3FB))
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(name, color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text(hint, color = NyagroColors.Muted, fontSize = 12.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { toolsOpen = false }) { Text("Close") } },
        )
    }

    if (newFolder) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { newFolder = false },
            title = { Text("New folder") },
            text = { OutlinedTextField(text, { text = it }, singleLine = true, placeholder = { Text("Folder name") }) },
            confirmButton = { TextButton(onClick = { onCreateFolder(text); newFolder = false }, enabled = text.isNotBlank()) { Text("Create") } },
            dismissButton = { TextButton(onClick = { newFolder = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Legend(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(color))
        Spacer(Modifier.width(5.dp))
        Text(label, color = NyagroColors.Muted, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
    }
}

@Composable
private fun QuickAction(label: String, icon: IconKind, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier
            .height(92.dp)
            .raised(shape, 12.dp)
            .clip(shape)
            .clickable(enabled = enabled) { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .size(38.dp)
                .shadow(8.dp, RoundedCornerShape(19.dp), clip = false, ambientColor = Color(0x551573CF), spotColor = Color(0x881573CF))
                .clip(RoundedCornerShape(19.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFFF3F9FF), Color(0xFFC9E2FB)))),
            contentAlignment = Alignment.Center,
        ) { NIcon(icon, if (enabled) NyagroColors.Sky600 else NyagroColors.NavInactive, Modifier.size(21.dp)) }
        Spacer(Modifier.height(8.dp))
        Text(label, color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}
