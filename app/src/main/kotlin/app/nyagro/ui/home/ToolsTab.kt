package app.nyagro.ui.home

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.storage.ByteFormat
import app.nyagro.transfer.FileItem
import app.nyagro.transfer.NOTE_MIME
import app.nyagro.transfer.UploadItem
import app.nyagro.ui.components.PrimaryButton
import app.nyagro.ui.theme.NyagroColors
import app.nyagro.ui.theme.raised

private enum class Tool { None, Notes, Music, Compress }

private enum class Preset(val label: String, val hint: String, val side: Int, val quality: Int) {
    High("High", "2560 px, best quality", 2560, 85),
    Balanced("Balanced", "1920 px, good for most photos", 1920, 75),
    Small("Small", "1280 px, smallest size", 1280, 60),
}

@Composable
fun ToolsTab(
    files: List<FileItem>,
    uploads: List<UploadItem>,
    storageReady: Boolean,
    onPlay: (String) -> Unit,
    onReadNote: suspend (String) -> String?,
    onSaveNote: (String?, String, String) -> Unit,
    onDeleteNote: (String) -> Unit,
    onCompress: (List<Uri>, Int, Int) -> Unit,
    onDismissUpload: (String) -> Unit,
    onRetryUpload: (String) -> Unit,
) {
    var tool by rememberSaveable { mutableStateOf(Tool.None.name) }
    val current = Tool.valueOf(tool)
    BackHandler(enabled = current != Tool.None) { tool = Tool.None.name }
    when (current) {
        Tool.None -> Menu(onOpen = { tool = it.name })
        Tool.Notes -> Notes(files, storageReady, onReadNote, onSaveNote, onDeleteNote) { tool = Tool.None.name }
        Tool.Music -> Music(files, onPlay) { tool = Tool.None.name }
        Tool.Compress -> Compress(uploads, storageReady, onCompress, onDismissUpload, onRetryUpload) { tool = Tool.None.name }
    }
}

@Composable
private fun Menu(onOpen: (Tool) -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
        Spacer(Modifier.height(8.dp))
        Text("Tools", style = MaterialTheme.typography.headlineLarge, color = NyagroColors.Ink)
        Spacer(Modifier.height(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ToolCard("Notes", "Private notes, encrypted like every other file.") { onOpen(Tool.Notes) }
            ToolCard("Music", "Play the audio files you have stored.") { onOpen(Tool.Music) }
            ToolCard("Compress photos", "Shrink photos on this phone, then store the smaller copies.") { onOpen(Tool.Compress) }
        }
    }
}

@Composable
private fun ToolCard(title: String, body: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().raised().clip(RoundedCornerShape(22.dp)).clickable { onClick() }.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = NyagroColors.Ink)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = NyagroColors.Muted)
    }
}

@Composable
private fun Header(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "‹ Back", color = NyagroColors.Sky600, fontWeight = FontWeight.Bold, fontSize = 15.sp,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onBack() }.padding(8.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, color = NyagroColors.Ink)
    }
}

