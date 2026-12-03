package com.drummer.metronome

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

data class SongTab(
    val id: Long,
    var name: String,
    var beats: Int,
    var bpm: Int
)

object Palette {
    val choices = listOf(
        Color(0xFF2196F3), Color(0xFF4CAF50), Color(0xFFFF9800),
        Color(0xFFE91E63), Color(0xFF9C27B0), Color(0xFFF44336),
        Color(0xFF00BCD4), Color(0xFFFFEB3B)
    )
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val (pool, sounds) = SoundFactory.build(this)
        val engine = MetronomeEngine(pool, sounds)
        val prefs = getSharedPreferences("metronome", MODE_PRIVATE)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                MetronomeApp(engine, prefs)
            }
        }
    }
}

@Composable
fun MetronomeApp(engine: MetronomeEngine, prefs: android.content.SharedPreferences) {
    val defaultTabName = stringResource(R.string.default_tab_name, 1)
    var tabs by remember {
        mutableStateOf(
            loadTabs(prefs).ifEmpty { listOf(SongTab(0L, defaultTabName, 4, 100)) }
        )
    }
    var selected by remember { mutableIntStateOf(0) }
    var showSettings by remember { mutableStateOf(false) }
    var showTabEditor by remember { mutableStateOf(false) }
    var activeBeat by remember { mutableIntStateOf(-1) }
    var playing by remember { mutableStateOf(false) }
    var volume by remember { mutableFloatStateOf(prefs.getFloat("volume", 0.8f)) }
    var sound by remember {
        mutableStateOf(
            SoundFactory.SoundType.values().getOrElse(prefs.getInt("sound", 0)) { SoundFactory.SoundType.CLICK }
        )
    }
    var accentColorIndex by remember { mutableIntStateOf(prefs.getInt("accentColor", 4)) }
    var normalColorIndex by remember { mutableIntStateOf(prefs.getInt("normalColor", 0)) }

    val current = tabs.getOrNull(selected) ?: tabs.first()

    fun persist() {
        prefs.edit().putString("tabs", tabsToJson(tabs)).apply()
    }

    LaunchedEffect(playing, current.beats, current.bpm, volume, sound) {
        engine.beatsPerBar = current.beats
        engine.bpm = current.bpm
        engine.volume = volume
        engine.sound = sound
        if (playing) {
            activeBeat = -1
            engine.onBeat = { activeBeat = it }
            engine.start()
        } else {
            engine.stop()
            activeBeat = -1
        }
    }

    DisposableEffect(Unit) {
        onDispose { engine.stop() }
    }

    val newTabName = stringResource(R.string.default_tab_name, tabs.size + 1)
    val context = LocalContext.current

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(tabsToJson(tabs).toByteArray())
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val imported = runCatching {
                context.contentResolver.openInputStream(uri)
                    ?.bufferedReader()?.use { it.readText() }?.let { parseTabs(it) }
            }.getOrNull()
            if (!imported.isNullOrEmpty()) {
                tabs = imported
                selected = 0
                persist()
            }
        }
    }

    if (showSettings) {
        SettingsScreen(
            sound = sound,
            onSound = { sound = it; prefs.edit().putInt("sound", it.ordinal).apply() },
            accentIndex = accentColorIndex,
            normalIndex = normalColorIndex,
            onAccent = { accentColorIndex = it; prefs.edit().putInt("accentColor", it).apply() },
            onNormal = { normalColorIndex = it; prefs.edit().putInt("normalColor", it).apply() },
            onExport = {
                exportLauncher.launch("setlist.json")
            },
            onImport = {
                importLauncher.launch(arrayOf("application/json", "application/octet-stream", "text/*"))
            },
            onBack = { showSettings = false }
        )
        return
    }

    if (showTabEditor) {
        TabEditorDialog(
            tabs = tabs,
            onRename = { i, name ->
                tabs = tabs.toMutableList().also { it[i] = it[i].copy(name = name) }; persist()
            },
            onMove = { from, to ->
                tabs = tabs.toMutableList().also { l -> l.add(to, l.removeAt(from)) }
                if (selected == from) selected = to
                persist()
            },
            onDelete = { i ->
                if (tabs.size > 1) {
                    tabs = tabs.toMutableList().also { it.removeAt(i) }
                    selected = 0
                    persist()
                }
            },
            onAdd = {
                tabs = tabs + SongTab(System.currentTimeMillis(), newTabName, 4, 100)
                selected = tabs.size - 1
                persist()
            },
            onDismiss = { showTabEditor = false }
        )
    }

    val isLandscape =
        LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    DisposableEffect(isLandscape) {
        val am = context.getSystemService(AudioManager::class.java)
        val streams = listOf(
            AudioManager.STREAM_RING,
            AudioManager.STREAM_NOTIFICATION,
            AudioManager.STREAM_ALARM,
            AudioManager.STREAM_SYSTEM
        )
        val saved = mutableMapOf<Int, Int>()
        if (am != null && isLandscape) {
            streams.forEach { s ->
                runCatching {
                    saved[s] = am.getStreamVolume(s)
                    am.setStreamVolume(s, 0, 0)
                }
            }
        }
        onDispose {
            saved.forEach { (s, v) ->
                runCatching { am?.setStreamVolume(s, v, 0) }
            }
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (!isLandscape) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                Image(
                    painter = painterResource(R.drawable.logo),
                    contentDescription = null,
                    modifier = Modifier.padding(top = 14.dp).height(80.dp).alpha(0.9f)
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TabBar(
                tabs = tabs,
                selected = selected,
                onSelect = { selected = it },
                onMove = { from, to ->
                    tabs = tabs.toMutableList().also { l -> l.add(to, l.removeAt(from)) }
                    if (selected == from) selected = to
                    persist()
                },
                onEdit = { showTabEditor = true },
                modifier = Modifier.weight(1f)
            )
        }
        if (!isLandscape) {
            Text(
                stringResource(R.string.hint_drag_drop),
                Modifier.padding(horizontal = 16.dp),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
            )
        }

        current.let { tab ->
            val bpmControls = @Composable {
                BpmSelector(bpm = tab.bpm, onChange = { newBpm ->
                    tabs = tabs.toMutableList().also { l -> l[selected] = l[selected].copy(bpm = newBpm) }
                    persist()
                })
                Spacer(Modifier.height(8.dp))
                TimeSignatureSelector(beats = tab.beats, onChange = { newBeats ->
                    tabs = tabs.toMutableList().also { l -> l[selected] = l[selected].copy(beats = newBeats) }
                    persist()
                })
            }
            val startButton = @Composable {
                Button(
                    onClick = { playing = !playing },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (playing) Palette.choices[4] else Palette.choices[1]
                    ),
                    modifier = Modifier.fillMaxWidth().height(if (isLandscape) 108.dp else 132.dp)
                ) {
                    Text(
                        stringResource(if (playing) R.string.stop else R.string.start),
                        fontSize = if (isLandscape) 30.sp else 34.sp
                    )
                }
            }
            Column(
                Modifier.fillMaxWidth().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "${tab.beats}/4 — ${tab.bpm} BPM",
                    fontSize = 22.sp,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(8.dp))
                BeatRow(
                    beatCount = tab.beats,
                    activeBeat = activeBeat,
                    accentColor = Palette.choices[accentColorIndex],
                    normalColor = Palette.choices[normalColorIndex],
                    beatHeight = if (isLandscape) 130.dp else 84.dp
                )
                Spacer(Modifier.height(16.dp))
                if (isLandscape) {
                    Spacer(Modifier.weight(1f))
                    startButton()
                } else {
                    bpmControls()
                    Spacer(Modifier.height(16.dp))
                    startButton()
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(R.string.rotate_hint),
                        Modifier.padding(horizontal = 32.dp),
                        fontSize = 13.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                    )
                }
            }
        }

        if (!isLandscape) {
            Spacer(Modifier.weight(1f))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VolumeControl(
                    volume = volume,
                    onChange = { volume = it; prefs.edit().putFloat("volume", it).apply() },
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { showSettings = true },
                    modifier = Modifier.padding(start = 12.dp)
                ) {
                    Text("⚙", fontSize = 24.sp, color = MaterialTheme.colorScheme.onBackground)
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.license_line),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                )
                Text(
                    stringResource(R.string.credit_line),
                    Modifier
                        .padding(start = 2.dp)
                        .clickable {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://www.sebastienmeunier.info")
                                )
                            )
                        },
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.primary,
                    textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline
                )
            }
        }
    }
}

