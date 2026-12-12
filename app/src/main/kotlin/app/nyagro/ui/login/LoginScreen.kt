package app.nyagro.ui.login

import android.content.Context
import android.telephony.TelephonyManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.telegram.AuthState
import app.nyagro.telegram.Countries
import app.nyagro.telegram.Country
import app.nyagro.telegram.PhoneFormat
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
    onChangeNumber: () -> Unit,
) {
    BackHandler(enabled = auth is AuthState.CodeNeeded || auth is AuthState.PasswordNeeded) { onChangeNumber() }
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
                    AuthState.MissingApiKeys -> Info(
                        "Telegram keys missing",
                        "This build has no Telegram API keys. Add TG_API_ID and TG_API_HASH as secrets in the GitHub repository settings, then run the build again.",
                    )
                    AuthState.PhoneNeeded -> PhoneStep(error = error, onEdit = onEdit, onSubmit = onPhone)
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
                        backLabel = "Use a different number",
                        onBack = onChangeNumber,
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
                        backLabel = "Use a different number",
                        onBack = onChangeNumber,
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
private fun ErrorBox(error: String) {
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

/** Best guess of the person's country: SIM, then network, then phone language region, then Bangladesh. */
private fun guessCountry(context: Context): Country {
    val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    val candidates = listOf(tm?.simCountryIso, tm?.networkCountryIso, java.util.Locale.getDefault().country)
    for (iso in candidates) {
        Countries.byIso(iso?.takeIf { it.isNotBlank() })?.let { return it }
    }
    return Countries.byIso("BD") ?: Countries.all().first()
}

@Composable
private fun PhoneStep(error: String?, onEdit: () -> Unit, onSubmit: (String) -> Unit) {
    val context = LocalContext.current
    var country by remember { mutableStateOf(guessCountry(context)) }
    var number by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    val canSubmit = number.count { it.isDigit() } >= 5
    var busy by remember(error) { mutableStateOf(false) }
    LaunchedEffect(busy) {
        if (busy) {
            delay(30_000)
            busy = false
        }
    }
    fun submit() {
        if (busy) return
        if (error != null) onEdit()
        busy = true
        onSubmit(PhoneFormat.full(country.dial, number))
    }

    Column {
        Text("Connect Telegram", style = MaterialTheme.typography.headlineLarge, color = NyagroColors.Ink)
        Spacer(Modifier.height(10.dp))
        Text(
            "Your files are stored in a private Telegram channel of your own account. Choose your country and enter your phone number.",
            style = MaterialTheme.typography.bodyLarge,
            color = NyagroColors.Muted,
        )
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .height(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(NyagroColors.Sky100.copy(alpha = 0.6f))
                    .clickable { picking = true }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(country.flag, fontSize = 22.sp)
                Spacer(Modifier.width(8.dp))
                Text("+${country.dial}", fontWeight = FontWeight.Bold, color = NyagroColors.Ink, fontSize = 16.sp)
                Spacer(Modifier.width(6.dp))
                Text("▾", color = NyagroColors.Muted, fontSize = 14.sp)
            }
            Spacer(Modifier.width(10.dp))
            OutlinedTextField(
                value = number,
                onValueChange = {
                    number = it.filter { c -> c.isDigit() || c == ' ' || c == '+' || c == '-' }
                    if (error != null) onEdit()
                },
                label = { Text("Phone number") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (canSubmit) submit() }),
                modifier = Modifier.weight(1f),
            )
        }
        if (error != null) {
            Spacer(Modifier.height(12.dp))
            ErrorBox(error)
        }
        Spacer(Modifier.height(20.dp))
        PrimaryButton("Send code", onClick = { submit() }, enabled = canSubmit, loading = busy)
    }

    if (picking) {
        CountrySheet(
            onPick = {
                country = it
                picking = false
                if (error != null) onEdit()
            },
            onDismiss = { picking = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CountrySheet(onPick: (Country) -> Unit, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    val all = remember { Countries.all() }
    val shown = remember(query) {
        val q = query.trim().removePrefix("+").lowercase()
        if (q.isEmpty()) all else all.filter { it.name.lowercase().contains(q) || it.dial.startsWith(q) || it.iso.lowercase() == q }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = Color.White) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
        ) {
            Text("Choose your country", style = MaterialTheme.typography.headlineMedium, color = NyagroColors.Ink)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Search country or code") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(shown, key = { it.iso }) { c ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onPick(c) }
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(c.flag, fontSize = 22.sp)
                        Spacer(Modifier.width(12.dp))
                        Text(c.name, Modifier.weight(1f), color = NyagroColors.Ink, fontSize = 16.sp)
                        Text("+${c.dial}", color = NyagroColors.Muted, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                }
            }
        }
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
    backLabel: String? = null,
    onBack: (() -> Unit)? = null,
) {
    var text by remember { mutableStateOf("") }
    val canSubmit = text.isNotBlank()
    var busy by remember(error) { mutableStateOf(false) }
    LaunchedEffect(busy) {
        if (busy) {
            delay(30_000)
            busy = false
        }
    }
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
            ErrorBox(error)
        }
        Spacer(Modifier.height(20.dp))
        PrimaryButton(
            button,
            onClick = {
                if (!busy) {
                    if (error != null) onEdit()
                    busy = true
                    onSubmit(text)
                }
            },
            enabled = canSubmit,
            loading = busy,
        )
        if (backLabel != null && onBack != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                backLabel,
                color = NyagroColors.Sky600,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onBack() }
                    .padding(vertical = 14.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}
