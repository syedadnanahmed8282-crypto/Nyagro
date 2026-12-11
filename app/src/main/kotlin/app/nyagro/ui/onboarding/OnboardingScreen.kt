package app.nyagro.ui.onboarding

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.ui.components.DoneDot
import app.nyagro.ui.components.LockGlyph
import app.nyagro.ui.components.NyagroMark
import app.nyagro.ui.components.PrimaryButton
import app.nyagro.ui.components.TypeTile
import app.nyagro.ui.theme.NyagroColors
import app.nyagro.ui.theme.raised
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

private const val PAGES = 4

@Composable
fun OnboardingScreen(onFinished: () -> Unit) {
    val pager = rememberPagerState(pageCount = { PAGES })
    val scope = rememberCoroutineScope()
    val last = pager.currentPage == PAGES - 1

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NyagroMark(Modifier.size(32.dp))
            Spacer(Modifier.width(8.dp))
            Text("Nyagro", color = NyagroColors.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
            Spacer(Modifier.weight(1f))
            Text(
                "Skip",
                color = NyagroColors.Muted,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onFinished)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }

        HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { page ->
            Column(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val o = ((pager.currentPage - page) + pager.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
                        alpha = 1f - o * 0.7f
                        translationY = o * 28.dp.toPx()
                    }
                    .padding(horizontal = 24.dp),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    when (page) {
                        0 -> BackupArt(active = pager.currentPage == 0)
                        1 -> SearchArt()
                        2 -> RestoreArt()
                        else -> PrivacyArt()
                    }
                }
                Spacer(Modifier.height(20.dp))
                Text(titleFor(page), style = MaterialTheme.typography.headlineLarge, color = NyagroColors.Ink)
                Spacer(Modifier.height(10.dp))
                Text(bodyFor(page), style = MaterialTheme.typography.bodyLarge, color = NyagroColors.Muted)
                Spacer(Modifier.height(12.dp))
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                repeat(PAGES) { i ->
                    val on = pager.currentPage == i
                    val w by animateDpAsState(if (on) 24.dp else 8.dp, tween(300), label = "dotW")
                    val c by animateColorAsState(if (on) NyagroColors.Sky600 else NyagroColors.Line, tween(300), label = "dotC")
                    Box(Modifier.height(8.dp).width(w).clip(RoundedCornerShape(50)).background(c))
                }
            }
            Spacer(Modifier.width(24.dp))
            PrimaryButton(
                text = if (last) "Get started" else "Next",
                onClick = {
                    if (last) onFinished() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private fun titleFor(page: Int) = when (page) {
    0 -> "Backed up and\nlocked, quietly."
    1 -> "Everything,\nin its place."
    2 -> "New phone?\nPick up right here."
    else -> "Private\nby design."
}

private fun bodyFor(page: Int) = when (page) {
    0 -> "Photos, videos and documents are encrypted on your phone, then stored in your own Telegram account."
    1 -> "Smart folders and instant search. File names are decrypted only on your device."
    2 -> "Sign in with Telegram, enter your recovery key, and your folders and files come back."
    else -> "Nyagro never sees your files or your key. Keep your recovery key safe: without it, nobody can bring your files back."
}

// ---------------------------------------------------------------- illustrations

@Composable
private fun FileRow(tag: String, tagColor: Color, name: String, meta: String, trailing: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        TypeTile(tag, tagColor)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(meta, color = NyagroColors.Muted, fontSize = 12.sp)
        }
        trailing()
    }
}

@Composable
private fun BackupArt(active: Boolean) {
    var go by remember { mutableStateOf(false) }
    LaunchedEffect(active) { go = active }
    val progress by animateFloatAsState(if (go) 0.64f else 0f, tween(1400), label = "backupProgress")
    Column(Modifier.fillMaxWidth().raised().padding(18.dp)) {
        Text("ENCRYPTING AND BACKING UP", style = MaterialTheme.typography.labelSmall, color = NyagroColors.Sky600)
        Spacer(Modifier.height(6.dp))
        FileRow("JPG", NyagroColors.Sky400, "Trip.jpg", "2.4 MB") { DoneDot() }
        FileRow("PDF", NyagroColors.Navy, "Notes.pdf", "Encrypting") {
            Text("${(progress * 100).toInt()}%", color = NyagroColors.Sky600, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(50))
                .background(NyagroColors.Line),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(progress)
                    .height(6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Brush.horizontalGradient(listOf(NyagroColors.ButtonTop, NyagroColors.ButtonBottom))),
            )
        }
        FileRow("MP4", NyagroColors.Sky600, "Clip.mp4", "48 MB") {
            Text("Waiting", color = NyagroColors.NavInactive, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
    }
}

@Composable
private fun SearchArt() {
    Column(Modifier.fillMaxWidth().raised().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(NyagroColors.Sky100.copy(alpha = 0.6f))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("holiday", color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("All", "Photos", "Docs", "Videos").forEachIndexed { i, label ->
                Text(
                    label,
                    color = if (i == 0) Color.White else NyagroColors.Muted,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (i == 0) NyagroColors.Sky600 else NyagroColors.Mist)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
        FileRow("DIR", NyagroColors.Navy, "Holiday 2024", "Folder · 128 items") {}
        FileRow("JPG", NyagroColors.Sky400, "holiday_beach.jpg", "Photo · 3.1 MB") {}
        FileRow("PDF", NyagroColors.Navy, "holiday_tickets.pdf", "PDF · 420 KB") {}
        FileRow("MP4", NyagroColors.Sky600, "Holiday reel.mp4", "Video · 64 MB") {}
        Text(
            "Searched on this phone. Names stay encrypted.",
            color = NyagroColors.Muted,
            fontSize = 12.sp,
        )
    }
}

@Composable
private fun PhoneCard(label: String, highlighted: Boolean) {
    Column(
        Modifier
            .width(120.dp)
            .height(190.dp)
            .then(if (highlighted) Modifier.raised(RoundedCornerShape(26.dp)) else Modifier.clip(RoundedCornerShape(26.dp)).background(NyagroColors.Mist))
            .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(Modifier.width(36.dp).height(5.dp).clip(RoundedCornerShape(50)).background(NyagroColors.Line))
        if (highlighted) NyagroMark(Modifier.size(56.dp)) else LockGlyph(Modifier.size(44.dp), NyagroColors.NavInactive)
        Text(label, color = if (highlighted) NyagroColors.Ink else NyagroColors.Muted, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
    }
}

@Composable
private fun RestoreArt() {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PhoneCard("Old phone", highlighted = false)
            Text("→", color = NyagroColors.Sky600, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 14.dp))
            PhoneCard("New phone", highlighted = true)
        }
        Spacer(Modifier.height(20.dp))
        Text(
            "Telegram sign-in + your recovery key",
            color = NyagroColors.Sky600,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(NyagroColors.Sky100)
                .padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun PrivacyArt() {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Box(
            Modifier
                .size(96.dp)
                .raised(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp, bottomStart = 48.dp, bottomEnd = 48.dp), elevation = 16.dp)
                .padding(10.dp)
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 42.dp, bottomEnd = 42.dp))
                .background(Brush.verticalGradient(listOf(NyagroColors.ButtonTop, NyagroColors.ButtonBottom))),
            contentAlignment = Alignment.Center,
        ) {
            LockGlyph(Modifier.size(44.dp))
        }
        Column(Modifier.fillMaxWidth().raised().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(
                "Encrypted before it leaves your phone",
                "Stored in your own Telegram account",
                "Only your recovery key opens it",
            ).forEach { line ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DoneDot()
                    Spacer(Modifier.width(12.dp))
                    Text(line, color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }
    }
}
