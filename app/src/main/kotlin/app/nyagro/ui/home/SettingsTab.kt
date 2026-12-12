package app.nyagro.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Switch
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.BuildConfig
import app.nyagro.storage.ByteFormat
import app.nyagro.telegram.ChannelState
import app.nyagro.transfer.FileItem
import app.nyagro.ui.components.PrimaryButton
import app.nyagro.ui.theme.NyagroColors
import app.nyagro.ui.theme.raised

private enum class Status(val label: String, val color: Color) {
    Done("DONE", NyagroColors.Ok),
    Working("WORKING", NyagroColors.Sky600),
    Pending("PENDING", NyagroColors.Warn),
    Failed("FAILED", NyagroColors.Danger),
}

@Composable
fun SettingsTab(
    accountName: String,
    channel: ChannelState,
    files: List<FileItem>,
    notice: String?,
    onDismissNotice: () -> Unit,
    onRetry: () -> Unit,
    onNewStorage: () -> Unit,
    onNewRecoveryKey: () -> Unit,
    lockEnabled: Boolean,
    lockAvailable: Boolean,
    onLockChange: (Boolean) -> Unit,
) {
    var confirmNew by remember { mutableStateOf(false) }
    var confirmKey by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        Text("Settings", style = MaterialTheme.typography.headlineLarge, color = NyagroColors.Ink)
        if (notice != null) {
            Spacer(Modifier.height(16.dp))
            Column(Modifier.fillMaxWidth().raised().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(notice, style = MaterialTheme.typography.bodyMedium, color = NyagroColors.Ink)
                Text(
                    "Dismiss", color = NyagroColors.Sky600, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onDismissNotice() }.padding(4.dp),
                )
            }
        }

        Section("ACCOUNT")
        Card("Telegram account", if (accountName.isBlank()) "Signed in." else "Signed in as $accountName.", Status.Done)

        Section("STORAGE")
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Card(
                "Your files",
                if (files.isEmpty()) "No files yet." else "${files.size} file${if (files.size == 1) "" else "s"} · ${ByteFormat.size(files.sumOf { it.size })}",
                Status.Done,
            )
            when (channel) {
                ChannelState.Idle -> Card("Private storage channel", "Waiting to start.", Status.Pending)
                ChannelState.Working -> Card("Private storage channel", "Checking your private channel in Telegram.", Status.Working)
                ChannelState.Ready -> Card(
                    "Private storage channel",
                    "Ready. It is muted and archived in Telegram. Please do not delete it, your files live there.",
                    Status.Done,
                )
                is ChannelState.Failed -> {
                    Card("Private storage channel", channel.message, Status.Failed)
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
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }

        Section("SECURITY")
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Card(
                "Encryption",
                "Files are encrypted with AES-256 on this phone before they reach Telegram. The key never leaves your phone, and Telegram only sees random data.",
                Status.Done,
            )
            Row(Modifier.fillMaxWidth().raised().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("App lock", style = MaterialTheme.typography.titleMedium, color = NyagroColors.Ink)
                    Text(
                        if (lockAvailable) "Ask for your phone's PIN, pattern or fingerprint when you come back to the app."
                        else "Set a screen lock on your phone first, then you can turn this on.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = NyagroColors.Muted,
                    )
                }
                Switch(checked = lockEnabled, onCheckedChange = onLockChange, enabled = lockAvailable)
            }
            Column(Modifier.fillMaxWidth().raised().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Recovery key", style = MaterialTheme.typography.titleMedium, color = NyagroColors.Ink)
                Text(
                    "Lost your recovery key, or want a fresh one? Make a new key. The old one stops working for restoring on a new phone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = NyagroColors.Muted,
                )
                PrimaryButton("Create a new recovery key", onClick = { confirmKey = true }, enabled = channel == ChannelState.Ready)
            }
        }

        Section("ABOUT")
        Card("Nyagro ${BuildConfig.VERSION_NAME}", "A private, encrypted drive that keeps your files in your own Telegram channel.\nfrom Ahmed Rasel", Status.Done, showLabel = false)
        Spacer(Modifier.height(24.dp))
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
    if (confirmKey) {
        AlertDialog(
            onDismissRequest = { confirmKey = false },
            title = { Text("Create a new recovery key?") },
            text = {
                Text(
                    "You will see a new key and must save it. Once you confirm, the old recovery key no longer unlocks your files on a new phone.",
                )
            },
            confirmButton = { TextButton(onClick = { confirmKey = false; onNewRecoveryKey() }) { Text("Continue") } },
            dismissButton = { TextButton(onClick = { confirmKey = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Section(title: String) {
    Spacer(Modifier.height(24.dp))
    Text(title, style = MaterialTheme.typography.labelSmall, color = NyagroColors.Sky600)
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun Card(title: String, body: String, status: Status, showLabel: Boolean = true) {
    Column(
        Modifier
            .fillMaxWidth()
            .raised()
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (showLabel) Text(status.label, style = MaterialTheme.typography.labelSmall, color = status.color)
        Text(title, style = MaterialTheme.typography.titleMedium, color = NyagroColors.Ink)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = NyagroColors.Muted)
    }
}
