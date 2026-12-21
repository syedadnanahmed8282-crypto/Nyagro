package app.nyagro.ui.home

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nyagro.device.PhoneFile
import app.nyagro.device.PhoneKind
import app.nyagro.people.PeopleEngine
import app.nyagro.people.PersonInfo
import app.nyagro.ui.components.AlertDialog
import app.nyagro.ui.components.GradientButton
import app.nyagro.ui.components.IconKind
import app.nyagro.ui.components.NIcon
import app.nyagro.ui.components.NyagroFieldShape
import app.nyagro.ui.components.ScreenTitle
import app.nyagro.ui.components.nyagroFieldColors
import app.nyagro.ui.theme.NyagroColors
import app.nyagro.ui.theme.raised
import kotlinx.coroutines.launch

/**
 * People: the faces found in the photos on this phone, grouped by person.
 * Everything happens on this phone. Photos and face data are never uploaded.
 */
@Composable
fun PeopleScreen(
    engine: PeopleEngine,
    onScan: (List<PhoneFile>) -> Unit,
    onStop: () -> Unit,
    onOpenDevice: (List<DevMedia>, DevMedia) -> Unit,
    hidden: Set<Int> = emptySet(),
    onHide: (Int) -> Unit = {},
) {
    val full by engine.state.collectAsState()
    val st = remember(full, hidden) { full.copy(people = full.people.filter { it.id !in hidden }) }
    LaunchedEffect(Unit) { engine.load() }
    var selected by remember { mutableStateOf<Int?>(null) }
    BackHandler(enabled = selected != null) { selected = null }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        PhoneFilesGate(header = { ScreenTitle("People") }) { result ->
            val photos = remember(result) { result.files.filter { it.kind == PhoneKind.Images && !it.isDir } }
            val sel = selected
            val person = st.people.firstOrNull { it.id == sel }
            if (person != null) {
                PersonDetail(engine, person, st.people, onOpenDevice, onBack = { selected = null }, onMerged = { selected = it }, onHide = { onHide(person.id); selected = null })
            } else {
                Overview(engine, st, photos, onScan, onStop, onOpen = { selected = it })
            }
        }
    }
}

