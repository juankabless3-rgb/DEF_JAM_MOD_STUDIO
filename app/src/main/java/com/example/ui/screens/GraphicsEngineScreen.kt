package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Stadium
import androidx.compose.material.icons.rounded.Texture
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.character.TextureProcessor
import com.example.core.disc.FormatUtils
import com.example.core.graphics.GxTextureEngine
import com.example.core.graphics.TplContainerInfo
import com.example.core.model.FstEntry
import com.example.core.model.StagedModCategory
import com.example.core.model.StagedModRecord
import com.example.ui.components.StudioSectionHeader
import com.example.ui.state.StudioUiState
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.AmberSoft
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.InkOnAmber
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.ObsidianStroke
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianTile
import com.example.ui.theme.ObsidianTileBorder
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningBorder
import com.example.ui.theme.WarningContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class GraphicsTab(val label: String) {
    EXPLORER("Explorador GX/TPL"),
    EDITOR("Editor & HD"),
    ARENAS("Arenas / Fondos"),
    LIGHTING("Iluminación (Visor)"),
    MANAGER("Gestor"),
}

@Composable
fun GraphicsEngineScreen(
    uiState: StudioUiState,
    onBack: () -> Unit,
    onReadFstBytes: suspend (FstEntry) -> Result<ByteArray>,
    onExtractEntry: (FstEntry) -> Unit,
    onSaveGraphicsVariant: (File, StagedModCategory, String, String, String?) -> Unit,
    onToggleMod: (StagedModRecord) -> Unit,
    onRestoreMod: (StagedModRecord) -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var tab by remember { mutableStateOf(GraphicsTab.EXPLORER) }
    var inspectedTpl by remember { mutableStateOf<TplContainerInfo?>(null) }
    var inspectedEntry by remember { mutableStateOf<FstEntry?>(null) }
    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var editedBitmap by remember { mutableStateOf<Bitmap?>(null) }

    // Texture & HD Editor controls
    var brightness by remember { mutableFloatStateOf(0f) }
    var contrast by remember { mutableFloatStateOf(1f) }
    var cropPercent by remember { mutableFloatStateOf(1f) }
    var targetSizePx by remember { mutableIntStateOf(512) }
    var compareSplit by remember { mutableFloatStateOf(1f) } // 0=orig, 1=mod
    var lightingExposure by remember { mutableFloatStateOf(1f) }
    var lightingWarmth by remember { mutableFloatStateOf(0f) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                TextureProcessor.loadBitmapFromUri(context, uri, maxDim = 2048).onSuccess { bmp ->
                    sourceBitmap = bmp
                    onNotify("Cargada textura ${bmp.width}x${bmp.height} px")
                    tab = GraphicsTab.EDITOR
                }.onFailure { err ->
                    onNotify("Error cargando imagen: ${err.message}")
                }
            }
        }
    }

    LaunchedEffect(sourceBitmap, brightness, contrast, cropPercent, targetSizePx, lightingExposure, lightingWarmth) {
        val src = sourceBitmap ?: return@LaunchedEffect
        val out = withContext(Dispatchers.Default) {
            transformGraphicsBitmap(
                src = src,
                cropFraction = cropPercent,
                targetSize = targetSizePx,
                brightness = brightness,
                contrast = contrast,
                exposure = lightingExposure,
                warmth = lightingWarmth,
            )
        }
        editedBitmap = out
    }

    val textureEntries = remember(uiState.fstResult) {
        uiState.fstResult?.entries.orEmpty()
            .filter { !it.isDirectory }
            .filter {
                val n = it.fullPath.lowercase()
                n.endsWith(".tpl") || n.endsWith(".dds") || n.endsWith(".fsh") ||
                    n.endsWith(".tex") || n.endsWith(".txd") || n.endsWith(".big") || n.contains("tex")
            }
            .take(80)
    }

    val arenaEntries = remember(uiState.fstResult) {
        uiState.fstResult?.entries.orEmpty()
            .filter { !it.isDirectory }
            .filter {
                val n = it.fullPath.lowercase()
                n.contains("arena") || n.contains("stage") || n.contains("crowd") ||
                    n.contains("env") || n.contains("sky") || n.contains("ring") || n.contains("club")
            }
            .take(80)
    }

    val graphicsMods = remember(uiState.stagedMods) {
        uiState.stagedMods.filter {
            it.category == StagedModCategory.GRAPHICS_TEXTURE || it.category == StagedModCategory.ARENA_BACKGROUND
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF10141C), ObsidianBase, Color(0xFF0A0D12)))),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "gfx_top") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("graphics_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver", tint = InkPrimary)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("GRAPHICS ENGINE", style = MaterialTheme.typography.headlineSmall, color = InkPrimary)
                        Text("Texturas GX/TPL, variantes HD, arenas y visor de luz", style = MaterialTheme.typography.bodySmall, color = AmberSoft)
                    }
                }
            }

            item(key = "gfx_tabs") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(GraphicsTab.entries) { item ->
                        FilterChip(
                            selected = tab == item,
                            onClick = { tab = item },
                            label = { Text(item.label, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AmberContainer,
                                selectedLabelColor = AmberPrimary,
                                containerColor = ObsidianSurface,
                                labelColor = InkSecondary,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = tab == item,
                                borderColor = ObsidianStroke,
                                selectedBorderColor = AmberPrimary,
                            ),
                            modifier = Modifier.height(48.dp).testTag("gfx_tab_${item.name.lowercase()}"),
                        )
                    }
                }
            }

            when (tab) {
                GraphicsTab.EXPLORER -> {
                    item(key = "gfx_tpl_info") {
                        inspectedTpl?.let { info ->
                            Surface(
                                color = ObsidianSurface,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, AmberPrimary.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "TPL: ${inspectedEntry?.name.orEmpty()} (${info.imageCount} textura(s))",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = EmeraldReady,
                                    )
                                    info.textures.take(8).forEach { tx ->
                                        Text(
                                            text = "#${tx.index}: ${tx.width}x${tx.height} • ${tx.format.label} • Paleta: ${tx.paletteFormat.label}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = InkSecondary,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item(key = "gfx_explorer_header") {
                        StudioSectionHeader(
                            title = "CANDIDATOS GRÁFICOS EN FST",
                            trailingText = "${textureEntries.size} ARCH.",
                        )
                    }

                    if (textureEntries.isEmpty()) {
                        item(key = "gfx_explorer_empty") {
                            Text(
                                text = if (uiState.fstResult == null) "Importa una ISO GameCube para explorar texturas TPL/DDS/FSH reales."
                                else "No se encontraron texturas con firma conocida en el filtro actual.",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary,
                            )
                        }
                    } else {
                        items(textureEntries, key = { "gfx_fst_${it.index}" }) { entry ->
                            Surface(
                                color = ObsidianTile,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, ObsidianTileBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        scope.launch {
                                            onReadFstBytes(entry).onSuccess { bytes ->
                                                val parsed = GxTextureEngine.parseTplHeader(bytes)
                                                if (parsed.isSuccess) {
                                                    val info = parsed.getOrThrow()
                                                    inspectedTpl = info
                                                    inspectedEntry = entry
                                                    val first = info.textures.firstOrNull()
                                                    if (first != null) {
                                                        GxTextureEngine.decodeTplToBitmap(bytes, first).onSuccess { bmp ->
                                                            sourceBitmap = bmp
                                                            onNotify("Textura GX decodificada (${first.width}x${first.height} ${first.format.label}).")
                                                        }.onFailure { err ->
                                                            onNotify("Cabecera TPL leída. ${err.message}")
                                                        }
                                                    }
                                                } else {
                                                    inspectedTpl = null
                                                    inspectedEntry = entry
                                                    onNotify("Archivo no es TPL estándar (${entry.name}): usa el Inspector Hex en FST.")
                                                }
                                            }.onFailure { err ->
                                                onNotify("Error leyendo archivo FST: ${err.message}")
                                            }
                                        }
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Rounded.Texture, contentDescription = null, tint = AmberPrimary, modifier = Modifier.size(18.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(entry.name, style = MaterialTheme.typography.bodyMedium, color = InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${entry.fullPath} • ${FormatUtils.formatBytes(entry.sizeBytes)}", style = MaterialTheme.typography.labelSmall, color = InkTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    IconButton(onClick = { onExtractEntry(entry) }) {
                                        Icon(Icons.Rounded.FileDownload, contentDescription = "Extraer ${entry.name}", tint = AmberSoft)
                                    }
                                }
                            }
                        }
                    }
                }

                GraphicsTab.EDITOR -> {
                    item(key = "gfx_editor_card") {
                        Surface(
                            color = ObsidianSurface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, ObsidianStroke),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                StudioSectionHeader(title = "EDITOR DE TEXTURAS & HD STUDIO")
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(210.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(ObsidianVoid)
                                        .border(1.dp, ObsidianTileBorder, RoundedCornerShape(12.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    val displayBmp = if (compareSplit < 0.5f) sourceBitmap else (editedBitmap ?: sourceBitmap)
                                    if (displayBmp != null) {
                                        Image(
                                            bitmap = displayBmp.asImageBitmap(),
                                            contentDescription = "Previsualización gráfica",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.fillMaxSize().padding(8.dp),
                                        )
                                    } else {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = InkTertiary, modifier = Modifier.size(34.dp))
                                            Text("Carga una textura o decodifica un TPL", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                                        }
                                    }
                                }

                                if (sourceBitmap != null) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("ORIG", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                                        Slider(
                                            value = compareSplit,
                                            onValueChange = { compareSplit = it },
                                            colors = SliderDefaults.colors(thumbColor = AmberPrimary, activeTrackColor = AmberPrimary),
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text("MOD", style = MaterialTheme.typography.labelSmall, color = AmberSoft)
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = {
                                            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = AmberPrimary, contentColor = InkOnAmber),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("gfx_import_image_button"),
                                    ) {
                                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("IMPORTAR", style = MaterialTheme.typography.labelLarge)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val bmp = editedBitmap ?: sourceBitmap
                                            if (bmp == null) {
                                                onNotify("Importa una textura primero.")
                                                return@OutlinedButton
                                            }
                                            scope.launch {
                                                TextureProcessor.saveTexturePng(context, bmp, "gfx_hd_${targetSizePx}").onSuccess { file ->
                                                    val target = inspectedEntry?.fullPath ?: "/graphics/texture_${targetSizePx}.png"
                                                    onSaveGraphicsVariant(
                                                        file,
                                                        StagedModCategory.GRAPHICS_TEXTURE,
                                                        target,
                                                        "HD ${targetSizePx}px • ${inspectedEntry?.name ?: file.name}",
                                                        "Brillo ${brightness.toInt()} • Contraste ${"%.2f".format(contrast)} • Recorte ${(cropPercent * 100).toInt()}%",
                                                    )
                                                }.onFailure { err ->
                                                    onNotify("Error guardando variante HD: ${err.message}")
                                                }
                                            }
                                        },
                                        border = BorderStroke(1.dp, AmberPrimary),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("gfx_save_hd_button"),
                                    ) {
                                        Icon(Icons.Rounded.Save, contentDescription = null, tint = AmberPrimary, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("GUARDAR HD", style = MaterialTheme.typography.labelLarge, color = AmberPrimary)
                                    }
                                }

                                StudioSlider("Brillo", brightness, -80f..80f, "${brightness.toInt()}") { brightness = it }
                                StudioSlider("Contraste", contrast, 0.5f..1.8f, "${"%.2f".format(contrast)}") { contrast = it }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Crop, contentDescription = null, tint = AmberSoft, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Recorte", style = MaterialTheme.typography.labelSmall, color = InkSecondary, modifier = Modifier.width(54.dp))
                                    Slider(
                                        value = cropPercent,
                                        onValueChange = { cropPercent = it },
                                        valueRange = 0.5f..1f,
                                        colors = SliderDefaults.colors(thumbColor = AmberPrimary, activeTrackColor = AmberPrimary),
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text("${(cropPercent * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = AmberSoft, modifier = Modifier.width(42.dp))
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("HD:", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                                    listOf(256, 512, 1024).forEach { px ->
                                        FilterChip(
                                            selected = targetSizePx == px,
                                            onClick = { targetSizePx = px },
                                            label = { Text("${px}px", style = MaterialTheme.typography.labelSmall) },
                                            modifier = Modifier.height(48.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                GraphicsTab.ARENAS -> {
                    item(key = "gfx_arenas_header") {
                        StudioSectionHeader(title = "ARENAS & FONDOS EN FST", trailingText = "${arenaEntries.size}")
                    }
                    if (arenaEntries.isEmpty()) {
                        item(key = "gfx_arenas_empty") {
                            Text(
                                text = "Importa una ISO GameCube para listar recursos de escenarios, público y fondos.",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary,
                            )
                        }
                    } else {
                        items(arenaEntries, key = { "arena_${it.index}" }) { entry ->
                            Surface(
                                color = ObsidianTile,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, ObsidianTileBorder),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Rounded.Stadium, contentDescription = null, tint = AmberPrimary, modifier = Modifier.size(18.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(entry.name, style = MaterialTheme.typography.bodyMedium, color = InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${entry.fullPath} • ${FormatUtils.formatBytes(entry.sizeBytes)}", style = MaterialTheme.typography.labelSmall, color = InkTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    IconButton(onClick = { onExtractEntry(entry) }) {
                                        Icon(Icons.Rounded.FileDownload, contentDescription = "Extraer arena", tint = AmberSoft)
                                    }
                                }
                            }
                        }
                    }
                }

                GraphicsTab.LIGHTING -> {
                    item(key = "gfx_lighting_card") {
                        Surface(
                            color = ObsidianSurface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, ObsidianStroke),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Surface(
                                    color = WarningContainer,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, WarningBorder),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Rounded.WbSunny, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(18.dp))
                                        Text(
                                            text = "SOLO VISOR: Simulación de exposición/temperatura sobre la textura cargada. No modifica shaders GX ni luces internas del ejecutable DOL.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = InkPrimary,
                                        )
                                    }
                                }
                                StudioSlider("Exposición", lightingExposure, 0.5f..1.6f, "${"%.2f".format(lightingExposure)}x") { lightingExposure = it }
                                StudioSlider("Calidez", lightingWarmth, -0.35f..0.35f, "${(lightingWarmth * 100).toInt()}%") { lightingWarmth = it }
                                editedBitmap?.let { bmp ->
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Simulación de iluminación",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(180.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(ObsidianVoid),
                                    )
                                }
                            }
                        }
                    }
                }

                GraphicsTab.MANAGER -> {
                    item(key = "gfx_mgr_header") {
                        StudioSectionHeader(title = "VARIANTES GRÁFICAS GUARDADAS", trailingText = "${graphicsMods.size}")
                    }
                    if (graphicsMods.isEmpty()) {
                        item(key = "gfx_mgr_empty") {
                            Text(
                                text = "Aún no has guardado variantes HD desde el Editor Gráfico.",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary,
                            )
                        }
                    } else {
                        items(graphicsMods, key = { "gmod_${it.id}" }) { mod ->
                            Surface(
                                color = ObsidianSurface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, ObsidianStroke),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(mod.targetLabel, style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                                    Text("${FormatUtils.formatBytes(mod.replacementSizeBytes)} • ${mod.status.label}", style = MaterialTheme.typography.labelSmall, color = AmberSoft)
                                    mod.loopMetadataNote?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = InkSecondary) }
                                    HorizontalDivider(color = ObsidianTileBorder)
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        TextButton(onClick = { onToggleMod(mod) }, modifier = Modifier.height(48.dp)) {
                                            Text("ALTERNAR", style = MaterialTheme.typography.labelSmall, color = AmberPrimary, fontWeight = FontWeight.Bold)
                                        }
                                        TextButton(onClick = { onRestoreMod(mod) }, modifier = Modifier.height(48.dp)) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Restaurar", tint = CrimsonError, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("ELIMINAR", style = MaterialTheme.typography.labelSmall, color = CrimsonError)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "gfx_bottom") { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun StudioSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, valueLabel: String, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = InkSecondary, modifier = Modifier.width(68.dp))
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = AmberPrimary, activeTrackColor = AmberPrimary),
            modifier = Modifier.weight(1f),
        )
        Text(valueLabel, style = MaterialTheme.typography.labelSmall, color = AmberSoft, modifier = Modifier.width(48.dp))
    }
}

private fun transformGraphicsBitmap(
    src: Bitmap,
    cropFraction: Float,
    targetSize: Int,
    brightness: Float,
    contrast: Float,
    exposure: Float,
    warmth: Float,
): Bitmap {
    val cf = cropFraction.coerceIn(0.5f, 1f)
    val cw = (src.width * cf).toInt().coerceAtLeast(1)
    val ch = (src.height * cf).toInt().coerceAtLeast(1)
    val ox = (src.width - cw) / 2
    val oy = (src.height - ch) / 2
    val cropped = Bitmap.createBitmap(src, ox, oy, cw, ch)
    val size = targetSize.coerceIn(64, 1024)
    val scaled = Bitmap.createScaledBitmap(cropped, size, size, true)

    val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val c = contrast * exposure
    val t = (1f - c) * 128f + brightness
    val rBoost = 1f + warmth.coerceAtLeast(0f)
    val bBoost = 1f + (-warmth).coerceAtLeast(0f)
    val cm = ColorMatrix(
        floatArrayOf(
            c * rBoost, 0f, 0f, 0f, t,
            0f, c, 0f, 0f, t,
            0f, 0f, c * bBoost, 0f, t,
            0f, 0f, 0f, 1f, 0f,
        )
    )
    paint.colorFilter = ColorMatrixColorFilter(cm)
    canvas.drawBitmap(scaled, 0f, 0f, paint)
    return out
}
