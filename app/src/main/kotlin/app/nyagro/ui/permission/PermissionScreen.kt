package app.nyagro.ui.permission

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.ui.components.IconKind
import app.nyagro.ui.components.NIcon
import app.nyagro.ui.components.IconChip
import app.nyagro.ui.theme.GlassButton
import app.nyagro.ui.theme.glass
import app.nyagro.ui.theme.riseIn
import app.nyagro.ui.theme.floating
import app.nyagro.ui.theme.popIn
import androidx.compose.ui.text.style.TextAlign
import app.nyagro.ui.theme.PageKind
import app.nyagro.ui.theme.pageBackground

private fun mediaPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= 34 -> arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
    )
    Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

/** Asks once for photo and video access. Documents are picked later with the system file picker. */
@Composable
fun PermissionScreen(onDone: () -> Unit) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onDone() }
    Box(Modifier.fillMaxSize().pageBackground(PageKind.Blobs).statusBarsPadding().navigationBarsPadding()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 150.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(40.dp))
            // glass tile with a sand folder chip and a small mint lock chip
            Box(Modifier.size(width = 240.dp, height = 220.dp).floating()) {
                Box(
                    Modifier.offset(20.dp, 20.dp).size(width = 200.dp, height = 170.dp).glass(48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    IconChip(IconKind.Folder, Color(0xFF6F5E22), Color(0xFFEEE7D1), size = 112.dp, iconSize = 54.dp, radius = 36.dp, bg2 = Color(0xFFE2D9B6))
                }
                Box(Modifier.offset(150.dp, 128.dp)) {
                    IconChip(IconKind.Lock, Color(0xFF2F6A5E), Color(0xFFD7EAE4), size = 64.dp, iconSize = 30.dp, radius = 22.dp, bg2 = Color(0xFFC3DED5))
                }
            }
            Spacer(Modifier.height(30.dp))
            Text(
                "One last thing.", modifier = Modifier.riseIn(150), color = Color(0xFF16324F), fontWeight = FontWeight.ExtraBold, fontSize = 28.sp,
                lineHeight = 34.sp, letterSpacing = (-0.6).sp, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "Allow access to your files so Nyagro can back up photos, videos and documents from this phone.",
                color = Color(0xFF3F5A75), fontSize = 15.sp, lineHeight = 23.sp, textAlign = TextAlign.Center,
                modifier = Modifier.riseIn(250).padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(28.dp))
            Column(Modifier.fillMaxWidth().riseIn(400), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                InfoRow(IconKind.Check, Color(0xFF86583A), Color(0xFFF0E1D4), Color(0xFFE6D0BE), "Only what you choose is uploaded")
                InfoRow(IconKind.Shield, Color(0xFF2F6A5E), Color(0xFFD7EAE4), Color(0xFFC3DED5), "Encrypted on this phone first")
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 44.dp).popIn(500),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            GlassButton("Allow access", onClick = { launcher.launch(mediaPermissions()) })
            Text(
                "Not now", color = Color(0xFF2A6AA3), fontWeight = FontWeight.Bold, fontSize = 15.sp,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { onDone() }.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun InfoRow(icon: IconKind, fg: Color, bg: Color, bg2: Color, text: String) {
    Row(Modifier.fillMaxWidth().glass(18.dp).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        IconChip(icon, fg, bg, size = 36.dp, iconSize = 18.dp, radius = 12.dp, bg2 = bg2)
        Spacer(Modifier.width(12.dp))
        Text(text, color = Color(0xFF16324F), fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}
