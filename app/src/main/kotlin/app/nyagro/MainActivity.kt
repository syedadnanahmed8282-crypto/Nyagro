package app.nyagro

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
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
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        // The app is light only, so bars stay transparent with dark icons.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setContent {
            NyagroTheme {
                val auth by vm.authState.collectAsState()
                val error by vm.error.collectAsState()
                val name by vm.accountName.collectAsState()
                val channel by vm.channelState.collectAsState()
                val uploads by vm.uploads.collectAsState()
                val files by vm.files.collectAsState()
                BackHandler(enabled = vm.stage == Stage.Recovery && vm.rotating) { vm.cancelRotation() }
                // During the splash the window background (the sharp system splash mark) shows through.
                Box(
                    Modifier.fillMaxSize().background(
                        if (vm.stage == Stage.Splash) androidx.compose.ui.graphics.Color.Transparent
                        else androidx.compose.ui.graphics.Color.White,
                    ),
                ) {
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
                                HomeShell(
                                    accountName = name.orEmpty(),
                                    channel = channel,
                                    uploads = uploads,
                                    files = files,
                                    notice = notice,
                                    viewer = viewer,
                                    onDismissNotice = vm::dismissNotice,
                                    onRetry = vm::setupChannel,
                                    onNewStorage = vm::createNewStorage,
                                    onNewRecoveryKey = vm::startNewRecoveryKey,
                                    onPick = vm::upload,
                                    onDismissUpload = vm::dismissUpload,
                                    onRetryUpload = vm::retryUpload,
                                    onSave = vm::saveFile,
                                    onDelete = vm::deleteFile,
                                    onOpenImage = vm::openImage,
                                    onCloseViewer = vm::closeViewer,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
