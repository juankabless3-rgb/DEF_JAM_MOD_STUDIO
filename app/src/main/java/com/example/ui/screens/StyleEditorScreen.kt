package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.character.TextureProcessor
import com.example.core.disc.FormatUtils
import com.example.core.graphics.GxTextureEngine
import com.example.core.model.FstEntry
import com.example.core.model.StagedModCategory
import com.example.core.model.StagedModRecord
import com.example.ui.components.StudioSectionHeader
import com.example.ui.state.StudioUiState
import com.example.ui.theme.AmberBorder
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.AmberSoft
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.InkOnAmber
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.ObsidianElevated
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

private enum class StyleSlotTab(
    val label: String,
    val category: StagedModCategory,
    val keywords: List<String>,
) {
    CLOTHING("Ropa", StagedModCategory.CHARACTER_CLOTHING, listOf("cloth", "shirt", "jacket", "pant", "hood", "jersey", "top", "outfit", "wear")),
    SHOES("Calzado", StagedModCategory.STYLE_SHOES, listOf("shoe", "boot", "sneak", "foot", "kicks")),
    ACCESSORIES("Accesorios", StagedModCategory.STYLE_ACCESSORIES, listOf("chain", "bling", "ring", "glass", "hat", "cap", "watch", "acc", "jewel")),
    HAIR("Cabello", StagedModCategory.STYLE_HAIR, listOf("hair", "braid", "afro", "corn", "dread", "fade", "beard")),
}

