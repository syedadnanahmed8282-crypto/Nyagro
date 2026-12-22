package app.nyagro.ui.onboarding

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.ui.components.IconChip
import app.nyagro.ui.components.IconKind
import app.nyagro.ui.components.NIcon
import app.nyagro.ui.components.NyagroLogoTile
import app.nyagro.ui.components.NyagroMark
import app.nyagro.ui.components.typeStyle
import app.nyagro.ui.theme.NyagroColors
import app.nyagro.ui.theme.PageKind
import app.nyagro.ui.theme.pageBackground
import app.nyagro.ui.theme.raised
import kotlinx.coroutines.launch

private const val PAGES = 4
private val Blue = Color(0xFF2A6AA3)
private val Ink = Color(0xFF16324F)
private val Muted = Color(0xFF5F748A)
private val Track = Color(0xFFD5E5F5)

/** Gradient round button shared with the permission screen. */
@Composable
fun RoundNextButton(onClick: () -> Unit) {
    Box(
        Modifier
            .size(64.dp)
            .shadow(16.dp, RoundedCornerShape(32.dp), clip = false, ambientColor = Color(0x662C6396), spotColor = Color(0x992C6396))
            .clip(RoundedCornerShape(32.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF3578B5), Color(0xFF285C8F))))
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) { NIcon(IconKind.Arrow, Color.White, Modifier.size(26.dp)) }
}

/** Logo, name and a text button on the right. Shared with the permission screen. */
@Composable
fun BrandHeader(action: String, onAction: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        NyagroLogoTile(30.dp)
        Spacer(Modifier.width(8.dp))
        Text("Nyagro", color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, modifier = Modifier.weight(1f))
        Text(
            action, color = Muted, fontWeight = FontWeight.Bold, fontSize = 14.sp,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onAction() }.padding(horizontal = 6.dp, vertical = 10.dp),
        )
    }
}

@Composable
fun BigTitle(text: String) {
    Text(text, color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-1.2).sp)
}

@Composable
fun BodyText(text: String) {
    Text(text, color = Muted, fontSize = 15.sp, lineHeight = 23.sp)
}

@Composable
fun OnboardingScreen(onFinished: () -> Unit) {
    val pager = rememberPagerState(pageCount = { PAGES })
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxSize().pageBackground(PageKind.Blobs).statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.height(10.dp))
            BrandHeader("Skip", onFinished)
            HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { page ->
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 24.dp, end = 24.dp, bottom = 120.dp),
                ) {
                    when (page) {
                        0 -> PageBackup(active = pager.currentPage == 0)
                        1 -> PageSearch()
                        2 -> PageRestore()
                        else -> PagePrivacy()
                    }
                }
            }
        }
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 28.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                repeat(PAGES) { i ->
                    val on = pager.currentPage == i
                    Box(
                        Modifier.height(7.dp).width(if (on) 28.dp else 7.dp).clip(RoundedCornerShape(4.dp))
                            .background(if (on) Blue else Color(0xFFC9DFF4)),
                    )
                }
            }
            RoundNextButton {
                if (pager.currentPage == PAGES - 1) onFinished()
                else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
            }
        }
    }
}

// ------------------------------------------------------------------ page 1: backup

