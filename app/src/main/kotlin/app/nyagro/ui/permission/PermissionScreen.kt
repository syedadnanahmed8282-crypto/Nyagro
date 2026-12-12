package app.nyagro.ui.permission

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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
import app.nyagro.ui.onboarding.BigTitle
import app.nyagro.ui.onboarding.BodyText
import app.nyagro.ui.onboarding.BrandHeader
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

private val Blue = Color(0xFF1573CF)

/** Asks once for photo and video access. Documents are picked later with the system file picker. */
@Composable
fun PermissionScreen(onDone: () -> Unit) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onDone() }
    Box(Modifier.fillMaxSize().pageBackground(PageKind.Blobs).statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.height(10.dp))
            BrandHeader("Not now", onDone)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 110.dp)) {
                Spacer(Modifier.height(26.dp))
                FolderArt()
                Spacer(Modifier.height(32.dp))
                BigTitle("One last\nthing.")
                Spacer(Modifier.height(12.dp))
                BodyText("To show and back up your photos, videos and files, Nyagro needs access to your storage. You choose what gets uploaded, and you can change this anytime in Settings.")
            }
        }
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 24.dp, end = 24.dp, bottom = 28.dp)
                .fillMaxWidth()
                .height(60.dp)
                .shadow(18.dp, RoundedCornerShape(30.dp), clip = false, ambientColor = Color(0x661573CF), spotColor = Color(0xA61573CF))
                .clip(RoundedCornerShape(30.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF3A9AEE), Color(0xFF1260B8))))
                .clickable { launcher.launch(mediaPermissions()) },
            contentAlignment = Alignment.Center,
        ) { Text("Allow access", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
    }
}

/** An open folder with a photo, a video and a document leaning out of it, and a small lock. */
@Composable
private fun FolderArt() {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.size(width = 272.dp, height = 226.dp)) {
            val sky = Brush.verticalGradient(listOf(Color(0xFF8CC8F8), Color(0xFF4AA8F0)))
            Box(Modifier.offset(12.dp, 22.dp).size(92.dp, 34.dp).clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)).background(sky))
            Box(
                Modifier.offset(12.dp, 44.dp).size(248.dp, 150.dp)
                    .shadow(26.dp, RoundedCornerShape(22.dp), clip = false, ambientColor = Color(0x661573CF), spotColor = Color(0x991573CF))
                    .clip(RoundedCornerShape(22.dp)).background(sky),
            )
            // photo card
            Box(
                Modifier.offset(30.dp, 6.dp).graphicsLayer { rotationZ = -8f }.size(76.dp, 98.dp)
                    .shadow(10.dp, RoundedCornerShape(16.dp), clip = false)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFFFFE3C2), Color(0xFFF08A7A), Color(0xFF7A64D8)))),
            ) {
                Box(Modifier.offset(24.dp, 30.dp).size(26.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xE6FFF6E6)))
            }
            // video card
            Box(
                Modifier.offset(100.dp, 0.dp).size(74.dp, 104.dp)
                    .shadow(10.dp, RoundedCornerShape(16.dp), clip = false)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF2B3550), Color(0xFF0F1626)))),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(30.dp).clip(RoundedCornerShape(15.dp)).background(Color(0x33FFFFFF)), contentAlignment = Alignment.Center) {
                    PlayTriangle()
                }
            }
            // document card
            Column(
                Modifier.offset(166.dp, 10.dp).graphicsLayer { rotationZ = 8f }.size(76.dp, 98.dp)
                    .shadow(10.dp, RoundedCornerShape(16.dp), clip = false)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFE3EEFA))))
                    .padding(horizontal = 12.dp, vertical = 14.dp),
            ) {
                listOf(Color(0xFFB7D3EE) to 1f, Color(0xFFCFE2F5) to 0.8f, Color(0xFFCFE2F5) to 0.9f, Color(0xFFCFE2F5) to 0.6f).forEach { (c, w) ->
                    Box(Modifier.fillMaxWidth(w).height(6.dp).clip(RoundedCornerShape(3.dp)).background(c))
                    Spacer(Modifier.height(7.dp))
                }
            }
            // front of the folder
            Box(
                Modifier.offset(8.dp, 78.dp).size(256.dp, 128.dp)
                    .shadow(24.dp, RoundedCornerShape(24.dp), clip = false, ambientColor = Color(0x661573CF), spotColor = Color(0x991573CF))
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFFCBE6FD), Color(0xFF7DBFF5)))),
            ) {
                Column(Modifier.align(Alignment.BottomStart).padding(start = 20.dp, bottom = 20.dp)) {
                    Text("Your files", color = Color(0xFF0B3A66), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                    Text("Photos · Videos · Docs", color = Color(0xFF1B4F82), fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                }
            }
            // lock badge
            Box(
                Modifier.offset(222.dp, 2.dp).size(54.dp)
                    .shadow(14.dp, RoundedCornerShape(27.dp), clip = false)
                    .clip(RoundedCornerShape(27.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF1B5A9E), Color(0xFF0B3A66)))),
                contentAlignment = Alignment.Center,
            ) { NIcon(IconKind.Lock, Color.White, Modifier.size(24.dp)) }
        }
    }
}

@Composable
private fun PlayTriangle() {
    androidx.compose.foundation.Canvas(Modifier.size(14.dp)) {
        val p = androidx.compose.ui.graphics.Path().apply {
            moveTo(size.width * 0.3f, size.height * 0.15f)
            lineTo(size.width * 0.95f, size.height * 0.5f)
            lineTo(size.width * 0.3f, size.height * 0.85f)
            close()
        }
        drawPath(p, Color.White)
    }
}
