package app.nyagro.ui.lock

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.security.AppLock
import app.nyagro.security.PinResult
import app.nyagro.ui.components.NyagroFieldShape
import app.nyagro.ui.components.NyagroLogoTile
import app.nyagro.ui.components.PrimaryButton
import app.nyagro.ui.components.nyagroFieldColors
import app.nyagro.ui.theme.NyagroColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The lock screen. Types a PIN on the keypad, or touches the sensor when that is on. */
@Composable
fun AppUnlockScreen(
    biometric: Boolean,
    onFingerprint: () -> Unit,
    tryPin: suspend (String) -> PinResult,
    waitLeft: () -> Long,
    checkKey: suspend (String) -> String?,
    saveNewPin: suspend (String) -> String?,
    onUnlocked: () -> Unit,
) {
    var page by remember { mutableStateOf(UnlockPage.Enter) }
    var noKeyHint by remember { mutableStateOf(false) }
    when (page) {
        UnlockPage.Enter -> EnterPage(
            biometric = biometric,
            onFingerprint = onFingerprint,
            tryPin = tryPin,
            waitLeft = waitLeft,
            onForgot = { page = UnlockPage.Forgot },
            onUnlocked = onUnlocked,
        )
        UnlockPage.Forgot -> ScreenFrame(title = "Forgot your PIN?", subtitle = "Nyagro cannot reset your PIN", top = {
            Text(
                "The app PIN is only a lock on this phone. Nobody can reset it for you: not Nyagro and not Telegram support. There is no email or SMS reset.",
                color = NyagroColors.Muted, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "You can set a new PIN by proving you own the library with your recovery key. The vault PIN is separate and does not change.",
                color = NyagroColors.Muted, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center,
            )
            if (noKeyHint) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "Without your recovery key nobody can reset the PIN. Keep trying your PIN.",
                    color = NyagroColors.Danger, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                )
            }
        }) {
            PrimaryButton("Use my recovery key", onClick = { page = UnlockPage.Reset })
            Spacer(Modifier.height(6.dp))
            LinkText("I do not have my key") { noKeyHint = true }
            LinkText("Cancel") { noKeyHint = false; page = UnlockPage.Enter }
        }
        UnlockPage.Reset -> NewPinFlow(
            requireKey = true,
            checkKey = checkKey,
            save = saveNewPin,
            doneText = "Your new app PIN is ready. Your vault PIN is separate and unchanged.",
            onDone = onUnlocked,
            onCancel = { page = UnlockPage.Enter },
        )
    }
}

private enum class UnlockPage { Enter, Forgot, Reset }

@Composable
private fun EnterPage(
    biometric: Boolean,
    onFingerprint: () -> Unit,
    tryPin: suspend (String) -> PinResult,
    waitLeft: () -> Long,
    onForgot: () -> Unit,
    onUnlocked: () -> Unit,
) {
    var pin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var wait by remember { mutableStateOf(waitLeft()) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { if (biometric && wait == 0L) onFingerprint() }
    LaunchedEffect(wait > 0) {
        while (wait > 0) {
            delay(1000)
            wait = waitLeft()
            if (wait == 0L) message = null
        }
    }
    val waiting = wait > 0
    ScreenFrame(
        title = "Welcome back",
        subtitle = if (waiting) "Too many wrong tries." else if (biometric) "Touch the sensor or enter your PIN" else "Enter your PIN to unlock Nyagro",
        top = {
            Dots(pin.length, bad = message != null && !waiting)
            val shown = if (waiting) "Too many tries, wait $wait seconds" else message
            Text(
                shown ?: " ", color = NyagroColors.Danger, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 12.dp).height(20.dp),
            )
            Spacer(Modifier.height(10.dp))
            PinPad(enabled = !waiting && !busy, onDigit = { if (pin.length < AppLock.MAX) { pin += it; message = null } }, onDelete = { pin = pin.dropLast(1) })
        },
    ) {
        PrimaryButton("Unlock", enabled = pin.length >= AppLock.MIN && !busy && !waiting, loading = busy, onClick = {
            busy = true
            val entered = pin
            scope.launch {
                when (val r = tryPin(entered)) {
                    PinResult.Ok -> onUnlocked()
                    is PinResult.Wrong -> message = if (r.left == 1) "Wrong PIN. 1 try left." else "Wrong PIN. ${r.left} tries left."
                    is PinResult.Wait -> { wait = r.seconds; message = null }
                }
                pin = ""
                busy = false
            }
        })
        Spacer(Modifier.height(6.dp))
        if (biometric && !waiting) LinkText("Use fingerprint") { onFingerprint() }
        LinkText("Forgot PIN?") { onForgot() }
    }
}

