package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.ViewInAr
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.character.ObjMeshParser
import com.example.core.character.ParsedMesh3D
import com.example.core.character.TextureAdjustments
import com.example.core.character.TextureProcessor
import com.example.core.character.Vec3
import com.example.core.disc.FormatUtils
import com.example.core.model.FstEntry
import com.example.core.model.StagedModCategory
import com.example.core.model.StagedModRecord
import com.example.core.model.StagedModStatus
import com.example.editors.contract.EditorRegistry
import com.example.ui.components.ModuleIconContainer
import com.example.ui.components.StudioEmptyBanner
import com.example.ui.components.StudioReadinessChip
import com.example.ui.state.StudioUiState
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.AmberSoft
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.InkOnAmber
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianStroke
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianTile
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningBorder
import com.example.ui.theme.WarningContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun CharacterEditorScreen(
    uiState: StudioUiState,
    onBack: () -> Unit,
    onExtractEntry: (FstEntry) -> Unit,
    onSaveVariant: (file: File, category: StagedModCategory, targetPath: String, label: String) -> Unit,
    onToggleMod: (StagedModRecord) -> Unit,
    onRestoreMod: (StagedModRecord) -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val module = remember { EditorRegistry.byRouteKey("character") }

    var activeTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Visor 3D", "Texturas", "Modelos", "Gestor")

    // 3D Viewer state
    var activeMesh by remember { mutableStateOf(ObjMeshParser.createMaterialCalibrationRig()) }
    var yawDeg by remember { mutableFloatStateOf(-28f) }
    var pitchDeg by remember { mutableFloatStateOf(16f) }
    var zoom by remember { mutableFloatStateOf(1.15f) }
    var lightAngleDeg by remember { mutableFloatStateOf(40f) }
    var wireframeOnly by remember { mutableStateOf(false) }

    // Texture Editor state (Face / Body / Clothing)
    var selectedSlot by remember { mutableStateOf(StagedModCategory.CHARACTER_FACE) }
    var rawBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var processedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var adjustments by remember { mutableStateOf(TextureAdjustments()) }

    LaunchedEffect(rawBitmap, adjustments) {
        val src = rawBitmap ?: return@LaunchedEffect
        processedBitmap = withContext(Dispatchers.Default) {
            TextureProcessor.applyAdjustments(src, adjustments)
        }
    }

    val objLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val parsed = withContext(Dispatchers.IO) {
                    runCatching {
                        val txt = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                            ?: throw IllegalStateException("No se pudo leer el archivo OBJ.")
                        ObjMeshParser.parseObj(txt, uri.lastPathSegment?.substringAfterLast('/') ?: "modelo.obj").getOrThrow()
                    }
                }
                parsed.onSuccess {
                    activeMesh = it
                    onNotify("Malla OBJ cargada (${it.vertexCount} vértices, ${it.faceCount} caras).")
                }.onFailure {
                    onNotify("OBJ inválido: ${it.message}")
                }
            }
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = TextureProcessor.loadBitmapFromUri(context, uri)
                res.onSuccess { bmp ->
                    rawBitmap = bmp
                    onNotify("Textura cargada (${bmp.width}x${bmp.height} px).")
                }.onFailure {
                    onNotify("Error cargando textura: ${it.message}")
                }
            }
        }
    }

    val characterMods = remember(uiState.stagedMods) {
        uiState.stagedMods.filter {
            it.category == StagedModCategory.CHARACTER_FACE ||
                it.category == StagedModCategory.CHARACTER_BODY ||
                it.category == StagedModCategory.CHARACTER_CLOTHING
        }
    }
    val modelCandidates = remember(uiState.fstResult) {
        module.matchEntries(uiState.fstResult?.entries.orEmpty()).take(120)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF10141C), ObsidianBase, Color(0xFF0A0D12)))),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(modifier = Modifier.fillMaxSize().widthIn(max = 680.dp)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("character_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back), tint = InkPrimary)
                }
                ModuleIconContainer(icon = Icons.Rounded.AccessibilityNew, size = 40.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text("CHARACTER EDITOR", style = MaterialTheme.typography.titleLarge, color = InkPrimary, maxLines = 1)
                    Text("Visor 3D real • Rostro, Cuerpo y Ropa", style = MaterialTheme.typography.labelSmall, color = AmberPrimary)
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
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (activeTab == idx) AmberPrimary else InkSecondary,
                                maxLines = 1,
                            )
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
                        item(key = "viewer_banner") {
                            if (activeMesh.isCalibrationRig) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = WarningContainer,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, WarningBorder),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(16.dp))
                                        Text(
                                            text = "Geometría de referencia para probar cámara, luz y color. Los modelos propietarios de Def Jam aún no tienen parser confirmado. Puedes importar un archivo .OBJ real abajo.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = InkPrimary,
                                        )
                                    }
                                }
                            }
                        }

                        item(key = "viewer_canvas") {
                            InteractiveMesh3DCanvas(
                                mesh = activeMesh,
                                yawDeg = yawDeg,
                                pitchDeg = pitchDeg,
                                zoom = zoom,
                                lightAngleDeg = lightAngleDeg,
                                wireframeOnly = wireframeOnly,
                                tintColor = processedBitmap?.let { AmberSoft } ?: Color(0xFFB7C2D4),
                                onTransform = { dy, dp, dz ->
                                    yawDeg += dy
                                    pitchDeg = (pitchDeg + dp).coerceIn(-80f, 80f)
                                    zoom = (zoom * dz).coerceIn(0.45f, 3.0f)
                                },
                            )
                        }

                        item(key = "viewer_controls") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = ObsidianSurface,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, ObsidianStroke),
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("${activeMesh.name} • ${activeMesh.vertexCount}V / ${activeMesh.faceCount}F", style = MaterialTheme.typography.labelSmall, color = AmberSoft, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text("Malla", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                                            Switch(
                                                checked = wireframeOnly,
                                                onCheckedChange = { wireframeOnly = it },
                                                colors = SwitchDefaults.colors(checkedThumbColor = AmberPrimary, checkedTrackColor = AmberContainer),
                                            )
                                        }
                                    }
                                    Text("Zoom: ${"%.2f".format(zoom)}x", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                                    Slider(
                                        value = zoom,
                                        onValueChange = { zoom = it },
                                        valueRange = 0.45f..3.0f,
                                        colors = SliderDefaults.colors(thumbColor = AmberPrimary, activeTrackColor = AmberPrimary),
                                    )
                                    Text("Ángulo de luz: ${lightAngleDeg.toInt()}°", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                                    Slider(
                                        value = lightAngleDeg,
                                        onValueChange = { lightAngleDeg = it },
                                        valueRange = -180f..180f,
                                        colors = SliderDefaults.colors(thumbColor = AmberPrimary, activeTrackColor = AmberPrimary),
                                    )
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { objLauncher.launch(arrayOf("*/*")) },
                                            colors = ButtonDefaults.buttonColors(containerColor = AmberPrimary, contentColor = InkOnAmber),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f).height(48.dp),
                                        ) {
                                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(17.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("IMPORTAR .OBJ", style = MaterialTheme.typography.labelMedium)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                activeMesh = ObjMeshParser.createMaterialCalibrationRig()
                                                yawDeg = -28f; pitchDeg = 16f; zoom = 1.15f
                                            },
                                            border = BorderStroke(1.dp, ObsidianStroke),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = InkPrimary),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f).height(48.dp),
                                        ) {
                                            Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(17.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("RESET CÁMARA", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        item(key = "tex_slots") {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(
                                    StagedModCategory.CHARACTER_FACE to "Rostro",
                                    StagedModCategory.CHARACTER_BODY to "Cuerpo",
                                    StagedModCategory.CHARACTER_CLOTHING to "Ropa",
                                ).forEach { (cat, label) ->
                                    FilterChip(
                                        selected = selectedSlot == cat,
                                        onClick = { selectedSlot = cat },
                                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = ObsidianSurface,
                                            selectedContainerColor = AmberContainer,
                                            selectedLabelColor = AmberPrimary,
                                        ),
                                        modifier = Modifier.weight(1f).height(48.dp),
                                    )
                                }
                            }
                        }

                        item(key = "tex_preview") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = ObsidianSurface,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, ObsidianStroke),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    val displayBmp = processedBitmap ?: rawBitmap
                                    if (displayBmp != null) {
                                        Image(
                                            bitmap = displayBmp.asImageBitmap(),
                                            contentDescription = "Previsualización de textura",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(210.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(ObsidianVoid),
                                        )
                                        Text(
                                            text = "Salida: ${displayBmp.width}x${displayBmp.height} px • ARGB_8888 PNG (no es malla 3D)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = EmeraldReady,
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(150.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(ObsidianVoid),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Icon(Icons.Rounded.Image, contentDescription = null, tint = InkSecondary, modifier = Modifier.size(32.dp))
                                                Text("Sin textura seleccionada (${selectedSlot.label})", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                                            }
                                        }
                                    }

                                    Button(
                                        onClick = {
                                            imagePickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = AmberPrimary, contentColor = InkOnAmber),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth().height(48.dp),
                                    ) {
                                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("IMPORTAR IMAGEN (PHOTO PICKER)", style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }
                        }

                        if (rawBitmap != null) {
                            item(key = "tex_controls") {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = ObsidianSurface,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, ObsidianStroke),
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("DIMENSIÓN OBJETIVO (POTENCIA DE 2)", style = MaterialTheme.typography.labelSmall, color = AmberPrimary)
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            listOf(64, 128, 256, 512).forEach { sz ->
                                                FilterChip(
                                                    selected = adjustments.targetSizePx == sz,
                                                    onClick = { adjustments = adjustments.copy(targetSizePx = sz) },
                                                    label = { Text("${sz}", style = MaterialTheme.typography.labelSmall) },
                                                    modifier = Modifier.weight(1f).height(48.dp),
                                                )
                                            }
                                        }
                                        Text("Brillo: ${adjustments.brightness.toInt()}", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                                        Slider(value = adjustments.brightness, onValueChange = { adjustments = adjustments.copy(brightness = it) }, valueRange = -80f..80f)
                                        Text("Contraste: ${"%.2f".format(adjustments.contrast)}", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                                        Slider(value = adjustments.contrast, onValueChange = { adjustments = adjustments.copy(contrast = it) }, valueRange = 0.5f..1.8f)
                                        Text("Saturación: ${"%.2f".format(adjustments.saturation)}", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                                        Slider(value = adjustments.saturation, onValueChange = { adjustments = adjustments.copy(saturation = it) }, valueRange = 0f..2.0f)
                                        Text("Tinte cálido/frío: ${"%.2f".format(adjustments.tintWarmth)}", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                                        Slider(value = adjustments.tintWarmth, onValueChange = { adjustments = adjustments.copy(tintWarmth = it) }, valueRange = -0.35f..0.35f)

                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(
                                                onClick = { adjustments = TextureAdjustments() },
                                                modifier = Modifier.weight(1f).height(48.dp),
                                            ) {
                                                Text("RESTAURAR", style = MaterialTheme.typography.labelMedium)
                                            }
                                            Button(
                                                onClick = {
                                                    val bmp = processedBitmap ?: return@Button
                                                    scope.launch {
                                                        TextureProcessor.saveTexturePng(context, bmp, selectedSlot.name).onSuccess { file ->
                                                            onSaveVariant(file, selectedSlot, "/textures/${selectedSlot.name.lowercase()}", "${selectedSlot.label} ${bmp.width}x${bmp.height}")
                                                        }.onFailure {
                                                            onNotify("Error guardando variante: ${it.message}")
                                                        }
                                                    }
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = AmberPrimary, contentColor = InkOnAmber),
                                                modifier = Modifier.weight(1f).height(48.dp),
                                            ) {
                                                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("GUARDAR VARIANTE", style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        item(key = "models_warning") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = WarningContainer,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, WarningBorder),
                            ) {
                                Text(
                                    text = "Los contenedores binarios propietarios de EA/AKI (.viv/.big/.o) pueden extraerse para análisis experimental, pero la sustitución de mallas 3D permanece bloqueada hasta validar esqueleto, materiales y dependencias.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkPrimary,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                        if (modelCandidates.isEmpty()) {
                            item(key = "models_empty") {
                                StudioEmptyBanner(
                                    icon = Icons.Rounded.ViewInAr,
                                    title = "Sin recursos FST cargados",
                                    body = "Importa una ISO de GameCube para listar paquetes candidatos de personajes, animaciones y mallas.",
                                )
                            }
                        } else {
                            items(modelCandidates, key = { it.index }) { entry ->
                                FstEntryRow(
                                    entry = entry,
                                    isBusy = uiState.isBusy,
                                    onExtract = { onExtractEntry(entry) },
                                )
                            }
                        }
                    }

                    3 -> {
                        if (characterMods.isEmpty()) {
                            item(key = "char_mgr_empty") {
                                StudioEmptyBanner(
                                    icon = Icons.Rounded.CheckCircle,
                                    title = "Sin variantes guardadas",
                                    body = "Edita y guarda una textura en la pestaña Texturas para administrarla y compararla aquí.",
                                )
                            }
                        } else {
                            items(characterMods, key = { it.id }) { mod ->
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
private fun InteractiveMesh3DCanvas(
    mesh: ParsedMesh3D,
    yawDeg: Float,
    pitchDeg: Float,
    zoom: Float,
    lightAngleDeg: Float,
    wireframeOnly: Boolean,
    tintColor: Color,
    onTransform: (dYaw: Float, dPitch: Float, dZoom: Float) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(270.dp)
            .clip(RoundedCornerShape(16.dp))
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, gestureZoom, _ ->
                    onTransform(pan.x * 0.45f, pan.y * 0.45f, gestureZoom)
                }
            },
        color = ObsidianVoid,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ObsidianStroke),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h / 2f
            val fov = minOf(w, h) * 0.62f * zoom

            // Subtle reference floor grid
            drawLine(ObsidianStroke.copy(alpha = 0.45f), Offset(0f, cy + h * 0.28f), Offset(w, cy + h * 0.28f), strokeWidth = 1f)
            drawLine(ObsidianStroke.copy(alpha = 0.25f), Offset(cx, 0f), Offset(cx, h), strokeWidth = 1f)

            val yaw = Math.toRadians(yawDeg.toDouble())
            val pitch = Math.toRadians(pitchDeg.toDouble())
            val cosY = cos(yaw).toFloat(); val sinY = sin(yaw).toFloat()
            val cosP = cos(pitch).toFloat(); val sinP = sin(pitch).toFloat()

            val lightRad = Math.toRadians(lightAngleDeg.toDouble())
            val lx = sin(lightRad).toFloat(); val ly = 0.55f; val lz = cos(lightRad).toFloat()
            val lLen = kotlin.math.sqrt(lx * lx + ly * ly + lz * lz).coerceAtLeast(1e-5f)
            val lnx = lx / lLen; val lny = ly / lLen; val lnz = lz / lLen

            val transformed = mesh.vertices.map { v ->
                val x1 = v.x * cosY + v.z * sinY
                val z1 = -v.x * sinY + v.z * cosY
                val y2 = v.y * cosP - z1 * sinP
                val z2 = v.y * sinP + z1 * cosP
                Vec3(x1, y2, z2)
            }

            data class ProjectedFace(val pts: List<Offset>, val avgZ: Float, val shade: Float)
            val projectedFaces = ArrayList<ProjectedFace>(mesh.faces.size)

            for (face in mesh.faces) {
                val idxs = face.indices
                if (idxs.size < 3) continue
                val v0 = transformed[idxs[0]]
                val v1 = transformed[idxs[1]]
                val v2 = transformed[idxs[2]]
                val n = ObjMeshParser.computeFaceNormal(v0, v1, v2)
                if (!wireframeOnly && n.z < -0.15f) continue // backface cull

                val pts = idxs.map { i ->
                    val v = transformed[i]
                    val persp = 3.2f / (3.2f - v.z).coerceAtLeast(0.4f)
                    Offset(cx + v.x * fov * persp, cy - v.y * fov * persp)
                }
                val avgZ = idxs.map { transformed[it].z }.average().toFloat()
                val diff = (n.x * lnx + n.y * lny + n.z * lnz).coerceIn(0f, 1f)
                projectedFaces.add(ProjectedFace(pts, avgZ, 0.24f + 0.76f * diff))
            }

            projectedFaces.sortBy { it.avgZ }
            for (pf in projectedFaces) {
                val path = Path().apply {
                    moveTo(pf.pts[0].x, pf.pts[0].y)
                    for (i in 1 until pf.pts.size) lineTo(pf.pts[i].x, pf.pts[i].y)
                    close()
                }
                if (!wireframeOnly) {
                    val shaded = Color(
                        red = (tintColor.red * pf.shade).coerceIn(0f, 1f),
                        green = (tintColor.green * pf.shade).coerceIn(0f, 1f),
                        blue = (tintColor.blue * pf.shade).coerceIn(0f, 1f),
                        alpha = 0.94f,
                    )
                    drawPath(path, color = shaded)
                    drawPath(path, color = AmberPrimary.copy(alpha = 0.35f), style = Stroke(width = 1.2f))
                } else {
                    drawPath(path, color = AmberPrimary.copy(alpha = 0.85f), style = Stroke(width = 1.4f))
                }
            }
        }
    }
}

@Composable
fun StagedModCard(
    record: StagedModRecord,
    onToggle: () -> Unit,
    onRestore: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = ObsidianSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (record.status == StagedModStatus.STAGED_ACTIVE) EmeraldReady.copy(alpha = 0.6f) else ObsidianStroke),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(record.targetLabel, style = MaterialTheme.typography.titleMedium, color = InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${record.category.label} • ${record.status.label}", style = MaterialTheme.typography.labelSmall, color = AmberSoft)
                }
                Switch(
                    checked = record.status == StagedModStatus.STAGED_ACTIVE,
                    onCheckedChange = { onToggle() },
                    colors = SwitchDefaults.colors(checkedThumbColor = EmeraldReady, checkedTrackColor = ObsidianElevated),
                )
            }
            Text(
                text = "Archivo: ${record.replacementFileName} (${FormatUtils.formatBytes(record.replacementSizeBytes)}) • CRC32 ${record.replacementCrc32}",
                style = MaterialTheme.typography.labelSmall,
                color = InkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            record.loopMetadataNote?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, color = EmeraldReady)
            }
            HorizontalDivider(color = ObsidianTile)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onRestore, modifier = Modifier.height(48.dp)) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = CrimsonError, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("RESTAURAR ORIGINAL", color = CrimsonError, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