@Composable
private fun Overview(
    engine: PeopleEngine,
    st: app.nyagro.people.PeopleState,
    photos: List<PhoneFile>,
    onScan: (List<PhoneFile>) -> Unit,
    onStop: () -> Unit,
    onOpen: (Int) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var confirmForget by remember { mutableStateOf(false) }
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                ScreenTitle("People")
                Text(
                    "Faces are found and compared on this phone only. Nothing is uploaded.",
                    color = NyagroColors.Muted, fontSize = 13.sp, lineHeight = 18.sp,
                )
                Spacer(Modifier.height(14.dp))
                Column(Modifier.fillMaxWidth().raised(RoundedCornerShape(22.dp), 12.dp).padding(16.dp)) {
                    when {
                        !st.loaded -> Text("Loading…", color = NyagroColors.Muted, fontSize = 14.sp)
                        st.scanning -> {
                            Text("Looking for faces: ${st.done} of ${st.total} photos", color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Spacer(Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { if (st.total > 0) st.done.toFloat() / st.total else 0f },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                color = NyagroColors.Sky600, trackColor = NyagroColors.Sky100,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text("You can leave this screen. Scanning continues while Nyagro is open.", color = NyagroColors.Muted, fontSize = 12.sp)
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "Stop", color = NyagroColors.Sky600, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onStop() }.padding(vertical = 6.dp, horizontal = 4.dp),
                            )
                        }
                        else -> {
                            Text(
                                if (st.photosLooked == 0) "Find the people in your photos" else "${st.photosLooked} photos checked · ${st.facesFound} faces",
                                color = NyagroColors.Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                            )
                            Spacer(Modifier.height(10.dp))
                            GradientButton(
                                if (st.photosLooked == 0) "Scan ${photos.size} photos" else "Scan new photos",
                                onClick = { onScan(photos) }, modifier = Modifier.fillMaxWidth(), enabled = photos.isNotEmpty(),
                            )
                        }
                    }
                    st.error?.let { Text(it, color = NyagroColors.Danger, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)) }
                }
                Spacer(Modifier.height(6.dp))
                if (st.people.isNotEmpty()) {
                    Text("${st.people.size} people", color = NyagroColors.Muted, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
                } else if (st.loaded && !st.scanning && st.photosLooked > 0) {
                    Text("No person with two or more photos yet.", color = NyagroColors.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
                }
            }
        }
        items(st.people, key = { it.id }) { p ->
            Column(Modifier.clip(RoundedCornerShape(14.dp)).clickable { onOpen(p.id) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Face(engine, p, Modifier.fillMaxWidth(0.86f).aspectRatio(1f))
                Spacer(Modifier.height(6.dp))
                Text(
                    p.name.ifEmpty { "Unnamed" }, color = if (p.name.isEmpty()) NyagroColors.Muted else NyagroColors.Ink,
                    fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                )
                Text(if (p.photos == 1) "1 photo" else "${p.photos} photos", color = NyagroColors.Muted, fontSize = 11.sp)
            }
        }
        if (st.photosLooked > 0 && !st.scanning) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    "Delete People data", color = NyagroColors.Danger, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                    modifier = Modifier.padding(top = 10.dp).clip(RoundedCornerShape(10.dp)).clickable { confirmForget = true }.padding(vertical = 8.dp, horizontal = 4.dp),
                )
            }
        }
    }
    if (confirmForget) {
        AlertDialog(
            onDismissRequest = { confirmForget = false },
            title = { Text("Delete People data?") },
            text = { Text("The faces and names saved on this phone are removed. Your photos are not touched. You can scan again later.") },
            confirmButton = { TextButton(onClick = { confirmForget = false; scope.launch { engine.forgetAll() } }) { Text("Delete", color = NyagroColors.Danger) } },
            dismissButton = { TextButton(onClick = { confirmForget = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Face(engine: PeopleEngine, p: PersonInfo, modifier: Modifier) {
    val bmp by produceState<Bitmap?>(null, p.id, p.photos) { value = try { engine.faceOf(p.id) } catch (_: Exception) { null } }
    Box(modifier.clip(CircleShape).background(NyagroColors.Sky100), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else NIcon(IconKind.Image, NyagroColors.Sky600, Modifier.size(28.dp))
    }
}

@Composable
private fun PersonDetail(
    engine: PeopleEngine,
    person: PersonInfo,
    all: List<PersonInfo>,
    onOpenDevice: (List<DevMedia>, DevMedia) -> Unit,
    onBack: () -> Unit,
    onMerged: (Int) -> Unit,
    onHide: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val photos by produceState<List<DevMedia>>(emptyList(), person.id, person.photos) { value = engine.photosOf(person.id) }
    var rename by remember { mutableStateOf(false) }
    var merge by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Text(
            "‹ People", color = NyagroColors.Sky600, fontWeight = FontWeight.Bold, fontSize = 15.sp,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onBack() }.padding(vertical = 6.dp, horizontal = 4.dp),
        )
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
            Face(engine, person, Modifier.size(64.dp))
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(person.name.ifEmpty { "Unnamed" }, color = NyagroColors.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (person.photos == 1) "1 photo" else "${person.photos} photos", color = NyagroColors.Muted, fontSize = 13.sp)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Add a name", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                modifier = Modifier.clip(RoundedCornerShape(18.dp)).background(NyagroColors.Sky600).clickable { rename = true }.padding(horizontal = 16.dp, vertical = 9.dp),
            )
            Text(
                "Hide", color = NyagroColors.Sky600, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                modifier = Modifier.clip(RoundedCornerShape(18.dp)).background(NyagroColors.Sky100).clickable { onHide() }.padding(horizontal = 16.dp, vertical = 9.dp),
            )
            if (all.size > 1) {
                Text(
                    "Same person as…", color = NyagroColors.Sky600, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                    modifier = Modifier.clip(RoundedCornerShape(18.dp)).background(NyagroColors.Sky100).clickable { merge = true }.padding(horizontal = 16.dp, vertical = 9.dp),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(photos, key = { it.id }) { m ->
                Box(
                    Modifier.aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(Color(0xFFDCE9F6)).clickable { onOpenDevice(photos, m) },
                ) {
                    val bmp by produceState<Bitmap?>(null, m.id) { value = DeviceThumbs.load(context, m.path, 220, m.uri) }
                    bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                }
            }
        }
    }
    if (rename) {
        var text by remember { mutableStateOf(person.name) }
        AlertDialog(
            onDismissRequest = { rename = false },
            title = { Text("Name this person") },
            text = {
                OutlinedTextField(
                    text, { text = it }, singleLine = true, placeholder = { Text("Name") },
                    shape = NyagroFieldShape, colors = nyagroFieldColors(),
                )
            },
            confirmButton = { TextButton(onClick = { rename = false; scope.launch { engine.rename(person.id, text) } }) { Text("Save", color = NyagroColors.Sky600) } },
            dismissButton = { TextButton(onClick = { rename = false }) { Text("Cancel") } },
        )
    }
    if (merge) {
        AlertDialog(
            onDismissRequest = { merge = false },
            title = { Text("Same person as…") },
            text = {
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    Text("Pick the person these photos belong to. The two groups are joined.", fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    all.filter { it.id != person.id }.take(60).forEach { other ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .clickable { merge = false; scope.launch { engine.merge(person.id, other.id); onMerged(other.id) } }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Face(engine, other, Modifier.size(40.dp))
                            Text(
                                other.name.ifEmpty { "Unnamed" } + " · ${other.photos}", color = NyagroColors.Ink, fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp, modifier = Modifier.padding(start = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { merge = false }) { Text("Cancel") } },
        )
    }
}
