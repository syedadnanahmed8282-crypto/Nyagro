package app.nyagro.ui.setup

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.crypto.RecoveryKey
import app.nyagro.ui.components.CheckDot
import app.nyagro.ui.components.NyagroLogoTile
import app.nyagro.ui.components.GradientButton
import app.nyagro.ui.components.OutlineButton
import app.nyagro.ui.components.IconKind
import app.nyagro.ui.components.NIcon
import app.nyagro.ui.theme.PageKind
import app.nyagro.ui.theme.pageBackground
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
    var step by remember { mutableIntStateOf(0) }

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
            .pageBackground(PageKind.Top)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            NyagroLogoTile(44.dp)
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (i in 0..2) {
                    Box(
                        Modifier.width(if (i == 1) 32.dp else 20.dp).height(5.dp).clip(RoundedCornerShape(3.dp))
                            .background(if (i == 1) NyagroColors.Sky600 else Color(0xFFC9E1F8)),
                    )
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        if (step == 0) {
            ShowKey(groups, recoveryText, onNext = { step = 1 })
        } else {
            ConfirmKey(groups, onBack = { step = 0 }, onConfirm = onConfirm)
        }
    }
}

@Composable
private fun ShowKey(groups: List<String>, recoveryText: String, onNext: () -> Unit) {
    val context = LocalContext.current
    var saved by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    var fileSaved by remember { mutableStateOf(false) }

    val saveFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri: Uri? ->
        if (uri != null) {
            val body = "Nyagro recovery key\n\n$recoveryText\n\nKeep this file offline. Anyone who has it can open your files.\n"
            val ok = try {
                context.contentResolver.openOutputStream(uri)?.use { it.write(body.toByteArray()) } != null
            } catch (e: Exception) {
                false
            }
            fileSaved = ok
        }
    }

    Text("Save your recovery key", color = NyagroColors.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.8).sp)
    Spacer(Modifier.height(8.dp))
    Text(
        "It opens your files on a new phone. Write it down and keep it somewhere safe and offline. It is created on this phone and never sent anywhere.",
        color = NyagroColors.Muted, fontSize = 14.sp, lineHeight = 21.sp,
    )
    Spacer(Modifier.height(16.dp))
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFFFFF4E0))
            .border(1.dp, Color(0xFFF3D9A6), RoundedCornerShape(18.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        NIcon(IconKind.Shield, Color(0xFF9A5B00), Modifier.size(22.dp))
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold)) { append("Lose it and your files are gone. ") }
                append("Nobody can reset it, not us and not Telegram. A saved file or copied text can be read by anyone who finds it, so keep it private.")
            },
            color = Color(0xFF7A4700), fontSize = 13.sp, lineHeight = 19.sp,
        )
    }
    Spacer(Modifier.height(16.dp))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        groups.chunked(3).forEachIndexed { row, trio ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                trio.forEachIndexed { col, g ->
                    Row(
                        Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White)
                            .border(1.dp, Color(0xFFE3EEF9), RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("${row * 3 + col + 1}", fontSize = 11.sp, color = NyagroColors.NavInactive, fontWeight = FontWeight.SemiBold)
                        Text(g, fontFamily = FontFamily.Monospace, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = NyagroColors.Ink, maxLines = 1)
                    }
                }
                repeat(3 - trio.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlineButton(if (copied) "Copied" else "Copy", onClick = { copyKey(context, recoveryText); copied = true }, modifier = Modifier.weight(1f))
        OutlineButton(if (fileSaved) "Saved to file" else "Save as file", onClick = { saveFile.launch("nyagro-recovery-key.txt") }, modifier = Modifier.weight(1f))
    }
    Spacer(Modifier.height(16.dp))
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
        Text("I stored it somewhere safe", color = NyagroColors.Ink, fontWeight = FontWeight.Medium, fontSize = 14.sp)
    }
    Spacer(Modifier.height(16.dp))
    GradientButton("Continue", onClick = onNext, modifier = Modifier.fillMaxWidth(), enabled = saved && recoveryText.isNotEmpty())
    Spacer(Modifier.height(12.dp))
    Text(
        "Next, re-enter two parts of the key to confirm.",
        color = NyagroColors.Muted, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun LinkButton(text: String, onClick: () -> Unit) {
    Text(
        text,
        color = NyagroColors.Sky600,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
    )
}

@Composable
private fun ConfirmKey(groups: List<String>, onBack: () -> Unit, onConfirm: () -> Unit) {
    // The key is cleared as soon as it is confirmed, while this screen is still animating out.
    if (groups.size < 2) return
    // Two different parts of the key, chosen at random each time this screen opens.
    val picks = remember(groups) { groups.indices.shuffled().take(2).sorted() }
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    val firstOk = RecoveryKey.normalizeGroup(first) == groups[picks[0]]
    val secondOk = RecoveryKey.normalizeGroup(second) == groups[picks[1]]
    val wrongFirst = first.length >= 5 && !firstOk
    val wrongSecond = second.length >= 5 && !secondOk

    Text("Confirm your key", style = MaterialTheme.typography.headlineLarge, color = NyagroColors.Ink)
    Spacer(Modifier.height(10.dp))
    Text(
        "Type part ${picks[0] + 1} and part ${picks[1] + 1} of your recovery key. This proves you saved it correctly.",
        style = MaterialTheme.typography.bodyLarge,
        color = NyagroColors.Muted,
    )
    Spacer(Modifier.height(24.dp))
    OutlinedTextField(
        value = first,
        onValueChange = { first = it.take(8) },
        label = { Text("Part ${picks[0] + 1}") },
        singleLine = true,
        isError = wrongFirst,
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(12.dp))
    OutlinedTextField(
        value = second,
        onValueChange = { second = it.take(8) },
        label = { Text("Part ${picks[1] + 1}") },
        singleLine = true,
        isError = wrongSecond,
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Done),
        modifier = Modifier.fillMaxWidth(),
    )
    if (wrongFirst || wrongSecond) {
        Spacer(Modifier.height(12.dp))
        Text(
            "That does not match. Go back and check your key.",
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
    PrimaryButton("Confirm", onClick = onConfirm, enabled = firstOk && secondOk)
    Spacer(Modifier.height(8.dp))
    LinkButton("Show the key again", onBack)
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
