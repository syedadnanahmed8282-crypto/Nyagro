package app.nyagro.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.ui.components.IconKind
import app.nyagro.ui.components.NIcon
import app.nyagro.ui.components.ScreenTitle
import app.nyagro.ui.components.SectionLabel
import app.nyagro.ui.theme.NyagroColors
import app.nyagro.ui.theme.raised

/** The Tools tab: tools for your cloud, and tools for this phone's own storage. */
@Composable
fun ToolsHomeTab(
    onOpenTool: (String) -> Unit,
    onOpenGallery: () -> Unit,
    onOpenTransfers: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp)) {
        ScreenTitle("Tools")
        SectionLabel("Your cloud")
        ToolGroup {
            ToolRow(IconKind.Note, "Notes", "Private notes, encrypted like every file") { onOpenTool("Notes") }
            ToolDivider()
            ToolRow(IconKind.Music, "Music", "Play the audio files you have stored") { onOpenTool("Music") }
            ToolDivider()
            ToolRow(IconKind.Compress, "Compress", "Shrink photos, then store the smaller copies") { onOpenTool("Compress") }
            ToolDivider()
            ToolRow(IconKind.Image, "Photos & videos", "Everything visual in your cloud") { onOpenGallery() }
            ToolDivider()
            ToolRow(IconKind.Transfer, "Transfers", "Uploads and downloads in progress") { onOpenTransfers() }
            ToolDivider()
            ToolRow(IconKind.Settings, "Settings", "Account, security and transfers") { onOpenSettings() }
        }
        SectionLabel("On this phone")
        ToolGroup {
            ToolRow(IconKind.Phone, "Storage analyzer", "See what fills your phone") { onOpenTool("Analyzer") }
            ToolDivider()
            ToolRow(IconKind.File, "Large files", "Files over 50 MB, biggest first") { onOpenTool("Large") }
            ToolDivider()
            ToolRow(IconKind.Compress, "Duplicates", "Identical copies taking extra space") { onOpenTool("Duplicates") }
            ToolDivider()
            ToolRow(IconKind.Trash, "Recycle bin", "Restore or permanently delete") { onOpenTool("Bin") }
            ToolDivider()
            ToolRow(IconKind.Lock, "Hidden files", "Files and folders starting with a dot") { onOpenTool("Hidden") }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun ToolGroup(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().raised(RoundedCornerShape(22.dp), 12.dp).clip(RoundedCornerShape(22.dp))) { content() }
}

@Composable
private fun ToolDivider() {
    Box(Modifier.fillMaxWidth().padding(start = 66.dp).height(1.dp).background(Color(0xFFE8F1FA)))
}

@Composable
private fun ToolRow(icon: IconKind, title: String, sub: String, soon: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(64.dp).then(if (soon) Modifier else Modifier.clickable { onClick() }).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(38.dp).clip(RoundedCornerShape(19.dp)).background(Brush.verticalGradient(listOf(Color(0xFFF3F9FF), Color(0xFFC9E2FB)))),
            contentAlignment = Alignment.Center,
        ) { NIcon(icon, if (soon) NyagroColors.NavInactive else NyagroColors.Sky600, Modifier.size(20.dp)) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = if (soon) NyagroColors.Muted else NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(sub, color = NyagroColors.Muted, fontSize = 12.sp)
        }
        if (soon) {
            Text(
                "Soon", color = NyagroColors.Sky600, fontWeight = FontWeight.Bold, fontSize = 11.sp,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(NyagroColors.Sky100).padding(horizontal = 10.dp, vertical = 4.dp),
            )
        } else {
            NIcon(IconKind.Chevron, Color(0xFF9AA9BA), Modifier.size(18.dp))
        }
    }
}
