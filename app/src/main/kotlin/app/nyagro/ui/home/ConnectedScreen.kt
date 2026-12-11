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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.nyagro.telegram.ChannelState
import app.nyagro.ui.components.NyagroMark
import app.nyagro.ui.components.PrimaryButton
import app.nyagro.ui.theme.NyagroColors
import app.nyagro.ui.theme.raised

private enum class Status(val label: String, val color: Color) {
    Done("DONE", NyagroColors.Ok),
    Working("WORKING", NyagroColors.Sky600),
    Pending("PENDING", NyagroColors.Warn),
    Failed("FAILED", NyagroColors.Danger),
}

/** Honest status screen until the file engine is built. Nothing here is simulated. */
@Composable
fun ConnectedScreen(accountName: String, channel: ChannelState, onRetry: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
    ) {
        NyagroMark(Modifier.size(44.dp))
        Spacer(Modifier.height(20.dp))
        Text("Connected", style = MaterialTheme.typography.headlineLarge, color = NyagroColors.Ink)
        Spacer(Modifier.height(24.dp))
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            StatusCard("Encryption key", "Created on this phone and protected by the Android Keystore.", Status.Done)
            StatusCard("Recovery key", "Confirmed by you. It is not stored on this phone.", Status.Done)
            StatusCard("Telegram account", if (accountName.isBlank()) "Signed in." else "Signed in as $accountName.", Status.Done)
            when (channel) {
                ChannelState.Idle -> StatusCard("Private storage channel", "Waiting to start.", Status.Pending)
                ChannelState.Working -> StatusCard("Private storage channel", "Creating your private channel in Telegram.", Status.Working)
                ChannelState.Ready -> StatusCard(
                    "Private storage channel",
                    "Ready. It is muted and archived in Telegram. Please do not delete it, your files will live there.",
                    Status.Done,
                )
                is ChannelState.Failed -> {
                    StatusCard("Private storage channel", channel.message, Status.Failed)
                    PrimaryButton("Try again", onClick = onRetry)
                }
            }
            StatusCard("Upload and download", "Not built yet. This arrives in the next update.", Status.Pending)
        }
    }
}

@Composable
private fun StatusCard(title: String, body: String, status: Status) {
    Column(
        Modifier
            .fillMaxWidth()
            .raised()
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(status.label, style = MaterialTheme.typography.labelSmall, color = status.color)
        Text(title, style = MaterialTheme.typography.titleMedium, color = NyagroColors.Ink)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = NyagroColors.Muted)
    }
}
