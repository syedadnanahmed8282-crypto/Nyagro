package app.nyagro.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.nyagro.R

// Plus Jakarta Sans (bundled in res/font). Bangla text falls back to the system font automatically.
private val Family = FontFamily(
    Font(R.font.plus_jakarta_sans_regular, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans_medium, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans_semibold, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans_bold, FontWeight.Bold),
    Font(R.font.plus_jakarta_sans_extrabold, FontWeight.ExtraBold),
)

private val Base = Typography()

val NyagroTypography = Typography(
    displayLarge = Base.displayLarge.copy(fontFamily = Family),
    displayMedium = Base.displayMedium.copy(fontFamily = Family),
    displaySmall = Base.displaySmall.copy(fontFamily = Family),
    headlineLarge = TextStyle(fontFamily = Family, fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.6).sp),
    headlineMedium = TextStyle(fontFamily = Family, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.4).sp),
    headlineSmall = Base.headlineSmall.copy(fontFamily = Family),
    titleLarge = Base.titleLarge.copy(fontFamily = Family),
    titleMedium = TextStyle(fontFamily = Family, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = Base.titleSmall.copy(fontFamily = Family),
    bodyLarge = TextStyle(fontFamily = Family, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = Family, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = Base.bodySmall.copy(fontFamily = Family),
    labelLarge = TextStyle(fontFamily = Family, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = Base.labelMedium.copy(fontFamily = Family),
    labelSmall = TextStyle(fontFamily = Family, fontWeight = FontWeight.Bold, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.6.sp),
)
