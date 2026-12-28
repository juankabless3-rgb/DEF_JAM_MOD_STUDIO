package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.core.model.DiscContainerFormat
import com.example.core.model.DiscImageRecord
import com.example.core.model.DiscVerificationState
import com.example.editors.contract.EditorModuleId
import com.example.editors.contract.EditorRegistry
import com.example.editors.contract.ModEditorModule
import com.example.ui.components.ActiveOperationBanner
import com.example.ui.components.DiscArtworkBadge
import com.example.ui.components.DiscStatusPill
import com.example.ui.components.ModuleIconContainer
import com.example.ui.components.StudioBrandEmblem
import com.example.ui.components.StudioConfirmDialog
import com.example.ui.components.StudioMetricTile
import com.example.ui.components.StudioReadinessChip
import com.example.ui.components.StudioSectionHeader
import com.example.ui.components.StudioStorageBar
import com.example.ui.components.verificationColor
import com.example.ui.components.verificationStatusLabel
import com.example.ui.state.StudioUiState
import com.example.ui.theme.AmberBorder
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.AmberSoft
import com.example.ui.theme.CrimsonBorder
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonError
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
import java.text.NumberFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: StudioUiState,
    onImportIso: () -> Unit,
    onImportRvz: () -> Unit,
    onAnalyzeRom: () -> Unit,
    onCancelOperation: () -> Unit,
    onSelectDisc: (Long) -> Unit,
    onRemoveDisc: (DiscImageRecord) -> Unit,
    onOpenEditor: (EditorModuleId) -> Unit,
    onOpenFst: () -> Unit,
    onScanResources: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeDisc = uiState.activeDisc
    val modules = remember { EditorRegistry.modules }
    var showLibrarySheet by remember { mutableStateOf(false) }
    var pendingDeleteDisc by remember { mutableStateOf<DiscImageRecord?>(null) }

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
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 1. Official Stitch Header Card
            item(key = "header") {
                StudioHeaderBar(
                    activeDisc = activeDisc,
                    isBusy = uiState.isBusy,
                )
            }

            // Active Streaming Progress Banner (real I/O progress)
            item(key = "active_op") {
                AnimatedVisibility(visible = uiState.activeOperation != null) {
                    uiState.activeOperation?.let { op ->
                        ActiveOperationBanner(
                            progress = op,
                            onCancel = onCancelOperation,
                        )
                    }
                }
            }

            // 2. GAME LIBRARY Section
            item(key = "library") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val countLabel = when (uiState.discs.size) {
                        0 -> "0 ROMs CARGADAS"
                        1 -> "1 ROM CARGADA"
                        else -> "${uiState.discs.size} ROMs CARGADAS"
                    }
                    StudioSectionHeader(
                        title = stringResource(R.string.section_game_library),
                        trailingText = countLabel,
                    )

                    if (activeDisc == null) {
                        EmptyDiscLibraryCard()
                    } else {
                        ActiveDiscHeroCard(
                            disc = activeDisc,
                            discCount = uiState.discs.size,
                            onOpenLibrary = { showLibrarySheet = true },
                            onInspectFst = onOpenFst,
                        )
                    }
                }
            }

            // 3. Dual Import CTAs (IMPORT ISO / IMPORT RVZ)
            item(key = "import_actions") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Button(
                        onClick = onImportIso,
                        enabled = !uiState.isBusy,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AmberPrimary,
                            contentColor = InkOnAmber,
                            disabledContainerColor = AmberPrimary.copy(alpha = 0.4f),
                            disabledContentColor = InkOnAmber.copy(alpha = 0.7f),
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("import_iso_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Album,
                            contentDescription = stringResource(R.string.cd_import_iso),
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_import_iso),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }

                    OutlinedButton(
                        onClick = onImportRvz,
                        enabled = !uiState.isBusy,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            width = 1.4.dp,
                            color = if (!uiState.isBusy) AmberPrimary else ObsidianStroke,
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = ObsidianSurface,
                            contentColor = AmberPrimary,
                            disabledContentColor = InkTertiary,
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("import_rvz_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = stringResource(R.string.cd_import_rvz),
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_import_rvz),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            // 4. GAME INFORMATION Card
            item(key = "game_info") {
                GameInformationCard(
                    disc = activeDisc,
                    dolHeader = uiState.dolHeader,
                    isBusy = uiState.isBusy,
                    onAnalyzeRom = onAnalyzeRom,
                )
            }

            // Automatic resource catalog
            item(key = "resource_scan") {
                ResourceScanCard(
                    report = uiState.resourceScanReport,
                    isScanning = uiState.isResourceScanning,
                    enabled = uiState.fstResult != null && !uiState.isBusy,
                    onScan = onScanResources,
                )
            }

            // 5. ESPACIO DISPONIBLE Storage Card (real StatFs)
            item(key = "storage") {
                StorageCard(
                    freeBytes = uiState.storageStats.freeBytes,
                    totalBytes = uiState.storageStats.totalBytes,
                    usedFraction = uiState.storageStats.usedFraction,
                )
            }

            // 6. MÓDULOS DE MODDING (2×2 grid + 5th full-width Arena & FST card)
            item(key = "modules") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    StudioSectionHeader(
                        title = stringResource(R.string.section_mod_modules),
                        trailingText = "5 EDITORES",
                    )

                    val gridModules = modules.take(4)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ModuleGridTile(
                            module = gridModules[0],
                            onClick = { onOpenEditor(gridModules[0].id) },
                            modifier = Modifier.weight(1f),
                        )
                        ModuleGridTile(
                            module = gridModules[1],
                            onClick = { onOpenEditor(gridModules[1].id) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ModuleGridTile(
                            module = gridModules[2],
                            onClick = { onOpenEditor(gridModules[2].id) },
                            modifier = Modifier.weight(1f),
                        )
                        ModuleGridTile(
                            module = gridModules[3],
                            onClick = { onOpenEditor(gridModules[3].id) },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (modules.size >= 5) {
                        ModuleWideTile(
                            module = modules[4],
                            fstCount = uiState.fstResult?.fileCount,
                            onClick = { onOpenEditor(modules[4].id) },
                        )
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    if (showLibrarySheet) {
        ModalBottomSheet(
            onDismissRequest = { showLibrarySheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = ObsidianElevated,
        ) {
            LibrarySelectorSheetContent(
                discs = uiState.discs,
                activeDiscId = activeDisc?.id,
                onSelect = { id ->
                    onSelectDisc(id)
                    showLibrarySheet = false
                },
                onDelete = { disc ->
                    pendingDeleteDisc = disc
                },
                onImportIso = {
                    showLibrarySheet = false
                    onImportIso()
                },
                onImportRvz = {
                    showLibrarySheet = false
                    onImportRvz()
                },
            )
        }
    }

    pendingDeleteDisc?.let { disc ->
        StudioConfirmDialog(
            title = "Quitar de la biblioteca",
            message = "Se quitará \"${disc.title}\" de la lista local. Tu archivo original (${disc.fileName}) permanecerá intacto en el almacenamiento.",
            confirmLabel = "QUITAR",
            onConfirm = {
                onRemoveDisc(disc)
                pendingDeleteDisc = null
                if (uiState.discs.size <= 1) {
                    showLibrarySheet = false
                }
            },
            onDismiss = { pendingDeleteDisc = null },
        )
    }
}

@Composable
private fun ResourceScanCard(
    report: com.example.core.mod.AutomaticResourceScanner.Report?,
    isScanning: Boolean,
    enabled: Boolean,
    onScan: () -> Unit,
) {
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = ObsidianTile, border = BorderStroke(1.dp, ObsidianTileBorder)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            StudioSectionHeader(title = "ESCÁNER AUTOMÁTICO DE RECURSOS", trailingText = report?.candidates?.size?.let { "${it} CANDIDATOS" } ?: "SIN ANALIZAR")
            Text("Detecta archivos ejecutables, contenedores BIG/VIV, gráficos, audio y datos dentro de la tabla FST.", color = InkSecondary, style = MaterialTheme.typography.bodySmall)
            Button(onClick = onScan, enabled = enabled && !isScanning, modifier = Modifier.fillMaxWidth()) {
                Text(if (isScanning) "ANALIZANDO..." else if (report == null) "ESCANEAR JUEGO" else "VOLVER A ESCANEAR")
            }
            if (report != null) {
                Text("${report.totalFiles} archivos examinados", color = InkPrimary, style = MaterialTheme.typography.titleSmall)
                report.countsByCategory.filterValues { it > 0 }.forEach { (category, count) ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(category.label, color = InkSecondary, style = MaterialTheme.typography.bodySmall)
                        Text(count.toString(), color = AmberPrimary, style = MaterialTheme.typography.labelLarge)
                    }
                }
                report.candidates.take(12).forEach { candidate ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(candidate.name, color = InkPrimary, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${candidate.category.label} • ${candidate.format} • ${candidate.readiness.label}", color = InkTertiary, style = MaterialTheme.typography.labelSmall)
                        Text(candidate.reason, color = InkSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                    HorizontalDivider(color = ObsidianStroke)
                }
                if (report.candidates.size > 12) Text("Se muestran 12 de ${report.candidates.size} candidatos. El informe conserva el catálogo completo.", color = InkTertiary, style = MaterialTheme.typography.labelSmall)
                report.warnings.forEach { Text("• $it", color = WarningAmber, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

@Composable
private fun StudioHeaderBar(
    activeDisc: DiscImageRecord?,
    isBusy: Boolean,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = ObsidianSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ObsidianStroke),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StudioBrandEmblem(size = 46.dp)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.studio_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.studio_subtitle),
                    style = MaterialTheme.typography.labelSmall,
                    color = AmberPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            DiscStatusPill(
                state = activeDisc?.verificationState,
                isBusy = isBusy,
            )
        }
    }
}

@Composable
private fun EmptyDiscLibraryCard() {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("empty_library_card"),
        color = ObsidianSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ObsidianStroke),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            DiscArtworkBadge(
                format = DiscContainerFormat.ISO,
                verificationState = DiscVerificationState.UNVERIFIED,
                size = 72.dp,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.empty_library_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = InkPrimary,
                )
                Text(
                    text = stringResource(R.string.empty_library_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary,
                )
            }
        }
    }
}

@Composable
private fun ActiveDiscHeroCard(
    disc: DiscImageRecord,
    discCount: Int,
    onOpenLibrary: () -> Unit,
    onInspectFst: () -> Unit,
) {
    val borderColor = when (disc.verificationState) {
        DiscVerificationState.INVALID_MAGIC,
        DiscVerificationState.ERROR -> CrimsonError.copy(alpha = 0.75f)
        else -> AmberPrimary
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onOpenLibrary() }
            .testTag("active_disc_card"),
        color = ObsidianSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.4.dp, borderColor),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                DiscArtworkBadge(
                    format = disc.format,
                    verificationState = disc.verificationState,
                    size = 78.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val regionShort = disc.regionLabel.substringBefore(" (")
                        val idLine = buildString {
                            append(disc.gameId.ifBlank { "SIN ID" })
                            if (regionShort.isNotBlank() && regionShort != "N/D") {
                                append(" • ")
                                append(regionShort)
                            }
                        }
                        Text(
                            text = idLine,
                            style = MaterialTheme.typography.labelMedium,
                            color = AmberPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            color = ObsidianElevated,
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, ObsidianStroke),
                        ) {
                            Text(
                                text = disc.format.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = InkPrimary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }

                    Text(
                        text = disc.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    val detailLine = when {
                        disc.fstFileCount != null && disc.fstFileCount > 0 ->
                            "${disc.consoleLabel} • ${formatCount(disc.fstFileCount)} archivos FST"
                        disc.format == DiscContainerFormat.RVZ || disc.format == DiscContainerFormat.WIA ->
                            "${disc.consoleLabel} • ${disc.rvzCompressionLabel ?: "Comprimido"}"
                        else ->
                            "${disc.consoleLabel} • ${disc.fileName}"
                    }
                    Text(
                        text = detailLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (discCount > 1 || disc.fstFileCount != null) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = ObsidianTileBorder)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SwapHoriz,
                            contentDescription = null,
                            tint = InkSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (discCount > 1) "Gestionar biblioteca ($discCount)" else "Ver detalles de biblioteca",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary,
                        )
                    }
                    if (disc.fstFileCount != null && disc.fstFileCount > 0) {
                        Text(
                            text = "EXPLORAR FST →",
                            style = MaterialTheme.typography.labelMedium,
                            color = AmberPrimary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onInspectFst() }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GameInformationCard(
    disc: DiscImageRecord?,
    dolHeader: com.example.core.disc.DolHeaderInfo?,
    isBusy: Boolean,
    onAnalyzeRom: () -> Unit,
) {
    val statusColor = verificationColor(disc?.verificationState)
    val statusText = verificationStatusLabel(disc?.verificationState)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("game_info_card"),
        color = ObsidianSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ObsidianStroke),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Memory,
                        contentDescription = null,
                        tint = AmberPrimary,
                        modifier = Modifier.size(19.dp),
                    )
                    Text(
                        text = stringResource(R.string.section_game_info),
                        style = MaterialTheme.typography.titleSmall,
                        color = InkPrimary,
                    )
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium,
                    color = statusColor,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                )
            }

            // 2×2 Metric Tiles
            val sizeValue = disc?.let { FormatUtils.formatBytes(it.fileSizeBytes) } ?: "—"
            val filesValue = when {
                disc == null -> "—"
                disc.fstFileCount != null -> "${formatCount(disc.fstFileCount)} FST"
                disc.format == DiscContainerFormat.RVZ || disc.format == DiscContainerFormat.WIA -> "Nativo pend."
                else -> "Sin leer"
            }
            val regionValue = disc?.regionLabel?.ifBlank { "—" } ?: "—"
            val buildValue = when {
                disc == null -> "—"
                disc.format == DiscContainerFormat.RVZ || disc.format == DiscContainerFormat.WIA ->
                    listOfNotNull(disc.rvzCompressionLabel, disc.rvzVersionLabel)
                        .joinToString(" ")
                        .ifBlank { "RVZ" }
                disc.dolOffset > 0L -> "Rev %02d DOL".format(disc.revision)
                else -> "Rev %02d".format(disc.revision)
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StudioMetricTile(
                        label = stringResource(R.string.label_size),
                        value = sizeValue,
                        modifier = Modifier.weight(1f),
                    )
                    StudioMetricTile(
                        label = stringResource(R.string.label_files),
                        value = filesValue,
                        valueColor = if (disc?.format == DiscContainerFormat.RVZ || disc?.format == DiscContainerFormat.WIA) {
                            WarningAmber
                        } else {
                            InkPrimary
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StudioMetricTile(
                        label = stringResource(R.string.label_region),
                        value = regionValue,
                        modifier = Modifier.weight(1f),
                    )
                    StudioMetricTile(
                        label = stringResource(R.string.label_build),
                        value = buildValue,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (dolHeader != null) {
                Text(
                    text = "DOL Entry: ${FormatUtils.formatHexOffset(dolHeader.entryPoint)} • TEXT: ${dolHeader.textSectionCount} / DATA: ${dolHeader.dataSectionCount} • BSS: ${FormatUtils.formatBytes(dolHeader.bssSizeBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = AmberSoft,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Honest real diagnostic note when non-verified or RVZ/invalid
            if (disc != null && disc.validationNote.isNotBlank()) {
                val (bg, stroke, tint, icon) = when (disc.verificationState) {
                    DiscVerificationState.INVALID_MAGIC,
                    DiscVerificationState.ERROR -> Quad(CrimsonContainer, CrimsonBorder, CrimsonError, Icons.Rounded.WarningAmber)
                    DiscVerificationState.RVZ_PARTIAL -> Quad(WarningContainer, WarningBorder, WarningAmber, Icons.Rounded.Info)
                    else -> Quad(ObsidianTile, ObsidianTileBorder, InkSecondary, Icons.Rounded.Info)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(bg)
                        .border(1.dp, stroke, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .size(16.dp),
                    )
                    Text(
                        text = disc.validationNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (tint == InkSecondary) InkSecondary else InkPrimary,
                    )
                }
            }

            HorizontalDivider(color = ObsidianTileBorder)

            // Footer: SHA-1 + ANALIZAR ROM →
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "SHA-1: ${FormatUtils.formatTruncatedHash(disc?.sha1Hex)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!disc?.crc32Hex.isNullOrBlank()) {
                        Text(
                            text = "CRC32: ${disc?.crc32Hex}",
                            style = MaterialTheme.typography.labelSmall,
                            color = verificationColor(disc?.verificationState),
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = disc != null && !isBusy) { onAnalyzeRom() }
                        .padding(horizontal = 10.dp, vertical = 12.dp)
                        .testTag("analyze_rom_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.action_analyze_rom),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (disc != null && !isBusy) AmberPrimary else InkTertiary,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = if (disc != null && !isBusy) AmberPrimary else InkTertiary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun StorageCard(
    freeBytes: Long,
    totalBytes: Long,
    usedFraction: Float,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("storage_card"),
        color = ObsidianSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ObsidianStroke),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SdStorage,
                        contentDescription = null,
                        tint = InkSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.section_storage),
                        style = MaterialTheme.typography.titleSmall,
                        color = InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val freeText = if (totalBytes > 0L) {
                    "${FormatUtils.formatBytes(freeBytes)} libres / ${FormatUtils.formatBytes(totalBytes)}"
                } else {
                    "No disponible"
                }
                Text(
                    text = freeText,
                    style = MaterialTheme.typography.labelMedium,
                    color = AmberSoft,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            StudioStorageBar(usedFraction = usedFraction)
        }
    }
}

@Composable
private fun ModuleGridTile(
    module: ModEditorModule,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .testTag("module_card_${module.id.routeKey}"),
        color = ObsidianSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ObsidianStroke),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ModuleIconContainer(icon = module.icon, size = 44.dp)
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = InkSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = module.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = module.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            StudioReadinessChip(readiness = module.readiness)
        }
    }
}

@Composable
private fun ModuleWideTile(
    module: ModEditorModule,
    fstCount: Int?,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .testTag("module_card_${module.id.routeKey}"),
        color = ObsidianSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ObsidianStroke),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ModuleIconContainer(icon = module.icon, size = 46.dp)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = module.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    StudioReadinessChip(readiness = module.readiness)
                }
                val detail = if (fstCount != null && fstCount > 0) {
                    "${module.subtitle} • ${formatCount(fstCount)} entradas en FST"
                } else {
                    module.subtitle
                }
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = InkSecondary,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun LibrarySelectorSheetContent(
    discs: List<DiscImageRecord>,
    activeDiscId: Long?,
    onSelect: (Long) -> Unit,
    onDelete: (DiscImageRecord) -> Unit,
    onImportIso: () -> Unit,
    onImportRvz: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "BIBLIOTECA LOCAL (${discs.size})",
            style = MaterialTheme.typography.titleLarge,
            color = InkPrimary,
        )
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            items(discs, key = { it.id }) { disc ->
                val isSelected = disc.id == activeDiscId
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelect(disc.id) },
                    color = if (isSelected) AmberContainer.copy(alpha = 0.5f) else ObsidianSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        width = if (isSelected) 1.3.dp else 1.dp,
                        color = if (isSelected) AmberPrimary else ObsidianStroke,
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = disc.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = InkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${disc.gameId.ifBlank { disc.format.label }} • ${FormatUtils.formatBytes(disc.fileSizeBytes)} • ${disc.verificationState.badgeLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) AmberSoft else InkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { onDelete(disc) }) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(R.string.cd_delete),
                                tint = InkSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(
                onClick = onImportIso,
                colors = ButtonDefaults.buttonColors(containerColor = AmberPrimary, contentColor = InkOnAmber),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Text(text = "+ ISO", style = MaterialTheme.typography.labelLarge)
            }
            OutlinedButton(
                onClick = onImportRvz,
                border = BorderStroke(1.2.dp, AmberPrimary),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = AmberPrimary),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Text(text = "+ RVZ", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

private fun formatCount(value: Int): String = NumberFormat.getIntegerInstance(Locale.US).format(value)
