package app.nyagro.ui.login

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import app.nyagro.telegram.AuthState
import app.nyagro.ui.components.NyagroMark
import app.nyagro.ui.components.PrimaryButton
import app.nyagro.ui.theme.NyagroColors

@Composable
fun LoginScreen(
    auth: AuthState,
    error: String?,
    onPhone: (String) -> Unit,
    onCode: (String) -> Unit,
    onPassword: (String) -> Unit,
    onEdit: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
    ) {
        NyagroMark(Modifier.size(44.dp))
        Spacer(Modifier.height(20.dp))
        AnimatedContent(
            targetState = auth,
            contentKey = { it::class },
            transitionSpec = {
                (fadeIn(tween(350)) + slideInVertically(tween(350)) { it / 12 }) togetherWith fadeOut(tween(150))
            },
            label = "loginStep",
        ) { state ->
            Column {
                when (state) {
                    AuthState.Starting, AuthState.Ready -> Info("Connecting to Telegram", "One moment.")
                    AuthState.TdlibNotBuilt -> Info(
                        "TDLib not bundled",
                        "This preview build does not include native TDLib. Push to GitHub Actions to build the full APK with TDLib.",
                    )
                    AuthState.MissingApiKeys -> Info(
                        "Telegram keys missing",
                        "This build has no Telegram API keys. Add TG_API_ID and TG_API_HASH as secrets in the GitHub repository settings, then run the build again.",
                    )
                    AuthState.PhoneNeeded -> Step(
                        title = "Connect Telegram",
                        body = "Your files are stored in a private Telegram channel of your own account. Enter your phone number with country code.",
                        label = "Phone number, e.g. +8801XXXXXXXXX",
                        keyboard = KeyboardType.Phone,
                        secret = false,
                        button = "Send code",
                        error = error,
                        onEdit = onEdit,
                        onSubmit = onPhone,
                    )
                    is AuthState.CodeNeeded -> Step(
                        title = "Enter the code",
                        body = "Telegram sent a login code to ${state.phone}. It usually arrives inside the Telegram app.",
                        label = "Code",
                        keyboard = KeyboardType.Number,
                        secret = false,
                        button = "Continue",
                        error = error,
                        onEdit = onEdit,
                        onSubmit = onCode,
                    )
                    is AuthState.PasswordNeeded -> Step(
                        title = "Two-step password",
                        body = if (state.hint.isBlank()) "Enter your Telegram two-step verification password." else "Hint: ${state.hint}",
                        label = "Password",
                        keyboard = KeyboardType.Password,
                        secret = true,
                        button = "Continue",
                        error = error,
                        onEdit = onEdit,
                        onSubmit = onPassword,
                    )
                    is AuthState.Unsupported -> Info(
                        "Not supported yet",
                        "Telegram asked for a step this version cannot handle (${state.what}). Please send this text to the developer.",
                    )
                    AuthState.Closed -> Info("Session closed", "Close and reopen the app.")
                }
            }
        }
    }
}

@Composable
private fun Info(title: String, body: String) {
    Column {
        Text(title, style = MaterialTheme.typography.headlineLarge, color = NyagroColors.Ink)
        Spacer(Modifier.height(10.dp))
        Text(body, style = MaterialTheme.typography.bodyLarge, color = NyagroColors.Muted)
    }
}

@Composable
private fun Step(
    title: String,
    body: String,
    label: String,
    keyboard: KeyboardType,
    secret: Boolean,
    button: String,
    error: String?,
    onEdit: () -> Unit,
    onSubmit: (String) -> Unit,
) {
    var text by remember { mutableStateOf("") }
    val canSubmit = text.isNotBlank()
    Column {
        Text(title, style = MaterialTheme.typography.headlineLarge, color = NyagroColors.Ink)
        Spacer(Modifier.height(10.dp))
        Text(body, style = MaterialTheme.typography.bodyLarge, color = NyagroColors.Muted)
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = text,
            onValueChange = {
                text = it
                if (error != null) onEdit()
            },
            label = { Text(label) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (canSubmit) onSubmit(text) }),
            modifier = Modifier.fillMaxWidth(),
        )
        if (error != null) {
            Spacer(Modifier.height(12.dp))
            Text(
                error,
                style = MaterialTheme.typography.bodyMedium,
                color = NyagroColors.Danger,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(NyagroColors.DangerBg)
                    .padding(12.dp),
            )
        }
        Spacer(Modifier.height(20.dp))
        PrimaryButton(button, onClick = { onSubmit(text) }, enabled = canSubmit)
    }
}
