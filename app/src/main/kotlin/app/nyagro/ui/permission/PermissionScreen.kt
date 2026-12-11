package app.nyagro.ui.permission

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.ui.components.NyagroMark
import app.nyagro.ui.components.PrimaryButton
import app.nyagro.ui.components.TypeTile
import app.nyagro.ui.theme.NyagroColors
import app.nyagro.ui.theme.raised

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
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        onDone()
    }
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NyagroMark(Modifier.size(32.dp))
            Spacer(Modifier.width(8.dp))
            Text("Nyagro", color = NyagroColors.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
            Spacer(Modifier.weight(1f))
            Text(
                "Not now",
                color = NyagroColors.Muted,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onDone)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
            Column(
                Modifier.fillMaxWidth().raised().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("Your files", color = NyagroColors.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    TypeTile("IMG", NyagroColors.Sky400, 48.dp)
                    TypeTile("VID", NyagroColors.Sky600, 48.dp)
                    TypeTile("DOC", NyagroColors.Navy, 48.dp)
                }
                Text("Photos · Videos · Docs", color = NyagroColors.Muted, fontSize = 14.sp)
            }
        }
        Column(Modifier.padding(horizontal = 24.dp)) {
            Text("One last\nthing.", style = MaterialTheme.typography.headlineLarge, color = NyagroColors.Ink)
            Spacer(Modifier.height(10.dp))
            Text(
                "To show and back up your photos, videos and files, Nyagro needs access to your storage. You choose what gets uploaded, and you can change this anytime in Settings.",
                style = MaterialTheme.typography.bodyLarge,
                color = NyagroColors.Muted,
            )
            Spacer(Modifier.height(20.dp))
            PrimaryButton("Allow access", onClick = { launcher.launch(mediaPermissions()) })
            Spacer(Modifier.height(16.dp))
        }
    }
}