@Composable
fun TabBar(
    tabs: List<SongTab>,
    selected: Int,
    onSelect: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentTabs by rememberUpdatedState(tabs)
    var draggingId by remember { mutableStateOf<Long?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    LazyRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        itemsIndexed(tabs, key = { _, t -> t.id }) { i, tab ->
            val isDragging = tab.id == draggingId
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (i == selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant,
                shadowElevation = if (isDragging) 8.dp else 0.dp,
                modifier = Modifier
                    .zIndex(if (isDragging) 1f else 0f)
                    .graphicsLayer { if (isDragging) translationY = -10.dp.toPx() }
                    .pointerInput(Unit) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                draggingId = tab.id
                                dragOffset = 0f
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                dragOffset += amount.x
                                val slotPx = 130.dp.toPx()
                                val idx = currentTabs.indexOfFirst { it.id == draggingId }
                                if (dragOffset > slotPx) {
                                    if (idx in 0 until currentTabs.size - 1) onMove(idx, idx + 1)
                                    dragOffset = 0f
                                } else if (dragOffset < -slotPx) {
                                    if (idx in 1 until currentTabs.size) onMove(idx, idx - 1)
                                    dragOffset = 0f
                                }
                            },
                            onDragEnd = { draggingId = null; dragOffset = 0f },
                            onDragCancel = { draggingId = null; dragOffset = 0f }
                        )
                    }
                    .clickable { onSelect(i) }
            ) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(tab.name, maxLines = 1, fontSize = 14.sp)
                }
            }
        }
        item {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.clickable { onEdit() }
            ) {
                Text("  ✎  ", Modifier.padding(vertical = 10.dp), fontSize = 14.sp)
            }
        }
    }
}

