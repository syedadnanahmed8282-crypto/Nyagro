package app.nyagro.ui.home

import android.graphics.Bitmap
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import app.nyagro.ui.components.AlertDialog
import app.nyagro.ui.components.NyagroFieldShape
import app.nyagro.ui.components.nyagroFieldColors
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.storage.ByteFormat
import app.nyagro.telegram.ChannelState
import app.nyagro.transfer.FileItem
import app.nyagro.transfer.NOTE_MIME
import app.nyagro.transfer.VAULT_FOLDER
import app.nyagro.transfer.inVault
import app.nyagro.ui.components.IconChip
import app.nyagro.ui.components.IconKind
import app.nyagro.ui.components.NIcon
import app.nyagro.ui.components.NyagroLogoTile
import app.nyagro.ui.components.NyagroMark
import app.nyagro.ui.components.SectionLabel
import app.nyagro.ui.components.typeStyle
import app.nyagro.ui.theme.NyagroColors
import app.nyagro.ui.theme.raised
import app.nyagro.ui.theme.riseIn
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

private fun initials(name: String): String {
    val parts = name.trim().split(' ', '@').filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> "N"
        parts.size == 1 -> parts[0].take(2).uppercase()
        else -> (parts[0].take(1) + parts[1].take(1)).uppercase()
    }
}

private fun greeting(): String {
    val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when {
        h < 5 -> "Good night"
        h < 12 -> "Good morning"
        h < 17 -> "Good afternoon"
        else -> "Good evening"
    }
}

