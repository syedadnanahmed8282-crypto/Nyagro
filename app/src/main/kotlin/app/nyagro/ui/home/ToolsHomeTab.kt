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
import app.nyagro.ui.theme.GlassHeader
import app.nyagro.ui.theme.GlassList
import app.nyagro.ui.theme.LrDivider
import app.nyagro.ui.theme.LrRow
import app.nyagro.ui.theme.Tone
import app.nyagro.ui.theme.ToneChip
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.fillMaxHeight

/** The Tools tab, laid out like the design's Tools board. */
@Composable
fun ToolsHomeTab(
    onOpenTool: (String) -> Unit,
    onOpenGallery: () -> Unit,
    onOpenTransfers: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val usage = remember {
        try {
            val st = android.os.StatFs(android.os.Environment.getExternalStorageDirectory().path)
            val total = st.totalBytes
            Pair(total - st.availableBytes, total)
        } catch (e: Exception) { Pair(0L, 0L) }
    }
    val gb = 1024.0 * 1024.0 * 1024.0
    val usedTxt = String.format("%.1f GB", usage.first / gb)
    val totalTxt = String.format("%.0f GB", usage.second / gb)
    val frac = if (usage.second > 0) (usage.first.toFloat() / usage.second.toFloat()).coerceIn(0.02f, 1f) else 0.02f
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
        GlassHeader("Tools", "Free up space and manage files")
        Spacer(Modifier.height(14.dp))
        Column(Modifier.fillMaxWidth().raised(RoundedCornerShape(22.dp), 12.dp).clip(RoundedCornerShape(22.dp)).clickable { onOpenTool("Analyzer") }.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ToneChip(IconKind.Phone, Tone.Sky, size = 40.dp, radius = 20.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Storage analyzer", color = Color(0xFF16324F), fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 19.sp)
                    Text("See what is using space", color = Color(0xFF5F748A), fontSize = 12.sp, lineHeight = 16.sp)
                }
                NIcon(IconKind.Chevron, Color(0xFF9AA9BA), Modifier.size(18.dp))
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(usedTxt, color = Color(0xFF16324F), fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, lineHeight = 32.sp, letterSpacing = (-0.8).sp)
                Text("  of $totalTxt used", color = Color(0xFF5F748A), fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(bottom = 3.dp))
            }
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFFDCE8F4))) {
                Box(Modifier.fillMaxWidth(frac).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(Color(0xFF2A6AA3)))
            }
        }
        Spacer(Modifier.height(14.dp))
        GlassList {
            LrRow("Notes", "Private notes, encrypted like every file", { onOpenTool("Notes") }, chip = { ToneChip(IconKind.Note, Tone.Sand) })
            LrDivider()
            LrRow("Compress", "Shrink photos, then store the smaller copies", { onOpenTool("Compress") }, chip = { ToneChip(IconKind.Compress, Tone.Sky) })
        }
        SectionLabel("Clean up")
        GlassList {
            LrRow("Large files", "Over 50 MB, biggest first", { onOpenTool("Large") }, chip = { ToneChip(IconKind.File, Tone.Sky) })
            LrDivider()
            LrRow("Duplicates", "Identical copies using extra space", { onOpenTool("Duplicates") }, chip = { ToneChip(IconKind.Compress, Tone.Lilac) })
            LrDivider()
            LrRow("Recycle bin", "Restore or delete for good", { onOpenTool("Bin") }, chip = { ToneChip(IconKind.Trash, Tone.Rose) })
        }
        SectionLabel("Files")
        GlassList {
            LrRow("Hidden files", "Names that start with a dot", { onOpenTool("Hidden") }, chip = { ToneChip(IconKind.Lock, Tone.Sand) })
        }
        SectionLabel("More")
        GlassList {
            LrRow("Music", "Play the audio files you have stored", { onOpenTool("Music") }, chip = { ToneChip(IconKind.Music, Tone.Lilac) })
            LrDivider()
            LrRow("Photos & videos", "Everything visual in your cloud", { onOpenGallery() }, chip = { ToneChip(IconKind.Image, Tone.Mint) })
            LrDivider()
            LrRow("Transfers", "Uploads and downloads in progress", { onOpenTransfers() }, chip = { ToneChip(IconKind.Transfer, Tone.Sky) })
        }
        Spacer(Modifier.height(24.dp))
    }
}