@Composable
fun VolumeControl(volume: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        SpeakerIcon(
            Modifier.padding(end = 12.dp),
            MaterialTheme.colorScheme.onSurface
        )
        BoxWithConstraints(Modifier.weight(1f).height(48.dp)) {
        val w = maxWidth
        Box(
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)

        ) {
            Box(
                Modifier
                    .fillMaxWidth(volume.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
                    .align(Alignment.CenterStart)
            )
            Text(
                "${(volume * 100).toInt()}%",
                Modifier.align(Alignment.Center),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 12.sp
            )
            val pointer = Modifier.pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    onChange((down.position.x / w.toPx()).coerceIn(0f, 1f))
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.any { it.pressed }
                        if (!pressed) break
                        onChange((event.changes.first().position.x / w.toPx()).coerceIn(0f, 1f))
                        event.changes.forEach { it.consume() }
                    }
                }
            }
            Box(Modifier.matchParentSize().then(pointer))
        }
        }
    }
}

@Composable
fun SpeakerIcon(modifier: Modifier = Modifier, tint: Color) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val body = Path().apply {
            moveTo(0f, h * 0.35f)
            lineTo(w * 0.3f, h * 0.35f)
            lineTo(w * 0.55f, h * 0.15f)
            lineTo(w * 0.55f, h * 0.85f)
            lineTo(w * 0.3f, h * 0.65f)
            lineTo(0f, h * 0.65f)
            close()
        }
        drawPath(body, tint)
        drawArc(
            tint, startAngle = -40f, sweepAngle = 80f, useCenter = false,
            topLeft = Offset(w * 0.58f, h * 0.25f), size = Size(w * 0.3f, h * 0.5f),
            style = Stroke(width = w * 0.07f)
        )
        drawArc(
            tint, startAngle = -40f, sweepAngle = 80f, useCenter = false,
            topLeft = Offset(w * 0.48f, h * 0.1f), size = Size(w * 0.5f, h * 0.8f),
            style = Stroke(width = w * 0.07f)
        )
    }
}

