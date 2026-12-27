package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.DiscContainerFormat
import com.example.core.model.FstEntry
import com.example.editors.contract.EditorModuleId
import com.example.editors.contract.ModEditorModule
import com.example.ui.components.ActiveOperationBanner
import com.example.ui.components.ModuleIconContainer
import com.example.ui.components.StudioEmptyBanner
import com.example.ui.components.StudioReadinessChip
import com.example.ui.components.StudioSectionHeader
import com.example.ui.state.StudioUiState
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.InkOnAmber
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.ObsidianStroke
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianTileBorder
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningBorder
import com.example.ui.theme.WarningContainer

@Composable
fun EditorDetailScreen(
    module: ModEditorModule,
    uiState: StudioUiState,
    onBack: () -> Unit,
    onImportIso: () -> Unit,
    onOpenFullFst: () -> Unit,
    onCreateSnapshot: () -> Unit,
    onExtractEntry: (FstEntry) -> Unit,
    onCancelOperation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeDisc = uiState.activeDisc
    val matchedAll = remember(uiState.fstResult, module.id) {
        module.matchEntries(uiState.fstResult?.entries.orEmpty())
    }
    var search by remember { mutableStateOf("") }
    val filtered by remember(matchedAll, search) {
        derivedStateOf {
            val q = search.trim().lowercase()
            matchedAll
                .filter { q.isEmpty() || it.name.lowercase().contains(q) || it.fullPath.lowercase().contains(q) }
                .take(250)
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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Top Bar with Back Arrow
            item(key = "editor_topbar") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("editor_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = InkPrimary,
                        )
                    }
                    ModuleIconContainer(icon = module.icon, size = 42.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = module.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = module.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberPrimary,
                        )
                    }
                    StudioReadinessChip(readiness = module.readiness)
                }
            }

            item(key = "editor_active_op") {
                AnimatedVisibility(visible = uiState.activeOperation != null) {
                    uiState.activeOperation?.let { op ->
                        ActiveOperationBanner(progress = op, onCancel = onCancelOperation)
                    }
                }
            }

            // Module Overview & Capabilities Matrix
            item(key = "editor_capabilities") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, ObsidianStroke),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = module.overview,
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkSecondary,
                        )
                        HorizontalDivider(color = ObsidianTileBorder)
                        Text(
                            text = "ESTADO DE CAPACIDADES",
                            style = MaterialTheme.typography.labelMedium,
                            color = AmberPrimary,
                            fontWeight = FontWeight.Bold,
                        )
                        module.capabilities.forEach { cap ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = if (cap.isImplemented) Icons.Rounded.CheckCircle else Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = if (cap.isImplemented) EmeraldReady else WarningAmber,
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(18.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (cap.isImplemented) cap.title else "${cap.title} (Pendiente)",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = InkPrimary,
                                    )
                                    Text(
                                        text = cap.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = InkSecondary,
                                    )
                                }
                            }
                        }

                        // Honest Technical Pending Note
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(WarningContainer, RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = WarningAmber,
                                modifier = Modifier
                                    .padding(top = 1.dp)
                                    .size(16.dp),
                            )
                            Text(
                                text = module.pendingTechnicalNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = InkPrimary,
                            )
                        }
                    }
                }
            }

            // Quick Actions
            item(key = "editor_quick_actions") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (module.id == EditorModuleId.ARENA) {
                        Button(
                            onClick = onOpenFullFst,
                            colors = ButtonDefaults.buttonColors(containerColor = AmberPrimary, contentColor = InkOnAmber),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("EXPLORAR FST", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    OutlinedButton(
                        onClick = onCreateSnapshot,
                        enabled = activeDisc != null && !uiState.isBusy,
                        border = BorderStroke(1.2.dp, if (activeDisc != null && !uiState.isBusy) AmberPrimary else ObsidianStroke),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AmberPrimary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("RESPALDO .DJBAK", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            // Filtered FST Target Extensions Info + Real Disc Entries
            item(key = "editor_fst_header") {
                StudioSectionHeader(
                    title = "ARCHIVOS CANDIDATOS EN FST",
                    trailingText = if (uiState.fstResult != null) "${matchedAll.size} detectados" else "Sin FST",
                )
            }

            when {
                activeDisc == null -> {
                    item(key = "editor_no_disc") {
                        StudioEmptyBanner(
                            icon = Icons.Rounded.Album,
                            title = "Sin ROM cargada",
                            body = "Importa una ISO de GameCube para que este módulo escanee sus archivos reales por extensión (${module.targetExtensions.take(5).joinToString(", ")}).",
                            action = {
                                Button(
                                    onClick = onImportIso,
                                    colors = ButtonDefaults.buttonColors(containerColor = AmberPrimary, contentColor = InkOnAmber),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.height(48.dp),
                                ) {
                                    Text(stringResource(R.string.action_import_iso), style = MaterialTheme.typography.labelLarge)
                                }
                            },
                        )
                    }
                }

                activeDisc.format == DiscContainerFormat.RVZ || activeDisc.format == DiscContainerFormat.WIA -> {
                    item(key = "editor_rvz_pending") {
                        StudioEmptyBanner(
                            icon = Icons.Rounded.Schedule,
                            title = "Lectura FST pendiente para RVZ",
                            body = "Para escanear y extraer archivos reales dentro de ${activeDisc.fileName}, vincula el puente nativo Dolphin (DiscIO/Zstd) o importa el archivo .ISO.",
                            action = {
                                Button(
                                    onClick = onImportIso,
                                    colors = ButtonDefaults.buttonColors(containerColor = AmberPrimary, contentColor = InkOnAmber),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.height(48.dp),
                                ) {
                                    Text(stringResource(R.string.action_import_iso), style = MaterialTheme.typography.labelLarge)
                                }
                            },
                        )
                    }
                }

                uiState.fstResult == null -> {
                    item(key = "editor_fst_unavailable") {
                        StudioEmptyBanner(
                            icon = Icons.Rounded.Info,
                            title = "FST no disponible",
                            body = uiState.fstError ?: activeDisc.validationNote,
                        )
                    }
                }

                matchedAll.isEmpty() -> {
                    item(key = "editor_no_candidates") {
                        StudioEmptyBanner(
                            icon = Icons.Rounded.Search,
                            title = "Sin archivos candidatos",
                            body = "No se encontraron archivos con las extensiones (${module.targetExtensions.joinToString(", ")}) o rutas objetivo en esta imagen.",
                        )
                    }
                }

                else -> {
                    item(key = "editor_search") {
                        OutlinedTextField(
                            value = search,
                            onValueChange = { search = it },
                            placeholder = { Text("Filtrar candidatos de ${module.title.lowercase()}...", color = InkTertiary) },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = InkSecondary) },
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
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    items(filtered, key = { it.index }) { entry ->
                        FstEntryRow(
                            entry = entry,
                            isBusy = uiState.isBusy,
                            onExtract = { onExtractEntry(entry) },
                        )
                    }
                }
            }

            item(key = "editor_bottom_space") {
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}
