package app.nyagro

import android.app.KeyguardManager
import android.graphics.Color
import android.os.SystemClock
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import app.nyagro.ui.components.NyagroLogoTile
import app.nyagro.ui.components.PrimaryButton
import app.nyagro.ui.theme.NyagroColors
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import app.nyagro.ui.home.HomeShell
import app.nyagro.ui.login.LoginScreen
import app.nyagro.ui.onboarding.OnboardingScreen
import app.nyagro.ui.permission.PermissionScreen
import app.nyagro.ui.setup.RecoveryKeyScreen
import app.nyagro.ui.restore.RestoreScreen
import app.nyagro.ui.splash.SplashScreen
import app.nyagro.ui.theme.NyagroTheme

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by lazy {
        ViewModelProvider(
            (application as NyagroApp).viewModels,
            ViewModelProvider.AndroidViewModelFactory.getInstance(application),
        )[AppViewModel::class.java]
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // The app is light only, so bars stay transparent with dark icons.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        vm.screenBack()
        setContent {
            NyagroTheme {
                val auth by vm.authState.collectAsState()
                val error by vm.error.collectAsState()
                val name by vm.accountName.collectAsState()
                val channel by vm.channelState.collectAsState()
                val uploads by vm.uploads.collectAsState()
                val files by vm.files.collectAsState()
                val avatar by vm.avatar.collectAsState()
                androidx.compose.runtime.LaunchedEffect(vm.blockScreenshots, vm.stage) {
                    if (vm.blockScreenshots) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                    else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                }
                BackHandler(enabled = vm.stage == Stage.Recovery && vm.rotating) { vm.cancelRotation() }
                // During the splash the window background (the sharp system splash mark) shows through.
                Box(
                    Modifier.fillMaxSize().background(
                        if (vm.stage == Stage.Splash) androidx.compose.ui.graphics.Color.Transparent
                        else androidx.compose.ui.graphics.Color.White,
                    ),
                ) {
                    val locked = vm.lockEnabled && lockedState.value && vm.stage == Stage.Home
                    AnimatedContent(
                        targetState = vm.stage,
                        transitionSpec = {
                            (fadeIn(tween(450)) + scaleIn(tween(450), initialScale = 0.98f)) togetherWith
                                fadeOut(tween(250))
                        },
                        label = "stage",
                    ) { stage ->
                        when (stage) {
                            Stage.Splash -> SplashScreen(onFinished = vm::onSplashFinished)
                            Stage.Onboarding -> OnboardingScreen(onFinished = vm::onOnboardingFinished)
                            Stage.Login -> LoginScreen(
                                auth = auth,
                                error = error,
                                onPhone = vm::submitPhone,
                                onCode = vm::submitCode,
                                onPassword = vm::submitPassword,
                                onEdit = vm::clearError,
                                onChangeNumber = vm::changeNumber,
                            )
                            Stage.Restore -> {
                                val restoreState by vm.restore.collectAsState()
                                RestoreScreen(
                                    state = restoreState,
                                    onSubmit = vm::restoreWithKey,
                                    onRetry = vm::retryRestoreFiles,
                                    onStartFresh = vm::startFresh,
                                    onEdit = vm::clearRestoreError,
                                )
                            }
                            Stage.Recovery -> RecoveryKeyScreen(
                                recoveryText = vm.recoveryText.orEmpty(),
                                onConfirm = vm::confirmRecoverySaved,
                            )
                            Stage.Permission -> PermissionScreen(onDone = vm::onPermissionHandled)
                            Stage.Home -> {
                                val notice by vm.notice.collectAsState()
                                val viewer by vm.viewer.collectAsState()
                                val player by vm.player.collectAsState()
                                val folders by vm.emptyFolders.collectAsState()
                                HomeShell(
                                    accountName = name.orEmpty(),
                                    channel = channel,
                                    uploads = uploads,
                                    files = files,
                                    notice = notice,
                                    viewer = viewer,
                                    player = player,
                                    emptyFolders = folders,
                                    lockEnabled = vm.lockEnabled,
                                    lockAvailable = true,
                                    appLock = app.nyagro.security.AppLockSettings(
                                        hasPin = vm.hasAppPin,
                                        autoLockMs = vm.autoLockMs,
                                        biometricOn = vm.biometricOn,
                                        biometricAvailable = fingerprintSupported(),
                                        onAutoLock = vm::changeAutoLock,
                                        onBiometric = { on -> if (on) askFingerprint { vm.changeBiometric(true) } else vm.changeBiometric(false) },
                                        onPinFlow = vm::startPinFlow,
                                    ),
                                    prefsUi = app.nyagro.ui.home.PrefsUi(
                                        saveTarget = vm.saveTarget,
                                        onSaveTarget = vm::changeSaveTarget,
                                        language = vm.language,
                                        onLanguage = vm::changeLanguage,
                                        hiddenIds = vm.hiddenFiles,
                                        hiddenFiles = files.filter { it.id in vm.hiddenFiles },
                                        onHideFile = vm::hideFile,
                                        onShowFile = vm::showFile,
                                        hiddenPeople = vm.hiddenPeople,
                                        onHidePerson = vm::hidePerson,
                                        onShowAllPeople = vm::showAllPeople,
                                        onSaveDirect = { vm.saveDirect(it) },
                                        vaultConfigured = vm.vaultConfigured,
                                        vaultFingerprintOn = vm.vaultBiometric,
                                        vaultFingerprintAvailable = fingerprintSupported(),
                                        onVaultFingerprint = { on -> if (on) askFingerprint { vm.changeVaultBiometric(true) } else vm.changeVaultBiometric(false) },
                                    ),
                                    loadThumb = vm::loadThumb,
                                    onLockChange = { on -> lockedState.value = false; vm.changeLock(on) },
                                    onCreateFolder = vm::createFolder,
                                    onForgetFolder = vm::forgetEmptyFolder,
                                    onMove = vm::moveFile,
                                    onRename = vm::renameFile,
                                    onPlay = vm::play,
                                    onCheckRecoveryKey = vm::checkRecoveryKey,
                                    cacheBytes = vm::cacheSize,
                                    onClearCache = vm::clearCache,
                                    onRebuildIndex = vm::rebuildIndex,
                                    onRegisterDevice = vm::registerDevice,
                                    peopleEngine = vm.people(),
                                    onScanPeople = vm::startPeopleScan,
                                    onStopPeople = vm::stopPeopleScan,
                                    syncEngine = vm.sync(),
                                    onSyncNow = { vm.syncNow(true) },
                                    onStopSync = vm::stopSync,
                                    syncBackground = vm.syncBackground,
                                    onSyncBackground = vm::changeSyncBackground,
                                    onClosePlayer = vm::stopPlayback,
                                    onReadNote = vm::readNote,
                                    onSaveNote = vm::saveNote,
                                    onCompress = vm::compressImages,
                                    onDismissNotice = vm::dismissNotice,
                                    onRetry = vm::setupChannel,
                                    onNewStorage = vm::createNewStorage,
                                    onNewRecoveryKey = vm::startNewRecoveryKey,
                                    onPick = vm::upload,
                                    onDismissUpload = vm::dismissUpload,
                                    onRetryUpload = vm::retryUpload,
                                    onCancelUpload = vm::cancelUpload,
                                    avatar = avatar,
                                    onPauseUpload = vm::togglePause,
                                    trashInfo = vm.trashInfo,
                                    onRestore = vm::restoreFile,
                                    onDeleteForever = vm::deleteForever,
                                    onEmptyTrash = vm::emptyTrash,
                                    onSave = vm::saveFile,
                                    onDelete = vm::deleteFile,
                                    onOpenImage = vm::openImage,
                                    onCloseViewer = vm::closeViewer,
                                    vaultOpen = vm.vaultOpen,
                                    vaultAvailable = true,
                                    vaultConfigured = vm.vaultConfigured,
                                    onChangeVaultLock = vm::requestVaultLockChange,
                                    onToggleVault = vm::requestVault,
                                    onMoveToVault = vm::moveToVault,
                                    onSaveMany = vm::saveFilesToFolder,
                                    blockScreenshots = vm.blockScreenshots,
                                    onBlockChange = vm::changeBlockScreenshots,
                                    wifiOnly = vm.wifiOnly,
                                    onWifiChange = vm::changeWifiOnly,
                                    chargingOnly = vm.chargingOnly,
                                    onChargingChange = vm::changeChargingOnly,
                                    starred = vm.starred,
                                    onToggleStar = vm::toggleStar,
                                    onFullscreen = { path, name, pos, speed ->
                                        unlocking = true
                                        fullscreenLauncher.launch(
                                            android.content.Intent(this@MainActivity, app.nyagro.ui.home.FullscreenActivity::class.java)
                                                .putExtra(app.nyagro.ui.home.FullscreenActivity.EXTRA_PATH, path)
                                                .putExtra(app.nyagro.ui.home.FullscreenActivity.EXTRA_NAME, name)
                                                .putExtra(app.nyagro.ui.home.FullscreenActivity.EXTRA_POSITION, pos)
                                                .putExtra(app.nyagro.ui.home.FullscreenActivity.EXTRA_SPEED, speed)
                                                .putExtra(app.nyagro.ui.home.FullscreenActivity.EXTRA_SECURE, vm.blockScreenshots),
                                        )
                                    },
                                )
                                app.nyagro.ui.home.VaultLockDialogs(
                                    prompt = vm.vaultPrompt,
                                    lockType = vm.vaultType,
                                    onSave = vm::saveVaultLock,
                                    onUnlock = vm::unlockVault,
                                    onForgot = vm::vaultForgot,
                                    onVerifyKey = vm::resetVaultLockWithKey,
                                    onDismiss = vm::dismissVaultPrompt,
                                    fingerprint = vm.vaultBiometric && fingerprintSupported(),
                                    onFingerprint = { askFingerprint { vm.unlockVaultWithFingerprint() } },
                                )
                                vm.saveProblem?.let { p ->
                                    app.nyagro.ui.home.SaveProblemDialog(
                                        title = p.title,
                                        message = p.message,
                                        canUseInternal = p.canUseInternal,
                                        onInternal = vm::saveProblemUseInternal,
                                        onDismiss = vm::dismissSaveProblem,
                                    )
                                }
                            }
                        }
                    }
                    if (locked) {
                        if (vm.hasAppPin) {
                            app.nyagro.ui.lock.AppUnlockScreen(
                                biometric = vm.biometricOn && fingerprintSupported(),
                                onFingerprint = { askFingerprint { lockedState.value = false } },
                                tryPin = vm::appPinUnlock,
                                waitLeft = vm::appPinWaitLeft,
                                checkKey = vm::checkRecoveryKey,
                                saveNewPin = vm::saveAppPin,
                                onUnlocked = { lockedState.value = false },
                            )
                        } else {
                            LockScreen(onUnlock = ::askUnlock)
                        }
                    }
                    if (!locked && vm.stage == Stage.Home && vm.pinFlow != app.nyagro.security.PinFlow.None) {
                        app.nyagro.ui.lock.NewPinScreen(
                            requireKey = vm.pinFlow == app.nyagro.security.PinFlow.ResetWithKey,
                            checkKey = vm::checkRecoveryKey,
                            save = vm::saveAppPin,
                            onClose = vm::endPinFlow,
                        )
                    }
                }
            }
        }
    }

    private val lockedState = mutableStateOf(false)
    private var stoppedAt = 0L

    private val unlockLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        unlocking = false
        if (r.resultCode == RESULT_OK) lockedState.value = false
    }
    private var unlocking = false

    private val fullscreenLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        unlocking = false
        app.nyagro.ui.home.FullscreenBridge.resultPos = r.data?.getLongExtra(app.nyagro.ui.home.FullscreenActivity.EXTRA_POSITION, 0L) ?: 0L
    }

    private fun deviceSecure(): Boolean =
        (getSystemService(KEYGUARD_SERVICE) as KeyguardManager).isDeviceSecure

    /** Asks for the fingerprint (Android 9 and newer). The PIN always works as well. */
    private var fpSignal: android.os.CancellationSignal? = null

    /** True when this phone can check a fingerprint: Android 9 and newer use the system prompt, Android 8 the older API. */
    @Suppress("DEPRECATION")
    private fun fingerprintSupported(): Boolean {
        if (android.os.Build.VERSION.SDK_INT >= 28) return true
        return try {
            getSystemService(android.hardware.fingerprint.FingerprintManager::class.java)?.isHardwareDetected == true
        } catch (_: Exception) {
            false
        }
    }

    private fun fingerprintNotReady() {
        android.widget.Toast.makeText(this, "Fingerprint is not ready on this phone. Use your PIN.", android.widget.Toast.LENGTH_LONG).show()
    }

    private fun askFingerprint(onOk: () -> Unit) {
        if (android.os.Build.VERSION.SDK_INT < 28) {
            askFingerprintOld(onOk)
            return
        }
        try {
            val exec = mainExecutor
            val prompt = android.hardware.biometrics.BiometricPrompt.Builder(this)
                .setTitle("Nyagro")
                .setSubtitle("Unlock your private files")
                .setNegativeButton("Use PIN", exec) { _, _ -> }
                .build()
            prompt.authenticate(
                android.os.CancellationSignal(), exec,
                object : android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: android.hardware.biometrics.BiometricPrompt.AuthenticationResult?) {
                        onOk()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        // 1 = hardware not usable, 11 = no fingerprint saved, 12 = no sensor. Cancels stay silent.
                        if (errorCode == 1 || errorCode == 11 || errorCode == 12) fingerprintNotReady()
                    }
                },
            )
        } catch (_: Exception) {
            fingerprintNotReady()
        }
    }

    /** Android 8: the older fingerprint API has no window of its own, so a short note asks the person to touch the sensor. */
    @Suppress("DEPRECATION")
    private fun askFingerprintOld(onOk: () -> Unit) {
        try {
            val fm = getSystemService(android.hardware.fingerprint.FingerprintManager::class.java)
            if (fm == null || !fm.isHardwareDetected || !fm.hasEnrolledFingerprints()) {
                fingerprintNotReady()
                return
            }
            fpSignal?.cancel()
            val signal = android.os.CancellationSignal()
            fpSignal = signal
            android.widget.Toast.makeText(this, "Touch the fingerprint sensor", android.widget.Toast.LENGTH_SHORT).show()
            fm.authenticate(
                null, signal, 0,
                object : android.hardware.fingerprint.FingerprintManager.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: android.hardware.fingerprint.FingerprintManager.AuthenticationResult?) {
                        fpSignal = null
                        onOk()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        // 5 = cancelled by us. Too many wrong touches lock the sensor for a while (7, 9).
                        if (errorCode == 7 || errorCode == 9) {
                            android.widget.Toast.makeText(this@MainActivity, "Too many tries. Use your PIN.", android.widget.Toast.LENGTH_LONG).show()
                        }
                    }

                    override fun onAuthenticationFailed() {
                        android.widget.Toast.makeText(this@MainActivity, "Fingerprint not recognised", android.widget.Toast.LENGTH_SHORT).show()
                    }
                },
                null,
            )
        } catch (_: Exception) {
            fingerprintNotReady()
        }
    }

    private fun askUnlock() {
        val km = getSystemService(KEYGUARD_SERVICE) as KeyguardManager
        if (!km.isDeviceSecure) {
            // The phone's lock was removed since the switch was turned on, so there is nothing to ask for.
            lockedState.value = false
            return
        }
        @Suppress("DEPRECATION")
        val intent = km.createConfirmDeviceCredentialIntent("Nyagro", "Unlock your private files")
        if (intent != null) {
            unlocking = true
            unlockLauncher.launch(intent)
        } else {
            lockedState.value = false
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        app.nyagro.ui.home.PipState.active = isInPictureInPictureMode
    }

    override fun onDestroy() {
        super.onDestroy()
        // A turn of the screen is not leaving. Otherwise the ViewModel stays only while a transfer still runs.
        if (!isChangingConfigurations) vm.screenGone()
    }

    override fun onStop() {
        fpSignal?.cancel()
        fpSignal = null
        super.onStop()
        if (!unlocking) vm.changeVault(false)
        stoppedAt = SystemClock.elapsedRealtime()
    }

    override fun onStart() {
        super.onStart()
        vm.onAppForeground()
        val coldStart = stoppedAt == 0L
        if (vm.lockEnabled && !unlocking && (coldStart || SystemClock.elapsedRealtime() - stoppedAt >= vm.autoLockMs)) {
            lockedState.value = true
            if (!vm.hasAppPin) askUnlock()
        }
    }

}

@Composable
private fun LockScreen(onUnlock: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.White).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        NyagroLogoTile(104.dp)
        Spacer(Modifier.height(24.dp))
        Text("Nyagro is locked", style = MaterialTheme.typography.headlineMedium, color = NyagroColors.Ink)
        Spacer(Modifier.height(24.dp))
        PrimaryButton("Unlock", onClick = onUnlock)
    }
}