@Composable
fun StyleEditorScreen(
    uiState: StudioUiState,
    onBack: () -> Unit,
    onExtractEntry: (FstEntry) -> Unit,
    onSaveVariant: (File, StagedModCategory, String, String, String?) -> Unit,
    onToggleMod: (StagedModRecord) -> Unit,
    onRestoreMod: (StagedModRecord) -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableStateOf(StyleSlotTab.CLOTHING) }
    var searchQuery by remember { mutableStateOf("") }
    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var hasTransparency by remember { mutableStateOf(false) }
    var showOriginal by remember { mutableStateOf(false) }

    // RGB Color Studio state
    var red by remember { mutableFloatStateOf(255f) }
    var green by remember { mutableFloatStateOf(122f) }
    var blue by remember { mutableFloatStateOf(26f) }
    var tintStrength by remember { mutableFloatStateOf(0f) }
    var targetSizePx by remember { mutableIntStateOf(256) }
    var hexInput by remember { mutableStateOf("#FF7A1A") }
    var selectedTargetPath by remember { mutableStateOf("/style/clothing_custom.png") }
    var outfitName by remember { mutableStateOf("Conjunto Urbano") }

    val customPalette = remember {
        mutableStateListOf(
            Color(0xFFFF7A1A),
            Color(0xFFE53935),
            Color(0xFF1E88E5),
            Color(0xFF00C853),
            Color(0xFFFDD835),
            Color(0xFF8E24AA),
            Color(0xFFEEEEEE),
            Color(0xFF181C24),
        )
    }

    val activeColor = remember(red, green, blue) {
        Color(red.toInt().coerceIn(0, 255), green.toInt().coerceIn(0, 255), blue.toInt().coerceIn(0, 255))
    }

    LaunchedEffect(red, green, blue) {
        hexInput = "#%02X%02X%02X".format(red.toInt(), green.toInt(), blue.toInt())
    }

    LaunchedEffect(sourceBitmap, red, green, blue, tintStrength, targetSizePx) {
        val src = sourceBitmap ?: return@LaunchedEffect
        val rendered = withContext(Dispatchers.Default) {
            applyStyleTint(src, red / 255f, green / 255f, blue / 255f, tintStrength, targetSizePx)
        }
        previewBitmap = rendered
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                TextureProcessor.loadBitmapFromUri(context, uri, maxDim = 1024).onSuccess { bmp ->
                    sourceBitmap = bmp
                    hasTransparency = GxTextureEngine.hasVisibleTransparency(bmp)
                    val isPow2 = isPowerOfTwo(bmp.width) && isPowerOfTwo(bmp.height)
                    val note = buildString {
                        append("Importada ${bmp.width}x${bmp.height}")
                        if (hasTransparency) append(" • Alfa OK") else append(" • Opaca")
                        if (!isPow2) append(" • Redimensionar a potencia de 2")
                    }
                    onNotify(note)
                }.onFailure { err ->
                    onNotify("Error importando textura: ${err.message}")
                }
            }
        }
    }

    val matchingFstEntries = remember(uiState.fstResult, selectedTab, searchQuery) {
        val all = uiState.fstResult?.entries.orEmpty().filter { !it.isDirectory }
        val q = searchQuery.trim().lowercase()
        all.filter { entry ->
            val lower = entry.fullPath.lowercase()
            val matchesCat = selectedTab.keywords.any { lower.contains(it) } ||
                lower.endsWith(".tpl") || lower.endsWith(".dds") || lower.endsWith(".fsh") || lower.endsWith(".big")
            val matchesQ = q.isBlank() || lower.contains(q)
            matchesCat && matchesQ
        }.take(60)
    }

    val savedOutfits = remember(uiState.stagedMods) {
        uiState.stagedMods.filter {
            it.category == StagedModCategory.CHARACTER_CLOTHING ||
                it.category == StagedModCategory.STYLE_OUTFIT ||
                it.category == StagedModCategory.STYLE_SHOES ||
                it.category == StagedModCategory.STYLE_ACCESSORIES ||
                it.category == StagedModCategory.STYLE_HAIR
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(Color(0xFF10141C), ObsidianBase, Color(0xFF0A0D12)))
            ),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "style_top") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("style_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver", tint = InkPrimary)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("STYLE EDITOR", style = MaterialTheme.typography.headlineSmall, color = InkPrimary)
                        Text("Ropa, calzado, accesorios, cabello y paletas RGB", style = MaterialTheme.typography.bodySmall, color = AmberSoft)
                    }
                }
            }

            item(key = "style_honesty_note") {
                Surface(
                    color = WarningContainer,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, WarningBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Cambiar una textura PNG/TPL no altera geometría 3D ni esqueletos propietarios EA/AKI. Respeta dimensiones potencia de 2 y canal alfa.",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkPrimary,
                        )
                    }
                }
            }

            item(key = "style_tabs") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(StyleSlotTab.entries) { tab ->
                        FilterChip(
                            selected = selectedTab == tab,
                            onClick = {
                                selectedTab = tab
                                selectedTargetPath = "/style/${tab.name.lowercase()}_variant.png"
                            },
                            label = { Text(tab.label, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AmberContainer,
                                selectedLabelColor = AmberPrimary,
                                containerColor = ObsidianSurface,
                                labelColor = InkSecondary,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selectedTab == tab,
                                borderColor = ObsidianStroke,
                                selectedBorderColor = AmberPrimary,
                            ),
                            modifier = Modifier.height(48.dp).testTag("style_tab_${tab.name.lowercase()}"),
                        )
                    }
                }
            }

            // Texture Importer + Comparison Preview
            item(key = "style_preview") {
                Surface(
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, ObsidianStroke),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        StudioSectionHeader(
                            title = "IMPORTADOR & VISTA PREVIA",
                            trailingText = if (hasTransparency) "ALFA DETECTADO" else "OPACO",
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(190.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(ObsidianVoid)
                                .border(1.dp, ObsidianTileBorder, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            val bmp = if (showOriginal) sourceBitmap else (previewBitmap ?: sourceBitmap)
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Vista previa de textura de estilo",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize().padding(8.dp),
                                )
                            } else {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(Icons.Rounded.Image, contentDescription = null, tint = InkTertiary, modifier = Modifier.size(34.dp))
                                    Text(
                                        text = "Importa una textura con Photo Picker",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = InkSecondary,
                                    )
                                }
                            }
                        }

                        if (sourceBitmap != null) {
                            val src = sourceBitmap!!
                            val pow2 = isPowerOfTwo(src.width) && isPowerOfTwo(src.height)
                            Text(
                                text = "Original: ${src.width}x${src.height} px • Salida: ${targetSizePx}x${targetSizePx} px • " +
                                    if (pow2) "Potencia de 2 OK" else "Se adaptará a ${targetSizePx}px",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (pow2) EmeraldReady else WarningAmber,
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = {
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AmberPrimary, contentColor = InkOnAmber),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("style_import_texture_button"),
                            ) {
                                Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("IMPORTAR", style = MaterialTheme.typography.labelLarge)
                            }
                            OutlinedButton(
                                onClick = { showOriginal = !showOriginal },
                                enabled = sourceBitmap != null,
                                border = BorderStroke(1.dp, if (sourceBitmap != null) AmberPrimary else ObsidianStroke),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.height(48.dp).testTag("style_compare_toggle"),
                            ) {
                                Text(
                                    text = if (showOriginal) "VER MOD." else "VER ORIG.",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (sourceBitmap != null) AmberSoft else InkTertiary,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Tamaño:", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                            listOf(64, 128, 256, 512).forEach { px ->
                                FilterChip(
                                    selected = targetSizePx == px,
                                    onClick = { targetSizePx = px },
                                    label = { Text("${px}", style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.height(48.dp),
                                )
                            }
                        }
                    }
                }
            }

            // RGB & Hex Color Studio
            item(key = "style_color_studio") {
                Surface(
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, ObsidianStroke),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        StudioSectionHeader(title = "COLOR STUDIO (RGB / HEX)")
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(activeColor)
                                    .border(1.dp, ObsidianStroke, RoundedCornerShape(10.dp)),
                            )
                            OutlinedTextField(
                                value = hexInput,
                                onValueChange = { raw ->
                                    hexInput = raw.take(7)
                                    parseHexColor(raw)?.let { c ->
                                        red = ((c shr 16) and 0xFF).toFloat()
                                        green = ((c shr 8) and 0xFF).toFloat()
                                        blue = (c and 0xFF).toFloat()
                                    }
                                },
                                label = { Text("HEX #RRGGBB") },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = AmberPrimary,
                                    unfocusedBorderColor = ObsidianStroke,
                                    focusedTextColor = InkPrimary,
                                    unfocusedTextColor = InkPrimary,
                                ),
                                modifier = Modifier.weight(1f).testTag("style_hex_input"),
                            )
                            IconButton(
                                onClick = {
                                    if (customPalette.none { it.toArgb() == activeColor.toArgb() }) {
                                        customPalette.add(0, activeColor)
                                        onNotify("Color $hexInput añadido a la paleta.")
                                    }
                                },
                                modifier = Modifier.testTag("style_add_palette_color"),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Guardar en paleta", tint = AmberPrimary)
                            }
                        }

                        ColorSliderRow("R", red, Color(0xFFEF5350)) { red = it }
                        ColorSliderRow("G", green, Color(0xFF66BB6A)) { green = it }
                        ColorSliderRow("B", blue, Color(0xFF42A5F5)) { blue = it }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Tinte", style = MaterialTheme.typography.labelSmall, color = InkSecondary, modifier = Modifier.width(42.dp))
                            Slider(
                                value = tintStrength,
                                onValueChange = { tintStrength = it },
                                valueRange = 0f..1f,
                                colors = SliderDefaults.colors(thumbColor = AmberPrimary, activeTrackColor = AmberPrimary),
                                modifier = Modifier.weight(1f),
                            )
                            Text("${(tintStrength * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = AmberSoft, modifier = Modifier.width(42.dp))
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(customPalette.size) { i ->
                                val swatch = customPalette[i]
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(swatch)
                                        .border(
                                            width = if (swatch.toArgb() == activeColor.toArgb()) 2.5.dp else 1.dp,
                                            color = if (swatch.toArgb() == activeColor.toArgb()) InkPrimary else ObsidianStroke,
                                            shape = CircleShape,
                                        )
                                        .clickable {
                                            val argb = swatch.toArgb()
                                            red = ((argb shr 16) and 0xFF).toFloat()
                                            green = ((argb shr 8) and 0xFF).toFloat()
                                            blue = (argb and 0xFF).toFloat()
                                        },
                                )
                            }
                        }
                    }
                }
            }

            // Outfit Manager — Save configuration / variant
            item(key = "style_outfit_save") {
                Surface(
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, ObsidianStroke),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        StudioSectionHeader(title = "OUTLOOK / CONJUNTOS")
                        OutlinedTextField(
                            value = outfitName,
                            onValueChange = { outfitName = it },
                            label = { Text("Nombre del conjunto o variante") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AmberPrimary,
                                unfocusedBorderColor = ObsidianStroke,
                                focusedTextColor = InkPrimary,
                                unfocusedTextColor = InkPrimary,
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("style_outfit_name_input"),
                        )
                        Text(
                            text = "Ruta destino FST: $selectedTargetPath",
                            style = MaterialTheme.typography.labelSmall,
                            color = InkTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Button(
                            onClick = {
                                val bmp = previewBitmap ?: sourceBitmap
                                if (bmp == null) {
                                    onNotify("Importa una textura antes de guardar la variante.")
                                    return@Button
                                }
                                scope.launch {
                                    TextureProcessor.saveTexturePng(context, bmp, selectedTab.name).onSuccess { file ->
                                        onSaveVariant(
                                            file,
                                            selectedTab.category,
                                            selectedTargetPath,
                                            outfitName.ifBlank { selectedTab.label },
                                            "Color $hexInput • Tinte ${(tintStrength * 100).toInt()}% • ${bmp.width}x${bmp.height}",
                                        )
                                    }.onFailure { err ->
                                        onNotify("Error guardando PNG: ${err.message}")
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AmberPrimary, contentColor = InkOnAmber),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("style_save_outfit_button"),
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("GUARDAR CONJUNTO (STAGED)", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            // Saved Outfits list
            if (savedOutfits.isNotEmpty()) {
                item(key = "style_saved_header") {
                    StudioSectionHeader(title = "CONJUNTOS GUARDADOS", trailingText = "${savedOutfits.size}")
                }
                items(savedOutfits, key = { "outfit_${it.id}" }) { mod ->
                    Surface(
                        color = ObsidianSurface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ObsidianStroke),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(mod.targetLabel, style = MaterialTheme.typography.titleSmall, color = InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${mod.category.label} • ${FormatUtils.formatBytes(mod.replacementSizeBytes)}", style = MaterialTheme.typography.labelSmall, color = AmberSoft)
                                }
                                Text(mod.status.label, style = MaterialTheme.typography.labelSmall, color = EmeraldReady)
                            }
                            mod.loopMetadataNote?.let {
                                Text(it, style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                            }
                            HorizontalDivider(color = ObsidianTileBorder)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                TextButton(onClick = { onToggleMod(mod) }, modifier = Modifier.height(48.dp)) {
                                    Icon(Icons.Rounded.Checkroom, contentDescription = null, tint = AmberPrimary, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("ALTERNAR", style = MaterialTheme.typography.labelSmall, color = AmberPrimary)
                                }
                                TextButton(
                                    onClick = {
                                        val srcFile = File(mod.replacementLocalPath)
                                        if (srcFile.exists()) {
                                            val copy = File(srcFile.parentFile, "dup_${System.currentTimeMillis()}_${srcFile.name}")
                                            srcFile.copyTo(copy, overwrite = true)
                                            onSaveVariant(copy, mod.category, mod.targetFstPath, "${mod.targetLabel} (Copia)", mod.loopMetadataNote)
                                        }
                                    },
                                    modifier = Modifier.height(48.dp),
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicar", tint = InkSecondary, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("DUPLICAR", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                                }
                                TextButton(onClick = { onRestoreMod(mod) }, modifier = Modifier.height(48.dp)) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Restaurar", tint = CrimsonError, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("RESTAURAR", style = MaterialTheme.typography.labelSmall, color = CrimsonError)
                                }
                            }
                        }
                    }
                }
            }

            // FST Assets Explorer for selected tab
            item(key = "style_fst_header") {
                StudioSectionHeader(
                    title = "RECURSOS FST (${selectedTab.label.uppercase()})",
                    trailingText = "${matchingFstEntries.size} ENCONTRADOS",
                )
            }
            item(key = "style_fst_search") {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Filtrar recursos de vestimenta o textura") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AmberPrimary,
                        unfocusedBorderColor = ObsidianStroke,
                        focusedTextColor = InkPrimary,
                        unfocusedTextColor = InkPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("style_fst_search_input"),
                )
            }

            if (matchingFstEntries.isEmpty()) {
                item(key = "style_fst_empty") {
                    Text(
                        text = if (uiState.fstResult == null) "Importa una ISO GameCube para explorar recursos reales de ropa, calzado y accesorios."
                        else "No hay coincidencias para este filtro en la tabla FST.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
            } else {
                items(matchingFstEntries, key = { "style_fst_${it.index}" }) { entry ->
                    Surface(
                        color = ObsidianTile,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ObsidianTileBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedTargetPath = entry.fullPath
                                outfitName = entry.name.substringBeforeLast('.')
                                onNotify("Destino FST fijado: ${entry.fullPath}")
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.Palette, contentDescription = null, tint = AmberPrimary, modifier = Modifier.size(18.dp))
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

            item(key = "style_bottom") { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun ColorSliderRow(label: String, value: Float, color: Color, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = color, fontWeight = FontWeight.Bold, modifier = Modifier.width(24.dp))
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = 0f..255f,
            colors = SliderDefaults.colors(thumbColor = color, activeTrackColor = color),
            modifier = Modifier.weight(1f),
        )
        Text("${value.toInt()}", style = MaterialTheme.typography.labelSmall, color = InkPrimary, modifier = Modifier.width(34.dp))
    }
}

private fun applyStyleTint(
    source: Bitmap,
    r: Float,
    g: Float,
    b: Float,
    strength: Float,
    targetSize: Int,
): Bitmap {
    val size = targetSize.coerceIn(64, 512)
    val scaled = Bitmap.createScaledBitmap(source, size, size, true)
    val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val inv = 1f - strength
    val cm = ColorMatrix(
        floatArrayOf(
            inv + strength * (0.4f + r * 0.9f), 0f, 0f, 0f, strength * r * 35f,
            0f, inv + strength * (0.4f + g * 0.9f), 0f, 0f, strength * g * 35f,
            0f, 0f, inv + strength * (0.4f + b * 0.9f), 0f, strength * b * 35f,
            0f, 0f, 0f, 1f, 0f,
        )
    )
    paint.colorFilter = ColorMatrixColorFilter(cm)
    canvas.drawBitmap(scaled, 0f, 0f, paint)
    return out
}

private fun parseHexColor(input: String): Int? = runCatching {
    val cleaned = if (input.startsWith("#")) input else "#$input"
    if (cleaned.length != 7) return null
    AndroidColor.parseColor(cleaned)
}.getOrNull()

private fun isPowerOfTwo(n: Int): Boolean = n > 0 && (n and (n - 1)) == 0
