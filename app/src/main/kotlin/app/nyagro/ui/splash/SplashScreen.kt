package app.nyagro.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.ui.components.NyagroMark
import app.nyagro.ui.theme.NyagroColors
import kotlinx.coroutines.delay

private val EaseOutExpo = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

// The system splash draws the 108dp launcher foreground inside a 288dp frame (scale 8/3).
// The mark's 64 unit box is therefore 64 * 8/3 dp, so both splashes show the same picture at the same size.
private const val MARK_DP = 64f * 288f / 108f

@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val finished by rememberUpdatedState(onFinished)
    val credit = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        delay(250)
        credit.animateTo(1f, tween(700, easing = EaseOutExpo))
        delay(900)
        finished()
    }

    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.White)) {
        NyagroMark(Modifier.align(Alignment.Center).size(MARK_DP.dp))
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 36.dp)
                .graphicsLayer {
                    alpha = credit.value
                    translationY = (1f - credit.value) * 8.dp.toPx()
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("from", color = NyagroColors.NavInactive, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text("Ahmed Rasel", color = NyagroColors.Ink, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.4.sp)
        }
    }
}