@Composable
private fun Notes(
    files: List<FileItem>,
    storageReady: Boolean,
    onRead: suspend (String) -> String?,
    onSave: (String?, String, String) -> Unit,
    onDelete: (String) -> Unit,
    onBack: () -> Unit,
) {
    val notes = remember(files) { files.filter { it.mime == NOTE_MIME }.sortedByDescending { it.createdAtMillis } }
    var editing by remember { mutableStateOf(false) }
    var openId by remember { mutableStateOf<String?>(null) }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    LaunchedEffect(openId, editing) {
        val id = openId
        if (editing && id != null) {
            loading = true
            failed = false
            val text = onRead(id)
            if (text == null) failed = true else body = text
            loading = false
        }
    }
    BackHandler(enabled = editing) { editing = false }

    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
        if (!editing) {
            Header("Notes", onBack)
            PrimaryButton("New note", onClick = { openId = null; title = ""; body = ""; editing = true }, enabled = storageReady)
            Spacer(Modifier.height(16.dp))
            if (notes.isEmpty()) Text("No notes yet.", style = MaterialTheme.typography.bodyMedium, color = NyagroColors.Muted)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                notes.forEach { n ->
                    Column(
                        Modifier.fillMaxWidth().raised().clip(RoundedCornerShape(22.dp))
                            .clickable { openId = n.id; title = n.name.removeSuffix(".txt"); body = ""; editing = true }
                            .padding(16.dp),
                    ) {
                        Text(n.name.removeSuffix(".txt"), color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
                        Text(ByteFormat.size(n.size), color = NyagroColors.Muted, fontSize = 12.sp)
                    }
                }
            }
        } else {
            Header(if (openId == null) "New note" else "Edit note") { editing = false }
            OutlinedTextField(title, { title = it }, singleLine = true, placeholder = { Text("Title") }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            if (loading) {
                Text("Decrypting…", color = NyagroColors.Muted)
            } else if (failed) {
                Text("This note could not be opened. Check your connection and try again.", color = NyagroColors.Danger)
            } else {
                OutlinedTextField(
                    body, { body = it }, placeholder = { Text("Write something") },
                    modifier = Modifier.fillMaxWidth().height(280.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            PrimaryButton(
                "Save",
                onClick = { onSave(openId, title.ifBlank { "Untitled" }, body); editing = false },
                enabled = storageReady && !loading && !failed,
            )
            val id = openId
            if (id != null) {
                Text(
                    "Delete note", color = NyagroColors.Danger, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onDelete(id); editing = false }.padding(vertical = 14.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun Music(files: List<FileItem>, onPlay: (String) -> Unit, onBack: () -> Unit) {
    val songs = remember(files) { files.filter { it.mime.startsWith("audio/") }.sortedBy { it.name.lowercase() } }
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
        Header("Music", onBack)
        if (songs.isEmpty()) Text("Upload audio files from the Files tab and they will show up here.", style = MaterialTheme.typography.bodyMedium, color = NyagroColors.Muted)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            songs.forEach { s ->
                Row(
                    Modifier.fillMaxWidth().raised().clip(RoundedCornerShape(22.dp)).clickable { onPlay(s.id) }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(NyagroColors.Sky100), contentAlignment = Alignment.Center) {
                        Text("♪", color = NyagroColors.Sky600, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.name, color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
                        Text(ByteFormat.size(s.size), color = NyagroColors.Muted, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun Compress(
    uploads: List<UploadItem>,
    storageReady: Boolean,
    onCompress: (List<Uri>, Int, Int) -> Unit,
    onDismiss: (String) -> Unit,
    onRetry: (String) -> Unit,
    onBack: () -> Unit,
) {
    var picked by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var preset by remember { mutableStateOf(Preset.Balanced) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> -> picked = uris }
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
        Header("Compress photos", onBack)
        Text(
            "Photos are shrunk on this phone, then the smaller copies are encrypted and stored in a folder called Compressed. Your originals stay where they are.",
            style = MaterialTheme.typography.bodyMedium, color = NyagroColors.Muted,
        )
        Spacer(Modifier.height(16.dp))
        PrimaryButton(if (picked.isEmpty()) "Choose photos" else "${picked.size} chosen, change", onClick = { picker.launch(arrayOf("image/*")) })
        Spacer(Modifier.height(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Preset.entries.forEach { p ->
                Row(
                    Modifier.fillMaxWidth().raised().clip(RoundedCornerShape(22.dp)).clickable { preset = p }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(p.label, color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(p.hint, color = NyagroColors.Muted, fontSize = 12.sp)
                    }
                    if (p == preset) Text("✓", color = NyagroColors.Sky600, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        PrimaryButton(
            "Compress and store",
            onClick = { onCompress(picked, preset.side, preset.quality); picked = emptyList() },
            enabled = storageReady && picked.isNotEmpty(),
        )
        if (uploads.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                uploads.forEach { UploadCard(it, onDismiss, onRetry) }
            }
        }
    }
}
