package app.nyagro.ui.home

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import app.nyagro.ui.theme.NyagroTheme

/**
 * Full-screen, landscape video in its own window, so the rest of the app stays upright behind it.
 * It plays the same decrypted temporary file and hands the position back when it closes.
 */
class FullscreenActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val path = intent.getStringExtra(EXTRA_PATH).orEmpty()
        val name = intent.getStringExtra(EXTRA_NAME).orEmpty()
        val start = intent.getLongExtra(EXTRA_POSITION, 0L)
        val speed = intent.getFloatExtra(EXTRA_SPEED, 1f)
        if (intent.getBooleanExtra(EXTRA_SECURE, false)) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        if (path.isEmpty()) {
            finish()
            return
        }
        setContent {
            NyagroTheme {
                val live = rememberLive(path) { }
                LaunchedEffect(live) {
                    live.player.seekTo(start)
                    live.player.setPlaybackSpeed(speed)
                    live.speed = speed
                }
                val leave = remember(live) {
                    {
                        setResult(RESULT_OK, Intent().putExtra(EXTRA_POSITION, live.player.currentPosition))
                        finish()
                    }
                }
                BackHandler { leave() }
                VideoFull(name, live, onExit = leave)
            }
        }
    }

    companion object {
        const val EXTRA_PATH = "path"
        const val EXTRA_NAME = "name"
        const val EXTRA_POSITION = "position"
        const val EXTRA_SPEED = "speed"
        const val EXTRA_SECURE = "secure"
    }
}
