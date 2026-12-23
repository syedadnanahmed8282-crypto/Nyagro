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
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.Brush
import app.nyagro.ui.components.IconKind
import app.nyagro.ui.components.NIcon
import app.nyagro.ui.theme.GlassHeader
import app.nyagro.ui.theme.GlassList
import app.nyagro.ui.theme.LrDivider
import app.nyagro.ui.theme.LrRow
import app.nyagro.ui.theme.SearchShell
import app.nyagro.ui.theme.Tone
import app.nyagro.ui.theme.ToneChip
import app.nyagro.ui.theme.floating
import app.nyagro.ui.theme.riseIn
import app.nyagro.ui.theme.raised

private enum class Kind(val label: String) { All("All"), Photos("Photos"), Docs("Docs"), Videos("Videos"), Audio("Audio") }

private fun FileItem.searchKind(): Kind = when {
    mime.startsWith("image/") -> Kind.Photos
    mime.startsWith("video/") -> Kind.Videos
    mime.startsWith("audio/") -> Kind.Audio
    else -> Kind.Docs
}

private fun FileItem.kindLabel(): String = when {
    mime.startsWith("image/") -> "Photo"
    mime.startsWith("video/") -> "Video"
    mime.startsWith("audio/") -> "Audio"
    mime == "application/pdf" -> "PDF"
    else -> "File"
}

/** Search tab: find a stored file by name, optionally narrowed by type. Searches names only, on this phone. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchTab(
    files: List<FileItem>,
    loadThumb: suspend (String) -> Bitmap?,
    onOpenFile: (FileItem) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var kind by remember { mutableStateOf(Kind.All) }
    // Recent searches live in memory only: search words are never written to disk.
    val recent = remember { mutableStateListOf<String>() }
    fun rememberTerm(q: String) {
        val t = q.trim()
        if (t.isEmpty()) return
        recent.remove(t)
        recent.add(0, t)
        while (recent.size > 5) recent.removeAt(recent.lastIndex)
    }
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
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).imePadding().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 120.dp)) {
        Box(Modifier.riseIn(0)) { GlassHeader("Search") }
        Spacer(Modifier.height(6.dp))
        SearchShell(modifier = Modifier.riseIn(70)) {
            NIcon(IconKind.Search, Color(0xFF5F748A), Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) Text("Search files", color = Color(0xFF5F748A), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Color(0xFF16324F), fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
                    cursorBrush = SolidColor(Color(0xFF2A6AA3)),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { rememberTerm(query) }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (query.isNotEmpty()) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(20.dp)).clickable(onClickLabel = "Clear") { query = "" }, contentAlignment = Alignment.Center) {
                    NIcon(IconKind.Close, Color(0xFF5F748A), Modifier.size(18.dp))
                }
            }
        }
        if (query.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth().riseIn(140).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Kind.entries.forEach { k -> PillChip(k.label, kind == k) { kind = k } }
            }
        }
        when {
            query.isBlank() -> {
                if (recent.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 10.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("RECENT", color = Color(0xFF5F748A), fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.8.sp, modifier = Modifier.weight(1f))
                        Text("Clear all", color = Color(0xFF2A6AA3), fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.clickable { recent.clear() })
                    }
                    GlassList(Modifier.riseIn(120)) {
                        recent.forEachIndexed { i, r ->
                            if (i > 0) LrDivider()
                            LrRow(r, null, onClick = { query = r }, chip = { ToneChip(IconKind.Search, Tone.Sky) })
                        }
                    }
                } else {
                    Text(
                        if (pool.isEmpty()) "Nothing stored yet." else "Type a name to search ${pool.size} files.",
                        color = Color(0xFF5F748A), fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(start = 4.dp, top = 16.dp),
                    )
                }
            }
            results.isEmpty() -> {
                Box(Modifier.fillMaxWidth().padding(top = 48.dp).riseIn(100), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .floating()
                            .size(128.dp)
                            .raised(RoundedCornerShape(44.dp), 16.dp)
                            .clip(RoundedCornerShape(44.dp)),
                        contentAlignment = Alignment.Center,
                    ) { ToneChip(IconKind.Search, Tone.Lilac, size = 64.dp, radius = 22.dp, iconSize = 30.dp) }
                }
                Spacer(Modifier.height(26.dp))
                Text(
                    "No results for \"${query.trim()}\"", color = Color(0xFF16324F), fontWeight = FontWeight.ExtraBold, fontSize = 22.sp,
                    lineHeight = 28.sp, letterSpacing = (-0.5).sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Check the spelling or try a shorter word. Names are searched on this phone only.",
                    color = Color(0xFF5F748A), fontSize = 14.sp, lineHeight = 22.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                )
            }
            else -> {
                Spacer(Modifier.height(14.dp))
                GlassList(Modifier.riseIn(60)) {
                    results.forEachIndexed { i, f ->
                        if (i > 0) LrDivider()
                        val style = typeStyle(f.mime)
                        LrRow(
                            f.name,
                            f.kindLabel() + " · " + ByteFormat.size(f.size),
                            onClick = { rememberTerm(query); onOpenFile(f) },
                            chip = {
                                if (f.hasThumb) {
                                    ThumbImage(f.id, true, "", loadThumb, Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(style.bg))
                                } else {
                                    IconChip(style.icon, style.fg, style.bg, size = 40.dp, iconSize = 20.dp, radius = 13.dp, bg2 = style.bg2, lifted = false)
                                }
                            },
                        )
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    NIcon(IconKind.Lock, Color(0xFF5F748A), Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Searched on this phone. Names stay encrypted.", color = Color(0xFF5F748A), fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                }
            }
        }
    }
}
