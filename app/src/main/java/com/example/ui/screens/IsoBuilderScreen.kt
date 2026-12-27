package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.disc.FormatUtils
import com.example.core.mod.ModPackageEngine
import com.example.core.model.BuildHistoryRecord
import com.example.core.model.DiscContainerFormat
import com.example.core.model.StagedModStatus
import com.example.ui.components.ActiveOperationBanner
import com.example.ui.components.StudioSectionHeader
import com.example.ui.components.StudioStorageBar
import com.example.ui.state.StudioUiState
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.AmberSoft
import com.example.ui.theme.CrimsonBorder
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldBorder
import com.example.ui.theme.EmeraldContainer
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
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningBorder
import com.example.ui.theme.WarningContainer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun IsoBuilderScreen(
    uiState: StudioUiState,
    onBack: () -> Unit,
    onImportIso: () -> Unit,
    onStartBuild: (Set<Long>, String) -> Unit,
    onCancelOperation: () -> Unit,
    onDeleteHistory: (BuildHistoryRecord) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeDisc = uiState.activeDisc
    val isIsoReady = activeDisc != null && activeDisc.format == DiscContainerFormat.ISO
    var selectedModIds by remember { mutableStateOf<Set<Long>>(emptySet()) }

    LaunchedEffect(uiState.stagedMods) {
        val activeIds = uiState.stagedMods
            .filter { it.status == StagedModStatus.STAGED_ACTIVE || it.status == StagedModStatus.NEEDS_REBUILD }
            .map { it.id }
            .toSet()
        if (selectedModIds.isEmpty() && activeIds.isNotEmpty()) {
            selectedModIds = activeIds
        }
    }

    val selectedMods = remember(uiState.stagedMods, selectedModIds) {
        uiState.stagedMods.filter { it.id in selectedModIds }
    }
    val selectedConflicts = remember(selectedMods) {
        ModPackageEngine.detectConflicts(selectedMods)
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
            item(key = "iso_top") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("iso_builder_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver", tint = InkPrimary)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("ISO BUILDER", style = MaterialTheme.typography.headlineSmall, color = InkPrimary)
                        Text("Reconstrucción GameCube FST • alineación 32 B • SHA-256", style = MaterialTheme.typography.bodySmall, color = AmberSoft)
                    }
                }
            }

            item(key = "iso_active_op") {
                AnimatedVisibility(visible = uiState.activeOperation != null) {
                    uiState.activeOperation?.let { ActiveOperationBanner(it, onCancelOperation) }
                }
            }

            // RVZ honest limitation notice
            item(key = "iso_rvz_note") {
                Surface(
                    color = WarningContainer,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, WarningBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Origen requerido: .ISO GameCube sin comprimir. La descompresión RVZ (Zstd/LZMA) sigue pendiente de integrar libdiscio/libzstd nativo. La ISO original nunca se modifica.",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkPrimary,
                        )
                    }
                }
            }

            // Source & Storage card
            item(key = "iso_source_card") {
                Surface(
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, ObsidianStroke),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        StudioSectionHeader(title = "ORIGEN & ESPACIO")
                        if (activeDisc == null) {
                            Text("Ninguna ROM activa.", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                            Button(
                                onClick = onImportIso,
                                colors = ButtonDefaults.buttonColors(containerColor = AmberPrimary, contentColor = InkOnAmber),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.height(48.dp),
                            ) {
                                Icon(Icons.Rounded.Album, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("IMPORTAR ISO", style = MaterialTheme.typography.labelLarge)
                            }
                        } else {
                            Text(
                                text = "${activeDisc.title} (${activeDisc.gameId}) • ${activeDisc.format.label}",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isIsoReady) InkPrimary else WarningAmber,
                            )
                            Text(
                                text = "Tamaño origen: ${FormatUtils.formatBytes(activeDisc.fileSizeBytes)} • Libre: ${FormatUtils.formatBytes(uiState.storageStats.freeBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = InkSecondary,
                            )
                            StudioStorageBar(usedFraction = uiState.storageStats.usedFraction)
                        }
                    }
                }
            }

            if (selectedConflicts.isNotEmpty()) {
                item(key = "iso_conflict_block") {
                    Surface(
                        color = CrimsonContainer,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, CrimsonBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = CrimsonError, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Bloqueado: ${selectedConflicts.size} ruta(s) FST duplicada(s) entre los mods seleccionados. Desmarca los duplicados.",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkPrimary,
                            )
                        }
                    }
                }
            }

            // Select mods to inject
            item(key = "iso_mods_header") {
                StudioSectionHeader(
                    title = "MODS A INYECTAR (${selectedModIds.size})",
                    trailingText = "${uiState.stagedMods.size} DISPONIBLES",
                )
            }

            if (uiState.stagedMods.isEmpty()) {
                item(key = "iso_mods_empty") {
                    Text(
                        text = "No hay mods staged. Puedes reconstruir igualmente una copia alineada a 32 bytes sin modificaciones.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary,
                    )
                }
            } else {
                items(uiState.stagedMods, key = { "build_mod_${it.id}" }) { mod ->
                    val checked = mod.id in selectedModIds
                    Surface(
                        color = ObsidianTile,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (checked) AmberPrimary.copy(alpha = 0.6f) else ObsidianTileBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedModIds = if (checked) selectedModIds - mod.id else selectedModIds + mod.id
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { c ->
                                    selectedModIds = if (c) selectedModIds + mod.id else selectedModIds - mod.id
                                },
                                colors = CheckboxDefaults.colors(checkedColor = AmberPrimary, checkmarkColor = InkOnAmber),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(mod.targetLabel, style = MaterialTheme.typography.bodyMedium, color = InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(mod.targetFstPath, style = MaterialTheme.typography.labelSmall, color = InkTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(FormatUtils.formatBytes(mod.replacementSizeBytes), style = MaterialTheme.typography.labelSmall, color = AmberSoft)
                        }
                    }
                }
            }

            // Build Button
            item(key = "iso_build_action") {
                Button(
                    onClick = {
                        val gid = activeDisc?.gameId.orEmpty().ifBlank { "defjam" }
                        onStartBuild(selectedModIds, "${FormatUtils.sanitizeFileName(gid)}_modded.iso")
                    },
                    enabled = isIsoReady && !uiState.isBusy && selectedConflicts.isEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = AmberPrimary, contentColor = InkOnAmber),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("iso_builder_start_button"),
                ) {
                    Icon(Icons.Rounded.Build, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("GENERAR Y VERIFICAR ISO (.ISO)", style = MaterialTheme.typography.labelLarge)
                }
            }

            // Latest Build Report
            uiState.lastBuildReport?.let { rep ->
                item(key = "iso_last_report") {
                    Surface(
                        color = if (rep.integrityValid) EmeraldContainer else WarningContainer,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, if (rep.integrityValid) EmeraldBorder else WarningBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(
                                    imageVector = if (rep.integrityValid) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = if (rep.integrityValid) EmeraldReady else WarningAmber,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = if (rep.integrityValid) "INTEGRIDAD VERIFICADA" else "COMPILADA CON ADVERTENCIAS",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (rep.integrityValid) EmeraldReady else WarningAmber,
                                )
                            }
                            Text("Tamaño: ${FormatUtils.formatBytes(rep.outputSizeBytes)} • Sustituidos: ${rep.replacedFileCount}/${rep.totalFileCount}", style = MaterialTheme.typography.bodySmall, color = InkPrimary)
                            Text("SHA-256: ${FormatUtils.formatTruncatedHash(rep.sha256Hex)}", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                            rep.warnings.forEach { w ->
                                Text("• $w", style = MaterialTheme.typography.labelSmall, color = WarningAmber)
                            }
                        }
                    }
                }
            }

            // Build History
            item(key = "iso_history_header") {
                StudioSectionHeader(title = "HISTORIAL DE COMPILACIONES", trailingText = "${uiState.buildHistory.size}")
            }
            if (uiState.buildHistory.isEmpty()) {
                item(key = "iso_history_empty") {
                    Text("Aún no se ha generado ninguna ISO modificada.", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                }
            } else {
                items(uiState.buildHistory, key = { "bh_${it.id}" }) { record ->
                    val date = remember(record.createdAtMillis) {
                        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).format(Date(record.createdAtMillis))
                    }
                    Surface(
                        color = ObsidianSurface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ObsidianStroke),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(record.outputFileName, style = MaterialTheme.typography.titleSmall, color = InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                IconButton(onClick = { onDeleteHistory(record) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Borrar historial", tint = CrimsonError, modifier = Modifier.size(18.dp))
                                }
                            }
                            Text("${record.gameId} • ${FormatUtils.formatBytes(record.outputSizeBytes)} • ${record.replacedFileCount} mod(s) • $date", style = MaterialTheme.typography.labelSmall, color = AmberSoft)
                            HorizontalDivider(color = ObsidianTileBorder)
                            Text(
                                text = "SHA-256: ${FormatUtils.formatTruncatedHash(record.sha256Hex)} • ${if (record.integrityValid) "OK" else "ADVERTENCIAS"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (record.integrityValid) EmeraldReady else WarningAmber,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            item(key = "iso_bottom") { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}
