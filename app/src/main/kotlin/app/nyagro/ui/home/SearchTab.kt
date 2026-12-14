package app.nyagro.ui.home

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.storage.ByteFormat
import app.nyagro.transfer.FileItem
import app.nyagro.transfer.NOTE_MIME
import app.nyagro.ui.components.IconChip
import app.nyagro.ui.components.PillChip
import app.nyagro.ui.components.ScreenTitle
import app.nyagro.ui.components.typeStyle
import app.nyagro.ui.theme.NyagroColors
import java.text.DateFormat
import java.util.Date

private enum class Kind(val label: String) { All("All"), Photos("Photos"), Videos("Videos"), Audio("Audio"), Docs("Docs") }

private fun FileItem.searchKind(): Kind = when {
    mime.startsWith("image/") -> Kind.Photos
    mime.startsWith("video/") -> Kind.Videos
    mime.startsWith("audio/") -> Kind.Audio
    else -> Kind.Docs
}

/** Search tab: find a stored file by name, optionally narrowed by type. Searches names only. */
@Composable
fun SearchTab(
    files: List<FileItem>,
    loadThumb: suspend (String) -> Bitmap?,
    onOpenFile: (FileItem) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(Kind.All) }
    val pool = remember(files) { files.filter { it.mime != NOTE_MIME } }
    val results = remember(pool, query, kind) {
        val q = query.trim()
        if (q.isEmpty()) emptyList()
        else pool
            .filter { kind == Kind.All || it.searchKind() == kind }
            .filter { it.name.contains(q, ignoreCase = true) }
            .sortedByDescending { it.createdAtMillis }
            .take(100)
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp)) {
        ScreenTitle("Search")
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search your files") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
        )
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Kind.entries.forEach { k -> PillChip(k.label, kind == k) { kind = k } }
        }
        Spacer(Modifier.height(12.dp))
        when {
            query.isBlank() -> Text(
                if (pool.isEmpty()) "Nothing stored yet." else "Type a name to search ${pool.size} files.",
                color = NyagroColors.Muted, fontSize = 14.sp,
            )
            results.isEmpty() -> Text("No files match.", color = NyagroColors.Muted, fontSize = 14.sp)
            else -> results.forEach { f ->
                val style = typeStyle(f.mime)
                Row(
                    Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(12.dp)).clickable { onOpenFile(f) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (f.hasThumb) {
                        ThumbImage(f.id, true, "", loadThumb, Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(style.bg))
                    } else {
                        IconChip(style.icon, style.fg, style.bg, size = 46.dp, iconSize = 22.dp, radius = 15.dp, bg2 = style.bg2)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(f.name, color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 20.sp, maxLines = 1)
                        Text(
                            "${ByteFormat.size(f.size)} · ${DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(f.createdAtMillis))}",
                            color = NyagroColors.Muted, fontSize = 12.sp, lineHeight = 16.sp,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
