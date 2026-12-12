package app.nyagro.ui.home

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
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
import app.nyagro.telegram.ChannelState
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

private enum class Status(val label: String, val color: Color) {
    Done("DONE", NyagroColors.Ok),
    Working("WORKING", NyagroColors.Sky600),
    Pending("PENDING", NyagroColors.Warn),
    Failed("FAILED", NyagroColors.Danger),
}

/** First real screen: upload a file, see progress, see what is stored. Download and open come next. */
@Composable
fun ConnectedScreen(
    accountName: String,
    channel: ChannelState,
    uploads: List<UploadItem>,
    files: List<FileItem>,
    onRetry: () -> Unit,
    onNewStorage: () -> Unit,
    onPick: (Uri) -> Unit,
    onDismissUpload: (String) -> Unit,
    onRetryUpload: (String) -> Unit,
    onSave: (String, Uri) -> Unit,
    onDelete: (String) -> Unit,
) {
    val context = LocalContext.current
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
    var confirmNew by remember { mutableStateOf(false) }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        val which = saving
        saving = null
        if (uri != null && which != null) onSave(which, uri)
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) onPick(uri)
    }
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
    ) {
        NyagroMark(Modifier.size(44.dp))
        Spacer(Modifier.height(20.dp))
        Text("Your files", style = MaterialTheme.typography.headlineLarge, color = NyagroColors.Ink)
        Spacer(Modifier.height(16.dp))
        PrimaryButton("Upload a file", onClick = { picker.launch(arrayOf("*/*")) }, enabled = channel == ChannelState.Ready)
        Spacer(Modifier.height(8.dp))
        Text(
            "Each file is encrypted on this phone first. You can leave the app while a file transfers, but do not swipe it away from recent apps.",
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
        Spacer(Modifier.height(8.dp))
        if (files.isEmpty()) {
            Text("Nothing here yet.", style = MaterialTheme.typography.bodyMedium, color = NyagroColors.Muted)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                files.forEach { f -> FileCard(f, onSave = { saving = f.id; saver.launch(f.name) }, onDelete = { deleting = f }) }
            }
        }

        Spacer(Modifier.height(28.dp))
        Text("STATUS", style = MaterialTheme.typography.labelSmall, color = NyagroColors.Sky600)
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            StatusCard("Telegram account", if (accountName.isBlank()) "Signed in." else "Signed in as $accountName.", Status.Done)
            when (channel) {
                ChannelState.Idle -> StatusCard("Private storage channel", "Waiting to start.", Status.Pending)
                ChannelState.Working -> StatusCard("Private storage channel", "Creating your private channel in Telegram.", Status.Working)
                ChannelState.Ready -> StatusCard(
                    "Private storage channel",
                    "Ready. It is muted and archived in Telegram. Please do not delete it, your files live there.",
                    Status.Done,
                )
                is ChannelState.Failed -> {
                    StatusCard("Private storage channel", channel.message, Status.Failed)
                    PrimaryButton("Try again", onClick = onRetry)
                    if (channel.missing) {
                        Text(
                            "Create new storage",
                            color = NyagroColors.Danger,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { confirmNew = true }
                                .padding(vertical = 14.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
    if (confirmNew) {
        AlertDialog(
            onDismissRequest = { confirmNew = false },
            title = { Text("Create new storage?") },
            text = {
                Text(
                    "Your old channel is gone, so the files listed here cannot be downloaded any more. " +
                        "This clears that list and creates a new private channel with the same keys.",
                )
            },
            confirmButton = { TextButton(onClick = { confirmNew = false; onNewStorage() }) { Text("Create", color = NyagroColors.Danger) } },
            dismissButton = { TextButton(onClick = { confirmNew = false }) { Text("Cancel") } },
        )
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
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onDismiss(item.id) }
                        .padding(4.dp),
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
private fun FileCard(file: FileItem, onSave: () -> Unit, onDelete: () -> Unit) {
    val tag = file.name.substringAfterLast('.', "").uppercase().take(3).ifEmpty { "FILE" }
    val date = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(file.createdAtMillis))
    Row(Modifier.fillMaxWidth().raised().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        TypeTile(tag, NyagroColors.Sky600)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(file.name, color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
            Text("${ByteFormat.size(file.size)} · $date · ${file.parts} part${if (file.parts == 1) "" else "s"}", color = NyagroColors.Muted, fontSize = 12.sp)
        }
        Text("Save", color = NyagroColors.Sky600, fontWeight = FontWeight.Bold, fontSize = 13.sp,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onSave() }.padding(8.dp))
        Text("Delete", color = NyagroColors.Danger, fontWeight = FontWeight.Bold, fontSize = 13.sp,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onDelete() }.padding(8.dp))
    }
}

@Composable
private fun StatusCard(title: String, body: String, status: Status) {
    Column(
        Modifier
            .fillMaxWidth()
            .raised()
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(status.label, style = MaterialTheme.typography.labelSmall, color = status.color)
        Text(title, style = MaterialTheme.typography.titleMedium, color = NyagroColors.Ink)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = NyagroColors.Muted)
    }
}
