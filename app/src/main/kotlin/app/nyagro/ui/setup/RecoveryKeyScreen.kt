package app.nyagro.ui.setup

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.os.PersistableBundle
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.ui.components.CheckDot
import app.nyagro.ui.components.NyagroMark
import app.nyagro.ui.components.PrimaryButton
import app.nyagro.ui.theme.NyagroColors
import app.nyagro.ui.theme.raised

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun RecoveryKeyScreen(recoveryText: String, onConfirm: () -> Unit) {
    val context = LocalContext.current
    var saved by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }

    // Block screenshots and the recents thumbnail while the key is on screen.
    DisposableEffect(Unit) {
        val window = context.findActivity()?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }

    val groups = recoveryText.split("-").filter { it.isNotEmpty() }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
    ) {
        NyagroMark(Modifier.size(44.dp))
        Spacer(Modifier.height(20.dp))
        Text("Save your recovery key", style = MaterialTheme.typography.headlineLarge, color = NyagroColors.Ink)
        Spacer(Modifier.height(10.dp))
        Text(
            "This key is the only way to open your files on a new phone. It is created on this device and " +
                "never sent anywhere, so nobody, including us, can recover it for you.",
            style = MaterialTheme.typography.bodyLarge,
            color = NyagroColors.Muted,
        )
        Spacer(Modifier.height(24.dp))

        Column(
            Modifier
                .fillMaxWidth()
                .raised()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("RECOVERY KEY", style = MaterialTheme.typography.labelSmall, color = NyagroColors.Sky600)
            groups.chunked(2).forEachIndexed { row, pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEachIndexed { col, g ->
                        Column(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(NyagroColors.Sky100.copy(alpha = 0.6f))
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            Text("${row * 2 + col + 1}", fontSize = 10.sp, color = NyagroColors.NavInactive, fontWeight = FontWeight.Bold)
                            Text(g, fontFamily = FontFamily.Monospace, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = NyagroColors.Ink, letterSpacing = 1.sp)
                        }
                    }
                }
            }
            Text(
                if (copied) "Copied. Paste it into a password manager, then clear the clipboard." else "Copy key",
                color = NyagroColors.Sky600,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                        copyKey(context, recoveryText)
                        copied = true
                    }
                    .padding(vertical = 6.dp),
            )
        }

        Spacer(Modifier.height(16.dp))
        Text(
            "Write it down or keep it in a password manager. If you lose this key and this phone, your files cannot be decrypted.",
            style = MaterialTheme.typography.bodyMedium,
            color = NyagroColors.Warn,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(NyagroColors.WarnBg)
                .padding(14.dp),
        )

        Spacer(Modifier.height(24.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { saved = !saved }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CheckDot(saved, onToggle = { saved = !saved })
            Text("I have saved my recovery key somewhere safe", style = MaterialTheme.typography.bodyLarge, color = NyagroColors.Ink)
        }
        Spacer(Modifier.height(16.dp))
        PrimaryButton("Continue", onClick = onConfirm, enabled = saved && recoveryText.isNotEmpty())
    }
}

private fun copyKey(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText("Nyagro recovery key", text)
    if (Build.VERSION.SDK_INT >= 33) {
        // Asks the system to hide the value in the clipboard preview.
        clip.description.extras = PersistableBundle().apply {
            putBoolean("android.content.extra.IS_SENSITIVE", true)
        }
    }
    cm.setPrimaryClip(clip)
}