/** Choose a new app PIN. With [requireKey] the recovery key is asked first, to prove the library is yours. */
@Composable
fun NewPinFlow(
    requireKey: Boolean,
    checkKey: suspend (String) -> String?,
    save: suspend (String) -> String?,
    doneText: String,
    onDone: () -> Unit,
    onCancel: () -> Unit,
) {
    var stage by remember { mutableStateOf(if (requireKey) NewStage.Key else NewStage.Create) }
    var first by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var key by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    when (stage) {
        NewStage.Key -> ScreenFrame(title = "Reset app PIN", subtitle = "Type your 29-character key", top = {
            OutlinedTextField(
                key, { key = it.uppercase(); message = null }, label = { Text("Recovery key") }, minLines = 2,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, keyboardType = KeyboardType.Ascii),
                shape = NyagroFieldShape, colors = nyagroFieldColors(), modifier = Modifier.fillMaxWidth(),
            )
            message?.let { Text(it, color = NyagroColors.Danger, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp)) }
            Text("The vault PIN is not changed by this.", color = NyagroColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
        }) {
            PrimaryButton("Check key", enabled = key.isNotBlank() && !busy, loading = busy, onClick = {
                busy = true
                scope.launch {
                    val err = checkKey(key)
                    key = ""
                    busy = false
                    if (err == null) stage = NewStage.Create else message = err
                }
            })
            LinkText("Cancel") { onCancel() }
        }
        NewStage.Create -> ScreenFrame(title = "Create app PIN", subtitle = "Choose 4 to 8 digits", top = {
            Dots(pin.length, bad = false)
            Text(message ?: " ", color = NyagroColors.Danger, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp).height(20.dp))
            Spacer(Modifier.height(10.dp))
            PinPad(enabled = true, onDigit = { if (pin.length < AppLock.MAX) { pin += it; message = null } }, onDelete = { pin = pin.dropLast(1) })
        }) {
            PrimaryButton("Continue", enabled = pin.length >= AppLock.MIN, onClick = { first = pin; pin = ""; message = null; stage = NewStage.Repeat })
            Text("The app PIN is separate from your vault PIN or password.", color = NyagroColors.Muted, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
            LinkText("Cancel") { onCancel() }
        }
        NewStage.Repeat -> ScreenFrame(title = "Repeat app PIN", subtitle = "Enter the same 4 to 8 digits again", top = {
            Dots(pin.length, bad = message != null)
            Text(message ?: " ", color = NyagroColors.Danger, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp).height(20.dp))
            Spacer(Modifier.height(10.dp))
            PinPad(enabled = !busy, onDigit = { if (pin.length < AppLock.MAX) { pin += it; message = null } }, onDelete = { pin = pin.dropLast(1) })
        }) {
            PrimaryButton("Save PIN", enabled = pin.length >= AppLock.MIN && !busy, loading = busy, onClick = {
                if (pin != first) {
                    message = "PINs do not match"
                    pin = ""
                    first = ""
                    stage = NewStage.Create
                } else {
                    busy = true
                    val chosen = pin
                    scope.launch {
                        val err = save(chosen)
                        busy = false
                        pin = ""
                        first = ""
                        if (err == null) stage = NewStage.Done else { message = err; stage = NewStage.Create }
                    }
                }
            })
            LinkText("Back") { pin = ""; first = ""; message = null; stage = NewStage.Create }
        }
        NewStage.Done -> ScreenFrame(title = "App PIN saved", subtitle = doneText, top = {}) {
            PrimaryButton("Back to Nyagro", onClick = onDone)
        }
    }
}

private enum class NewStage { Key, Create, Repeat, Done }

/** The full-screen version used from Settings. */
@Composable
fun NewPinScreen(
    requireKey: Boolean,
    checkKey: suspend (String) -> String?,
    save: suspend (String) -> String?,
    onClose: () -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        NewPinFlow(
            requireKey = requireKey,
            checkKey = checkKey,
            save = save,
            doneText = "Your new app PIN is ready. Your vault PIN is separate and unchanged.",
            onDone = onClose,
            onCancel = onClose,
        )
    }
}

@Composable
private fun ScreenFrame(
    title: String,
    subtitle: String,
    top: @Composable () -> Unit,
    bottom: @Composable () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.White)
            .statusBarsPadding().navigationBarsPadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(12.dp))
        NyagroLogoTile(76.dp)
        Spacer(Modifier.height(16.dp))
        Text(title, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, color = NyagroColors.Ink, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, fontSize = 14.sp, color = NyagroColors.Muted, textAlign = TextAlign.Center)
        Spacer(Modifier.height(22.dp))
        top()
        Spacer(Modifier.height(16.dp))
        bottom()
    }
}

@Composable
private fun LinkText(text: String, onClick: () -> Unit) {
    Text(
        text, color = NyagroColors.Sky600, fontWeight = FontWeight.Bold, fontSize = 14.sp,
        modifier = Modifier.padding(top = 6.dp).clip(RoundedCornerShape(8.dp)).clickable { onClick() }.padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

@Composable
private fun Dots(count: Int, bad: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        val total = maxOf(4, count)
        for (i in 0 until total) {
            val filled = i < count
            Box(
                Modifier.size(14.dp).clip(CircleShape).background(
                    when {
                        filled && bad -> androidx.compose.ui.graphics.Color(0xFFB5707F)
                        filled -> NyagroColors.Sky600
                        else -> androidx.compose.ui.graphics.Color(0xFFC8DBEC)
                    },
                ),
            )
        }
    }
}

@Composable
private fun PinPad(enabled: Boolean, onDigit: (String) -> Unit, onDelete: () -> Unit) {
    val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"))
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { d -> PadKey(Modifier.weight(1f), d, enabled) { onDigit(d) } }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Spacer(Modifier.weight(1f))
            PadKey(Modifier.weight(1f), "0", enabled) { onDigit("0") }
            PadKey(Modifier.weight(1f), "\u232B", enabled, label = "Delete") { onDelete() }
        }
    }
}

@Composable
private fun PadKey(modifier: Modifier, text: String, enabled: Boolean, label: String? = null, onClick: () -> Unit) {
    Box(
        modifier.height(62.dp).clip(RoundedCornerShape(20.dp)).background(NyagroColors.Mist)
            .clickable(enabled = enabled, onClickLabel = label) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, fontSize = 22.sp, fontWeight = FontWeight.Bold,
            color = if (enabled) NyagroColors.Ink else NyagroColors.NavInactive,
        )
    }
}
