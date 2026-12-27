package com.example.ui.screens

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.editors.contract.EditorModuleId
import com.example.editors.contract.EditorRegistry
import com.example.editors.contract.ModEditorModule
import com.example.ui.components.ModuleIconContainer
import com.example.ui.components.StudioReadinessChip
import com.example.ui.state.StudioUiState
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.AmberSoft
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.ObsidianStroke
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianTile
import com.example.ui.theme.ObsidianTileBorder

@Composable
fun ModulesHubScreen(
    uiState: StudioUiState,
    onOpenEditor: (EditorModuleId) -> Unit,
    onOpenModManager: () -> Unit = {},
    onOpenIsoBuilder: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val modules = remember { EditorRegistry.modules }
    val allEntries = uiState.fstResult?.entries.orEmpty()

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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "modules_hub_header") {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "ARQUITECTURA MODULAR",
                        style = MaterialTheme.typography.headlineSmall,
                        color = InkPrimary,
                    )
                    Text(
                        text = "5 editores + Mod Manager (.djmod) + ISO Builder (FST/32 B)",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary,
                    )
                }
            }

            item(key = "modules_hub_tools_row") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        color = ObsidianSurface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, AmberPrimary.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onOpenModManager() }
                            .testTag("hub_open_mod_manager"),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ModuleIconContainer(icon = Icons.Rounded.Extension, size = 38.dp)
                            Text("MOD MANAGER", style = MaterialTheme.typography.titleSmall, color = InkPrimary, maxLines = 1)
                            Text(
                                text = "${uiState.stagedMods.size} mods • ${uiState.profiles.size} perf.",
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberSoft,
                            )
                        }
                    }
                    Surface(
                        color = ObsidianSurface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, AmberPrimary.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onOpenIsoBuilder() }
                            .testTag("hub_open_iso_builder"),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ModuleIconContainer(icon = Icons.Rounded.Build, size = 38.dp)
                            Text("ISO BUILDER", style = MaterialTheme.typography.titleSmall, color = InkPrimary, maxLines = 1)
                            Text(
                                text = "${uiState.buildHistory.size} comp. • SHA-256",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldReady,
                            )
                        }
                    }
                }
            }

            items(modules, key = { it.id.routeKey }) { module ->
                val matchedCount = remember(allEntries, module.id) {
                    module.matchEntries(allEntries).size
                }
                ModuleHubCard(
                    module = module,
                    matchedFstCount = if (uiState.fstResult != null) matchedCount else null,
                    onClick = { onOpenEditor(module.id) },
                )
            }

            item(key = "modules_hub_bottom") {
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun ModuleHubCard(
    module: ModEditorModule,
    matchedFstCount: Int?,
    onClick: () -> Unit,
) {
    val implementedCount = module.capabilities.count { it.isImplemented }
    val totalCaps = module.capabilities.size

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .testTag("hub_module_${module.id.routeKey}"),
        color = ObsidianSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ObsidianStroke),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ModuleIconContainer(icon = module.icon, size = 48.dp)
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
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
                        color = AmberSoft,
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = AmberPrimary,
                )
            }

            Text(
                text = module.overview,
                style = MaterialTheme.typography.bodySmall,
                color = InkSecondary,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(ObsidianTile)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StudioReadinessChip(readiness = module.readiness)
                Text(
                    text = "$implementedCount/$totalCaps funciones activas",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldReady,
                )
                Text(
                    text = matchedFstCount?.let { "$it arch." } ?: "Sin FST",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (matchedFstCount != null && matchedFstCount > 0) InkPrimary else InkTertiary,
                )
            }
        }
    }
}
