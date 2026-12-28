package com.example.ui.screens

import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.disc.FormatUtils
import com.example.core.disc.ResourceInspectionReport
import com.example.core.model.BinaryComparisonResult
import com.example.core.model.DiscContainerFormat
import com.example.core.model.DiscImageRecord
import com.example.core.model.FstEntry
import com.example.core.rvz.PendingNativeRvzBridge
import com.example.ui.components.ActiveOperationBanner
import com.example.ui.components.StudioEmptyBanner
import com.example.ui.components.StudioMetricTile
import com.example.ui.components.StudioSectionHeader
import com.example.ui.state.StudioUiState
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.AmberSoft
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.CyanInfo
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
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningBorder
import com.example.ui.theme.WarningContainer

private enum class FstFilterCategory(val label: String) {
    ALL("Todos"),
    AUDIO("Audio"),
    TEXTURES("Texturas"),
    ARCHIVES("Paquetes"),
    VIDEO("Video"),
    DIRS("Carpetas"),
}

private enum class FstQuickTarget(val label: String, val extensions: Set<String>) {
    ALL("Todos", emptySet()),
    CONTAINERS("VIV / BIG", setOf("viv", "big", "arc", "szs")),
    TEXTURES("Texturas", setOf("dds", "fsh", "tpl", "txd", "tex")),
    AUDIO("Audio", setOf("adx", "dsp", "ast", "mus", "asf", "bnk", "sfx", "abk", "mpf", "wav")),
    DATA("Datos", setOf("xml", "dat", "hdr", "bin")),
    CODE("DOL / REL", setOf("dol", "rel")),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FstExplorerScreen(
    uiState: StudioUiState,
    onImportIso: () -> Unit,
    onReloadFst: () -> Unit,
    onExtractEntry: (FstEntry) -> Unit,
    onExportZip: (List<FstEntry>) -> Unit,
    onInspectEntry: (FstEntry) -> Unit,
    onClearInspector: () -> Unit,
    onCompareEntry: (FstEntry, Uri) -> Unit,
    onStageReplacement: (FstEntry, Uri) -> Unit,
    onCancelOperation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeDisc = uiState.activeDisc
    val fstResult = uiState.fstResult
    var query by remember { mutableStateOf("") }
    var exactMatch by remember { mutableStateOf(false) }
    var selectedFilter by remember { mutableStateOf(FstFilterCategory.ALL) }
    var quickTarget by remember { mutableStateOf(FstQuickTarget.ALL) }
    var treeMode by remember { mutableStateOf(true) }
    var currentDirIndex by remember(activeDisc?.id) { mutableStateOf(0) }
    var multiSelectMode by remember { mutableStateOf(false) }
    val selectedIds = remember(activeDisc?.id) { mutableStateListOf<Int>() }
    var inspectedEntry by remember { mutableStateOf<FstEntry?>(null) }
    // Keep the selected FST entry independently of the inspector sheet lifecycle.
    // The sheet is dismissed while the system document picker is in the foreground.
    var pendingCompareEntry by remember { mutableStateOf<FstEntry?>(null) }
    var pendingReplacementEntry by remember { mutableStateOf<FstEntry?>(null) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    val compareLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val target = pendingCompareEntry
        pendingCompareEntry = null
        if (uri != null && target != null) onCompareEntry(target, uri)
    }
    val stageReplaceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val target = pendingReplacementEntry
        pendingReplacementEntry = null
        if (uri != null && target != null) onStageReplacement(target, uri)
    }

    val currentDirEntry by remember(fstResult, currentDirIndex) {
        derivedStateOf {
            fstResult?.entries?.getOrNull(currentDirIndex)?.takeIf { it.isDirectory }
                ?: fstResult?.entries?.firstOrNull()
        }
    }

