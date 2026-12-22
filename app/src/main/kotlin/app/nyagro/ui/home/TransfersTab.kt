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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.storage.ByteFormat
import app.nyagro.transfer.UploadItem
import app.nyagro.transfer.UploadStatus
import app.nyagro.ui.components.IconKind
import app.nyagro.ui.components.NIcon
import app.nyagro.ui.components.ScreenTitle
import app.nyagro.ui.theme.NyagroColors

private enum class Dir(val label: String) { Up("Uploads"), Down("Downloads") }
private enum class Show(val label: String) { All("All"), Active("Active"), Failed("Failed") }

private fun UploadItem.active() = status == UploadStatus.Queued || status == UploadStatus.Encrypting || status == UploadStatus.Uploading

/** Uploads and downloads: one big card for what is moving now, then a row per file. */
@Composable
fun TransfersTab(uploads: List<UploadItem>, onDismiss: (String) -> Unit, onRetry: (String) -> Unit, onCancel: (String) -> Unit = {}, onPause: (String) -> Unit = {}) {
    var dir by remember { mutableStateOf(Dir.Up) }
    var show by remember { mutableStateOf(Show.All) }
    val inDir = uploads.filter { (it.download) == (dir == Dir.Down) }
    val nActive = inDir.count { it.active() }
    val nFailed = inDir.count { it.status == UploadStatus.Failed }
    val list = when (show) {
        Show.All -> inDir
        Show.Active -> inDir.filter { it.active() }
        Show.Failed -> inDir.filter { it.status == UploadStatus.Failed }
    }
    val hero = list.firstOrNull { it.status == UploadStatus.Uploading || it.status == UploadStatus.Encrypting }
    val rest = list.filter { it !== hero }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        ScreenTitle("Transfers")
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(21.dp)).background(Color(0xFFE8F2FC)).padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Dir.entries.forEach { d ->
                Box(
                    Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(18.dp))
                        .background(if (d == dir) Color.White else Color.Transparent)
                        .clickable { dir = d },
                    contentAlignment = Alignment.Center,
                ) { Text(d.label, color = if (d == dir) NyagroColors.Sky600 else NyagroColors.Muted, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Show.entries.forEach { s ->
                val n = when (s) { Show.All -> inDir.size; Show.Active -> nActive; Show.Failed -> nFailed }
                val on = s == show
                Text(
                    "${s.label} $n",
                    color = if (on) Color.White else NyagroColors.Sky600,
                    fontWeight = FontWeight.Bold, fontSize = 13.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (on) NyagroColors.Sky600 else Color.White)
                        .border(1.dp, if (on) NyagroColors.Sky600 else Color(0xFFD4E6F8), RoundedCornerShape(18.dp))
                        .clickable { show = s }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        if (list.isEmpty()) {
            Text(
                if (dir == Dir.Up) "Nothing is uploading. Files you add show up here with their progress."
                else "Nothing is downloading. Files you save to your phone show up here.",
                color = NyagroColors.Muted, fontSize = 14.sp, lineHeight = 20.sp,
            )
        }
        if (hero != null) {
            HeroCard(hero, onCancel, onPause)
            Spacer(Modifier.height(12.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            rest.forEach { TransferRow(it, onDismiss, onRetry, onCancel) }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun HeroCard(u: UploadItem, onCancel: (String) -> Unit, onPause: (String) -> Unit) {
    val pct = if (u.totalBytes > 0) (u.doneBytes * 100 / u.totalBytes).toInt().coerceIn(0, 100) else 0
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .shadow(14.dp, shape, clip = false, ambientColor = Color(0x332C6396), spotColor = Color(0x552C6396))
            .clip(shape)
            .background(Color.White)
            .border(1.dp, Color(0xFFE1EDF8), shape)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(NyagroColors.Sky100),
                contentAlignment = Alignment.Center,
            ) { NIcon(if (u.download) IconKind.Download else IconKind.Upload, NyagroColors.Sky600, Modifier.size(22.dp)) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(u.name, color = NyagroColors.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${ByteFormat.size(u.doneBytes)} of ${ByteFormat.size(u.totalBytes)}", color = NyagroColors.Muted, fontSize = 12.sp)
            }
            Text("$pct%", color = NyagroColors.Sky600, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
        }
        Spacer(Modifier.height(14.dp))
        val cells = 25
        val filled = pct * cells / 100
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            for (i in 0 until cells) {
                Box(
                    Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(3.dp)).background(
                        when {
                            i < filled -> NyagroColors.Sky600
                            i == filled -> Color(0xFF7FBDF3)
                            else -> Color(0xFFE4EEF8)
                        },
                    ),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            if (u.paused) "Paused. Tap Resume to continue." else if (u.status == UploadStatus.Encrypting) "Encrypting on this phone" else if (u.download) "Downloading and decrypting" else "Sending encrypted pieces to Telegram",
            color = NyagroColors.Muted, fontSize = 12.sp,
        )
        if (!u.download) {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (u.paused) "Resume" else "Pause", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                    modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(NyagroColors.Sky600).clickable { onPause(u.id) }.padding(horizontal = 14.dp, vertical = 8.dp),
                )
                Text(
                    "Cancel", color = Color(0xFF8F4A5B), fontWeight = FontWeight.Bold, fontSize = 12.sp,
                    modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Color(0xFFEDDDE1)).clickable { onCancel(u.id) }.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun TransferRow(u: UploadItem, onDismiss: (String) -> Unit, onRetry: (String) -> Unit, onCancel: (String) -> Unit) {
    data class Look(val icon: IconKind, val fg: Color, val bg: Color, val textColor: Color, val text: String)
    val look = when (u.status) {
        UploadStatus.Failed -> Look(IconKind.CircleX, Color(0xFF8F4A5B), Color(0xFFEDDDE1), Color(0xFF8F4A5B), u.note ?: "Failed")
        UploadStatus.Done -> Look(IconKind.CircleCheck, Color(0xFF0F7B5F), Color(0xFFE4F6EF), Color(0xFF5F748A), if (u.download) "Saved to your phone" else "Uploaded · encrypted")
        UploadStatus.Queued -> Look(IconKind.CircleClock, Color(0xFF6F5E22), Color(0xFFEEE7D1), Color(0xFF8A5300), u.note ?: "Waiting")
        else -> Look(IconKind.CircleClock, Color(0xFF6F5E22), Color(0xFFEEE7D1), Color(0xFF8A5300), u.note ?: "Working")
    }
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().height(60.dp).clip(shape).background(Color.White).border(1.dp, Color(0xFFE4EEF8), shape).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(look.bg), contentAlignment = Alignment.Center) {
            NIcon(look.icon, look.fg, Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(u.name, color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(look.text, color = look.textColor, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (u.status == UploadStatus.Failed) {
            Text(
                "Retry", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(NyagroColors.Sky600).clickable { onRetry(u.id) }.padding(horizontal = 14.dp, vertical = 8.dp),
            )
            Spacer(Modifier.width(6.dp))
        }
        if (u.active() && !u.download) {
            Box(Modifier.size(32.dp).clip(RoundedCornerShape(16.dp)).clickable { onCancel(u.id) }, contentAlignment = Alignment.Center) {
                NIcon(IconKind.Close, Color(0xFF8F4A5B), Modifier.size(16.dp))
            }
        }
        if (u.status == UploadStatus.Failed || u.status == UploadStatus.Done) {
            Box(Modifier.size(32.dp).clip(RoundedCornerShape(16.dp)).clickable { onDismiss(u.id) }, contentAlignment = Alignment.Center) {
                NIcon(IconKind.Close, NyagroColors.NavInactive, Modifier.size(16.dp))
            }
        }
    }
}
