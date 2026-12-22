package app.nyagro.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.ui.components.NyagroLogoTile
import app.nyagro.ui.theme.NyagroColors
import app.nyagro.ui.theme.pageBackground
import kotlinx.coroutines.delay

private val EaseOutExpo = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

/** Splash board of the design: sky background, floating logo tile, wordmark, tagline, progress bar, credit. */
@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val finished by rememberUpdatedState(onFinished)
    val rise = remember { Animatable(0f) }
    val credit = remember { Animatable(0f) }
    val progress = remember { Animatable(0.25f) }

    LaunchedEffect(Unit) {
        rise.animateTo(1f, tween(700, easing = EaseOutExpo))
    }
    LaunchedEffect(Unit) {
        delay(600)
        credit.animateTo(1f, tween(600, easing = EaseOutExpo))
    }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(1500, easing = LinearEasing))
    }
    LaunchedEffect(Unit) {
        delay(1700)
        finished()
    }

    val float = rememberInfiniteTransition(label = "float")
    val floatY by float.animateFloat(
        initialValue = 0f,
        targetValue = -6f,
        animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Reverse),
        label = "floatY",
    )

    Box(Modifier.fillMaxSize().pageBackground()) {
        Column(
            Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.graphicsLayer { translationY = floatY.dp.toPx() }) {
                NyagroLogoTile(132.dp)
            }
            Spacer(Modifier.height(26.dp))
            Text(
                "Nyagro",
                color = NyagroColors.Ink,
                fontSize = 40.sp,
                lineHeight = 44.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-1.5).sp,
                modifier = Modifier.graphicsLayer {
                    alpha = rise.value
                    translationY = (1f - rise.value) * 10.dp.toPx()
                },
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Your private cloud, on Telegram",
                color = Color(0xFF3F5A75),
                fontSize = 15.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.graphicsLayer { alpha = rise.value },
            )
        }

        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 44.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // progress track 110 x 5
            Box(
                Modifier
                    .width(110.dp)
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0xFFDCEBFA)),
            ) {
                Box(
                    Modifier
                        .width((110f * progress.value).dp)
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFF6FA6D8), Color(0xFF2F6FA8)))),
                )
            }
            Spacer(Modifier.height(36.dp))
            Column(
                Modifier.graphicsLayer {
                    alpha = credit.value
                    translationY = (1f - credit.value) * 8.dp.toPx()
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("from", color = NyagroColors.NavInactive, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)
                Spacer(Modifier.height(2.dp))
                Text("AHMED RASEL", color = NyagroColors.Ink, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
            }
        }
    }
}