    val filteredEntries by remember(fstResult, query, exactMatch, selectedFilter, quickTarget, treeMode, currentDirEntry) {
        derivedStateOf {
            val raw = fstResult?.entries.orEmpty()
            val trimmed = query.trim().lowercase()
            val useHierarchy = !exactMatch && treeMode && trimmed.isEmpty() && selectedFilter == FstFilterCategory.ALL
            val source = if (useHierarchy && currentDirEntry != null) {
                val cur = currentDirEntry!!
                val curPath = cur.fullPath
                raw.filter { e ->
                    if (e.index == cur.index || e.index <= cur.index || e.index >= cur.nextEntryIndex) return@filter false
                    val expectedDepth = cur.depth + 1
                    e.depth == expectedDepth && e.fullPath.startsWith(if (curPath == "/") "/" else "$curPath/")
                }
            } else {
                raw.filter { it.index > 0 }
            }

            source.asSequence()
                .filter { entry ->
                    if (quickTarget != FstQuickTarget.ALL &&
                        (entry.isDirectory || entry.extension !in quickTarget.extensions)
                    ) return@filter false
                    when (selectedFilter) {
                        FstFilterCategory.ALL -> true
                        FstFilterCategory.AUDIO -> !entry.isDirectory && entry.extension in setOf("adx", "dsp", "ast", "mus", "asf", "bnk", "sfx", "abk", "mpf", "wav")
                        FstFilterCategory.TEXTURES -> !entry.isDirectory && entry.extension in setOf("dds", "fsh", "tpl", "txd", "tex")
                        FstFilterCategory.ARCHIVES -> !entry.isDirectory && entry.extension in setOf("viv", "big", "arc", "szs", "bin", "dol", "rel")
                        FstFilterCategory.VIDEO -> !entry.isDirectory && entry.extension in setOf("thp", "vp6", "mv", "m2v")
                        FstFilterCategory.DIRS -> entry.isDirectory
                    }
                }
                .filter { entry ->
                    if (trimmed.isEmpty()) return@filter true
                    if (exactMatch) {
                        entry.name.equals(trimmed, ignoreCase = true) ||
                            entry.fullPath.trimEnd('/').equals(trimmed.trimEnd('/'), ignoreCase = true)
                    } else {
                        entry.name.lowercase().contains(trimmed) ||
                            entry.fullPath.lowercase().contains(trimmed)
                    }
                }
                .let { matches -> if (exactMatch) matches.toList() else matches.take(350).toList() }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF10141C), ObsidianBase, Color(0xFF0A0D12))
                )
            ),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "fst_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "EXPLORADOR FST",
                            style = MaterialTheme.typography.headlineSmall,
                            color = InkPrimary,
                        )
                        Text(
                            text = activeDisc?.let { "${it.gameId.ifBlank { it.format.label }} • ${it.fileName}" }
                                ?: "Sistema de archivos GameCube (fst.bin)",
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (activeDisc != null) {
                        Row {
                            if (fstResult != null) {
                                IconButton(
                                    onClick = {
                                        multiSelectMode = !multiSelectMode
                                        if (!multiSelectMode) selectedIds.clear()
                                    },
                                    modifier = Modifier.testTag("toggle_multiselect_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Checklist,
                                        contentDescription = "Selección múltiple",
                                        tint = if (multiSelectMode) AmberPrimary else InkSecondary,
                                    )
                                }
                            }
                            IconButton(
                                onClick = onReloadFst,
                                modifier = Modifier.testTag("reload_fst_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = stringResource(R.string.cd_refresh),
                                    tint = AmberPrimary,
                                )
                            }
                        }
                    }
                }
            }

            item(key = "fst_active_op") {
                AnimatedVisibility(visible = uiState.activeOperation != null) {
                    uiState.activeOperation?.let { op ->
                        ActiveOperationBanner(progress = op, onCancel = onCancelOperation)
                    }
                }
            }

            when {
                activeDisc == null -> {
                    item(key = "fst_empty_disc") {
                        StudioEmptyBanner(
                            icon = Icons.Rounded.FolderOpen,
                            title = "Sin imagen ISO cargada",
                            body = "Importa un archivo .ISO real de GameCube para navegar la jerarquía fst.bin, inspeccionar cabeceras binarias y extraer archivos.",
                            action = {
                                Button(
                                    onClick = onImportIso,
                                    colors = ButtonDefaults.buttonColors(containerColor = AmberPrimary, contentColor = InkOnAmber),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.height(48.dp),
                                ) {
                                    Icon(Icons.Rounded.Album, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.action_import_iso), style = MaterialTheme.typography.labelLarge)
                                }
                            },
                        )
                    }
                }

                activeDisc.format == DiscContainerFormat.RVZ || activeDisc.format == DiscContainerFormat.WIA -> {
                    item(key = "rvz_bridge_info") {
                        RvzBridgeStatusCard(disc = activeDisc, onImportIso = onImportIso)
                    }
                }

                uiState.isFstLoading -> {
                    item(key = "fst_loading") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = ObsidianSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, ObsidianStroke),
                        ) {
                            Row(
                                modifier = Modifier.padding(20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                CircularProgressIndicator(color = AmberPrimary, modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                                Text("Leyendo tabla fst.bin desde FileChannel...", style = MaterialTheme.typography.bodyMedium, color = InkPrimary)
                            }
                        }
                    }
                }

                uiState.fstError != null -> {
                    item(key = "fst_error") {
                        StudioEmptyBanner(
                            icon = Icons.Rounded.WarningAmber,
                            title = "No se pudo leer la tabla FST",
                            body = uiState.fstError,
                            action = {
                                Button(
                                    onClick = onImportIso,
                                    colors = ButtonDefaults.buttonColors(containerColor = AmberPrimary, contentColor = InkOnAmber),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.height(48.dp),
                                ) {
                                    Text("IMPORTAR OTRA ISO", style = MaterialTheme.typography.labelLarge)
                                }
                            },
                        )
                    }
                }

                fstResult != null -> {
                    item(key = "fst_summary") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            StudioMetricTile(label = "ARCHIVOS", value = fstResult.fileCount.toString(), modifier = Modifier.weight(1f))
                            StudioMetricTile(label = "CARPETAS", value = fstResult.directoryCount.toString(), modifier = Modifier.weight(1f))
                            StudioMetricTile(label = "FST BIN", value = FormatUtils.formatBytes(activeDisc.fstSize), modifier = Modifier.weight(1f))
                        }
                    }

                    // Multi-select batch action bar
                    if (multiSelectMode) {
                        item(key = "fst_batch_bar") {
                            val selectedFiles = fstResult.entries.filter { !it.isDirectory && it.index in selectedIds }
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = AmberContainer.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, AmberPrimary),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "${selectedFiles.size} seleccionados",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = InkPrimary,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        TextButton(
                                            onClick = {
                                                selectedIds.clear()
                                                filteredEntries.filter { !it.isDirectory }.forEach { selectedIds.add(it.index) }
                                            },
                                        ) {
                                            Text("TODOS", color = AmberSoft, style = MaterialTheme.typography.labelMedium)
                                        }
                                        Button(
                                            onClick = { onExportZip(selectedFiles) },
                                            enabled = selectedFiles.isNotEmpty() && !uiState.isBusy,
                                            colors = ButtonDefaults.buttonColors(containerColor = AmberPrimary, contentColor = InkOnAmber),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.height(48.dp),
                                        ) {
                                            Icon(Icons.Rounded.FolderZip, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("ZIP", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (fstResult.warnings.isNotEmpty()) {
                        item(key = "fst_warnings") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = WarningContainer,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, WarningBorder),
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "${fstResult.warnings.size} ADVERTENCIA(S) EN FST",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = WarningAmber,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    fstResult.warnings.take(3).forEach { warn ->
                                        Text("• $warn", style = MaterialTheme.typography.bodySmall, color = InkPrimary)
                                    }
                                }
                            }
                        }
                    }

                    item(key = "fst_search") {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = { Text("Buscar archivo o ruta (/audio, .adx, .viv...)", color = InkTertiary) },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = stringResource(R.string.cd_search), tint = InkSecondary) },
                            trailingIcon = {
                                if (query.isNotEmpty()) {
                                    IconButton(onClick = { query = "" }) {
                                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close), tint = InkSecondary)
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = ObsidianSurface,
                                unfocusedContainerColor = ObsidianSurface,
                                focusedBorderColor = AmberPrimary,
                                unfocusedBorderColor = ObsidianStroke,
                                focusedTextColor = InkPrimary,
                                unfocusedTextColor = InkPrimary,
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("fst_search_input"),
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            FilterChip(
                                selected = exactMatch,
                                onClick = {
                                    exactMatch = !exactMatch
                                    treeMode = false
                                },
                                label = { Text(if (exactMatch) "BÚSQUEDA EXACTA" else "Coincidencia parcial", style = MaterialTheme.typography.labelMedium) },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = ObsidianSurface,
                                    selectedContainerColor = AmberContainer,
                                    labelColor = InkSecondary,
                                    selectedLabelColor = AmberPrimary,
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = exactMatch,
                                    borderColor = ObsidianStroke,
                                    selectedBorderColor = AmberPrimary,
                                ),
                            )
                            if (exactMatch) {
                                Text("Nombre o ruta completa", color = InkTertiary, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    item(key = "fst_quick_targets") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "ACCESO RÁPIDO A ARCHIVOS PARA MODIFICAR",
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberSoft,
                                fontWeight = FontWeight.Bold,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                FstQuickTarget.entries.forEach { target ->
                                    FilterChip(
                                        selected = quickTarget == target,
                                        onClick = {
                                            quickTarget = target
                                            query = ""
                                            exactMatch = false
                                            treeMode = false
                                            if (target != FstQuickTarget.ALL) selectedFilter = FstFilterCategory.ALL
                                        },
                                        label = { Text(target.label, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = ObsidianSurface,
                                            selectedContainerColor = AmberContainer,
                                            labelColor = InkSecondary,
                                            selectedLabelColor = AmberPrimary,
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = quickTarget == target,
                                            borderColor = ObsidianStroke,
                                            selectedBorderColor = AmberPrimary,
                                        ),
                                        modifier = Modifier.height(44.dp),
                                    )
                                }
                            }
                            Text(
                                when (quickTarget) {
                                    FstQuickTarget.ALL -> "Muestra todos los archivos. Usa los accesos rápidos para reducir la lista por tipo."
                                    FstQuickTarget.CONTAINERS -> "Localiza contenedores .VIV y .BIG. Sus archivos internos requieren abrir el contenedor."
                                    FstQuickTarget.TEXTURES -> "Localiza posibles recursos gráficos; no todos son texturas editables."
                                    FstQuickTarget.AUDIO -> "Localiza bancos y archivos de audio."
                                    FstQuickTarget.DATA -> "Localiza datos y metadatos como XML, DAT y HDR."
                                    FstQuickTarget.CODE -> "Localiza ejecutables y módulos del juego."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = InkTertiary,
                            )
                        }
                    }

                    item(key = "fst_filters") {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FilterChip(
                                selected = treeMode,
                                onClick = { treeMode = !treeMode },
                                label = { Text(if (treeMode) "Árbol" else "Plano", style = MaterialTheme.typography.labelMedium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = ObsidianElevated,
                                    selectedContainerColor = AmberContainer,
                                    labelColor = InkSecondary,
                                    selectedLabelColor = AmberPrimary,
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = treeMode,
                                    borderColor = ObsidianStroke,
                                    selectedBorderColor = AmberPrimary,
                                ),
                                modifier = Modifier.height(48.dp),
                            )
                            FstFilterCategory.entries.forEach { cat ->
                                FilterChip(
                                    selected = selectedFilter == cat,
                                    onClick = { selectedFilter = cat },
                                    label = { Text(cat.label, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = ObsidianSurface,
                                        selectedContainerColor = AmberContainer,
                                        labelColor = InkSecondary,
                                        selectedLabelColor = AmberSoft,
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selectedFilter == cat,
                                        borderColor = ObsidianStroke,
                                        selectedBorderColor = AmberPrimary,
                                    ),
                                    modifier = Modifier.height(48.dp),
                                )
                            }
                        }
                    }

                    // Breadcrumb navigation bar when browsing folders hierarchically
                    if (treeMode && query.isBlank() && selectedFilter == FstFilterCategory.ALL && currentDirEntry != null) {
                        val cur = currentDirEntry!!
                        item(key = "fst_breadcrumb") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = ObsidianTile,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, ObsidianTileBorder),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (cur.index != 0) {
                                        IconButton(
                                            onClick = { currentDirIndex = cur.parentIndex.coerceAtLeast(0) },
                                            modifier = Modifier.testTag("fst_up_button"),
                                        ) {
                                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Subir carpeta", tint = AmberPrimary)
                                        }
                                    }
                                    Icon(Icons.Rounded.Folder, contentDescription = null, tint = AmberSoft, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = cur.fullPath,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = InkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (cur.index != 0) {
                                        TextButton(onClick = { currentDirIndex = 0 }) {
                                            Text("RAÍZ", style = MaterialTheme.typography.labelSmall, color = AmberPrimary)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "fst_list_header") {
                        StudioSectionHeader(
                            title = if (exactMatch && query.isNotBlank()) "RESULTADOS EXACTOS" else if (treeMode && query.isBlank() && selectedFilter == FstFilterCategory.ALL) "CONTENIDO DE CARPETA" else "ENTRADAS DEL DISCO",
                            trailingText = "${filteredEntries.size} elementos",
                        )
                    }

                    if (filteredEntries.isEmpty()) {
                        item(key = "fst_no_matches") {
                            StudioEmptyBanner(
                                icon = Icons.Rounded.Search,
                                title = "Sin elementos",
                                body = if (exactMatch && query.isNotBlank()) "No existe una entrada cuyo nombre o ruta completa coincida exactamente. Comprueba la extensión y la ruta." else "Esta carpeta o filtro no contiene archivos coincidentes.",
                            )
                        }
                    } else {
                        items(filteredEntries, key = { it.index }) { entry ->
                            val isSelected = entry.index in selectedIds
                            FstEntryRow(
                                entry = entry,
                                isBusy = uiState.isBusy,
                                showCheckbox = multiSelectMode && !entry.isDirectory,
                                checked = isSelected,
                                onToggleCheck = {
                                    if (isSelected) selectedIds.remove(entry.index) else selectedIds.add(entry.index)
                                },
                                onClick = {
                                    if (entry.isDirectory) {
                                        currentDirIndex = entry.index
                                        treeMode = true
                                        query = ""
                                        selectedFilter = FstFilterCategory.ALL
                                    } else if (multiSelectMode) {
                                        if (isSelected) selectedIds.remove(entry.index) else selectedIds.add(entry.index)
                                    } else {
                                        inspectedEntry = entry
                                        onInspectEntry(entry)
                                    }
                                },
                                onExtract = { onExtractEntry(entry) },
                            )
                        }
                    }
                }
            }
            item(key = "fst_bottom_space") { Spacer(Modifier.height(8.dp)) }
        }
    }

    inspectedEntry?.let { entry ->
        ModalBottomSheet(
            onDismissRequest = {
                inspectedEntry = null
                onClearInspector()
            },
            sheetState = sheetState,
            containerColor = ObsidianElevated,
        ) {
            ResourceInspectorSheet(
                entry = entry,
                report = uiState.inspectedResource,
                comparison = uiState.comparisonResult,
                isBusy = uiState.isBusy,
                onExtract = { onExtractEntry(entry) },
                onCompareExternal = {
                    pendingCompareEntry = entry
                    scope.launch {
                        sheetState.hide()
                        inspectedEntry = null
                        onClearInspector()
                        compareLauncher.launch(arrayOf("*/*"))
                    }
                },
                onStageReplace = {
                    pendingReplacementEntry = entry
                    scope.launch {
                        sheetState.hide()
                        inspectedEntry = null
                        onClearInspector()
                        stageReplaceLauncher.launch(arrayOf("*/*"))
                    }
                },
            )
        }
    }
}

