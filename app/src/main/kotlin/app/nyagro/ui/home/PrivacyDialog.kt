package app.nyagro.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.ui.components.AlertDialog
import app.nyagro.ui.theme.NyagroColors

private val privacyParts = listOf(
    "Who makes it" to "Nyagro is made by Ahmed Rasel. It has no server of its own: your phone talks straight to Telegram.",
    "Your files" to "Every file is encrypted on this phone (AES-256) before it is sent to your own private Telegram channel. " +
        "The key stays on this phone. Telegram can only see random data, how big the pieces are and when they were sent.",
    "What Nyagro collects" to "Nyagro itself collects nothing: no account, no ads, no tracking of its own. Your file list, previews, " +
        "settings and keys are kept on this phone only.",
    "Telegram" to "You sign in with Telegram's own library. Your phone number and login code go to Telegram only. " +
        "What Telegram keeps is covered by Telegram's privacy policy.",
    "Libraries it uses" to "Face grouping uses Google's ML Kit on this phone. ML Kit may send technical and usage numbers to Google, " +
        "never your photos.",
    "Permissions" to "Files and media access shows and uploads what you choose. Notifications show transfer progress. " +
        "The battery setting is optional and only keeps transfers running.",
    "Folder sync" to "Only the phone folders you choose are synced. If you allow it, Nyagro checks them about every 30 minutes, even when the app is closed, " +
        "and sends new files encrypted to your private channel. You can turn this off on the Folder sync screen.",
    "People (faces)" to "Faces are found and grouped on this phone and never uploaded. \"Delete People data\" removes them.",
    "Recovery key" to "Only you hold it. Nyagro cannot recover your files if you lose both the key and your Telegram account.",
    "Deleting" to "Deleting a file removes its pieces from your channel. Uninstalling the app removes everything stored on this phone. " +
        "Deleting the channel in Telegram deletes your files for good.",
)

/** A plain-language summary of what the app does with data. */
@Composable
fun PrivacyDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Privacy policy") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                privacyParts.forEach { (head, body) ->
                    Text(head, color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
                    Text(body, color = NyagroColors.Muted, fontSize = 13.sp, lineHeight = 19.sp)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