@Composable
fun BeatRow(
    beatCount: Int,
    activeBeat: Int,
    accentColor: Color,
    normalColor: Color,
    beatHeight: androidx.compose.ui.unit.Dp = 84.dp
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        repeat(beatCount.coerceIn(1, 16)) { i ->
            val isAccent = i == 0
            val isActive = i == activeBeat
            Box(
                Modifier
                    .weight(1f)
                    .height(beatHeight)
                    .background(
                        if (isActive) accentColor
                        else if (isAccent) accentColor.copy(alpha = 0.35f)
                        else normalColor.copy(alpha = 0.25f),
                        RoundedCornerShape(12.dp)
                    )
                    .border(
                        width = if (isAccent) 4.dp else 2.dp,
                        color = if (isAccent) accentColor else normalColor,
                        shape = RoundedCornerShape(12.dp)
                    )
            )
        }
    }
}

@Composable
fun BpmSelector(bpm: Int, onChange: (Int) -> Unit) {
    var tapTimes by remember { mutableStateOf(listOf<Long>()) }
    Row {
        listOf(-10, -1, +1, +10).forEach { d ->
            OutlinedButton(
                onClick = { onChange((bpm + d).coerceIn(20, 300)) },
                modifier = Modifier.padding(4.dp)
            ) { Text(if (d > 0) "+$d" else "$d") }
        }
    }
    OutlinedButton(
        onClick = {
            val now = System.currentTimeMillis()
            tapTimes = (tapTimes + now).filter { now - it < 2000 }
            if (tapTimes.size >= 2) {
                val intervals = tapTimes.zipWithNext { a, b -> (b - a).toDouble() }
                onChange((60000.0 / intervals.average()).toInt().coerceIn(20, 300))
            }
        },
        modifier = Modifier.padding(top = 4.dp)
    ) { Text(stringResource(R.string.tap_tempo)) }
}

@Composable
fun TimeSignatureSelector(beats: Int, onChange: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(2 to "2/4", 3 to "3/4", 4 to "4/4", 5 to "5/4", 6 to "6/8", 7 to "7/8").forEach { (b, label) ->
            FilterChip(
                selected = beats == b,
                onClick = { onChange(b) },
                label = { Text(label) }
            )
        }
    }
}

