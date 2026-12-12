package app.nyagro.ui.home

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.transfer.FileItem
import app.nyagro.ui.theme.NyagroColors

/** Photos and videos only, newest first, as a grid of previews. */
@Composable
fun GalleryTab(
    files: List<FileItem>,
    loadThumb: suspend (String) -> Bitmap?,
    onOpenImage: (String) -> Unit,
    onPlay: (String) -> Unit,
) {
    val media = remember(files) {
        files.filter { it.mime.startsWith("image/") || it.mime.startsWith("video/") }.sortedByDescending { it.createdAtMillis }
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Text("Gallery", style = MaterialTheme.typography.headlineLarge, color = NyagroColors.Ink)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (media.isEmpty()) "Photos and videos you upload will show up here." else "${media.size} photo${if (media.size == 1) "" else "s"} and videos",
                    style = MaterialTheme.typography.bodyMedium,
                    color = NyagroColors.Muted,
                )
                Spacer(Modifier.height(12.dp))
            }
        }
        items(media, key = { it.id }) { f ->
            val video = f.mime.startsWith("video/")
            Box(
                Modifier
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(NyagroColors.Sky100)
                    .clickable { if (video) onPlay(f.id) else onOpenImage(f.id) },
            ) {
                ThumbImage(f.id, f.hasThumb, if (video) "VIDEO" else "IMG", loadThumb, Modifier.fillMaxSize())
                if (video) {
                    Text(
                        "▶", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
            }
        }
    }
}
