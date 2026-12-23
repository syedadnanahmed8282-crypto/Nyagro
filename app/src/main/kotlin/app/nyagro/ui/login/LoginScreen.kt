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
import app.nyagro.ui.components.NyagroLogoTile
import app.nyagro.ui.components.PrimaryButton
import app.nyagro.ui.theme.NyagroColors
import app.nyagro.ui.theme.pageBackground
import app.nyagro.ui.theme.PageKind
import app.nyagro.ui.components.NIcon
import app.nyagro.ui.components.IconKind
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.RowScope
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.style.TextAlign
import app.nyagro.ui.components.IconChip
import app.nyagro.ui.components.RoundIconButton
import app.nyagro.ui.theme.GlassButton
import app.nyagro.ui.theme.glass
import app.nyagro.ui.theme.riseIn
import app.nyagro.ui.theme.floating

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
            .pageBackground(PageKind.Blobs)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 24.dp),
    ) {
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
                    is AuthState.CodeNeeded -> CodeStep(phone = state.phone, error = error, onEdit = onEdit, onSubmit = onCode, onBack = onChangeNumber)
                    is AuthState.PasswordNeeded -> PasswordStep(hint = state.hint, error = error, onEdit = onEdit, onSubmit = onPassword, onBack = onChangeNumber)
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

private val LoginInk = Color(0xFF16324F)
private val LoginSecondary = Color(0xFF3F5A75)
private val LoginMuted = Color(0xFF5F748A)
private val LoginBlue = Color(0xFF2A6AA3)

@Composable
private fun StepPill(text: String) {
    Box(
        Modifier.height(34.dp).glass(17.dp).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = LoginBlue, fontWeight = FontWeight.SemiBold, fontSize = 13.sp) }
}

/** Step 1 header: logo tile, name, "Step 1 of 3". */
@Composable
private fun BrandRow(step: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.floating(4.dp)) { NyagroLogoTile(44.dp) }
        Spacer(Modifier.width(12.dp))
        Text("Nyagro", color = LoginInk, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f))
        StepPill(step)
    }
}

/** Steps 2 and 3 header: round back button and "Step n of 3". */
@Composable
private fun BackRow(step: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        RoundIconButton(IconKind.Back, "Back", onBack)
        StepPill(step)
    }
}

@Composable
private fun Overline(text: String) {
    Text(text.uppercase(), color = LoginMuted, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 0.9.sp)
}

