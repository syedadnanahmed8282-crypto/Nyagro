package app.nyagro.ui.home

import android.os.StatFs
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.device.PhoneAccess
import app.nyagro.storage.ByteFormat
import app.nyagro.transfer.FileItem
import app.nyagro.ui.components.AlertDialog
import app.nyagro.ui.components.Lang
import app.nyagro.ui.theme.NyagroColors

/**
 * Everything the new Settings rows, the Hide action and the save buttons need, in one piece.
 * Defaults do nothing, so a screen can be shown without any of it.
 */
data class PrefsUi(
    val saveTarget: String = "internal",
    val onSaveTarget: (String) -> Unit = {},
    val language: String = "en",
    val onLanguage: (String) -> Unit = {},
    val hiddenIds: Set<String> = emptySet(),
    val hiddenFiles: List<FileItem> = emptyList(),
    val onHideFile: (String) -> Unit = {},
    val onShowFile: (String) -> Unit = {},
    val hiddenPeople: Set<Int> = emptySet(),
    val onHidePerson: (Int) -> Unit = {},
    val onShowAllPeople: () -> Unit = {},
    /** Saves into the Nyagro folder of Downloads. Returns false when the system picker must be used instead. */
    val onSaveDirect: (List<String>) -> Boolean = { false },
    val vaultConfigured: Boolean = false,
    val vaultFingerprintOn: Boolean = false,
    val vaultFingerprintAvailable: Boolean = false,
    val onVaultFingerprint: (Boolean) -> Unit = {},
)

private class Volume(val used: Long, val total: Long)

private fun volumeOf(path: java.io.File): Volume? = try {
    val st = StatFs(path.path)
    val total = st.blockCountLong * st.blockSizeLong
    Volume(total - st.availableBlocksLong * st.blockSizeLong, total)
} catch (_: Exception) {
    null
}

private fun usedText(v: Volume?): String =
    if (v == null) "" else "${ByteFormat.size(v.used)} of ${ByteFormat.size(v.total)} used"

@Composable
private fun ChoiceRow(title: String, hint: String, picked: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .background(if (picked) NyagroColors.Sky100 else NyagroColors.Mist, shape)
            .border(1.dp, if (picked) NyagroColors.Sky600 else NyagroColors.Line, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(20.dp).border(2.dp, if (picked) NyagroColors.Sky600 else NyagroColors.NavInactive, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (picked) Box(Modifier.size(10.dp).background(NyagroColors.Sky600, CircleShape))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(Lang.t(title), color = if (enabled) NyagroColors.Ink else NyagroColors.Muted, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            if (hint.isNotEmpty()) Text(Lang.t(hint), color = NyagroColors.Muted, fontSize = 12.sp)
        }
    }
}

/** "Save downloads to": the phone's own storage or the SD card. */
@Composable
fun SaveToDialog(current: String, onApply: (String) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val sdRoot = remember { PhoneAccess.removableRoots(ctx).firstOrNull() }
    val internal = remember { volumeOf(PhoneAccess.root) }
    val sd = remember { sdRoot?.let { volumeOf(it) } }
    var pick by remember { mutableStateOf(if (current == "sd" && sdRoot != null) "sd" else "internal") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Lang.t("Save downloads to")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ChoiceRow("Internal storage", usedText(internal), pick == "internal") { pick = "internal" }
                ChoiceRow(
                    "SD card", if (sdRoot == null) "No SD card found" else usedText(sd), pick == "sd",
                    enabled = sdRoot != null,
                ) { pick = "sd" }
                Text("Files go into the Nyagro folder inside Downloads.", color = NyagroColors.Muted, fontSize = 12.sp)
            }
        },
        confirmButton = { TextButton(onClick = { onApply(pick) }) { Text(Lang.t("Apply"), color = NyagroColors.Sky600) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(Lang.t("Cancel")) } },
    )
}

@Composable
fun LanguageDialog(current: String, onApply: (String) -> Unit, onDismiss: () -> Unit) {
    var pick by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Lang.t("Language")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ChoiceRow("English", "", pick == "en") { pick = "en" }
                ChoiceRow("বাংলা", "Bengali", pick == "bn") { pick = "bn" }
                Text(
                    "Titles, buttons and Settings change now. Other screens follow in a later update.",
                    color = NyagroColors.Muted, fontSize = 12.sp,
                )
            }
        },
        confirmButton = { TextButton(onClick = { onApply(pick) }) { Text(Lang.t("Apply"), color = NyagroColors.Sky600) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(Lang.t("Cancel")) } },
    )
}

/** A save that could not go where it was meant to, with the way out. */
@Composable
fun SaveProblemDialog(title: String, message: String, canUseInternal: Boolean, onInternal: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Lang.t(title)) },
        text = { Text(message, color = NyagroColors.Muted, fontSize = 14.sp, lineHeight = 20.sp) },
        confirmButton = {
            if (canUseInternal) TextButton(onClick = onInternal) { Text(Lang.t("Save to internal storage"), color = NyagroColors.Sky600) }
            else TextButton(onClick = onDismiss) { Text(Lang.t("Close"), color = NyagroColors.Sky600) }
        },
        dismissButton = if (canUseInternal) ({ TextButton(onClick = onDismiss) { Text(Lang.t("Cancel")) } }) else null,
    )
}

/** Files and people the person hid, each with a way to show them again. */
@Composable
fun HiddenItemsDialog(
    files: List<FileItem>,
    peopleCount: Int,
    onShowFile: (String) -> Unit,
    onShowPeople: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Lang.t("Hidden items")) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                if (files.isEmpty() && peopleCount == 0) {
                    Text("Nothing is hidden.", color = NyagroColors.Muted, fontSize = 14.sp)
                }
                files.take(30).forEach { f ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(f.name, Modifier.weight(1f), color = NyagroColors.Ink, fontSize = 14.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        TextButton(onClick = { onShowFile(f.id) }) { Text(Lang.t("Show"), color = NyagroColors.Sky600) }
                    }
                }
                if (files.size > 30) Text("and ${files.size - 30} more", color = NyagroColors.Muted, fontSize = 12.sp)
                if (peopleCount > 0) {
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("$peopleCount hidden ${if (peopleCount == 1) "person" else "people"}", Modifier.weight(1f), color = NyagroColors.Ink, fontSize = 14.sp)
                        TextButton(onClick = onShowPeople) { Text(Lang.t("Show"), color = NyagroColors.Sky600) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(Lang.t("Close"), color = NyagroColors.Sky600) } },
    )
}
