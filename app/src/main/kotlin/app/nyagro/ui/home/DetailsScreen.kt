package app.nyagro.ui.home

import android.graphics.Bitmap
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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.nyagro.storage.ByteFormat
import app.nyagro.transfer.FileItem
import app.nyagro.ui.components.IconKind
import app.nyagro.ui.components.NIcon
import app.nyagro.ui.components.RoundIconButton
import app.nyagro.ui.components.typeStyle
import app.nyagro.ui.theme.NyagroColors
import app.nyagro.ui.theme.PageKind
import app.nyagro.ui.theme.pageBackground
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Everything about one file: preview, actions, how it is stored, and what Telegram can see. */
@Composable
fun FileDetails(
    file: FileItem,
    loadThumb: suspend (String) -> Bitmap?,
    starred: Boolean,
    onToggleStar: () -> Unit,
    onClose: () -> Unit,
    onOpen: (() -> Unit)?,
    onSave: () -> Unit,
    onMove: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val kind = when {
        file.mime.startsWith("video/") -> "Video"
        file.mime.startsWith("image/") -> "Photo"
        file.mime.startsWith("audio/") -> "Audio"
        else -> "File"
    }
    val previewBrush = when (kind) {
        "Video" -> Brush.linearGradient(listOf(Color(0xFF9AB4F4), Color(0xFF3446B8)))
        "Photo" -> Brush.linearGradient(listOf(Color(0xFFBFE3FF), Color(0xFF5BB0F2)))
        "Audio" -> Brush.linearGradient(listOf(Color(0xFFC9B8F4), Color(0xFF7A3FD1)))
        else -> Brush.linearGradient(listOf(Color(0xFFDDEBF7), Color(0xFF9DB8D3)))
    }
    val added = SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(file.createdAtMillis))
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(
            Modifier
                .fillMaxSize()
                .pageBackground(PageKind.Top)
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp),
        ) {
            Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundIconButton(IconKind.Back, "Back", onClose)
                Spacer(Modifier.weight(1f))
                RoundIconButton(if (starred) IconKind.StarFill else IconKind.Star, if (starred) "Remove star" else "Add star", onToggleStar, tint = if (starred) Color(0xFFF2B01E) else NyagroColors.Ink)
            }
            Spacer(Modifier.height(8.dp))
            val shape = RoundedCornerShape(28.dp)
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .shadow(18.dp, shape, clip = false, ambientColor = Color(0x403446B8), spotColor = Color(0x663446B8))
                    .clip(shape)
                    .background(previewBrush)
                    .then(if (onOpen != null) Modifier.clickable { onOpen() } else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                if (file.hasThumb) ThumbImage(file.id, true, "", loadThumb, Modifier.fillMaxSize())
                if (kind == "Video" || kind == "Audio") {
                    Box(
                        Modifier.size(66.dp).shadow(12.dp, RoundedCornerShape(33.dp)).clip(RoundedCornerShape(33.dp)).background(Color(0xF0FFFFFF)),
                        contentAlignment = Alignment.Center,
                    ) { NIcon(if (kind == "Video") IconKind.Play else IconKind.Music, NyagroColors.Sky600, Modifier.size(30.dp)) }
                }
                Row(
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(14.dp)
                        .height(30.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(Color(0xE6FFFFFF))
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NIcon(IconKind.Lock, Color(0xFF0B3A66), Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Decrypted on this phone only", color = Color(0xFF0B3A66), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(file.name, color = NyagroColors.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 21.sp, lineHeight = 27.sp, letterSpacing = (-0.4).sp)
            Text("$kind · ${ByteFormat.size(file.size)} · Added $added", color = NyagroColors.Muted, fontSize = 13.sp, lineHeight = 18.sp)
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionTile("Download", IconKind.CircleDown, NyagroColors.Sky600, Modifier.weight(1f), onSave)
                ActionTile("Move", IconKind.Folder, NyagroColors.Sky600, Modifier.weight(1f), onMove)
                ActionTile("Rename", IconKind.File, NyagroColors.Sky600, Modifier.weight(1f), onRename)
                ActionTile("Delete", IconKind.Trash, NyagroColors.Danger, Modifier.weight(1f), onDelete)
            }
            Spacer(Modifier.height(14.dp))
            val card = RoundedCornerShape(22.dp)
            Column(
                Modifier.fillMaxWidth().clip(card).background(Color.White).border(1.dp, Color(0xFFE3EEF9), card).padding(horizontal = 18.dp, vertical = 6.dp),
            ) {
                KeyValue("Folder", when {
                    file.folder.isEmpty() -> "Home"
                    file.folder.startsWith(".vault") -> "Private vault"
                    else -> file.folder.substringAfterLast('/')
                })
                KeyValue("Chunks", if (file.parts == 1) "1 × up to 16 MB" else "${file.parts} × up to 16 MB")
                KeyValue("Encryption", "AES-256-GCM")
                KeyValue("Integrity", "Checked every time you open it", accent = true)
                KeyValue("Key version", "v1")
            }
            Spacer(Modifier.height(12.dp))
            val dash = Color(0xFFB9D6F2)
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(card)
                    .background(Color(0xFFF4F9FF))
                    .drawBehind {
                        drawRoundRect(
                            dash, cornerRadius = CornerRadius(22.dp.toPx()),
                            style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))),
                        )
                    }
                    .padding(horizontal = 18.dp, vertical = 12.dp),
            ) {
                Text("What Telegram can see", color = Color(0xFF0B3A66), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Seen("File name", "none")
                        Seen("Preview", "none")
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Seen("Type", "binary blob")
                        Seen("Caption", "empty")
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionTile(label: String, icon: IconKind, tint: Color, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier
            .height(62.dp)
            .shadow(6.dp, shape, clip = false, ambientColor = Color(0x1F1573CF), spotColor = Color(0x331573CF))
            .clip(shape)
            .background(Color.White)
            .border(1.dp, Color(0xFFE3EEF9), shape)
            .clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        NIcon(icon, tint, Modifier.size(21.dp))
        Spacer(Modifier.height(5.dp))
        Text(label, color = if (tint == NyagroColors.Danger) tint else NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 12.sp)
    }
}

@Composable
private fun KeyValue(key: String, value: String, accent: Boolean = false) {
    Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(key, color = NyagroColors.Muted, fontWeight = FontWeight.Medium, fontSize = 14.sp, modifier = Modifier.weight(1f))
        if (accent) NIcon(IconKind.Check, NyagroColors.Sky600, Modifier.size(15.dp))
        if (accent) Spacer(Modifier.width(5.dp))
        Text(value, color = if (accent) NyagroColors.Sky600 else NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}

@Composable
private fun Seen(label: String, value: String) {
    Text(
        buildAnnotatedString {
            append("$label ")
            withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = NyagroColors.Ink)) { append(value) }
        },
        color = NyagroColors.Muted, fontSize = 13.sp, lineHeight = 18.sp,
    )
}
