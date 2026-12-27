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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.example.core.model.ModProfile
import com.example.core.model.StagedModRecord
import com.example.core.model.StagedModStatus
import com.example.ui.components.ActiveOperationBanner
import com.example.ui.components.StudioSectionHeader
import com.example.ui.state.StudioUiState
import com.example.ui.theme.AmberContainer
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
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianStroke
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianTileBorder
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningBorder
import com.example.ui.theme.WarningContainer

@Composable
fun ModManagerScreen(
    uiState: StudioUiState,
    onBack: () -> Unit,
    onImportPackage: () -> Unit,
    onExportPackage: (String, String, List<StagedModRecord>) -> Unit,
    onToggleMod: (StagedModRecord) -> Unit,
    onDeleteMod: (StagedModRecord) -> Unit,
    onCreateProfile: (String, String) -> Unit,
    onDuplicateProfile: (ModProfile) -> Unit,
    onRenameProfile: (ModProfile, String) -> Unit,
    onApplyProfile: (ModProfile) -> Unit,
    onDeleteProfile: (ModProfile) -> Unit,
    onOpenBackups: () -> Unit,
    onOpenIsoBuilder: () -> Unit,
    onCancelOperation: () -> Unit,
    onClearValidation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var search by remember { mutableStateOf("") }
    var showCreateProfile by remember { mutableStateOf(false) }
    var profileToRename by remember { mutableStateOf<ModProfile?>(null) }
    var profileNameInput by remember { mutableStateOf("") }
    var profileDescInput by remember { mutableStateOf("") }

    val filteredMods = remember(uiState.stagedMods, search) {
        val q = search.trim().lowercase()
        if (q.isBlank()) uiState.stagedMods
        else uiState.stagedMods.filter {
            it.targetLabel.lowercase().contains(q) ||
                it.targetFstPath.lowercase().contains(q) ||
                it.category.label.lowercase().contains(q)
        }
    }

    val activeMods = remember(uiState.stagedMods) {
        uiState.stagedMods.filter { it.status == StagedModStatus.STAGED_ACTIVE || it.status == StagedModStatus.NEEDS_REBUILD }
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
            item(key = "mm_top") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("mod_manager_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver", tint = InkPrimary)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("MOD MANAGER", style = MaterialTheme.typography.headlineSmall, color = InkPrimary)
                        Text("Perfiles, conflictos FST y paquetes .djmod (SHA-256)", style = MaterialTheme.typography.bodySmall, color = AmberSoft)
                    }
                }
            }

            item(key = "mm_active_op") {
                AnimatedVisibility(visible = uiState.activeOperation != null) {
                    uiState.activeOperation?.let { ActiveOperationBanner(it, onCancelOperation) }
                }
            }

            // Conflict Detector Banner
            if (uiState.modConflicts.isNotEmpty()) {
                item(key = "mm_conflicts") {
                    Surface(
                        color = CrimsonContainer,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, CrimsonBorder),
                        modifier = Modifier.fillMaxWidth().testTag("mod_conflicts_banner"),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = CrimsonError, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "${uiState.modConflicts.size} conflicto(s) de ruta FST detectados",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = CrimsonError,
                                )
                            }
                            uiState.modConflicts.forEach { conflict ->
                                Text(
                                    text = "• ${conflict.targetPath} (${conflict.mods.size} mods activos colisionan)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkPrimary,
                                )
                            }
                        }
                    }
                }
            }

            // Package validation result card
            uiState.lastPackageValidation?.let { valRes ->
                item(key = "mm_validation_result") {
                    Surface(
                        color = if (valRes.rejectedCount == 0) EmeraldContainer else WarningContainer,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, if (valRes.rejectedCount == 0) EmeraldBorder else WarningBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Validación: ${valRes.packageName} v${valRes.version}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (valRes.rejectedCount == 0) EmeraldReady else WarningAmber,
                                )
                                TextButton(onClick = onClearValidation) {
                                    Text("OK", style = MaterialTheme.typography.labelSmall, color = InkPrimary)
                                }
                            }
                            Text(
                                text = "Importados: ${valRes.importedCount} (en estado DESACTIVADA) • Rechazados: ${valRes.rejectedCount}",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkPrimary,
                            )
                            valRes.errors.forEach { err ->
                                Text("• $err", style = MaterialTheme.typography.labelSmall, color = CrimsonError)
                            }
                        }
                    }
                }
            }

            // Actions row: Import .djmod / Export .djmod / Backups / ISO Builder
            item(key = "mm_actions") {
                Surface(
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, ObsidianStroke),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        StudioSectionHeader(title = "PAQUETES .DJMOD (OFFLINE)")
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onImportPackage,
                                enabled = !uiState.isBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = AmberPrimary, contentColor = InkOnAmber),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("mm_import_djmod_button"),
                            ) {
                                Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("IMPORTAR", style = MaterialTheme.typography.labelLarge)
                            }
                            OutlinedButton(
                                onClick = {
                                    val gid = uiState.activeDisc?.gameId.orEmpty().ifBlank { "DefJam" }
                                    onExportPackage("${gid}_Pack", "1.0", activeMods.ifEmpty { uiState.stagedMods })
                                },
                                enabled = !uiState.isBusy && uiState.stagedMods.isNotEmpty(),
                                border = BorderStroke(1.dp, if (uiState.stagedMods.isNotEmpty()) AmberPrimary else ObsidianStroke),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("mm_export_djmod_button"),
                            ) {
                                Icon(Icons.Rounded.FileUpload, contentDescription = null, tint = AmberPrimary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("EXPORTAR", style = MaterialTheme.typography.labelLarge, color = AmberPrimary)
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = onOpenBackups,
                                border = BorderStroke(1.dp, ObsidianStroke),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) {
                                Icon(Icons.Rounded.Backup, contentDescription = null, tint = InkSecondary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("RESPALDOS", style = MaterialTheme.typography.labelMedium, color = InkSecondary)
                            }
                            Button(
                                onClick = onOpenIsoBuilder,
                                colors = ButtonDefaults.buttonColors(containerColor = AmberContainer, contentColor = AmberPrimary),
                                border = BorderStroke(1.dp, AmberPrimary.copy(alpha = 0.6f)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("mm_open_iso_builder_button"),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("ISO BUILDER", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }

            // Profiles Section
            item(key = "mm_profiles_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StudioSectionHeader(title = "PERFILES (${uiState.profiles.size})", modifier = Modifier.weight(1f))
                    TextButton(
                        onClick = {
                            profileNameInput = ""
                            profileDescInput = ""
                            showCreateProfile = true
                        },
                        modifier = Modifier.height(48.dp).testTag("mm_create_profile_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = AmberPrimary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("NUEVO", style = MaterialTheme.typography.labelMedium, color = AmberPrimary)
                    }
                }
            }

            if (uiState.profiles.isEmpty()) {
                item(key = "mm_profiles_empty") {
                    Text(
                        text = "Guarda la combinación actual de mods activos como un perfil reutilizable.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary,
                    )
                }
            } else {
                items(uiState.profiles, key = { "prof_${it.id}" }) { prof ->
                    Surface(
                        color = ObsidianSurface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, if (prof.isActive) AmberPrimary else ObsidianStroke),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(prof.name, style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                                    Text("${prof.enabledModIds.size} mods • ${prof.gameId}", style = MaterialTheme.typography.labelSmall, color = AmberSoft)
                                }
                                if (prof.isActive) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = "Activo", tint = EmeraldReady, modifier = Modifier.size(20.dp))
                                }
                            }
                            if (prof.description.isNotBlank()) {
                                Text(prof.description, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                            }
                            HorizontalDivider(color = ObsidianTileBorder)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                TextButton(onClick = { onApplyProfile(prof) }, modifier = Modifier.height(48.dp)) {
                                    Text("APLICAR", style = MaterialTheme.typography.labelSmall, color = EmeraldReady, fontWeight = FontWeight.Bold)
                                }
                                TextButton(onClick = { onDuplicateProfile(prof) }, modifier = Modifier.height(48.dp)) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicar", tint = InkSecondary, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("DUPLICAR", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                                }
                                TextButton(onClick = {
                                    profileNameInput = prof.name
                                    profileToRename = prof
                                }, modifier = Modifier.height(48.dp)) {
                                    Text("RENOMBRAR", style = MaterialTheme.typography.labelSmall, color = AmberSoft)
                                }
                                IconButton(onClick = { onDeleteProfile(prof) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar perfil", tint = CrimsonError)
                                }
                            }
                        }
                    }
                }
            }

            // Library of staged mods
            item(key = "mm_library_header") {
                StudioSectionHeader(
                    title = "BIBLIOTECA DE MODS (${filteredMods.size})",
                    trailingText = "${activeMods.size} ACTIVOS",
                )
            }
            item(key = "mm_search") {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("Buscar por nombre, categoría o ruta FST") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AmberPrimary,
                        unfocusedBorderColor = ObsidianStroke,
                        focusedTextColor = InkPrimary,
                        unfocusedTextColor = InkPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("mm_search_input"),
                )
            }

            if (filteredMods.isEmpty()) {
                item(key = "mm_empty_mods") {
                    Text(
                        text = "No hay mods staged todavía. Crea variantes desde los editores o importa un paquete .djmod.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary,
                    )
                }
            } else {
                items(filteredMods, key = { "mod_${it.id}" }) { mod ->
                    Surface(
                        color = ObsidianSurface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            1.dp,
                            if (mod.status == StagedModStatus.STAGED_ACTIVE || mod.status == StagedModStatus.NEEDS_REBUILD) AmberPrimary.copy(alpha = 0.55f) else ObsidianStroke
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.Extension, contentDescription = null, tint = AmberPrimary, modifier = Modifier.size(18.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(mod.targetLabel, style = MaterialTheme.typography.titleSmall, color = InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${mod.category.label} • ${mod.targetFstPath}", style = MaterialTheme.typography.labelSmall, color = InkTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(
                                    text = mod.status.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (mod.status == StagedModStatus.DISABLED) InkTertiary else EmeraldReady,
                                )
                            }
                            Text(
                                text = "${FormatUtils.formatBytes(mod.replacementSizeBytes)} • CRC32: ${mod.replacementCrc32}",
                                style = MaterialTheme.typography.labelSmall,
                                color = InkSecondary,
                            )
                            HorizontalDivider(color = ObsidianTileBorder)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                TextButton(onClick = { onToggleMod(mod) }, modifier = Modifier.height(48.dp)) {
                                    Text(
                                        text = if (mod.status == StagedModStatus.DISABLED) "ACTIVAR" else "DESACTIVAR",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AmberPrimary,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                TextButton(onClick = { onDeleteMod(mod) }, modifier = Modifier.height(48.dp)) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar mod", tint = CrimsonError, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("RESTAURAR", style = MaterialTheme.typography.labelSmall, color = CrimsonError)
                                }
                            }
                        }
                    }
                }
            }

            item(key = "mm_bottom") { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }

    if (showCreateProfile) {
        AlertDialog(
            onDismissRequest = { showCreateProfile = false },
            containerColor = ObsidianElevated,
            title = { Text("Nuevo perfil de mods", color = InkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = profileNameInput,
                        onValueChange = { profileNameInput = it },
                        label = { Text("Nombre del perfil") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = profileDescInput,
                        onValueChange = { profileDescInput = it },
                        label = { Text("Descripción (opcional)") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onCreateProfile(profileNameInput, profileDescInput)
                    showCreateProfile = false
                }) { Text("GUARDAR", color = AmberPrimary) }
            },
            dismissButton = {
                TextButton(onClick = { showCreateProfile = false }) { Text("CANCELAR", color = InkSecondary) }
            },
        )
    }

    profileToRename?.let { prof ->
        AlertDialog(
            onDismissRequest = { profileToRename = null },
            containerColor = ObsidianElevated,
            title = { Text("Renombrar perfil", color = InkPrimary) },
            text = {
                OutlinedTextField(
                    value = profileNameInput,
                    onValueChange = { profileNameInput = it },
                    label = { Text("Nuevo nombre") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRenameProfile(prof, profileNameInput)
                    profileToRename = null
                }) { Text("RENOMBRAR", color = AmberPrimary) }
            },
            dismissButton = {
                TextButton(onClick = { profileToRename = null }) { Text("CANCELAR", color = InkSecondary) }
            },
        )
    }
}
