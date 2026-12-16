package app.nyagro.ui.restore

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import app.nyagro.ui.components.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.ui.components.NyagroLogoTile
import app.nyagro.ui.components.PrimaryButton
import app.nyagro.ui.theme.NyagroColors

/** What the restore step is doing, as shown to the person. */
sealed interface RestoreState {
    /** Waiting for the recovery key. [error] is set after a wrong attempt. */
    data class AskKey(val error: String? = null) : RestoreState

    /** The key was accepted; the list of files is being read back from the channel. */
    data class Reading(val found: Int) : RestoreState

    /** Reading the files failed. The key itself was accepted, so this can simply be retried. */
    data class Failed(val message: String) : RestoreState
}

@Composable
fun RestoreScreen(
    state: RestoreState,
    onSubmit: (String) -> Unit,
    onRetry: () -> Unit,
    onStartFresh: () -> Unit,
    onEdit: () -> Unit,
) {
    var text by remember { mutableStateOf("") }
    var confirmFresh by remember { mutableStateOf(false) }
    val working = state is RestoreState.Reading
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
    ) {
        NyagroLogoTile(52.dp)
        Spacer(Modifier.height(20.dp))
        Text("Welcome back", style = MaterialTheme.typography.headlineLarge, color = NyagroColors.Ink)
        Spacer(Modifier.height(10.dp))
        Text(
            "We found your private Nyagro storage in this Telegram account. Enter the recovery key you saved when you first set up Nyagro. It unlocks your files on this phone. The key is never sent anywhere.",
            style = MaterialTheme.typography.bodyLarge,
            color = NyagroColors.Muted,
        )
        Spacer(Modifier.height(20.dp))
        OutlinedTextField(
            value = text,
            onValueChange = {
                text = it
                if (state is RestoreState.AskKey && state.error != null) onEdit()
            },
            label = { Text("Recovery key") },
            placeholder = { Text("XXXXX-XXXXX-XXXXX-XXXXX-XXXXX-XXXX") },
            enabled = !working,
            isError = state is RestoreState.AskKey && state.error != null,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            modifier = Modifier.fillMaxWidth(),
            shape = app.nyagro.ui.components.NyagroFieldShape,
            colors = app.nyagro.ui.components.nyagroFieldColors(),
        )
        val shown = when (state) {
            is RestoreState.AskKey -> state.error
            is RestoreState.Failed -> state.message
            else -> null
        }
        if (shown != null) {
            Spacer(Modifier.height(12.dp))
            Text(shown, color = NyagroColors.Danger, fontSize = 14.sp)
        }
        Spacer(Modifier.height(20.dp))
        when (state) {
            is RestoreState.Failed -> PrimaryButton("Try again", onClick = onRetry)
            else -> PrimaryButton(
                "Unlock my files",
                onClick = { onSubmit(text) },
                enabled = text.isNotBlank(),
                loading = working,
            )
        }
        if (state is RestoreState.Reading) {
            Spacer(Modifier.height(12.dp))
            Text(
                if (state.found == 0) "Reading your files from Telegram…" else "Reading your files from Telegram… ${state.found} found",
                color = NyagroColors.Muted,
                fontSize = 14.sp,
            )
        }
        if (!working) {
            Spacer(Modifier.height(12.dp))
            Text(
                "I don't have my recovery key",
                color = NyagroColors.Sky600,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { confirmFresh = true }
                    .padding(vertical = 14.dp),
            )
        }
    }
    if (confirmFresh) {
        AlertDialog(
            onDismissRequest = { confirmFresh = false },
            title = { Text("Start with new storage?") },
            text = {
                Text(
                    "Without the recovery key nobody can open the old files, not even us. You can start with new, empty storage. " +
                        "The old encrypted files stay in your Telegram channel but stay locked.",
                )
            },
            confirmButton = { TextButton(onClick = { confirmFresh = false; onStartFresh() }) { Text("Start new storage", color = NyagroColors.Danger) } },
            dismissButton = { TextButton(onClick = { confirmFresh = false }) { Text("Go back") } },
        )
    }
}
