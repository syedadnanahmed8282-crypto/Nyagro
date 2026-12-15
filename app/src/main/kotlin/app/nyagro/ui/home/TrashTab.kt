package app.nyagro.ui.home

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.storage.ByteFormat
import app.nyagro.transfer.FileItem
import app.nyagro.transfer.TRASH_DAYS
import app.nyagro.transfer.TrashInfo
import app.nyagro.ui.components.IconKind
import app.nyagro.ui.components.NIcon
import app.nyagro.ui.components.ScreenTitle
import app.nyagro.ui.theme.NyagroColors

/** Files deleted from the cloud. They stay here for 30 days, then they are removed from the channel for good. */
@Composable
fun TrashTab(
    trashed: List<FileItem>,
    info: Map<String, TrashInfo>,
    onRestore: (String) -> Unit,
    onDeleteForever: (String) -> Unit,
    onEmpty: () -> Unit,
) {
    var confirmOne by remember { mutableStateOf<FileItem?>(null) }
    var confirmAll by remember { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp)) {
        ScreenTitle("Trash")
        Spacer(Modifier.height(6.dp))
        Text(
            "Deleted files stay here for $TRASH_DAYS days. After that they are removed from your private channel for good.",
            color = NyagroColors.Muted, fontSize = 13.sp, lineHeight = 19.sp,
        )
        Spacer(Modifier.height(14.dp))
        if (trashed.isEmpty()) {
            Text("The Trash is empty.", color = NyagroColors.Muted, fontSize = 14.sp)
        } else {
            Text(
                "Empty Trash", color = Color(0xFFB42318), fontWeight = FontWeight.Bold, fontSize = 13.sp,
                modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Color(0xFFFDECEA)).clickable { confirmAll = true }.padding(horizontal = 14.dp, vertical = 8.dp),
            )
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                trashed.sortedBy { info[it.id]?.deletedAt ?: now }.forEach { f ->
                    val at = info[f.id]?.deletedAt ?: now
                    val left = (TRASH_DAYS - (now - at) / (24L * 60 * 60 * 1000)).coerceIn(0, TRASH_DAYS.toLong())
                    val shape = RoundedCornerShape(18.dp)
                    Row(
                        Modifier.fillMaxWidth().clip(shape).background(Color.White).border(1.dp, Color(0xFFE3EEF9), shape).padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(NyagroColors.Sky100), contentAlignment = Alignment.Center) {
                            NIcon(IconKind.Trash, NyagroColors.Sky600, Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(f.name, color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${ByteFormat.size(f.size)} · $left days left", color = NyagroColors.Muted, fontSize = 12.sp)
                        }
                        Text(
                            "Restore", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                            modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(NyagroColors.Sky600).clickable { onRestore(f.id) }.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Box(Modifier.size(32.dp).clip(RoundedCornerShape(16.dp)).clickable { confirmOne = f }, contentAlignment = Alignment.Center) {
                            NIcon(IconKind.Close, Color(0xFFB42318), Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
    confirmOne?.let { f ->
        AlertDialog(
            onDismissRequest = { confirmOne = null },
            title = { Text("Delete for good?") },
            text = { Text("${f.name} will be removed from your private channel. This cannot be undone.") },
            confirmButton = { TextButton(onClick = { onDeleteForever(f.id); confirmOne = null }) { Text("Delete", color = NyagroColors.Danger) } },
            dismissButton = { TextButton(onClick = { confirmOne = null }) { Text("Cancel") } },
        )
    }
    if (confirmAll) {
        AlertDialog(
            onDismissRequest = { confirmAll = false },
            title = { Text("Empty the Trash?") },
            text = { Text("All ${trashed.size} file${if (trashed.size == 1) "" else "s"} will be removed from your private channel. This cannot be undone.") },
            confirmButton = { TextButton(onClick = { onEmpty(); confirmAll = false }) { Text("Empty", color = NyagroColors.Danger) } },
            dismissButton = { TextButton(onClick = { confirmAll = false }) { Text("Cancel") } },
        )
    }
}
