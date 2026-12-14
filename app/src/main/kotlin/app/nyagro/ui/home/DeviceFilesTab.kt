package app.nyagro.ui.home

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.ui.components.GradientButton
import app.nyagro.ui.components.IconKind
import app.nyagro.ui.components.NIcon
import app.nyagro.ui.components.ScreenTitle
import app.nyagro.ui.theme.NyagroColors
import app.nyagro.ui.theme.raised

/**
 * The Files tab is for this phone's own files. Browsing them is not built yet,
 * so for now it offers the system file picker, which stores a chosen file in the cloud.
 */
@Composable
fun DeviceFilesTab(storageReady: Boolean, onPick: (Uri, String) -> Unit) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) onPick(uri, "")
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
        ScreenTitle("Files")
        Spacer(Modifier.height(16.dp))
        Column(
            Modifier.fillMaxWidth().raised(RoundedCornerShape(26.dp), 14.dp).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            NIcon(IconKind.Phone, NyagroColors.Sky600, Modifier.size(40.dp))
            Spacer(Modifier.height(12.dp))
            Text("Browsing this phone is coming later", color = NyagroColors.Ink, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold, fontSize = 17.sp)
            Spacer(Modifier.height(6.dp))
            Text(
                "For now, pick any file with the system file picker and Nyagro will encrypt it and store it in your cloud.",
                color = NyagroColors.Muted, fontSize = 14.sp, lineHeight = 21.sp,
            )
            Spacer(Modifier.height(16.dp))
            GradientButton("Pick a file to upload", onClick = { picker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth(), icon = IconKind.Upload, enabled = storageReady)
        }
    }
}
