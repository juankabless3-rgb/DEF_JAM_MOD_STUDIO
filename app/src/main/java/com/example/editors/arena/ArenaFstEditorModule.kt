package com.example.editors.arena

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Stadium
import com.example.editors.contract.EditorCapability
import com.example.editors.contract.EditorModuleId
import com.example.editors.contract.EditorReadiness
import com.example.editors.contract.ModEditorModule

class ArenaFstEditorModule : ModEditorModule {
    override val id = EditorModuleId.ARENA
    override val title = "ARENA & FST EDITOR"
    override val subtitle = "Escenarios y archivos"
    override val overview =
        "Quinto módulo modular: localiza escenarios/arenas y conecta con el explorador real completo del sistema de archivos GameCube FST."
    override val icon = Icons.Rounded.Stadium
    override val readiness = EditorReadiness.FST_INSPECTION_READY
    override val targetExtensions = setOf("viv", "big", "arc", "szs", "bin", "rel", "map", "env", "col")
    override val targetPathKeywords = setOf("arena", "stage", "venue", "crowd", "ring", "club", "env", "level", "map", "room")
    override val capabilities = listOf(
        EditorCapability(
            title = "Lectura real del árbol FST completo",
            detail = "Navega todas las carpetas, offsets hexadecimales y tamaños listados en fst.bin.",
            isImplemented = true,
        ),
        EditorCapability(
            title = "Filtrado por escenarios/arenas",
            detail = "Detecta archivos candidatos de escenarios, público y entornos dentro del disco.",
            isImplemented = true,
        ),
        EditorCapability(
            title = "Extracción de archivos individuales",
            detail = "Lee por bloques de 64 KB desde FileChannel y guarda vía SAF.",
            isImplemented = true,
        ),
        EditorCapability(
            title = "Reconstrucción de ISO (FST Rebuild)",
            detail = "Pendiente de generador de imágenes GCM alineadas a 32 bytes / 0x8000.",
            isImplemented = false,
        ),
    )
    override val pendingTechnicalNote =
        "La inspección y extracción de archivos FST es 100% funcional en modo seguro de solo lectura. La reconstrucción de ISO está pendiente."
}
