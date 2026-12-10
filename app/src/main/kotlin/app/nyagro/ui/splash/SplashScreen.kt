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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.ui.components.NyagroMark
import app.nyagro.ui.theme.NyagroColors
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val EaseOutExpo = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val finished by rememberUpdatedState(onFinished)
    val logo = remember { Animatable(0f) }
    val credit = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        coroutineScope {
            launch { logo.animateTo(1f, tween(1000, easing = EaseOutExpo)) }
            launch {
                delay(500)
                credit.animateTo(1f, tween(700, easing = EaseOutExpo))
            }
        }
        delay(550)
        finished()
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color.White, NyagroColors.Mist))),
    ) {
        NyagroMark(
            Modifier
                .align(Alignment.Center)
                .size(132.dp)
                .graphicsLayer {
                    val p = logo.value
                    alpha = p
                    scaleX = 0.84f + 0.16f * p
                    scaleY = 0.84f + 0.16f * p
                    translationY = (1f - p) * 18.dp.toPx()
                },
        )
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
