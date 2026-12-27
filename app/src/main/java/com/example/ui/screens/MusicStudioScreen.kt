package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.audio.AndroidAudioImporter
import com.example.core.audio.AudioPcmEngine
import com.example.core.audio.PcmAudioBuffer
import com.example.core.audio.StudioAudioPlayer
import com.example.core.disc.FormatUtils
import com.example.core.model.FstEntry
import com.example.core.model.StagedModCategory
import com.example.core.model.StagedModRecord
import com.example.editors.contract.EditorRegistry
import com.example.ui.components.ModuleIconContainer
import com.example.ui.components.StudioEmptyBanner
import com.example.ui.components.StudioMetricTile
import com.example.ui.components.StudioReadinessChip
import com.example.ui.state.StudioUiState
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.AmberSoft
import com.example.ui.theme.CyanInfo
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.InkOnAmber
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.ObsidianStroke
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningBorder
import com.example.ui.theme.WarningContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

@Composable
fun MusicStudioScreen(
    uiState: StudioUiState,
    onBack: () -> Unit,
    onReadFstAudio: suspend (FstEntry) -> Result<ByteArray>,
    onExtractEntry: (FstEntry) -> Unit,
    onSaveStagedAudio: (file: File, targetPath: String, label: String, originalSize: Long, loopNote: String?) -> Unit,
    onToggleMod: (StagedModRecord) -> Unit,
    onRestoreMod: (StagedModRecord) -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val module = remember { EditorRegistry.byRouteKey("music") }
    val player = remember { StudioAudioPlayer() }

    DisposableEffect(Unit) {
        onDispose { player.stop() }
    }

    var activeTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Player", "Onda/Loop", "Conversor", "Gestor")

    var loadedName by remember { mutableStateOf<String?>(null) }
    var targetFstEntry by remember { mutableStateOf<FstEntry?>(null) }
    var activeBuffer by remember { mutableStateOf<PcmAudioBuffer?>(null) }
    var waveformPeaks by remember { mutableStateOf(FloatArray(0)) }

    var isPlaying by remember { mutableStateOf(false) }
    var isPaused by remember { mutableStateOf(false) }
    var playFrame by remember { mutableIntStateOf(0) }
    var volume by remember { mutableFloatStateOf(0.85f) }

    var trimStart by remember { mutableFloatStateOf(0f) }
    var trimEnd by remember { mutableFloatStateOf(1f) }
    var loopEnabled by remember { mutableStateOf(false) }
    var loopStart by remember { mutableFloatStateOf(0.15f) }
    var loopEnd by remember { mutableFloatStateOf(0.85f) }

    var targetRate by remember { mutableIntStateOf(32000) }
    var targetChannels by remember { mutableIntStateOf(1) }

    LaunchedEffect(activeBuffer) {
        val buf = activeBuffer ?: return@LaunchedEffect
        waveformPeaks = withContext(Dispatchers.Default) {
            AudioPcmEngine.extractWaveformPeaks(buf, barCount = 120)
        }
        playFrame = 0
        trimStart = 0f
        trimEnd = 1f
        loopEnabled = buf.info.loopEnabled
        if (buf.info.loopEnabled && buf.info.sampleCountPerChannel > 0) {
            loopStart = (buf.info.loopStartSample.toFloat() / buf.info.sampleCountPerChannel).coerceIn(0f, 0.9f)
            loopEnd = (buf.info.loopEndSample.toFloat() / buf.info.sampleCountPerChannel).coerceIn(loopStart + 0.05f, 1f)
        }
    }

    val importAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val name = uri.lastPathSegment?.substringAfterLast('/') ?: "audio_custom"
                AndroidAudioImporter.decodeUriToPcm(context, uri, name).onSuccess { buf ->
                    player.stop()
                    isPlaying = false
                    isPaused = false
                    loadedName = name
                    activeBuffer = buf
                    onNotify("Audio decodificado: ${buf.info.formatLabel} (${buf.info.sampleRate} Hz, ${buf.info.channels} ch).")
                }.onFailure {
                    onNotify("Error decodificando audio: ${it.message}")
                }
            }
        }
    }

    val audioCandidates = remember(uiState.fstResult) {
        module.matchEntries(uiState.fstResult?.entries.orEmpty()).take(120)
    }
    val audioMods = remember(uiState.stagedMods) {
        uiState.stagedMods.filter { it.category == StagedModCategory.AUDIO_TRACK }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF10141C), ObsidianBase, Color(0xFF0A0D12)))),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(modifier = Modifier.fillMaxSize().widthIn(max = 680.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("music_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back), tint = InkPrimary)
                }
                ModuleIconContainer(icon = Icons.Rounded.GraphicEq, size = 40.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text("MUSIC STUDIO", style = MaterialTheme.typography.titleLarge, color = InkPrimary, maxLines = 1)
                    Text("WAV / MP3 / OGG • CRI ADX • GC DSP ADPCM", style = MaterialTheme.typography.labelSmall, color = AmberPrimary)
                }
                StudioReadinessChip(readiness = module.readiness)
            }

            TabRow(
                selectedTabIndex = activeTab,
                containerColor = ObsidianVoid,
                contentColor = AmberPrimary,
                indicator = { positions ->
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(positions[activeTab]),
                        color = AmberPrimary,
                    )
                },
            ) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = activeTab == idx,
                        onClick = { activeTab = idx },
                        text = {
                            Text(label, style = MaterialTheme.typography.labelMedium, color = if (activeTab == idx) AmberPrimary else InkSecondary, maxLines = 1)
                        },
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (activeTab) {
                    0 -> {
                        item(key = "audio_import_card") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = ObsidianSurface,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, ObsidianStroke),
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = loadedName ?: "Ninguna pista cargada",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = InkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    activeBuffer?.let { buf ->
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            StudioMetricTile("FORMATO", buf.info.formatLabel, modifier = Modifier.weight(1f))
                                            StudioMetricTile("HZ / CH", "${buf.info.sampleRate} / ${buf.info.channels}", modifier = Modifier.weight(1f))
                                            StudioMetricTile("DURACIÓN", "%.1fs".format(Locale.US, buf.info.durationSeconds), modifier = Modifier.weight(1f))
                                        }
                                    }
                                    Button(
                                        onClick = { importAudioLauncher.launch(arrayOf("audio/*", "*/*")) },
                                        colors = ButtonDefaults.buttonColors(containerColor = AmberPrimary, contentColor = InkOnAmber),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth().height(48.dp),
                                    ) {
                                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("IMPORTAR AUDIO (WAV / MP3 / OGG / ADX / DSP)", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                    }
                                }
                            }
                        }

                        if (activeBuffer != null) {
                            item(key = "audio_player_controls") {
                                val buf = activeBuffer!!
                                val total = buf.info.sampleCountPerChannel.coerceAtLeast(1)
                                val elapsedSec = playFrame.toDouble() / buf.info.sampleRate.coerceAtLeast(1)
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = ObsidianSurface,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, AmberPrimary.copy(alpha = 0.6f)),
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("%.1f s".format(Locale.US, elapsedSec), style = MaterialTheme.typography.labelMedium, color = AmberSoft)
                                            Text("%.1f s".format(Locale.US, buf.info.durationSeconds), style = MaterialTheme.typography.labelMedium, color = InkSecondary)
                                        }
                                        Slider(
                                            value = (playFrame.toFloat() / total.toFloat()).coerceIn(0f, 1f),
                                            onValueChange = { f ->
                                                val target = (f * total).toInt()
                                                playFrame = target
                                                player.seekTo(target, total)
                                            },
                                            colors = SliderDefaults.colors(thumbColor = AmberPrimary, activeTrackColor = AmberPrimary),
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            IconButton(
                                                onClick = {
                                                    player.stop()
                                                    isPlaying = false
                                                    isPaused = false
                                                    playFrame = 0
                                                },
                                            ) {
                                                Icon(Icons.Rounded.Stop, contentDescription = "Detener", tint = InkSecondary)
                                            }
                                            Spacer(Modifier.width(12.dp))
                                            Button(
                                                onClick = {
                                                    if (!isPlaying) {
                                                        val sFrame = (trimStart * total).toInt()
                                                        val eFrame = (trimEnd * total).toInt().coerceAtLeast(sFrame + 1)
                                                        val lStart = (loopStart * total).toInt()
                                                        val lEnd = (loopEnd * total).toInt()
                                                        isPlaying = true
                                                        isPaused = false
                                                        player.play(
                                                            scope = scope,
                                                            buffer = buf,
                                                            startFrame = sFrame,
                                                            endFrame = eFrame,
                                                            loopEnabled = loopEnabled,
                                                            loopStartFrame = lStart,
                                                            loopEndFrame = lEnd,
                                                            volume = volume,
                                                        ) { frame, active ->
                                                            playFrame = frame
                                                            if (!active) {
                                                                isPlaying = false
                                                                isPaused = false
                                                            }
                                                        }
                                                    } else {
                                                        isPaused = !isPaused
                                                        player.setPaused(isPaused)
                                                    }
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = AmberPrimary, contentColor = InkOnAmber),
                                                shape = RoundedCornerShape(50),
                                                modifier = Modifier.height(52.dp),
                                            ) {
                                                Icon(
                                                    imageVector = if (isPlaying && !isPaused) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                    contentDescription = "Reproducir / Pausar",
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(if (isPlaying && !isPaused) "PAUSAR" else "REPRODUCIR", style = MaterialTheme.typography.labelLarge)
                                            }
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Icon(Icons.Rounded.VolumeUp, contentDescription = null, tint = InkSecondary, modifier = Modifier.size(18.dp))
                                            Slider(
                                                value = volume,
                                                onValueChange = {
                                                    volume = it
                                                    player.setVolume(it)
                                                },
                                                modifier = Modifier.weight(1f),
                                                colors = SliderDefaults.colors(thumbColor = AmberSoft, activeTrackColor = AmberSoft),
                                            )
                                            Text("${(volume * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                                        }
                                    }
                                }
                            }
                        }

                        // Real FST Audio Explorer quick loader
                        item(key = "fst_audio_header") {
                            Text("PISTAS EN FST (${audioCandidates.size})", style = MaterialTheme.typography.titleSmall, color = AmberPrimary)
                        }
                        if (audioCandidates.isEmpty()) {
                            item(key = "fst_audio_empty") {
                                StudioEmptyBanner(
                                    icon = Icons.Rounded.Audiotrack,
                                    title = "Sin pistas FST cargadas",
                                    body = "Importa una ISO de GameCube para cargar, decodificar (ADX/DSP/WAV) y reproducir sus pistas.",
                                )
                            }
                        } else {
                            items(audioCandidates.take(40), key = { it.index }) { entry ->
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = ObsidianSurface,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, ObsidianStroke),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(entry.name, style = MaterialTheme.typography.titleMedium, color = InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${entry.fullPath} • ${FormatUtils.formatBytes(entry.sizeBytes)}", style = MaterialTheme.typography.labelSmall, color = InkSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        IconButton(onClick = {
                                            targetFstEntry = entry
                                            scope.launch {
                                                onReadFstAudio(entry).onSuccess { raw ->
                                                    AndroidAudioImporter.decodeBytes(context, null, entry.name, raw).onSuccess { buf ->
                                                        player.stop()
                                                        isPlaying = false
                                                        loadedName = entry.name
                                                        activeBuffer = buf
                                                        onNotify("Decodificado desde ISO: ${buf.info.formatLabel}")
                                                    }.onFailure {
                                                        onNotify("Formato propietario (${entry.extension}): extráelo para análisis externo.")
                                                    }
                                                }.onFailure {
                                                    onNotify("No se pudo leer: ${it.message}")
                                                }
                                            }
                                        }) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Cargar audio FST", tint = AmberPrimary)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        if (activeBuffer == null) {
                            item(key = "wave_empty") {
                                StudioEmptyBanner(
                                    icon = Icons.Rounded.GraphicEq,
                                    title = "Carga un audio primero",
                                    body = "Importa un archivo WAV/MP3/OGG o carga una pista ADX/DSP en la pestaña Player para editar onda y loop.",
                                )
                            }
                        } else {
                            val buf = activeBuffer!!
                            val total = buf.info.sampleCountPerChannel.coerceAtLeast(1)
                            item(key = "waveform_card") {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = ObsidianSurface,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, ObsidianStroke),
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text("FORMA DE ONDA REAL (${waveformPeaks.size} bandas)", style = MaterialTheme.typography.labelMedium, color = AmberPrimary)
                                        WaveformCanvas(
                                            peaks = waveformPeaks,
                                            playFraction = (playFrame.toFloat() / total).coerceIn(0f, 1f),
                                            trimStart = trimStart,
                                            trimEnd = trimEnd,
                                            loopEnabled = loopEnabled,
                                            loopStart = loopStart,
                                            loopEnd = loopEnd,
                                        )
                                        Text("Recorte Inicio: ${"%.2f".format(trimStart * buf.info.durationSeconds)}s  →  Fin: ${"%.2f".format(trimEnd * buf.info.durationSeconds)}s", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                                        Slider(value = trimStart, onValueChange = { trimStart = it.coerceAtMost(trimEnd - 0.05f) })
                                        Slider(value = trimEnd, onValueChange = { trimEnd = it.coerceAtLeast(trimStart + 0.05f) })
                                        Button(
                                            onClick = {
                                                val trimmed = AudioPcmEngine.trim(buf, trimStart, trimEnd)
                                                activeBuffer = trimmed
                                                onNotify("Audio recortado a ${"%.2f".format(trimmed.info.durationSeconds)} s.")
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = AmberPrimary, contentColor = InkOnAmber),
                                            modifier = Modifier.fillMaxWidth().height(48.dp),
                                        ) {
                                            Text("APLICAR RECORTE AL BUFFER", style = MaterialTheme.typography.labelLarge)
                                        }
                                    }
                                }
                            }
                            item(key = "loop_card") {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = ObsidianSurface,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, ObsidianStroke),
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Icon(Icons.Rounded.Loop, contentDescription = null, tint = EmeraldReady)
                                                Text("EDITOR DE LOOP", style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                                            }
                                            Switch(
                                                checked = loopEnabled,
                                                onCheckedChange = { loopEnabled = it },
                                                colors = SwitchDefaults.colors(checkedThumbColor = EmeraldReady, checkedTrackColor = ObsidianVoid),
                                            )
                                        }
                                        val lsFrame = (loopStart * total).toInt()
                                        val leFrame = (loopEnd * total).toInt()
                                        Text("Loop Start: $lsFrame  |  Loop End: $leFrame muestras", style = MaterialTheme.typography.labelSmall, color = CyanInfo)
                                        Slider(value = loopStart, onValueChange = { loopStart = it.coerceAtMost(loopEnd - 0.05f) })
                                        Slider(value = loopEnd, onValueChange = { loopEnd = it.coerceAtLeast(loopStart + 0.05f) })
                                        OutlinedButton(
                                            onClick = {
                                                val snappedStart = AudioPcmEngine.snapToZeroCrossing(buf, lsFrame)
                                                val snappedEnd = AudioPcmEngine.snapToZeroCrossing(buf, leFrame)
                                                loopStart = (snappedStart.toFloat() / total).coerceIn(0f, 0.9f)
                                                loopEnd = (snappedEnd.toFloat() / total).coerceIn(loopStart + 0.05f, 1f)
                                                activeBuffer = buf.copy(
                                                    info = buf.info.copy(
                                                        loopEnabled = loopEnabled,
                                                        loopStartSample = snappedStart,
                                                        loopEndSample = snappedEnd,
                                                    )
                                                )
                                                onNotify("Puntos ajustados a cruce por cero ($snappedStart / $snappedEnd).")
                                            },
                                            modifier = Modifier.fillMaxWidth().height(48.dp),
                                        ) {
                                            Text("AJUSTAR A CRUCE POR CERO", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        if (activeBuffer == null) {
                            item(key = "conv_empty") {
                                StudioEmptyBanner(
                                    icon = Icons.Rounded.SwapHoriz,
                                    title = "Sin pista para convertir",
                                    body = "Importa un archivo de audio en Player para remuestrear a PCM WAV o codificar a Nintendo GC DSP ADPCM.",
                                )
                            }
                        } else {
                            val buf = activeBuffer!!
                            item(key = "conv_settings") {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = ObsidianSurface,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, ObsidianStroke),
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text("FRECUENCIA DE SALIDA", style = MaterialTheme.typography.labelSmall, color = AmberPrimary)
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            listOf(22050, 32000, 44100, 48000).forEach { hz ->
                                                FilterChip(
                                                    selected = targetRate == hz,
                                                    onClick = { targetRate = hz },
                                                    label = { Text("${hz / 1000}k", style = MaterialTheme.typography.labelSmall) },
                                                    modifier = Modifier.weight(1f).height(48.dp),
                                                )
                                            }
                                        }
                                        Text("CANALES", style = MaterialTheme.typography.labelSmall, color = AmberPrimary)
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            FilterChip(selected = targetChannels == 1, onClick = { targetChannels = 1 }, label = { Text("Mono (DSP)") }, modifier = Modifier.weight(1f).height(48.dp))
                                            FilterChip(selected = targetChannels == 2, onClick = { targetChannels = 2 }, label = { Text("Estéreo (WAV)") }, modifier = Modifier.weight(1f).height(48.dp))
                                        }

                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    val converted = withContext(Dispatchers.Default) {
                                                        AudioPcmEngine.convertPcm(buf, targetRate, targetChannels)
                                                    }
                                                    val dir = File(context.filesDir, "staged/audio").apply { mkdirs() }
                                                    val outFile = File(dir, "converted_${System.currentTimeMillis()}.wav")
                                                    withContext(Dispatchers.IO) { AudioPcmEngine.writeWavFile(converted, outFile) }
                                                    val note = if (loopEnabled) "Loop: ${converted.info.loopStartSample}-${converted.info.loopEndSample} @ ${targetRate}Hz" else "PCM ${targetRate}Hz ${targetChannels}ch"
                                                    onSaveStagedAudio(
                                                        outFile,
                                                        targetFstEntry?.fullPath ?: "/audio/${loadedName ?: "custom.wav"}",
                                                        loadedName ?: "Audio WAV",
                                                        targetFstEntry?.sizeBytes ?: 0L,
                                                        note,
                                                    )
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = AmberPrimary, contentColor = InkOnAmber),
                                            modifier = Modifier.fillMaxWidth().height(48.dp),
                                        ) {
                                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("CONVERTIR Y GUARDAR WAV PCM", style = MaterialTheme.typography.labelLarge)
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                scope.launch {
                                                    val converted = withContext(Dispatchers.Default) {
                                                        AudioPcmEngine.convertPcm(
                                                            buf.copy(
                                                                info = buf.info.copy(
                                                                    loopEnabled = loopEnabled,
                                                                    loopStartSample = (loopStart * buf.info.sampleCountPerChannel).toInt(),
                                                                    loopEndSample = (loopEnd * buf.info.sampleCountPerChannel).toInt(),
                                                                )
                                                            ),
                                                            targetRate,
                                                            1,
                                                        )
                                                    }
                                                    val dspRes = withContext(Dispatchers.Default) { AudioPcmEngine.encodeGcDsp(converted) }
                                                    dspRes.onSuccess { dspBytes ->
                                                        val dir = File(context.filesDir, "staged/audio").apply { mkdirs() }
                                                        val outFile = File(dir, "encoded_${System.currentTimeMillis()}.dsp")
                                                        withContext(Dispatchers.IO) { FileOutputStream(outFile).use { it.write(dspBytes) } }
                                                        val note = "GC DSP ADPCM ${targetRate}Hz • ${FormatUtils.formatBytes(dspBytes.size.toLong())}"
                                                        onSaveStagedAudio(
                                                            outFile,
                                                            targetFstEntry?.fullPath ?: "/audio/${loadedName ?: "track"}.dsp",
                                                            loadedName ?: "Audio DSP",
                                                            targetFstEntry?.sizeBytes ?: 0L,
                                                            note,
                                                        )
                                                    }.onFailure {
                                                        onNotify("Error codificando DSP: ${it.message}")
                                                    }
                                                }
                                            },
                                            border = BorderStroke(1.2.dp, EmeraldReady),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldReady),
                                            modifier = Modifier.fillMaxWidth().height(48.dp),
                                        ) {
                                            Text("CODIFICAR A NINTENDO GC .DSP ADPCM", style = MaterialTheme.typography.labelLarge)
                                        }
                                    }
                                }
                            }
                            item(key = "conv_note") {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = WarningContainer,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, WarningBorder),
                                ) {
                                    Text(
                                        text = "El disco ISO original nunca se modifica. Las pistas convertidas se registran como sustituciones preparadas (rebuild ISO + prueba Dolphin pendientes).",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = InkPrimary,
                                        modifier = Modifier.padding(10.dp),
                                    )
                                }
                            }
                        }
                    }

                    3 -> {
                        if (audioMods.isEmpty()) {
                            item(key = "audio_mgr_empty") {
                                StudioEmptyBanner(
                                    icon = Icons.Rounded.Audiotrack,
                                    title = "Sin reemplazos registrados",
                                    body = "Convierte una canción a WAV o GC DSP ADPCM en la pestaña Conversor para activarla, desactivarla o restaurarla aquí.",
                                )
                            }
                        } else {
                            items(audioMods, key = { it.id }) { mod ->
                                StagedModCard(
                                    record = mod,
                                    onToggle = { onToggleMod(mod) },
                                    onRestore = { onRestoreMod(mod) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WaveformCanvas(
    peaks: FloatArray,
    playFraction: Float,
    trimStart: Float,
    trimEnd: Float,
    loopEnabled: Boolean,
    loopStart: Float,
    loopEnd: Float,
) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(ObsidianVoid),
    ) {
        val w = size.width
        val h = size.height
        val midY = h / 2f
        if (peaks.isEmpty()) return@Canvas
        val barSpacing = w / peaks.size.toFloat()

        // Highlight loop region
        if (loopEnabled) {
            drawRect(
                color = CyanInfo.copy(alpha = 0.14f),
                topLeft = Offset(w * loopStart, 0f),
                size = androidx.compose.ui.geometry.Size(w * (loopEnd - loopStart).coerceAtLeast(0.01f), h),
            )
        }
        // Highlight trim bounds
        drawLine(AmberPrimary, Offset(w * trimStart, 0f), Offset(w * trimStart, h), strokeWidth = 3f)
        drawLine(AmberPrimary, Offset(w * trimEnd, 0f), Offset(w * trimEnd, h), strokeWidth = 3f)

        peaks.forEachIndexed { idx, amp ->
            val x = idx * barSpacing + barSpacing / 2f
            val frac = idx.toFloat() / peaks.size.toFloat()
            val insideTrim = frac in trimStart..trimEnd
            val color = when {
                !insideTrim -> InkSecondary.copy(alpha = 0.25f)
                frac <= playFraction -> AmberPrimary
                loopEnabled && frac in loopStart..loopEnd -> CyanInfo
                else -> EmeraldReady.copy(alpha = 0.75f)
            }
            val barH = amp * h * 0.44f
            drawLine(
                color = color,
                start = Offset(x, midY - barH),
                end = Offset(x, midY + barH),
                strokeWidth = (barSpacing * 0.58f).coerceAtLeast(2f),
                cap = StrokeCap.Round,
            )
        }
        // Playhead
        drawLine(Color.White, Offset(w * playFraction, 0f), Offset(w * playFraction, h), strokeWidth = 2.5f)
    }
}
