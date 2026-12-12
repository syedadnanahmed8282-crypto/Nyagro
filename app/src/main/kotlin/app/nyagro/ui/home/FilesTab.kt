package app.nyagro.ui.home

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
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
import androidx.compose.material3.AlertDialog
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
import app.nyagro.transfer.UploadItem
import app.nyagro.transfer.UploadStatus
import app.nyagro.ui.components.DoneDot
import app.nyagro.ui.components.NyagroMark
import app.nyagro.ui.components.PrimaryButton
import app.nyagro.ui.components.TypeTile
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

/** Upload, see progress, search and open what is stored. */
@Composable
fun FilesTab(
    storageReady: Boolean,
    uploads: List<UploadItem>,
    files: List<FileItem>,
    onPick: (Uri) -> Unit,
    onDismissUpload: (String) -> Unit,
    onRetryUpload: (String) -> Unit,
    onSave: (String, Uri) -> Unit,
    onDelete: (String) -> Unit,
    onOpenImage: (String) -> Unit,
) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) onPick(uri)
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
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(Filter.All) }
    var sort by remember { mutableStateOf(Sort.Newest) }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        val which = saving
        saving = null
        if (uri != null && which != null) onSave(which, uri)
    }

    val shown = remember(files, query, filter, sort) {
        files
            .filter { filter == Filter.All || it.kind() == filter }
            .filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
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
        Spacer(Modifier.height(16.dp))
        PrimaryButton("Upload a file", onClick = { picker.launch(arrayOf("*/*")) }, enabled = storageReady)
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
        Text("STORED", style = MaterialTheme.typography.labelSmall, color = NyagroColors.Sky600)
        if (files.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search your files") },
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
        Spacer(Modifier.height(10.dp))
        when {
            files.isEmpty() -> Text("Nothing here yet.", style = MaterialTheme.typography.bodyMedium, color = NyagroColors.Muted)
            shown.isEmpty() -> Text("No files match.", style = MaterialTheme.typography.bodyMedium, color = NyagroColors.Muted)
            else -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                shown.forEach { f ->
                    FileCard(
                        f,
                        onOpen = if (f.mime.startsWith("image/")) ({ onOpenImage(f.id) }) else null,
                        onSave = { saving = f.id; saver.launch(f.name) },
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
private fun UploadCard(item: UploadItem, onDismiss: (String) -> Unit, onRetry: (String) -> Unit) {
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
                        UploadStatus.Done -> (if (item.download) "Saved · " else "Stored · ") + ByteFormat.size(item.totalBytes)
                        UploadStatus.Failed -> item.note ?: "Failed"
                    },
                    color = if (item.status == UploadStatus.Failed) NyagroColors.Danger else NyagroColors.Muted,
                    fontSize = 12.sp,
                )
            }
            if (item.status == UploadStatus.Done) DoneDot()
            if (item.status == UploadStatus.Failed && !item.download && item.name != "Delete failed") {
                Text(
                    "Retry",
                    color = NyagroColors.Sky600,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onRetry(item.id) }.padding(4.dp),
                )
            }
            if (item.status == UploadStatus.Done || item.status == UploadStatus.Failed) {
                Spacer(Modifier.width(8.dp))
                Text(
                    "Dismiss",
                    color = NyagroColors.Sky600,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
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
private fun FileCard(file: FileItem, onOpen: (() -> Unit)?, onSave: () -> Unit, onDelete: () -> Unit) {
    val tag = file.name.substringAfterLast('.', "").uppercase().take(3).ifEmpty { "FILE" }
    val date = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(file.createdAtMillis))
    Row(
        Modifier
            .fillMaxWidth()
            .raised()
            .clip(RoundedCornerShape(22.dp))
            .then(if (onOpen != null) Modifier.clickable { onOpen() } else Modifier)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TypeTile(tag, NyagroColors.Sky600)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(file.name, color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
            Text(
                "${ByteFormat.size(file.size)} · $date · ${file.parts} part${if (file.parts == 1) "" else "s"}" +
                    if (onOpen != null) " · tap to view" else "",
                color = NyagroColors.Muted,
                fontSize = 12.sp,
            )
        }
        Text(
            "Save", color = NyagroColors.Sky600, fontWeight = FontWeight.Bold, fontSize = 13.sp,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onSave() }.padding(8.dp),
        )
        Text(
            "Delete", color = NyagroColors.Danger, fontWeight = FontWeight.Bold, fontSize = 13.sp,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onDelete() }.padding(8.dp),
        )
    }
}
