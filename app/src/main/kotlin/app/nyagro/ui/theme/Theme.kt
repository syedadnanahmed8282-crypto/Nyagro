package app.nyagro.ui.theme

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.TextUnit
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Scheme = lightColorScheme(
    primary = NyagroColors.Sky600,
    onPrimary = Color.White,
    secondary = NyagroColors.Sky400,
    background = Color.White,
    onBackground = NyagroColors.Ink,
    surface = Color.White,
    onSurface = NyagroColors.Ink,
    surfaceVariant = NyagroColors.Mist,
    onSurfaceVariant = NyagroColors.Muted,
    outline = NyagroColors.Line,
    error = NyagroColors.Danger,
)

/** The app is light only: white and sky blue. */
@Composable
fun NyagroTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, typography = NyagroTypography) {
        // Material gives every plain Text a 24sp line height. The design sets line heights itself, so plain Text uses the font's own.
        CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(lineHeight = TextUnit.Unspecified)) {
            content()
        }
    }
}