@Composable
private fun PageBackup(active: Boolean) {
    var go by remember { mutableStateOf(false) }
    LaunchedEffect(active) { go = active }
    val ring by animateFloatAsState(if (go) 0.70f else 0.1f, tween(1200), label = "ring")
    val bar by animateFloatAsState(if (go) 0.64f else 0.1f, tween(1400), label = "bar")
    Spacer(Modifier.height(14.dp))
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(116.dp)
                .shadow(22.dp, RoundedCornerShape(58.dp), clip = false, ambientColor = Color(0x552C6396), spotColor = Color(0x882C6396))
                .clip(RoundedCornerShape(58.dp))
                .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFE8F3FF)))),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(116.dp)) {
                val sw = 4.dp.toPx()
                val r = size.width * 53f / 116f
                drawCircle(Track, r, center, style = Stroke(sw))
                drawArc(
                    Blue, -90f, 360f * ring, false,
                    topLeft = Offset(center.x - r, center.y - r), size = Size(r * 2, r * 2),
                    style = Stroke(sw, cap = StrokeCap.Round),
                )
            }
            NIcon(IconKind.CloudUp, Blue, Modifier.size(40.dp))
        }
    }
    Spacer(Modifier.height(20.dp))
    Column(Modifier.fillMaxWidth().raised(RoundedCornerShape(26.dp), 14.dp).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 10.dp)) {
        Row(Modifier.fillMaxWidth().height(26.dp), verticalAlignment = Alignment.CenterVertically) {
            NIcon(IconKind.Lock, Blue, Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
            Text("Encrypting and backing up", color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Text("1/3", color = Blue, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        MiniRow("image/jpeg", "Trip.jpg") {
            Column(Modifier.weight(1f)) {
                Text("Trip.jpg", color = Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text("2.4 MB", color = Muted, fontSize = 11.sp)
            }
            Box(
                Modifier.size(26.dp).clip(RoundedCornerShape(13.dp)).background(Brush.verticalGradient(listOf(Color(0xFF5AA3DE), Blue))),
                contentAlignment = Alignment.Center,
            ) { NIcon(IconKind.Check, Color.White, Modifier.size(14.dp)) }
        }
        MiniRow("application/pdf", "Notes.pdf") {
            Column(Modifier.weight(1f)) {
                Text("Notes.pdf", color = Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Track)) {
                    Box(
                        Modifier.fillMaxWidth(bar).height(6.dp).clip(RoundedCornerShape(3.dp))
                            .background(Brush.verticalGradient(listOf(Color(0xFF5AA3DE), Blue))),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Text("${(bar * 100).toInt()}%", color = Blue, fontWeight = FontWeight.Bold, fontSize = 11.sp)
        }
        MiniRow("video/mp4", "Clip.mp4") {
            Column(Modifier.weight(1f)) {
                Text("Clip.mp4", color = Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text("48 MB", color = Muted, fontSize = 11.sp)
            }
            Text("Waiting", color = Muted, fontSize = 11.sp)
        }
    }
    Spacer(Modifier.height(28.dp))
    BigTitle("Backed up and\nlocked, quietly.")
    Spacer(Modifier.height(12.dp))
    BodyText("Photos, videos and documents are encrypted on your phone, then stored in your own Telegram account.")
}

@Composable
private fun MiniRow(mime: String, @Suppress("UNUSED_PARAMETER") name: String, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val st = typeStyle(mime)
    Row(Modifier.fillMaxWidth().height(50.dp), verticalAlignment = Alignment.CenterVertically) {
        IconChip(st.icon, st.fg, st.bg, size = 36.dp, iconSize = 18.dp, radius = 12.dp, bg2 = st.bg2)
        Spacer(Modifier.width(12.dp))
        content()
    }
}

// ------------------------------------------------------------------ page 2: search

@Composable
private fun PageSearch() {
    Spacer(Modifier.height(16.dp))
    Row(
        Modifier.fillMaxWidth().height(54.dp).raised(RoundedCornerShape(27.dp), 14.dp).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NIcon(IconKind.Search, Blue, Modifier.size(24.dp))
        Spacer(Modifier.width(10.dp))
        Text("holiday", color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        Spacer(Modifier.width(2.dp))
        Box(Modifier.width(2.dp).height(20.dp).clip(RoundedCornerShape(1.dp)).background(Blue))
    }
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("All", "Photos", "Docs", "Videos").forEachIndexed { i, label ->
            val on = i == 1
            Box(
                Modifier
                    .height(32.dp)
                    .then(if (on) Modifier.shadow(8.dp, RoundedCornerShape(16.dp), clip = false, ambientColor = Color(0x552C6396), spotColor = Color(0x882C6396)) else Modifier)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (on) Brush.verticalGradient(listOf(Color(0xFF3578B5), Color(0xFF285C8F))) else Brush.verticalGradient(listOf(Color.White, Color.White)))
                    .then(if (on) Modifier else Modifier.border(1.dp, Color(0xFFE1EDF8), RoundedCornerShape(16.dp)))
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label, color = if (on) Color.White else Ink, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
        }
    }
    Spacer(Modifier.height(12.dp))
    Column(Modifier.fillMaxWidth().raised(RoundedCornerShape(26.dp), 14.dp).padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 12.dp)) {
        SearchRow("", "Holiday", " 2024", "Folder · 128 items", "folder")
        SearchRow("", "holiday", "_beach.jpg", "Photo · 3.1 MB", "image/jpeg")
        SearchRow("", "holiday", "_tickets.pdf", "PDF · 420 KB", "application/pdf")
        SearchRow("", "Holiday", " reel.mp4", "Video · 64 MB", "video/mp4")
    }
    Spacer(Modifier.height(12.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        NIcon(IconKind.Lock, Blue, Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        Text("Searched on this phone. Names stay encrypted.", color = Muted, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
    }
    Spacer(Modifier.height(22.dp))
    BigTitle("Everything,\nin its place.")
    Spacer(Modifier.height(12.dp))
    BodyText("Smart folders and instant search. File names are decrypted only on your device.")
}

@Composable
private fun SearchRow(@Suppress("UNUSED_PARAMETER") pre: String, hit: String, rest: String, meta: String, mime: String) {
    val st = if (mime == "folder") typeStyle("") else typeStyle(mime)
    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        IconChip(if (mime == "folder") IconKind.Folder else st.icon, st.fg, st.bg, size = 36.dp, iconSize = 18.dp, radius = 12.dp, bg2 = st.bg2)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(background = Color(0xFFCFE6FC))) { append(hit) }
                    append(rest)
                },
                color = Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp,
            )
            Text(meta, color = Muted, fontSize = 11.sp)
        }
    }
}

// ------------------------------------------------------------------ page 3: restore

@Composable
private fun PhoneArt(angle: Float, filled: Int, label: String, labelColor: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        val outer = RoundedCornerShape(36.dp)
        Box(
            Modifier
                .graphicsLayer { rotationZ = angle }
                .size(width = 128.dp, height = 208.dp)
                .shadow(24.dp, outer, clip = false, ambientColor = Color(0x552C6396), spotColor = Color(0x882C6396))
                .clip(outer)
                .background(Color.White)
                .border(1.dp, Color(0xFFE1EDF8), outer)
                .padding(6.dp),
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(30.dp))
                    .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFEAF4FF))))
                    .border(1.dp, Color(0xFFD7E7F7), RoundedCornerShape(30.dp))
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NyagroMark(Modifier.size(38.dp))
                val widths = listOf(1f, 0.8f, 0.6f, 0.9f)
                widths.forEachIndexed { i, w ->
                    val full = i < filled
                    Box(
                        Modifier.fillMaxWidth(w).height(8.dp).clip(RoundedCornerShape(4.dp))
                            .background(if (full) Brush.horizontalGradient(listOf(Color(0xFF8CC8F8), Color(0xFF5AA3DE))) else Brush.horizontalGradient(listOf(Track, Track))),
                    )
                }
            }
        }
        Text(label, color = labelColor, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

@Composable
private fun PageRestore() {
    Spacer(Modifier.height(28.dp))
    Box(Modifier.fillMaxWidth().height(250.dp)) {
        Row(Modifier.fillMaxSize().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            PhoneArt(-4f, 4, "Old phone", Muted)
            PhoneArt(4f, 2, "New phone", Blue)
        }
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = 84.dp)
                .size(56.dp)
                .shadow(16.dp, RoundedCornerShape(28.dp), clip = false, ambientColor = Color(0x662C6396), spotColor = Color(0x992C6396))
                .clip(RoundedCornerShape(28.dp))
                .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFCFE4FA)))),
            contentAlignment = Alignment.Center,
        ) { NIcon(IconKind.Key, Blue, Modifier.size(26.dp)) }
    }
    Spacer(Modifier.height(10.dp))
    Row(
        Modifier.fillMaxWidth().height(48.dp).raised(RoundedCornerShape(24.dp), 14.dp).padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        NIcon(IconKind.Shield, Blue, Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text("Telegram sign-in + your recovery key", color = Ink, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
    Spacer(Modifier.height(26.dp))
    BigTitle("New phone?\nPick up right here.")
    Spacer(Modifier.height(12.dp))
    BodyText("Sign in with Telegram, enter your recovery key, and your folders and files come back.")
}

// ------------------------------------------------------------------ page 4: privacy

@Composable
private fun ShieldArt(size: Dp) {
    Canvas(Modifier.size(size)) {
        val k = this.size.width / 64f
        val body = Path().apply {
            moveTo(32f * k, 6f * k)
            lineTo(52f * k, 14f * k)
            lineTo(52f * k, 29f * k)
            cubicTo(52f * k, 43f * k, 43.5f * k, 52f * k, 32f * k, 58f * k)
            cubicTo(20.5f * k, 52f * k, 12f * k, 43f * k, 12f * k, 29f * k)
            lineTo(12f * k, 14f * k)
            close()
        }
        drawPath(body, Brush.verticalGradient(listOf(Color(0xFF1B5A9E), Color(0xFF16324F))))
        val tick = Path().apply {
            moveTo(22.5f * k, 32f * k)
            lineTo(29.5f * k, 39f * k)
            lineTo(42f * k, 25f * k)
        }
        drawPath(tick, Color(0xFF7CC3FF), style = Stroke(4.5f * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun PagePrivacy() {
    Spacer(Modifier.height(14.dp))
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(128.dp)
                .shadow(28.dp, RoundedCornerShape(44.dp), clip = false, ambientColor = Color(0x662C6396), spotColor = Color(0x992C6396))
                .clip(RoundedCornerShape(44.dp))
                .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFD9EAFC)))),
            contentAlignment = Alignment.Center,
        ) { ShieldArt(76.dp) }
    }
    Spacer(Modifier.height(24.dp))
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        CheckPill(1f, "Encrypted before it leaves your phone")
        CheckPill(0.94f, "Stored in your own Telegram account")
        CheckPill(0.88f, "Only your recovery key opens it")
    }
    Spacer(Modifier.height(28.dp))
    BigTitle("Private\nby design.")
    Spacer(Modifier.height(12.dp))
    BodyText("Nyagro never sees your files or your key. Keep your recovery key safe: without it, nobody can bring your files back.")
}

@Composable
private fun CheckPill(fraction: Float, text: String) {
    Row(
        Modifier.fillMaxWidth(fraction).height(52.dp).raised(RoundedCornerShape(26.dp), 12.dp).padding(start = 12.dp, end = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(28.dp).clip(RoundedCornerShape(14.dp)).background(Brush.verticalGradient(listOf(Color(0xFF5AA3DE), Blue))),
            contentAlignment = Alignment.Center,
        ) { NIcon(IconKind.Check, Color.White, Modifier.size(15.dp)) }
        Spacer(Modifier.width(12.dp))
        Text(text, color = Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
    }
}
