package app.nyagro.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.nyagro.ui.components.NyagroMark
import app.nyagro.ui.theme.NyagroColors
import app.nyagro.ui.theme.raised

/** Honest status screen until the storage channel and file engine are built. Nothing here is simulated. */
@Composable
fun ConnectedScreen(accountName: String) {
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
    ) {
        NyagroMark(Modifier.size(44.dp))
        Spacer(Modifier.height(20.dp))
        Text("Connected", style = MaterialTheme.typography.headlineLarge, color = NyagroColors.Ink)
        Spacer(Modifier.height(24.dp))
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            StatusCard("Encryption key", "Created on this device and protected by the Android Keystore.", done = true)
            StatusCard("Telegram account", if (accountName.isBlank()) "Signed in." else "Signed in as $accountName.", done = true)
            StatusCard("Storage channel", "Not created yet. This arrives in the next update.", done = false)
        }
    }
}

@Composable
private fun StatusCard(title: String, body: String, done: Boolean) {
    Column(
        Modifier
            .fillMaxWidth()
            .raised()
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            if (done) "DONE" else "PENDING",
            style = MaterialTheme.typography.labelSmall,
            color = if (done) NyagroColors.Ok else NyagroColors.Warn,
        )
        Text(title, style = MaterialTheme.typography.titleMedium, color = NyagroColors.Ink)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = NyagroColors.Muted)
    }
}
