package app.nyagro.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.ui.components.AlertDialog
import app.nyagro.ui.components.NyagroFieldShape
import app.nyagro.ui.components.nyagroFieldColors
import app.nyagro.ui.theme.NyagroColors
import kotlinx.coroutines.launch

/**
 * Lets the person type the recovery key they saved and see whether it really opens their storage.
 * Nothing is changed and the key is not kept. It is the safe way to test the key before a new phone needs it.
 */
@Composable
fun RecoveryCheckDialog(onCheck: suspend (String) -> String?, onClose: () -> Unit) {
    var text by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<String?>(null) }
    var good by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        title = { Text("Check my recovery key") },
        text = {
            Column {
                Text("Type the recovery key you saved. Nyagro checks that it opens your storage. Nothing is changed and the key is not kept.")
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.uppercase(); result = null; good = false },
                    label = { Text("Recovery key") },
                    minLines = 2,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    shape = NyagroFieldShape,
                    colors = nyagroFieldColors(),
                )
                result?.let {
                    Text(
                        it, color = if (good) NyagroColors.Ok else NyagroColors.Danger, fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && text.isNotBlank(), onClick = {
                busy = true
                scope.launch {
                    val err = onCheck(text)
                    good = err == null
                    result = err ?: "Correct. This key will restore your files on a new phone."
                    busy = false
                }
            }) { Text(if (busy) "Checking…" else "Check", color = NyagroColors.Sky600) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onClose) { Text("Close") } },
    )
}
