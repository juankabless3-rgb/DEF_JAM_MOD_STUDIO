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
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.disc.FormatUtils
import com.example.core.model.BackupRecord
import com.example.core.model.BackupType
import com.example.core.model.BackupVerificationState
import com.example.ui.components.ActiveOperationBanner
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioConfirmDialog
import com.example.ui.components.StudioEmptyBanner
import com.example.ui.components.StudioSectionHeader
import com.example.ui.components.StudioStorageBar
import com.example.ui.state.StudioUiState
import com.example.ui.theme.AmberBorder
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BackupsScreen(
    uiState: StudioUiState,
    onCreateSnapshot: () -> Unit,
    onCreateFullBackup: () -> Unit,
    onVerifyBackup: (BackupRecord) -> Unit,
    onExportBackup: (BackupRecord) -> Unit,
    onDeleteBackup: (BackupRecord) -> Unit,
    onImportIso: () -> Unit,
    onCancelOperation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeDisc = uiState.activeDisc
    var pendingDelete by remember { mutableStateOf<BackupRecord?>(null) }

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
            item(key = "backups_header") {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "COPIAS DE SEGURIDAD",
                        style = MaterialTheme.typography.headlineSmall,
                        color = InkPrimary,
                    )
                    Text(
                        text = "Almacenamiento local seguro con verificación CRC32 y SHA-1",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary,
                    )
                }
            }

            item(key = "backups_active_op") {
                AnimatedVisibility(visible = uiState.activeOperation != null) {
                    uiState.activeOperation?.let { op ->
                        ActiveOperationBanner(progress = op, onCancel = onCancelOperation)
                    }
                }
            }

            // Storage headroom summary
            item(key = "backups_storage") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ObsidianStroke),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "ESPACIO LIBRE EN DISPOSITIVO",
                                style = MaterialTheme.typography.labelMedium,
                                color = InkSecondary,
                            )
                            Text(
                                text = FormatUtils.formatBytes(uiState.storageStats.freeBytes),
                                style = MaterialTheme.typography.labelMedium,
                                color = AmberSoft,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        StudioStorageBar(usedFraction = uiState.storageStats.usedFraction)
                    }
                }
            }

            // Create Backup Controls
            item(key = "backups_actions") {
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.Shield, contentDescription = null, tint = AmberPrimary, modifier = Modifier.size(19.dp))
                            Text(
                                text = if (activeDisc != null) "RESPALDAR: ${activeDisc.title}" else "CREAR RESPALDO",
                                style = MaterialTheme.typography.titleSmall,
                                color = InkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = "El Snapshot (.djbak) guarda solo cabecera + tabla FST (ideal para Galaxy A51). La copia completa requiere espacio libre + 128 MB de margen.",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Button(
                                onClick = onCreateSnapshot,
                                enabled = activeDisc != null && !uiState.isBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = AmberPrimary, contentColor = InkOnAmber),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("create_snapshot_button"),
                            ) {
                                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("SNAPSHOT", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onCreateFullBackup,
                                enabled = activeDisc != null && !uiState.isBusy,
                                border = BorderStroke(1.2.dp, if (activeDisc != null && !uiState.isBusy) AmberPrimary else ObsidianStroke),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = AmberPrimary),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("create_full_backup_button"),
                            ) {
                                Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("COPIA TOTAL", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                            }
                        }
                    }
                }
            }

            item(key = "backups_list_header") {
                StudioSectionHeader(
                    title = "HISTORIAL DE RESPALDOS",
                    trailingText = "${uiState.backups.size} GUARDADOS",
                )
            }

            if (uiState.backups.isEmpty()) {
                item(key = "backups_empty") {
                    StudioEmptyBanner(
                        icon = Icons.Rounded.Backup,
                        title = "Sin copias registradas",
                        body = if (activeDisc == null) {
                            "Importa una imagen ISO o RVZ primero para crear tu primer snapshot de seguridad."
                        } else {
                            "Usa SNAPSHOT para guardar una copia ultraligera de la cabecera y tabla FST o COPIA TOTAL para duplicar el disco entero."
                        },
                        action = if (activeDisc == null) {
                            {
                                Button(
                                    onClick = onImportIso,
                                    colors = ButtonDefaults.buttonColors(containerColor = AmberPrimary, contentColor = InkOnAmber),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.height(48.dp),
                                ) {
                                    Icon(Icons.Rounded.Album, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.action_import_iso), style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        } else null,
                    )
                }
            } else {
                items(uiState.backups, key = { it.id }) { backup ->
                    BackupItemCard(
                        record = backup,
                        isBusy = uiState.isBusy,
                        onVerify = { onVerifyBackup(backup) },
                        onExport = { onExportBackup(backup) },
                        onDelete = { pendingDelete = backup },
                    )
                }
            }

            item(key = "backups_bottom_space") {
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    pendingDelete?.let { record ->
        StudioConfirmDialog(
            title = "Eliminar respaldo",
            message = "¿Eliminar permanentemente \"${record.fileName}\" (${FormatUtils.formatBytes(record.sizeBytes)}) del almacenamiento local de la app?",
            confirmLabel = "ELIMINAR",
            onConfirm = {
                onDeleteBackup(record)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )
    }
}

@Composable
private fun BackupItemCard(
    record: BackupRecord,
    isBusy: Boolean,
    onVerify: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
) {
    val (dot, bg, stroke) = when (record.verificationState) {
        BackupVerificationState.VERIFIED -> Triple(EmeraldReady, EmeraldContainer, EmeraldBorder)
        BackupVerificationState.UNVERIFIED -> Triple(WarningAmber, WarningContainer, WarningBorder)
        BackupVerificationState.MISSING_FILE,
        BackupVerificationState.CORRUPT -> Triple(CrimsonError, CrimsonContainer, CrimsonBorder)
    }
    val dateLabel = remember(record.createdAtMillis) {
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).format(Date(record.createdAtMillis))
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("backup_card_${record.id}"),
        color = ObsidianSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, ObsidianStroke),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = record.fileName,
                        style = MaterialTheme.typography.titleMedium,
                        color = InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${record.gameTitle} (${record.gameId.ifBlank { "DISC" }})",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                StatusPill(
                    label = record.verificationState.label,
                    dotColor = dot,
                    containerColor = bg,
                    borderColor = stroke,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    color = ObsidianElevated,
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text(
                        text = if (record.type == BackupType.HEADER_FST_SNAPSHOT) "SNAPSHOT .DJBAK" else "COPIA COMPLETA",
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberSoft,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                Text(
                    text = "${FormatUtils.formatBytes(record.sizeBytes)} • $dateLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = InkSecondary,
                )
            }

            Text(
                text = "CRC32: ${record.crc32Hex}  •  SHA-1: ${FormatUtils.formatTruncatedHash(record.sha1Hex)}",
                style = MaterialTheme.typography.labelSmall,
                color = InkTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            HorizontalDivider(color = ObsidianTileBorder)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onVerify,
                    enabled = !isBusy,
                    modifier = Modifier.height(48.dp),
                ) {
                    Icon(Icons.Rounded.VerifiedUser, contentDescription = stringResource(R.string.cd_verify), tint = EmeraldReady, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("VERIFICAR", style = MaterialTheme.typography.labelMedium, color = if (!isBusy) EmeraldReady else InkTertiary)
                }
                TextButton(
                    onClick = onExport,
                    enabled = !isBusy,
                    modifier = Modifier.height(48.dp),
                ) {
                    Icon(Icons.Rounded.FileUpload, contentDescription = stringResource(R.string.cd_export), tint = AmberPrimary, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("EXPORTAR", style = MaterialTheme.typography.labelMedium, color = if (!isBusy) AmberPrimary else InkTertiary)
                }
                TextButton(
                    onClick = onDelete,
                    enabled = !isBusy,
                    modifier = Modifier.height(48.dp),
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.cd_delete), tint = CrimsonError, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("BORRAR", style = MaterialTheme.typography.labelMedium, color = if (!isBusy) CrimsonError else InkTertiary)
                }
            }
        }
    }
}