@Composable
fun TabEditorDialog(
    tabs: List<SongTab>,
    onRename: (Int, String) -> Unit,
    onMove: (Int, Int) -> Unit,
    onDelete: (Int) -> Unit,
    onAdd: () -> Unit,
    onDismiss: () -> Unit
) {
    var renaming by remember { mutableStateOf<Int?>(null) }
    var nameDraft by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.manage_tabs)) },
        text = {
            LazyColumn {
                itemsIndexed(tabs, key = { _, t -> t.id }) { i, tab ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (renaming == i) {
                            OutlinedTextField(
                                value = nameDraft,
                                onValueChange = { nameDraft = it },
                                modifier = Modifier.weight(1f),
                                singleLine = true
                            )
                            TextButton(onClick = {
                                if (nameDraft.isNotBlank()) onRename(i, nameDraft.trim())
                                renaming = null
                            }) { Text(stringResource(R.string.ok)) }
                        } else {
                            Text(tab.name, Modifier.weight(1f), maxLines = 1)
                            IconButton(onClick = { renaming = i; nameDraft = tab.name }, Modifier.size(40.dp)) { Text("✎", fontSize = 16.sp) }
                            IconButton(
                                onClick = { if (i > 0) onMove(i, i - 1) },
                                enabled = i > 0
                            ) { Text("←", fontSize = 16.sp) }
                            IconButton(
                                onClick = { if (i < tabs.size - 1) onMove(i, i + 1) },
                                enabled = i < tabs.size - 1
                            ) { Text("→", fontSize = 16.sp) }
                            IconButton(
                                onClick = { onDelete(i) },
                                enabled = tabs.size > 1
                            ) { Text("🗑", fontSize = 16.sp) }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = onAdd) { Text(stringResource(R.string.new_tab)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
            }
        }
    )
}

@Composable
fun SettingsScreen(
    sound: SoundFactory.SoundType,
    onSound: (SoundFactory.SoundType) -> Unit,
    accentIndex: Int,
    normalIndex: Int,
    onAccent: (Int) -> Unit,
    onNormal: (Int) -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onBack: () -> Unit
) {
    val textColor = MaterialTheme.colorScheme.onBackground
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Text("←", fontSize = 24.sp, color = textColor) }
            Text(stringResource(R.string.settings), fontSize = 24.sp, color = textColor)
        }
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.sound_setting), fontSize = 18.sp, color = textColor)
        SoundFactory.SoundType.values().forEach { type ->
            Row(
                Modifier.fillMaxWidth().clickable { onSound(type) }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = sound == type, onClick = { onSound(type) })
                Text(soundLabel(type), Modifier.padding(start = 8.dp), color = textColor)
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.accent_color_setting), fontSize = 18.sp, color = textColor)
        ColorRow(selected = accentIndex, onSelect = onAccent)
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.normal_color_setting), fontSize = 18.sp, color = textColor)
        ColorRow(selected = normalIndex, onSelect = onNormal)
        Spacer(Modifier.height(24.dp))
        Text(stringResource(R.string.setlist_section), fontSize = 18.sp, color = textColor)
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(onClick = onExport, Modifier.weight(1f)) {
                Text(stringResource(R.string.export_setlist), color = textColor, maxLines = 1)
            }
            OutlinedButton(onClick = onImport, Modifier.weight(1f)) {
                Text(stringResource(R.string.import_setlist), color = textColor, maxLines = 1)
            }
        }
    }
}

@Composable
fun ColorRow(selected: Int, onSelect: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Palette.choices.forEachIndexed { i, color ->
            Box(
                Modifier
                    .size(44.dp)
                    .background(color, CircleShape)
                    .border(
                        width = if (i == selected) 4.dp else 0.dp,
                        color = Color.White,
                        shape = CircleShape
                    )
                    .clickable { onSelect(i) }
            )
        }
    }
}

@Composable
private fun soundLabel(type: SoundFactory.SoundType): String = when (type) {
    SoundFactory.SoundType.CLICK -> stringResource(R.string.sound_click)
    SoundFactory.SoundType.WOODBLOCK -> stringResource(R.string.sound_woodblock)
    SoundFactory.SoundType.BEEP -> stringResource(R.string.sound_beep)
    SoundFactory.SoundType.RIM -> stringResource(R.string.sound_rim)
}

private fun tabsToJson(tabs: List<SongTab>): String {
    val arr = JSONArray()
    tabs.forEach { t ->
        arr.put(JSONObject().put("id", t.id).put("name", t.name).put("beats", t.beats).put("bpm", t.bpm))
    }
    return arr.toString()
}

private fun parseTabs(raw: String): List<SongTab> {
    return try {
        val arr = JSONArray(raw)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            SongTab(o.getLong("id"), o.getString("name"), o.getInt("beats"), o.getInt("bpm"))
        }
    } catch (_: Exception) {
        emptyList()
    }
}

private fun loadTabs(prefs: android.content.SharedPreferences): List<SongTab> {
    val raw = prefs.getString("tabs", null) ?: return emptyList()
    return parseTabs(raw)
}
