package app.nyagro.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import app.nyagro.ui.components.AlertDialog
import app.nyagro.ui.components.NyagroFieldShape
import app.nyagro.ui.components.nyagroFieldColors
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.security.VaultLock
import app.nyagro.security.VaultPrompt
import app.nyagro.ui.theme.NyagroColors
import kotlinx.coroutines.launch

/** The three small windows of the vault lock: choose, unlock, and forgot. */
@Composable
fun VaultLockDialogs(
    prompt: VaultPrompt,
    lockType: String,
    onSave: suspend (type: String, secret: String, again: String) -> String?,
    onUnlock: suspend (String) -> String?,
    onForgot: () -> Unit,
    onVerifyKey: suspend (String) -> String?,
    onDismiss: () -> Unit,
    fingerprint: Boolean = false,
    onFingerprint: () -> Unit = {},
) {
    when (prompt) {
        VaultPrompt.None -> Unit
        is VaultPrompt.Setup -> SetupDialog(prompt, onSave, onDismiss)
        VaultPrompt.Unlock -> UnlockDialog(lockType, onUnlock, onForgot, onDismiss, fingerprint, onFingerprint)
        VaultPrompt.Forgot -> ForgotDialog(onVerifyKey, onDismiss)
    }
}

@Composable
private fun SetupDialog(prompt: VaultPrompt.Setup, onSave: suspend (String, String, String) -> String?, onDismiss: () -> Unit) {
    var type by remember { mutableStateOf(VaultLock.PIN) }
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val pin = type == VaultLock.PIN
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(if (prompt.reset) "Choose a new vault lock" else if (prompt.change) "Change vault lock" else "Lock your private vault") },
        text = {
            Column {
                Text(
                    "Only you can open the vault in this app, with a PIN or a password you choose. It is separate from your phone's lock.",
                    color = NyagroColors.Muted, fontSize = 13.sp, lineHeight = 18.sp,
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFFE8F2FC)).padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    listOf(VaultLock.PIN to "PIN", VaultLock.PASSWORD to "Password").forEach { (t, label) ->
                        Box(
                            Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(17.dp))
                                .background(if (t == type) Color.White else Color.Transparent)
                                .clickable { type = t; first = ""; second = ""; error = null },
                            contentAlignment = Alignment.Center,
                        ) { Text(label, color = if (t == type) NyagroColors.Sky600 else NyagroColors.Muted, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                    }
                }
                Spacer(Modifier.height(10.dp))
                val opts = KeyboardOptions(keyboardType = if (pin) KeyboardType.NumberPassword else KeyboardType.Password)
                OutlinedTextField(
                    first, { first = if (pin) it.filter { c -> c.isDigit() }.take(8) else it }, singleLine = true,
                    label = { Text(if (pin) "New PIN (4 to 8 digits)" else "New password (6 or more)") },
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = opts, shape = NyagroFieldShape, colors = nyagroFieldColors(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    second, { second = if (pin) it.filter { c -> c.isDigit() }.take(8) else it }, singleLine = true,
                    label = { Text(if (pin) "Repeat PIN" else "Repeat password") },
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = opts, shape = NyagroFieldShape, colors = nyagroFieldColors(),
                )
                error?.let { Text(it, color = NyagroColors.Danger, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)) }
                Text(
                    "If you forget it, your recovery key can reset it. Keep the recovery key safe.",
                    color = NyagroColors.Muted, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    error = onSave(type, first, second)
                    busy = false
                }
            }) { Text(if (busy) "Saving…" else "Save", color = NyagroColors.Sky600) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun UnlockDialog(
    lockType: String,
    onUnlock: suspend (String) -> String?,
    onForgot: () -> Unit,
    onDismiss: () -> Unit,
    fingerprint: Boolean,
    onFingerprint: () -> Unit,
) {
    // Ask for the fingerprint once, as the window opens. The PIN stays below for when it does not work.
    androidx.compose.runtime.LaunchedEffect(fingerprint) { if (fingerprint) onFingerprint() }
    var secret by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val pin = lockType == VaultLock.PIN
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Unlock private vault") },
        text = {
            Column {
                OutlinedTextField(
                    secret, { secret = if (pin) it.filter { c -> c.isDigit() }.take(8) else it }, singleLine = true,
                    label = { Text(if (pin) "PIN" else "Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = if (pin) KeyboardType.NumberPassword else KeyboardType.Password), shape = NyagroFieldShape, colors = nyagroFieldColors(),
                )
                error?.let { Text(it, color = NyagroColors.Danger, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)) }
                if (fingerprint) {
                    Text(
                        "Use fingerprint", color = NyagroColors.Sky600, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                        modifier = Modifier.padding(top = 12.dp).clip(RoundedCornerShape(8.dp)).clickable { onFingerprint() }.padding(vertical = 4.dp),
                    )
                }
                Text(
                    if (pin) "Forgot PIN?" else "Forgot password?", color = NyagroColors.Sky600, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                    modifier = Modifier.padding(top = 12.dp).clip(RoundedCornerShape(8.dp)).clickable { onForgot() }.padding(vertical = 4.dp),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && secret.isNotEmpty(), onClick = {
                busy = true
                scope.launch {
                    error = onUnlock(secret)
                    secret = ""
                    busy = false
                }
            }) { Text("Unlock", color = NyagroColors.Sky600) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ForgotDialog(onVerifyKey: suspend (String) -> String?, onDismiss: () -> Unit) {
    var key by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Reset with recovery key") },
        text = {
            Column {
                Text(
                    "Type the recovery key you saved when you set up Nyagro. Then you can choose a new PIN or password. Your files are not changed.",
                    color = NyagroColors.Muted, fontSize = 13.sp, lineHeight = 18.sp,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    key, { key = it.uppercase() }, label = { Text("Recovery key") }, minLines = 2,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii), shape = NyagroFieldShape, colors = nyagroFieldColors(),
                )
                error?.let { Text(it, color = NyagroColors.Danger, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && key.isNotBlank(), onClick = {
                busy = true
                scope.launch {
                    error = onVerifyKey(key)
                    busy = false
                }
            }) { Text(if (busy) "Checking…" else "Continue", color = NyagroColors.Sky600) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } },
    )
}