/** The design's ".fld": 54dp white field, optional focus ring, optional error ring. */
@Composable
private fun Fld(
    modifier: Modifier = Modifier,
    focused: Boolean = true,
    bad: Boolean = false,
    padH: androidx.compose.ui.unit.Dp = 16.dp,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    val ring = if (bad) Color(0x33B5707F) else Color(0x384E96D3)
    val line = if (bad) Color(0xFFB5707F) else if (focused) Color(0xFF3A7DB9) else Color(0xFFDCE9F6)
    val width = if (bad || focused) 1.5.dp else 1.dp
    val inner = RoundedCornerShape(16.dp)
    Row(
        modifier
            .height(54.dp)
            .drawBehind {
                if (bad || focused) {
                    val g = 4.dp.toPx()
                    drawRoundRect(
                        ring,
                        topLeft = Offset(-g, -g),
                        size = Size(size.width + 2 * g, size.height + 2 * g),
                        cornerRadius = CornerRadius(20.dp.toPx()),
                    )
                }
            }
            .clip(inner)
            .background(Color.White)
            .border(width, line, inner)
            .padding(horizontal = padH),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun FieldError(error: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        NIcon(IconKind.CircleX, Color(0xFF8F4A5B), Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        Text(error, color = Color(0xFF8F4A5B), fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 16.sp)
    }
}

@Composable
private fun Info(title: String, body: String) {
    Column {
        BrandRow("Nyagro")
        Spacer(Modifier.height(24.dp))
        Column(Modifier.fillMaxWidth().glass().padding(16.dp)) {
            Text(title, color = LoginInk, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.5).sp)
            Spacer(Modifier.height(8.dp))
            Text(body, color = LoginSecondary, fontSize = 15.sp, lineHeight = 23.sp)
        }
    }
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
        BrandRow("Step 1 of 3")
        Spacer(Modifier.height(24.dp))
        Text("Welcome to\nNyagro", color = LoginInk, fontWeight = FontWeight.ExtraBold, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-1).sp, modifier = Modifier.riseIn(100))
        Spacer(Modifier.height(10.dp))
        Text(
            modifier = Modifier.riseIn(200),
            text = "Sign in with Telegram. Every file is encrypted on this phone before it is stored.",
            color = LoginSecondary, fontSize = 15.sp, lineHeight = 23.sp,
        )
        Spacer(Modifier.height(22.dp))
        Column(Modifier.fillMaxWidth().riseIn(250).glass().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Overline("Phone number")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Fld(Modifier.clickable { picking = true }, focused = false, bad = false, padH = 12.dp) {
                    Text(country.iso.uppercase(), color = LoginSecondary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Spacer(Modifier.width(6.dp))
                    Text("+${country.dial}", color = LoginInk, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Spacer(Modifier.width(6.dp))
                    Text("▾", color = LoginMuted, fontSize = 12.sp)
                }
                Fld(Modifier.weight(1f), focused = true, bad = error != null) {
                    BasicTextField(
                        value = number,
                        onValueChange = {
                            number = it.filter { c -> c.isDigit() || c == ' ' || c == '+' || c == '-' }
                            if (error != null) onEdit()
                        },
                        singleLine = true,
                        textStyle = TextStyle(color = LoginInk, fontSize = 17.sp, fontWeight = FontWeight.Bold),
                        cursorBrush = SolidColor(Color(0xFF3A7DB9)),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { if (canSubmit) submit() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            if (error != null) {
                FieldError(error)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NIcon(IconKind.Phone, LoginMuted, Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("The login code arrives in your Telegram app.", color = LoginMuted, fontWeight = FontWeight.Medium, fontSize = 12.sp)
                }
            }
            GlassButton("Send code", onClick = { submit() }, enabled = canSubmit, loading = busy)
            Text(
                "Your files live in your own Telegram account. If it is banned or deleted, they cannot be recovered.",
                color = Color(0xFF7A4E2F), fontSize = 12.sp, lineHeight = 17.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(22.dp))
        Column(Modifier.riseIn(400), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TrustRow(IconKind.Shield, Color(0xFF2F6A5E), Color(0xFFD7EAE4), "Private by design.", "Only you hold the key.")
            TrustRow(IconKind.Folder, Color(0xFF51499A), Color(0xFFE3E0F0), "Your own channel.", "Stored in your Telegram account.")
        }
        Spacer(Modifier.height(28.dp))
        Text(
            "We never see your Telegram password or login codes.",
            color = LoginMuted, fontSize = 12.sp, lineHeight = 17.sp, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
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
private fun CodeStep(phone: String, error: String?, onEdit: () -> Unit, onSubmit: (String) -> Unit, onBack: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val canSubmit = text.isNotBlank()
    var busy by remember(error) { mutableStateOf(false) }
    LaunchedEffect(busy) {
        if (busy) {
            delay(30_000)
            busy = false
        }
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    fun submit() {
        if (busy || !canSubmit) return
        if (error != null) onEdit()
        busy = true
        onSubmit(text)
    }
    Column {
        BackRow("Step 2 of 3", onBack)
        Spacer(Modifier.height(30.dp))
        Box(Modifier.floating()) { IconChip(IconKind.Phone, Color(0xFF2A6AA3), Color(0xFFDCEAF8), size = 64.dp, iconSize = 30.dp, radius = 21.dp, bg2 = Color(0xFFC5DBF1)) }
        Spacer(Modifier.height(20.dp))
        Text("Enter the code", color = LoginInk, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.6).sp)
        Spacer(Modifier.height(8.dp))
        Text(
            "Telegram sent a login code to $phone. It usually arrives inside the Telegram app.",
            color = LoginSecondary, fontSize = 15.sp, lineHeight = 23.sp,
        )
        Spacer(Modifier.height(24.dp))
        Column(Modifier.fillMaxWidth().riseIn(200).glass().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            val boxes = maxOf(5, text.length)
            BasicTextField(
                value = text,
                onValueChange = {
                    text = it.filter { c -> c.isDigit() }.take(8)
                    if (error != null) onEdit()
                },
                singleLine = true,
                textStyle = TextStyle(color = Color.Transparent, fontSize = 1.sp),
                cursorBrush = SolidColor(Color.Transparent),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                decorationBox = {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        repeat(boxes) { i ->
                            val on = i == text.length
                            val ch = text.getOrNull(i)
                            val bad = error != null
                            val line = if (bad) Color(0xFFB5707F) else if (on) Color(0xFF3A7DB9) else Color(0xFFDCE9F6)
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(58.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White)
                                    .border(if (on || bad) 1.5.dp else 1.dp, line, RoundedCornerShape(14.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (ch != null) Text(ch.toString(), color = LoginInk, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
                                else if (on) Box(Modifier.width(2.dp).height(26.dp).background(Color(0xFF3A7DB9)))
                            }
                        }
                    }
                },
            )
            if (error != null) FieldError(error)
            GlassButton("Continue", onClick = { submit() }, enabled = canSubmit, loading = busy)
        }
        Spacer(Modifier.height(16.dp))
        LinkText("Use a different number", onBack)
    }
}

@Composable
private fun PasswordStep(hint: String, error: String?, onEdit: () -> Unit, onSubmit: (String) -> Unit, onBack: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val canSubmit = text.isNotBlank()
    var busy by remember(error) { mutableStateOf(false) }
    LaunchedEffect(busy) {
        if (busy) {
            delay(30_000)
            busy = false
        }
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    fun submit() {
        if (busy || !canSubmit) return
        if (error != null) onEdit()
        busy = true
        onSubmit(text)
    }
    Column {
        BackRow("Step 3 of 3", onBack)
        Spacer(Modifier.height(30.dp))
        Box(Modifier.floating()) { IconChip(IconKind.Lock, Color(0xFF51499A), Color(0xFFE3E0F0), size = 64.dp, iconSize = 30.dp, radius = 21.dp, bg2 = Color(0xFFD3CEEA)) }
        Spacer(Modifier.height(20.dp))
        Text("Two-step password", color = LoginInk, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.6).sp)
        Spacer(Modifier.height(8.dp))
        Text(
            "Your Telegram account has extra protection. Enter your two-step verification password.",
            color = LoginSecondary, fontSize = 15.sp, lineHeight = 23.sp,
        )
        Spacer(Modifier.height(24.dp))
        Column(Modifier.fillMaxWidth().riseIn(200).glass().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Overline("Password")
            Fld(Modifier.fillMaxWidth(), focused = true, bad = error != null) {
                BasicTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        if (error != null) onEdit()
                    },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    textStyle = TextStyle(color = LoginInk, fontSize = 17.sp, fontWeight = FontWeight.Bold),
                    cursorBrush = SolidColor(Color(0xFF3A7DB9)),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
            if (error != null) FieldError(error)
            if (hint.isNotBlank()) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xD9E3E0F0)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NIcon(IconKind.Key, Color(0xFF51499A), Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Hint: $hint", color = Color(0xFF51499A), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            }
            GlassButton("Continue", onClick = { submit() }, enabled = canSubmit, loading = busy)
        }
        Spacer(Modifier.height(16.dp))
        LinkText("Use a different number", onBack)
    }
}

@Composable
private fun LinkText(text: String, onClick: () -> Unit) {
    Text(
        text,
        color = LoginBlue,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onClick() }.padding(vertical = 10.dp),
    )
}

@Composable
private fun TrustRow(icon: IconKind, fg: Color, bg: Color, bold: String, rest: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconChip(icon, fg, bg, size = 40.dp, iconSize = 20.dp, radius = 13.dp, bg2 = bg)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(bold, color = LoginInk, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text(rest, color = LoginSecondary, fontSize = 12.sp)
        }
    }
}
