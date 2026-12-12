package app.nyagro.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.nyagro.transfer.UploadItem
import app.nyagro.ui.components.ScreenTitle
import app.nyagro.ui.theme.NyagroColors

/** Everything that is uploading, downloading or recently finished. */
@Composable
fun TransfersTab(uploads: List<UploadItem>, onDismiss: (String) -> Unit, onRetry: (String) -> Unit) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        ScreenTitle("Transfers")
        Spacer(Modifier.height(8.dp))
        if (uploads.isEmpty()) {
            Text(
                "Nothing is transferring. Uploads and downloads show up here with their progress.",
                style = MaterialTheme.typography.bodyMedium,
                color = NyagroColors.Muted,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                uploads.forEach { UploadCard(it, onDismiss, onRetry) }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
