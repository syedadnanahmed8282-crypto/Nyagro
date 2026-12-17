package app.nyagro.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.device.PhoneAccess
import app.nyagro.sync.FolderInfo
import app.nyagro.sync.SyncEngine
import app.nyagro.ui.components.AlertDialog
import app.nyagro.ui.components.GradientButton
import app.nyagro.ui.components.IconKind
import app.nyagro.ui.components.NIcon
import app.nyagro.ui.components.NSwitch
import app.nyagro.ui.components.NyagroFieldShape
import app.nyagro.ui.components.ScreenTitle
import app.nyagro.ui.components.nyagroFieldColors
import app.nyagro.ui.theme.NyagroColors
import app.nyagro.ui.theme.raised
import kotlinx.coroutines.launch
import java.io.File

/**
 * Folder sync: chosen phone folders are backed up to the cloud. One way for now, phone to cloud: a file deleted on the
 * phone stays in the cloud, and a changed file is sent again with the old version going to the cloud trash.
 */
@Composable
fun SyncScreen(engine: SyncEngine, onSync: () -> Unit, onStop: () -> Unit, background: Boolean, onBackground: (Boolean) -> Unit) {
    val st by engine.state.collectAsState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { engine.load() }
    var adding by remember { mutableStateOf(false) }
    var addError by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<FolderInfo?>(null) }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        StorageAccessGate(header = { ScreenTitle("Folder sync") }) {
            if (PhoneAccess.mediaOnly()) {
                ScreenTitle("Folder sync")
                Text(
                    "Android 10 does not let apps read folders directly, so Folder sync is not available on this phone yet.",
                    color = NyagroColors.Muted, fontSize = 14.sp, lineHeight = 20.sp,
                )
            } else {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    ScreenTitle("Folder sync")
                    Text(
                        "Keep folders on this phone and in your private cloud the same. New and changed files go to the cloud, encrypted before they leave the phone. " +
                            "New files in the linked cloud folder are saved to the phone folder. A changed file is sent again and the old version goes to the cloud trash for 30 days. " +
                            "Deleting is not synced unless you turn on Sync deletions for a folder. Then a file deleted on one side goes to the trash on the other side (cloud trash or the phone Recycle bin) for 30 days.",
                        color = NyagroColors.Muted, fontSize = 13.sp, lineHeight = 18.sp,
                    )
                    Spacer(Modifier.height(14.dp))
                    Column(Modifier.fillMaxWidth().raised(RoundedCornerShape(22.dp), 12.dp).padding(16.dp)) {
                        if (st.running) {
                            Text(
                                if (st.total > 0) "Syncing ${st.sent} of ${st.total} files" else (st.message ?: "Working…"),
                                color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                            )
                            if (st.total > 0) {
                                Spacer(Modifier.height(10.dp))
                                LinearProgressIndicator(
                                    progress = { (st.sent.toFloat() / st.total).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                    color = NyagroColors.Sky600, trackColor = NyagroColors.Sky100,
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text("You can leave this screen. Files keep going while Nyagro is open. See Transfers for each file.", color = NyagroColors.Muted, fontSize = 12.sp)
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "Stop", color = NyagroColors.Sky600, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onStop() }.padding(vertical = 6.dp, horizontal = 4.dp),
                            )
                        } else {
                            Text(
                                st.message ?: if (st.folders.isEmpty()) "No folder is backed up yet." else "Ready to check your folders.",
                                color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                            )
                            Spacer(Modifier.height(10.dp))
                            GradientButton("Sync now", onClick = onSync, modifier = Modifier.fillMaxWidth(), enabled = st.folders.any { it.enabled })
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        Modifier.fillMaxWidth().raised(RoundedCornerShape(22.dp), 12.dp).padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Sync in the background", color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(
                                "About every 30 minutes, even when Nyagro is closed. Follows your Wi-Fi only and Charging settings. " +
                                    "Some phones stop this unless you allow it in Settings > Keep transfers running.",
                                color = NyagroColors.Muted, fontSize = 12.sp, lineHeight = 17.sp,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        NSwitch(background, onBackground)
                    }
                    Spacer(Modifier.height(16.dp))
                    st.folders.forEach { f ->
                        FolderCard(f, onToggle = { on -> scope.launch { engine.setEnabled(f.id, on) } }, onTwoWay = { on -> scope.launch { engine.setTwoWay(f.id, on) } }, onDeletes = { on -> scope.launch { engine.setSyncDeletes(f.id, on) } }, onRemove = { removing = f })
                        Spacer(Modifier.height(10.dp))
                    }
                    GradientButton("Add a folder", onClick = { addError = null; adding = true }, modifier = Modifier.fillMaxWidth(), icon = IconKind.FolderPlus)
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
    if (adding) {
        AddFolderDialog(
            error = addError,
            onDismiss = { adding = false },
            onAdd = { path, cloud, existing ->
                scope.launch {
                    val err = engine.addFolder(path, cloud, existing)
                    if (err == null) { adding = false; onSync() } else addError = err
                }
            },
        )
    }
    removing?.let { f ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Stop syncing this folder?") },
            text = { Text("Files already in the cloud stay there. Nyagro just stops checking ${f.path.substringAfterLast('/')}.") },
            confirmButton = { TextButton(onClick = { removing = null; scope.launch { engine.removeFolder(f.id) } }) { Text("Stop", color = NyagroColors.Danger) } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun FolderCard(f: FolderInfo, onToggle: (Boolean) -> Unit, onTwoWay: (Boolean) -> Unit, onDeletes: (Boolean) -> Unit, onRemove: () -> Unit) {
    Column(Modifier.fillMaxWidth().raised(RoundedCornerShape(22.dp), 12.dp).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(f.path.substringAfterLast('/'), color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(f.path, color = NyagroColors.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            NSwitch(f.enabled, onToggle)
        }
        Spacer(Modifier.height(8.dp))
        Text("Cloud folder: ${f.cloud}", color = NyagroColors.Ink, fontSize = 13.sp)
        Text(if (f.synced == 1) "1 file in sync" else "${f.synced} files in sync", color = NyagroColors.Muted, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Bring new cloud files here", color = NyagroColors.Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text("Off: this folder only uploads", color = NyagroColors.Muted, fontSize = 11.sp)
            }
            NSwitch(f.twoWay, onTwoWay)
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Sync deletions", color = NyagroColors.Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text("Off: deleting a file never removes the other copy", color = NyagroColors.Muted, fontSize = 11.sp)
            }
            NSwitch(f.syncDeletes, onDeletes)
        }
        Text(
            "Stop syncing", color = NyagroColors.Danger, fontWeight = FontWeight.Bold, fontSize = 13.sp,
            modifier = Modifier.padding(top = 6.dp).clip(RoundedCornerShape(10.dp)).clickable { onRemove() }.padding(vertical = 6.dp, horizontal = 2.dp),
        )
    }
}

@Composable
private fun AddFolderDialog(error: String?, onDismiss: () -> Unit, onAdd: (String, String, Boolean) -> Unit) {
    val context = LocalContext.current
    val roots = remember { PhoneAccess.allRoots(context) }
    var current by remember { mutableStateOf<File?>(null) }
    var chosen by remember { mutableStateOf<File?>(null) }
    var cloud by remember { mutableStateOf("") }
    var existing by remember { mutableStateOf(false) }
    val picked = chosen
    if (picked == null) {
        val quick = remember {
            listOf("DCIM/Camera", "Pictures/Screenshots", "DCIM/Screenshots", "Download", "Pictures")
                .map { File(PhoneAccess.root, it) }.filter { it.isDirectory }
        }
        val here = current
        val rows: List<File> = if (here == null) roots else (here.listFiles { f -> f.isDirectory && !f.name.startsWith(".") && f.name != "Android" } ?: emptyArray())
            .sortedBy { it.name.lowercase() }
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Choose a folder") },
            text = {
                Column {
                    Text(here?.path ?: "Pick a folder to back up", color = NyagroColors.Muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(Modifier.heightIn(max = 300.dp)) {
                        if (here != null) {
                            item {
                                FolderRow("Up", null) { current = if (roots.any { it.path == here.path }) null else here.parentFile }
                            }
                        } else if (quick.isNotEmpty()) {
                            items(quick, key = { "q" + it.path }) { q ->
                                FolderRow(q.path.removePrefix(PhoneAccess.root.path + "/"), "Quick pick") { current = q }
                            }
                        }
                        items(rows, key = { it.path }) { d ->
                            FolderRow(
                                if (here == null) (if (d.path == PhoneAccess.root.path) "Phone storage" else "SD card or USB (${d.name})") else d.name,
                                null,
                            ) { current = d }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = here != null && roots.none { it.path == here.path }, onClick = {
                    chosen = here
                    cloud = here?.name.orEmpty()
                }) { Text("Use this folder") }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        )
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Sync this folder") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(picked.path, color = NyagroColors.Muted, fontSize = 12.sp)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = cloud, onValueChange = { cloud = it }, singleLine = true,
                        label = { Text("Folder name in your cloud") },
                        shape = NyagroFieldShape, colors = nyagroFieldColors(), modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    ModeRow(!existing, "Only new files", "Files added or changed from now on, on the phone or in the cloud folder") { existing = false }
                    ModeRow(existing, "Also files already here", "Sends what is on the phone and brings what is in that cloud folder. It can take a long time.") { existing = true }
                    if (error != null) Text(error, color = NyagroColors.Danger, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                }
            },
            confirmButton = { TextButton(onClick = { onAdd(picked.path, cloud, existing) }) { Text("Start") } },
            dismissButton = { TextButton(onClick = { chosen = null }) { Text("Back") } },
        )
    }
}

@Composable
private fun FolderRow(title: String, sub: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onClick() }.padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NIcon(IconKind.Folder, NyagroColors.Sky600, Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = NyagroColors.Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, color = NyagroColors.Muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun ModeRow(selected: Boolean, title: String, sub: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onClick() }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = onClick, colors = RadioButtonDefaults.colors(selectedColor = NyagroColors.Sky600))
        Column(Modifier.weight(1f)) {
            Text(title, color = NyagroColors.Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(sub, color = NyagroColors.Muted, fontSize = 12.sp)
        }
    }
}
