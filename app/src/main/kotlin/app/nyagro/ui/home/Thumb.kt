package app.nyagro.ui.home

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.nyagro.ui.theme.NyagroColors

/** A file's preview picture, loaded when it scrolls into view. Shows a plain tag while it loads or if there is none. */
@Composable
fun ThumbImage(
    hex: String,
    hasThumb: Boolean,
    tag: String,
    loadThumb: suspend (String) -> Bitmap?,
    modifier: Modifier = Modifier,
) {
    val bmp by produceState<Bitmap?>(initialValue = null, hex, hasThumb) {
        value = if (hasThumb) loadThumb(hex) else null
    }
    Box(modifier.run { this }, contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) {
            Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Text(tag, color = NyagroColors.Sky600, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}