/** Home: greeting, search, storage card, folders, vault, library and the latest files. */
@Composable
fun HomeTab(
    accountName: String,
    avatar: android.graphics.Bitmap? = null,
    channel: ChannelState,
    files: List<FileItem>,
    allFiles: List<FileItem>,
    emptyFolders: Set<String>,
    storageReady: Boolean,
    vaultAvailable: Boolean,
    vaultOpen: Boolean,
    starredCount: Int,
    starredFiles: List<FileItem> = emptyList(),
    loadThumb: suspend (String) -> Bitmap?,
    onPick: (Uri, String) -> Unit,
    onCreateFolder: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTransfers: () -> Unit,
    onOpenFolder: (String) -> Unit,
    onOpenVault: () -> Unit,
    onOpenGallery: () -> Unit,
    onOpenPeople: () -> Unit = {},
    onOpenSync: () -> Unit = {},
    onOpenMusic: () -> Unit,
    onOpenStarred: () -> Unit,
    onSeeAll: () -> Unit,
    onOpenPhoneStorage: () -> Unit,
    onOpenFile: (FileItem) -> Unit,
) {
    val visible = remember(files) { files.filter { it.mime != NOTE_MIME } }
    val total = remember(visible) { visible.sumOf { it.size } }
    val photos = remember(visible) { visible.filter { it.mime.startsWith("image/") }.sumOf { it.size } }
    val videos = remember(visible) { visible.filter { it.mime.startsWith("video/") }.sumOf { it.size } }
    val docs = total - photos - videos
    val folders = remember(visible, emptyFolders) { allFolders(visible, emptyFolders).filter { !it.contains('/') && it != VAULT_FOLDER } }
    val vaultCount = remember(allFiles) { allFiles.count { it.inVault() } }
    val photoCount = remember(files) { files.count { it.mime.startsWith("image/") } }
    val videoCount = remember(files) { files.count { it.mime.startsWith("video/") } }
    val recent = remember(visible) { visible.sortedByDescending { it.createdAtMillis }.take(4) }
    var newFolder by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) onPick(uri, "")
    }
    val first = accountName.trim().substringBefore(' ').substringBefore('@').ifBlank { "there" }
    val failed = channel is ChannelState.Failed
    val status = when (channel) {
        ChannelState.Ready -> "Encrypted in your channel"
        ChannelState.Working -> "Checking your private channel"
        ChannelState.Idle -> "Getting ready"
        is ChannelState.Failed -> "Storage needs attention"
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth().height(52.dp).riseIn(0), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(greeting(), color = NyagroColors.Muted, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 16.sp)
                Text(first, color = NyagroColors.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.9).sp, maxLines = 1)
            }
            Box(
                Modifier.size(46.dp).raised(RoundedCornerShape(23.dp), 8.dp).clip(RoundedCornerShape(23.dp)).clickable(onClickLabel = "Settings") { onOpenSettings() },
                contentAlignment = Alignment.Center,
            ) {
                if (avatar != null) {
                    androidx.compose.foundation.Image(
                        avatar.asImageBitmap(), null, Modifier.fillMaxSize().clip(RoundedCornerShape(23.dp)),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    )
                } else {
                    Text(initials(accountName), color = NyagroColors.Sky600, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .riseIn(80)
                .height(48.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFFE3F0FD), Color(0xFFEEF6FF))))
                .clickable(onClickLabel = "Search") { onOpenSearch() }
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NIcon(IconKind.Search, NyagroColors.Muted, Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text("Search files, photos, people", color = NyagroColors.Muted, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        }
        Spacer(Modifier.height(16.dp))

        // Storage card (no stacked layers behind it).
        Box(Modifier.fillMaxWidth().riseIn(160).padding(bottom = 4.dp)) {
            val heroShape = RoundedCornerShape(26.dp)
            Box(
                Modifier
                    .fillMaxWidth()
                    .shadow(26.dp, heroShape, clip = false, ambientColor = Color(0x552C6396), spotColor = Color(0x882C6396))
                    .clip(heroShape)
                    .background(Brush.linearGradient(0f to Color.White, 0.55f to Color(0xFFEDF5FE), 1f to Color(0xFFD9EAFA), start = Offset(0f, 0f), end = Offset(300f, 900f)))
                    .border(1.dp, Color(0xFFDCEAF7), heroShape),
            ) {
                NyagroMark(Modifier.align(Alignment.TopEnd).offset(x = 14.dp, y = (-10).dp).size(136.dp).graphicsLayer { alpha = 0.16f })
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NyagroLogoTile(30.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(status, color = if (failed) NyagroColors.Danger else Color(0xFF3F5A75), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(8.dp))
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
                        (if (visible.size == 1) "1 file" else "${visible.size} files") + " · " + (if (folders.size == 1) "1 folder" else "${folders.size} folders"),
                        color = NyagroColors.Muted, fontSize = 13.sp,
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(
                        Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFFD5E5F5)).padding(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (total > 0) {
                            if (photos > 0) Box(Modifier.weight(photos.toFloat()).fillMaxSize().clip(RoundedCornerShape(4.dp)).background(Brush.verticalGradient(listOf(Color(0xFF2A6AA3), Color(0xFF2A6AA3)))))
                            if (videos > 0) Box(Modifier.weight(videos.toFloat()).fillMaxSize().clip(RoundedCornerShape(4.dp)).background(Brush.verticalGradient(listOf(Color(0xFF6FA6D8), Color(0xFF6FA6D8)))))
                            if (docs > 0) Box(Modifier.weight(docs.toFloat()).fillMaxSize().clip(RoundedCornerShape(4.dp)).background(Brush.verticalGradient(listOf(Color(0xFFB3CFEA), Color(0xFFB3CFEA)))))
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Legend("Photos", Color(0xFF2A6AA3))
                        Legend("Videos", Color(0xFF6FA6D8))
                        Legend("Docs", Color(0xFFB3CFEA))
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        QuickAction("Upload", IconKind.Upload, Modifier.weight(1f), enabled = storageReady) { picker.launch(arrayOf("*/*")) }
                        QuickAction("Folder", IconKind.FolderPlus, Modifier.weight(1f)) { newFolder = true }
                        QuickAction("Sync", IconKind.Transfer, Modifier.weight(1f)) { onOpenTransfers() }
                    }
                }
            }
        }

        if (starredFiles.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 10.dp, start = 4.dp), verticalAlignment = Alignment.Bottom) {
                Text("STARRED", color = NyagroColors.Muted, fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.8.sp, modifier = Modifier.weight(1f))
                Text("See all", color = Color(0xFF2A6AA3), fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.clickable { onOpenStarred() })
            }
            Row(Modifier.fillMaxWidth().riseIn(240).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                starredFiles.forEach { f ->
                    Text(
                        f.name, color = Color(0xFF2A6AA3), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1,
                        modifier = Modifier
                            .height(34.dp)
                            .raised(RoundedCornerShape(17.dp), 6.dp)
                            .clip(RoundedCornerShape(17.dp))
                            .clickable { onOpenFile(f) }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 10.dp, start = 4.dp), verticalAlignment = Alignment.Bottom) {
            Text("FOLDERS", color = NyagroColors.Muted, fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.8.sp)
            Spacer(Modifier.width(6.dp))
            Text("${folders.size}", color = Color(0xFF7D91A6), fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 16.sp)
        }
        folders.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { f ->
                    val count = visible.count { it.folder == f || it.folder.startsWith("$f/") }
                    HomeFolder(f, count, Modifier.weight(1f)) { onOpenFolder(f) }
                }
                if (pair.size == 1) NewFolderTile(Modifier.weight(1f)) { newFolder = true }
            }
        }
        if (folders.size % 2 == 0) {
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NewFolderTile(Modifier.weight(1f)) { newFolder = true }
                Spacer(Modifier.weight(1f))
            }
        }
        if (vaultAvailable) Box(Modifier.riseIn(400)) { VaultCard(vaultOpen, vaultCount, onOpenVault) }

        SectionLabel("Library")
        Column(Modifier.fillMaxWidth().riseIn(500).raised(RoundedCornerShape(22.dp), 12.dp).clip(RoundedCornerShape(22.dp))) {
            LibraryRow(IconKind.Image, "Photos & videos", "On this phone", 0, onOpenGallery)
            LibraryDivider()
            LibraryRow(IconKind.Shield, "People", "Grouped by face", 1, onOpenPeople)
            LibraryDivider()
            LibraryRow(IconKind.CloudUp, "Folder sync", "Keep folders backed up", 2, onOpenSync)
            LibraryDivider()
            LibraryRow(IconKind.Music, "Music", "On this phone and in your cloud", 3, onOpenMusic)
            LibraryDivider()
            LibraryRow(IconKind.Star, "Starred", if (starredCount == 1) "1 file" else "$starredCount files", 4, onOpenStarred)
        }

        Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 10.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("RECENT FILES", color = NyagroColors.Muted, fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.8.sp, modifier = Modifier.weight(1f))
            Text("See all", color = Color(0xFF2A6AA3), fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.clickable { onSeeAll() })
        }
        if (recent.isEmpty()) {
            Text("Nothing stored yet. Tap Upload to add your first file.", color = NyagroColors.Muted, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(start = 4.dp))
        } else {
            Column(Modifier.fillMaxWidth().raised(RoundedCornerShape(22.dp), 12.dp).clip(RoundedCornerShape(22.dp))) {
                recent.forEachIndexed { i, f ->
                    val style = typeStyle(f.mime)
                    if (i > 0) LibraryDivider()
                    Row(
                        Modifier.fillMaxWidth().height(64.dp).clickable { onOpenFile(f) }.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (f.hasThumb) {
                            ThumbImage(f.id, true, "", loadThumb, Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(style.bg))
                        } else {
                            IconChip(style.icon, style.fg, style.bg, size = 40.dp, iconSize = 20.dp, radius = 13.dp, bg2 = style.bg2, lifted = false)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(f.name, color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 1)
                            Text(
                                "${ByteFormat.size(f.size)} · ${DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(f.createdAtMillis))}",
                                color = NyagroColors.Muted, fontSize = 11.sp, lineHeight = 14.sp,
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        PhoneStorageSection(onOpenPhoneStorage)
        Spacer(Modifier.height(16.dp))
    }

    if (newFolder) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { newFolder = false },
            title = { Text("New folder") },
            text = { OutlinedTextField(text, { text = it }, singleLine = true, shape = NyagroFieldShape, colors = nyagroFieldColors(), placeholder = { Text("Folder name") }) },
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
        NIcon(icon, if (enabled) Color(0xFF2A6AA3) else NyagroColors.NavInactive, Modifier.size(20.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 12.sp)
    }
}

@Composable
private fun HomeFolder(path: String, count: Int, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    val tones = listOf(
        Triple(Color(0xFF2A6AA3), Color(0xFFDCEAF8), Color(0xFFC5DBF1)),
        Triple(Color(0xFF2F6A5E), Color(0xFFD7EAE4), Color(0xFFC3DED5)),
        Triple(Color(0xFF51499A), Color(0xFFE3E0F0), Color(0xFFD3CEEA)),
        Triple(Color(0xFF86583A), Color(0xFFF0E1D4), Color(0xFFE6D0BE)),
    )
    val tone = tones[(path.hashCode() and 0x7fffffff) % tones.size]
    Column(
        modifier.height(92.dp).raised(shape, 12.dp).clip(shape).clickable { onClick() }.padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(
            Modifier.size(34.dp).clip(RoundedCornerShape(17.dp)).background(Brush.linearGradient(listOf(tone.second, tone.third))),
            contentAlignment = Alignment.Center,
        ) { NIcon(IconKind.Folder, tone.first, Modifier.size(19.dp)) }
        Column {
            Text(path, color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
            Text(if (count == 1) "1 file" else "$count files", color = NyagroColors.Muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun NewFolderTile(modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier.height(92.dp).clip(shape).background(Color(0x66FFFFFF)).border(1.5.dp, Color(0xFF9CC3E8), shape).clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        NIcon(IconKind.FolderPlus, NyagroColors.Sky600, Modifier.size(22.dp))
        Spacer(Modifier.height(6.dp))
        Text("New folder", color = NyagroColors.Sky600, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}

@Composable
private fun VaultRow(open: Boolean, count: Int, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier.fillMaxWidth().height(68.dp).raised(shape, 12.dp).clip(shape).clickable { onClick() }.padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xFF16324F)), contentAlignment = Alignment.Center) {
            NIcon(IconKind.Lock, Color.White, Modifier.size(19.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Private Vault", color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(if (open) "Unlocked · $count files" else "Encrypted · opens with your phone lock", color = NyagroColors.Muted, fontSize = 12.sp)
        }
        NIcon(IconKind.Chevron, NyagroColors.Sky600, Modifier.size(18.dp))
    }
}

@Composable
private fun LibraryRow(icon: IconKind, title: String, sub: String, tone: Int, onClick: () -> Unit) {
    val fg = listOf(Color(0xFF86583A), Color(0xFF51499A), Color(0xFF2F6A5E), Color(0xFF2A6AA3), Color(0xFF6F5E22))[tone]
    val bg = listOf(Color(0xFFF0E1D4), Color(0xFFE3E0F0), Color(0xFFD7EAE4), Color(0xFFDCEAF8), Color(0xFFEEE7D1))[tone]
    val bg2 = listOf(Color(0xFFE6D0BE), Color(0xFFD3CEEA), Color(0xFFC3DED5), Color(0xFFC5DBF1), Color(0xFFE0D6B0))[tone]
    Row(Modifier.fillMaxWidth().height(64.dp).clickable { onClick() }.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        IconChip(icon, fg, bg, size = 40.dp, iconSize = 20.dp, radius = 13.dp, bg2 = bg2, lifted = false)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(sub, color = NyagroColors.Muted, fontSize = 12.sp)
        }
        NIcon(IconKind.Chevron, Color(0xFF9AA9BA), Modifier.size(18.dp))
    }
}

@Composable
private fun LibraryDivider() {
    Box(Modifier.fillMaxWidth().padding(start = 66.dp).height(1.dp).background(Color(0xFFE8F1FA)))
}