@Composable
private fun ResourceInspectorSheet(
    entry: FstEntry,
    report: ResourceInspectionReport?,
    comparison: BinaryComparisonResult?,
    isBusy: Boolean,
    onExtract: () -> Unit,
    onCompareExternal: () -> Unit,
    onStageReplace: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "INSPECTOR BINARIO",
            style = MaterialTheme.typography.titleLarge,
            color = AmberPrimary,
        )
        Text(
            text = entry.fullPath,
            style = MaterialTheme.typography.labelMedium,
            color = InkSecondary,
        )

        if (report == null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator(color = AmberPrimary, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Text("Analizando firma binaria real...", style = MaterialTheme.typography.bodyMedium, color = InkPrimary)
            }
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = ObsidianSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, ObsidianStroke),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(report.detectedFormat, style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                    Text(
                        text = "${report.category.label} • ${report.confidenceLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (report.extensionMatchesContent) EmeraldReady else WarningAmber,
                    )
                    HorizontalDivider(color = ObsidianTileBorder)
                    report.technicalDetails.forEach { (k, v) ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(k, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                            Text(v, style = MaterialTheme.typography.labelMedium, color = InkPrimary)
                        }
                    }
                }
            }

            if (report.bigArchiveEntries.isNotEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ObsidianStroke),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "DIRECTORIO INTERNO BIG/VIV (${report.bigArchiveEntries.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = AmberSoft,
                            fontWeight = FontWeight.Bold,
                        )
                        report.bigArchiveEntries.take(15).forEach { sub ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(sub.name, style = MaterialTheme.typography.labelSmall, color = InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Text(FormatUtils.formatBytes(sub.sizeBytes), style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                            }
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = ObsidianTile,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, ObsidianTileBorder),
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("VOLCADO HEX (PRIMEROS 128 BYTES)", style = MaterialTheme.typography.labelSmall, color = AmberPrimary)
                    Text(
                        text = report.hexDump,
                        style = MaterialTheme.typography.labelSmall,
                        color = InkPrimary,
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                    )
                }
            }
        }

        comparison?.let { cmp ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = ObsidianSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, if (cmp.fitsInOriginalSlot) EmeraldReady else WarningAmber),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (cmp.isIdentical) "COMPARACIÓN: IDÉNTICOS (100%)" else "COMPARACIÓN: ${"%.1f".format(cmp.similarityPercent)}% SIMILAR",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (cmp.isIdentical) EmeraldReady else AmberSoft,
                        fontWeight = FontWeight.Bold,
                    )
                    Text("Original: ${FormatUtils.formatBytes(cmp.originalSizeBytes)} • CRC32 ${cmp.originalCrc32}", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                    Text("Externo: ${FormatUtils.formatBytes(cmp.replacementSizeBytes)} • CRC32 ${cmp.replacementCrc32}", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                    cmp.firstDiffOffset?.let { off ->
                        Text("Primera diferencia: ${FormatUtils.formatHexOffset(off)}", style = MaterialTheme.typography.labelSmall, color = WarningAmber)
                    }
                    Text(
                        text = buildString {
                            append(if (cmp.fitsInOriginalSlot) "Cabe en el slot original. " else "EXCEDE el tamaño original (requiere rebuild). ")
                            append(if (cmp.alignedTo32Bytes) "Alineado a 32 B." else "No alineado a 32 B.")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (cmp.fitsInOriginalSlot && cmp.alignedTo32Bytes) EmeraldReady else WarningAmber,
                    )
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onExtract,
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = AmberPrimary, contentColor = InkOnAmber),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("EXTRAER", style = MaterialTheme.typography.labelMedium)
            }
            OutlinedButton(
                onClick = onCompareExternal,
                enabled = !isBusy,
                border = BorderStroke(1.2.dp, AmberPrimary),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = AmberPrimary),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Icon(Icons.Rounded.CompareArrows, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("COMPARAR", style = MaterialTheme.typography.labelMedium)
            }
        }
        OutlinedButton(
            onClick = onStageReplace,
            enabled = !isBusy,
            border = BorderStroke(1.2.dp, WarningAmber),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = WarningAmber),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
            Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("PREPARAR SUSTITUCIÓN SEGURA (ORIGINAL INTACTO)", style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun RvzBridgeStatusCard(
    disc: DiscImageRecord,
    onImportIso: () -> Unit,
) {
    val bridge = remember { PendingNativeRvzBridge() }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = ObsidianSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, WarningBorder),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.Terminal, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("CONTENEDOR ${disc.format.label} DETECTADO", style = MaterialTheme.typography.titleSmall, color = WarningAmber)
                    Text(bridge.bridgeName, style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                }
            }
            Text(disc.validationNote, style = MaterialTheme.typography.bodySmall, color = InkPrimary)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StudioMetricTile(label = "COMPRESIÓN", value = disc.rvzCompressionLabel ?: "—", modifier = Modifier.weight(1f))
                StudioMetricTile(
                    label = "SHA-1 CAB. #1",
                    value = if (disc.rvzHeaderHashValid == true) "VÁLIDO" else "INVÁLIDO",
                    valueColor = if (disc.rvzHeaderHashValid == true) EmeraldReady else WarningAmber,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StudioMetricTile(label = "ISO ORIGINAL", value = disc.rvzOriginalSizeBytes?.let { FormatUtils.formatBytes(it) } ?: "—", modifier = Modifier.weight(1f))
                StudioMetricTile(label = "BLOQUE", value = disc.rvzChunkSizeBytes?.let { FormatUtils.formatBytes(it) } ?: "—", modifier = Modifier.weight(1f))
            }
            Button(
                onClick = onImportIso,
                colors = ButtonDefaults.buttonColors(containerColor = AmberPrimary, contentColor = InkOnAmber),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Icon(Icons.Rounded.Album, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("IMPORTAR VERSIÓN .ISO PARA LEER FST", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun FstEntryRow(
    entry: FstEntry,
    isBusy: Boolean,
    onExtract: () -> Unit,
    modifier: Modifier = Modifier,
    showCheckbox: Boolean = false,
    checked: Boolean = false,
    onToggleCheck: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val icon = when {
        entry.isDirectory -> Icons.Rounded.Folder
        entry.extension in setOf("adx", "dsp", "ast", "mus", "asf", "bnk", "sfx", "abk", "mpf", "wav") -> Icons.Rounded.GraphicEq
        entry.extension in setOf("dds", "fsh", "tpl", "txd", "tex") -> Icons.Rounded.Image
        entry.extension in setOf("thp", "vp6", "mv", "m2v") -> Icons.Rounded.Movie
        else -> Icons.AutoMirrored.Rounded.InsertDriveFile
    }
    val iconTint = when {
        entry.isDirectory -> AmberSoft
        entry.extension in setOf("adx", "dsp", "ast", "mus", "asf") -> CyanInfo
        entry.extension in setOf("dds", "fsh", "tpl") -> EmeraldReady
        else -> InkSecondary
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        color = if (checked) AmberContainer.copy(alpha = 0.45f) else if (entry.isDirectory) ObsidianTile else ObsidianSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (checked) AmberPrimary else ObsidianTileBorder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = if (showCheckbox) 4.dp else 12.dp, end = if (entry.isDirectory) 12.dp else 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (showCheckbox) {
                Checkbox(
                    checked = checked,
                    onCheckedChange = { onToggleCheck?.invoke() },
                    colors = CheckboxDefaults.colors(checkedColor = AmberPrimary, checkmarkColor = InkOnAmber),
                )
            }
            Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = if (entry.isDirectory) {
                    "Carpeta • ${entry.fullPath}"
                } else {
                    "${entry.fullPath} • ${FormatUtils.formatHexOffset(entry.discOffset)} • ${FormatUtils.formatBytes(entry.sizeBytes)}"
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!entry.isDirectory) {
                IconButton(
                    onClick = onExtract,
                    enabled = !isBusy,
                    modifier = Modifier.testTag("extract_fst_${entry.index}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = stringResource(R.string.cd_extract),
                        tint = if (!isBusy) AmberPrimary else InkTertiary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
