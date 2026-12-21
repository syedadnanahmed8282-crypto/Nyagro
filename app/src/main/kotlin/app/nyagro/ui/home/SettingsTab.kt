package app.nyagro.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import app.nyagro.ui.components.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.nyagro.BuildConfig
import app.nyagro.storage.ByteFormat
import app.nyagro.telegram.ChannelState
import app.nyagro.transfer.FileItem
import app.nyagro.transfer.NOTE_MIME
import app.nyagro.ui.components.IconChip
import app.nyagro.ui.components.IconKind
import app.nyagro.ui.components.NIcon
import app.nyagro.ui.components.NSwitch
import app.nyagro.ui.components.ScreenTitle
import app.nyagro.ui.components.SectionLabel
import app.nyagro.ui.components.GradientButton
import app.nyagro.ui.theme.NyagroColors
import app.nyagro.ui.theme.raised

@Composable
fun SettingsTab(
    accountName: String,
    avatar: android.graphics.Bitmap? = null,
    channel: ChannelState,
    files: List<FileItem>,
    notice: String?,
    onDismissNotice: () -> Unit,
    onRetry: () -> Unit,
    onNewStorage: () -> Unit,
    onNewRecoveryKey: () -> Unit,
    onCheckRecoveryKey: suspend (String) -> String? = { "Not available." },
    cacheBytes: suspend () -> Long = { 0L },
    onClearCache: () -> Unit = {},
    onRebuildIndex: () -> Unit = {},
    lockEnabled: Boolean,
    lockAvailable: Boolean,
    onLockChange: (Boolean) -> Unit,
    vaultOpen: Boolean,
    vaultConfigured: Boolean = false,
    onChangeVaultLock: () -> Unit = {},
    onToggleVault: () -> Unit,
    blockScreenshots: Boolean,
    onBlockChange: (Boolean) -> Unit,
    wifiOnly: Boolean,
    onWifiChange: (Boolean) -> Unit,
    chargingOnly: Boolean,
    onChargingChange: (Boolean) -> Unit,
    appLock: app.nyagro.security.AppLockSettings = app.nyagro.security.AppLockSettings(),
    prefsUi: PrefsUi = PrefsUi(),
) {
    var showSaveTo by remember { mutableStateOf(false) }
    var showLanguage by remember { mutableStateOf(false) }
    var showHidden by remember { mutableStateOf(false) }
    var showAutoLock by remember { mutableStateOf(false) }
    var confirmNew by remember { mutableStateOf(false) }
    var confirmKey by remember { mutableStateOf(false) }
    var checkKey by remember { mutableStateOf(false) }
    var showPrivacy by remember { mutableStateOf(false) }
    var confirmRebuild by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var cache by remember { mutableStateOf<Long?>(null) }
    androidx.compose.runtime.LaunchedEffect(notice, files) { cache = try { cacheBytes() } catch (_: Exception) { null } }
    val stored = remember(files) { files.filter { it.mime != NOTE_MIME } }
    val ready = channel == ChannelState.Ready
    val initials = remember(accountName) {
        val p = accountName.trim().split(' ', '@').filter { it.isNotBlank() }
        when {
            p.isEmpty() -> "N"
            p.size == 1 -> p[0].take(2).uppercase()
            else -> (p[0].take(1) + p[1].take(1)).uppercase()
        }
    }
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        ScreenTitle("Settings")
        if (notice != null) {
            Spacer(Modifier.height(10.dp))
            NoticeCard(notice, onDismissNotice)
        }
        Spacer(Modifier.height(12.dp))
        Group {
            Row(Modifier.fillMaxWidth().height(74.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(46.dp).raised(RoundedCornerShape(23.dp), 8.dp), contentAlignment = Alignment.Center) {
                    if (avatar != null) {
                        androidx.compose.foundation.Image(
                            avatar.asImageBitmap(), null,
                            Modifier.fillMaxSize().clip(RoundedCornerShape(23.dp)),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        )
                    } else {
                        Text(initials, color = NyagroColors.Sky600, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (accountName.isBlank()) "Telegram account" else accountName, color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
                    Text(
                        when (channel) {
                            ChannelState.Ready -> "Connected · private channel OK"
                            ChannelState.Working -> "Checking your private channel"
                            ChannelState.Idle -> "Getting ready"
                            is ChannelState.Failed -> "Private channel needs attention"
                        },
                        color = if (channel is ChannelState.Failed) NyagroColors.Danger else NyagroColors.Sky600,
                        fontWeight = FontWeight.Bold, fontSize = 12.sp,
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        ResponsibilityCard()

        SectionLabel("Appearance")
        Group {
            SettingRow(IconKind.Image, "Theme", "Nyagro has one light theme for now", "Light", enabled = false) { }
            Divider()
            SettingRow(IconKind.Captions, "Language", "Choose the language of the app", if (prefsUi.language == "bn") "বাংলা" else "English", enabled = true) { showLanguage = true }
        }

        SectionLabel("Security")
        Group {
            SwitchRow(
                IconKind.Shield, "App lock",
                if (lockEnabled && !appLock.hasPin) "Still uses your phone's lock. Set an app PIN to change that" else "Ask for your app PIN when you come back",
                lockEnabled, onLockChange, true,
            )
            if (lockEnabled) {
                Divider()
                if (!appLock.hasPin) {
                    SettingRow(IconKind.Key, "Set app PIN", "A PIN of 4 to 8 digits, only for this app", "Set", enabled = true) { appLock.onPinFlow(app.nyagro.security.PinFlow.Create) }
                } else {
                    if (appLock.biometricAvailable) {
                        SwitchRow(IconKind.Shield, "Biometric unlock", "Use your fingerprint instead of typing the PIN", appLock.biometricOn, appLock.onBiometric, true)
                        Divider()
                    }
                    SettingRow(IconKind.Timer, "Auto-lock", "Ask for the PIN after you leave the app", app.nyagro.security.AppLock.autoLabel(appLock.autoLockMs), enabled = true) { showAutoLock = true }
                    Divider()
                    SettingRow(IconKind.Key, "Reset app PIN", "Needs your recovery key", "Reset", enabled = true) { appLock.onPinFlow(app.nyagro.security.PinFlow.ResetWithKey) }
                }
            }
            Divider()
            SwitchRow(IconKind.Phone, "Block screenshots", "Hide Nyagro in the app switcher and stop screenshots", blockScreenshots, onBlockChange, true)
            Divider()
            SettingRow(IconKind.Lock, "Private vault", "Hidden files behind your own PIN or password", if (vaultOpen) "Unlocked" else if (vaultConfigured) "Locked" else "Not set", enabled = true) { onToggleVault() }
            Divider()
            if (vaultConfigured && prefsUi.vaultFingerprintAvailable) {
                SwitchRow(IconKind.Shield, "Fingerprint for vault", "Open the vault with your fingerprint or the PIN", prefsUi.vaultFingerprintOn, prefsUi.onVaultFingerprint, true)
                Divider()
            }
            if (vaultOpen) {
                SettingRow(IconKind.Key, "Change vault lock", "Choose a new PIN or password", "Change", enabled = true) { onChangeVaultLock() }
                Divider()
            }
            SettingRow(IconKind.Key, "Check my recovery key", "Make sure the key you saved really works", "Check", enabled = ready) { checkKey = true }
            Divider()
            SettingRow(IconKind.Key, "Recovery key", "Needed to restore your files on a new phone", "Create new", enabled = ready) { confirmKey = true }
            Divider()
            SettingRow(IconKind.Lock, "Encryption", "Applied on this phone before upload", "AES-256", enabled = false) { }
        }
        Text(
            "Files are encrypted on this phone before they reach Telegram. The key never leaves your phone, and Telegram only sees random data.",
            color = NyagroColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp, top = 8.dp),
        )

        SectionLabel("Transfers")
        Group {
            SwitchRow(IconKind.Wifi, "Upload on Wi-Fi only", "Wait for Wi-Fi before uploading or saving", wifiOnly, onWifiChange, true)
            Divider()
            SwitchRow(IconKind.Bolt, "Upload only while charging", "Big transfers wait until you plug in", chargingOnly, onChargingChange, true)
        }
        Spacer(Modifier.height(12.dp))
        KeepRunningCard()

        SectionLabel("Storage")
        Group {
            SettingRow(
                IconKind.Folder, "Your files", "Stored in your private channel",
                if (stored.isEmpty()) "None yet" else "${stored.size} · ${ByteFormat.size(stored.sumOf { it.size })}",
                enabled = false,
            ) { }
            Divider()
            SettingRow(
                IconKind.Transfer, "Private channel", "Where the encrypted parts live",
                when (channel) {
                    ChannelState.Ready -> "Ready"
                    ChannelState.Working -> "Checking"
                    ChannelState.Idle -> "Waiting"
                    is ChannelState.Failed -> "Problem"
                },
                enabled = false,
            ) { }
            Divider()
            SettingRow(
                IconKind.Download, "Save downloads to", "Where files you save from the cloud go",
                if (prefsUi.saveTarget == "sd") "SD card" else "Internal", enabled = true,
            ) { showSaveTo = true }
            Divider()
            SettingRow(
                IconKind.Lock, "Hidden items", "Files and people you hid",
                (prefsUi.hiddenFiles.size + prefsUi.hiddenPeople.size).let { if (it == 0) "None" else "$it" }, enabled = true,
            ) { showHidden = true }
            Divider()
            SettingRow(
                IconKind.Trash, "Clear cache", "Temporary copies and saved previews. Your files stay safe.",
                cache?.let { ByteFormat.size(it) } ?: "", enabled = true,
            ) { onClearCache() }
            Divider()
            SettingRow(
                IconKind.Transfer, "Rebuild file list", "Read your private channel again and add back anything missing here",
                "Run", enabled = ready,
            ) { confirmRebuild = true }
        }
        if (channel is ChannelState.Failed) {
            Spacer(Modifier.height(10.dp))
            Text(channel.message, color = NyagroColors.Danger, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp))
            Spacer(Modifier.height(10.dp))
            GradientButton("Try again", onClick = onRetry, modifier = Modifier.fillMaxWidth())
            if (channel.missing) {
                Text(
                    "Create new storage",
                    color = NyagroColors.Danger, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { confirmNew = true }.padding(vertical = 14.dp),
                    textAlign = TextAlign.Center,
                )
            }
        } else if (ready) {
            Text(
                "Your channel is muted and archived in Telegram. Please do not delete it, your files live there.",
                color = NyagroColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp, top = 8.dp),
            )
        }

        SectionLabel("About")
        Group {
            SettingRow(IconKind.Shield, "About Nyagro", "from Ahmed Rasel", "Version ${BuildConfig.VERSION_NAME}", enabled = false) { }
            Divider()
            SettingRow(IconKind.Lock, "Privacy policy", "What Nyagro does with your data", "Read", enabled = true) { showPrivacy = true }
            if (SupportInfo.email.isNotBlank()) {
                Divider()
                SettingRow(IconKind.Note, "Contact support", "Write to the developer", "Email", enabled = true) {
                    try {
                        context.startActivity(
                            android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:"))
                                .putExtra(android.content.Intent.EXTRA_EMAIL, arrayOf(SupportInfo.email))
                                .putExtra(android.content.Intent.EXTRA_SUBJECT, "Nyagro support"),
                        )
                    } catch (_: Exception) {
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    if (showSaveTo) SaveToDialog(prefsUi.saveTarget, { prefsUi.onSaveTarget(it); showSaveTo = false }, { showSaveTo = false })
    if (showLanguage) LanguageDialog(prefsUi.language, { prefsUi.onLanguage(it); showLanguage = false }, { showLanguage = false })
    if (showHidden) HiddenItemsDialog(
        prefsUi.hiddenFiles, prefsUi.hiddenPeople.size,
        onShowFile = prefsUi.onShowFile, onShowPeople = prefsUi.onShowAllPeople, onDismiss = { showHidden = false },
    )
    if (showAutoLock) {
        AlertDialog(
            onDismissRequest = { showAutoLock = false },
            title = { Text("Auto-lock") },
            text = {
                Column {
                    app.nyagro.security.AppLock.choices.forEach { (ms, label) ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { appLock.onAutoLock(ms); showAutoLock = false }.padding(vertical = 12.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(label, color = NyagroColors.Ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                            if (ms == appLock.autoLockMs) Text("\u2713", color = NyagroColors.Sky600, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showAutoLock = false }) { Text("Close") } },
        )
    }

    if (confirmNew) {
        AlertDialog(
            onDismissRequest = { confirmNew = false },
            title = { Text("Create new storage?") },
            text = {
                Text(
                    "Your old channel is gone, so the files listed here cannot be downloaded any more. " +
                        "This clears that list and creates a new private channel with the same keys.",
                )
            },
            confirmButton = { TextButton(onClick = { confirmNew = false; onNewStorage() }) { Text("Create", color = NyagroColors.Danger) } },
            dismissButton = { TextButton(onClick = { confirmNew = false }) { Text("Cancel") } },
        )
    }
    if (checkKey) RecoveryCheckDialog(onCheckRecoveryKey) { checkKey = false }
    if (showPrivacy) PrivacyDialog { showPrivacy = false }
    if (confirmRebuild) {
        AlertDialog(
            onDismissRequest = { confirmRebuild = false },
            title = { Text("Rebuild the file list?") },
            text = {
                Text(
                    "Nyagro reads your private channel again and adds back any file that is missing on this phone. " +
                        "Nothing is deleted. It can take a while if you have many files.",
                )
            },
            confirmButton = { TextButton(onClick = { confirmRebuild = false; onRebuildIndex() }) { Text("Rebuild") } },
            dismissButton = { TextButton(onClick = { confirmRebuild = false }) { Text("Cancel") } },
        )
    }
    if (confirmKey) {
        AlertDialog(
            onDismissRequest = { confirmKey = false },
            title = { Text("Create a new recovery key?") },
            text = {
                Text(
                    "You will see a new key and must save it. Once you confirm, the old recovery key no longer unlocks your files on a new phone.",
                )
            },
            confirmButton = { TextButton(onClick = { confirmKey = false; onNewRecoveryKey() }) { Text("Continue") } },
            dismissButton = { TextButton(onClick = { confirmKey = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Group(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier.fillMaxWidth().raised(shape, 12.dp).clip(shape).padding(horizontal = 16.dp),
        content = content,
    )
}

private data class Note(val icon: IconKind, val title: String, val body: String)

private val responsibilityNotes = listOf(
    Note(IconKind.Key, "Keep your account secure", "Turn on Two-Step Verification in Telegram (Settings, Privacy and Security) and never share your login code with anyone."),
    Note(IconKind.Shield, "Follow Telegram's Terms of Service", "Telegram can restrict or delete accounts that break its rules, for example by storing or sharing illegal content."),
    Note(IconKind.Bolt, "Stay active", "Telegram deletes accounts that stay inactive for a set period. Open Telegram and send one message every few months."),
    Note(IconKind.Lock, "If your account is lost, your files are lost too", "Nyagro cannot recover them. Keep your recovery key safe, since only you hold it."),
)

/** A card that opens to four things to know about keeping the Telegram account that holds the files. */
@Composable
private fun ResponsibilityCard() {
    var open by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(22.dp)
    Column(Modifier.fillMaxWidth().raised(shape, 12.dp).clip(shape).clickable { open = !open }.padding(horizontal = 16.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconChip(IconKind.Shield, Color(0xFFC26A1F), Color(0xFFFFF6EE), size = 40.dp, iconSize = 20.dp, radius = 13.dp, bg2 = Color(0xFFFAD8BC))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Your Telegram account, your responsibility", color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text("4 things to know · 1 min read", color = NyagroColors.Muted, fontSize = 12.sp)
            }
            NIcon(IconKind.Chevron, NyagroColors.NavInactive, Modifier.size(20.dp).graphicsLayer { rotationZ = if (open) 90f else 0f })
        }
        if (open) {
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFE8F1FA)))
            Spacer(Modifier.height(8.dp))
            Text("Nyagro stores your files in your own Telegram account, encrypted on your phone before they are sent.", color = NyagroColors.Muted, fontSize = 12.sp, lineHeight = 17.sp)
            responsibilityNotes.forEach { n ->
                Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                    NIcon(n.icon, NyagroColors.Muted, Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(n.title, color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(n.body, color = NyagroColors.Muted, fontSize = 12.sp, lineHeight = 17.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun Divider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFEEF4FA)))
}

@Composable
private fun SettingRow(icon: IconKind, label: String, hint: String, value: String, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).then(if (enabled) Modifier.clickable { onClick() } else Modifier).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Puck(icon)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(app.nyagro.ui.components.Lang.t(label), color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(app.nyagro.ui.components.Lang.t(hint), color = NyagroColors.Muted, fontSize = 12.sp)
        }
        Spacer(Modifier.width(8.dp))
        Text(app.nyagro.ui.components.Lang.t(value), color = if (enabled) NyagroColors.Sky600 else NyagroColors.Muted, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        if (enabled) NIcon(IconKind.Chevron, NyagroColors.NavInactive, Modifier.size(18.dp))
    }
}

@Composable
private fun Puck(icon: IconKind) {
    Box(
        Modifier.size(38.dp).clip(RoundedCornerShape(19.dp)).background(Brush.verticalGradient(listOf(Color(0xFFF3F9FF), Color(0xFFC9E2FB)))),
        contentAlignment = Alignment.Center,
    ) { NIcon(icon, NyagroColors.Sky600, Modifier.size(20.dp)) }
}

@Composable
private fun SwitchRow(icon: IconKind, label: String, hint: String, on: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Puck(icon)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(app.nyagro.ui.components.Lang.t(label), color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(app.nyagro.ui.components.Lang.t(hint), color = NyagroColors.Muted, fontSize = 12.sp)
        }
        NSwitch(on, onChange, enabled = enabled)
    }
}

/** Phone makers stop background apps to save battery. This card helps the person let Nyagro finish its transfers. */
@Composable
private fun KeepRunningCard() {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    var allowed by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        allowed = try {
            context.getSystemService(android.os.PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
        } catch (_: Exception) {
            false
        }
        onPauseOrDispose { }
    }
    fun openSettings(batteryList: Boolean) {
        val first = if (batteryList) android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        else android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + context.packageName))
        try {
            context.startActivity(first)
        } catch (_: Exception) {
            try {
                context.startActivity(
                    android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + context.packageName)),
                )
            } catch (_: Exception) {
            }
        }
    }
    val shape = RoundedCornerShape(22.dp)
    Column(Modifier.fillMaxWidth().raised(shape, 12.dp).clip(shape).clickable { open = !open }.padding(horizontal = 16.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconChip(IconKind.Bolt, NyagroColors.Sky600, NyagroColors.Sky100, size = 40.dp, iconSize = 20.dp, radius = 13.dp, bg2 = Color(0xFFCFE6FB))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Keep transfers running", color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(
                    if (allowed) "Battery limits are off for Nyagro" else "Some phones stop big uploads in the background",
                    color = NyagroColors.Muted, fontSize = 12.sp,
                )
            }
            NIcon(IconKind.Chevron, NyagroColors.NavInactive, Modifier.size(20.dp).graphicsLayer { rotationZ = if (open) 90f else 0f })
        }
        if (open) {
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFE8F1FA)))
            Spacer(Modifier.height(8.dp))
            Text(
                "Vivo, Xiaomi, Realme, Oppo and Samsung phones often close apps that run in the background. " +
                    "A transfer keeps going if you allow it below. Menu names change a little between phone versions.",
                color = NyagroColors.Muted, fontSize = 12.sp, lineHeight = 17.sp,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Battery settings", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                    modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(NyagroColors.Sky600).clickable { openSettings(true) }.padding(horizontal = 14.dp, vertical = 8.dp),
                )
                Text(
                    "App settings", color = NyagroColors.Sky600, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                    modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(NyagroColors.Sky100).clickable { openSettings(false) }.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
            keepRunningSteps.forEach { (brand, steps) ->
                Column(Modifier.padding(top = 12.dp)) {
                    Text(brand, color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(steps, color = NyagroColors.Muted, fontSize = 12.sp, lineHeight = 17.sp)
                }
            }
            Text(
                "On any phone: open the recent apps screen and lock Nyagro there (pull the card down, or tap the lock or menu icon on it) so the cleaner does not close it.",
                color = NyagroColors.Muted, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

private val keepRunningSteps = listOf(
    "Vivo" to "Settings > Battery > Background power consumption management > Nyagro > Allow high background power consumption. Also allow Auto-start for Nyagro in i Manager > Apps, or in Settings > Apps.",
    "Xiaomi" to "Settings > Apps > Manage apps > Nyagro: turn on Autostart, and set Battery saver to No restrictions.",
    "Realme and Oppo" to "Settings > Battery > App battery management > Nyagro > Allow background activity. Also allow Auto-launch for Nyagro in App management.",
    "Samsung" to "Settings > Battery > Background usage limits > Never sleeping apps > add Nyagro.",
)
