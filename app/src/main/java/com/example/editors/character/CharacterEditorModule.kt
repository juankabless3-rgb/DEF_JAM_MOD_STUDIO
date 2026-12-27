package com.example.editors.character

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import com.example.editors.contract.EditorCapability
import com.example.editors.contract.EditorModuleId
import com.example.editors.contract.EditorReadiness
import com.example.editors.contract.ModEditorModule

class CharacterEditorModule : ModEditorModule {
    override val id = EditorModuleId.CHARACTER
    override val title = "CHARACTER EDITOR"
    override val subtitle = "Stats, mallas y movs"
    override val overview =
        "Módulo aislado para inspeccionar archivos de luchadores, animaciones y tablas de atributos en el FST de Def Jam."
    override val icon = Icons.Rounded.AccessibilityNew
    override val readiness = EditorReadiness.WRITE_PENDING
    override val targetExtensions = setOf("viv", "big", "o", "bin", "db", "str")
    override val targetPathKeywords = setOf("char", "fight", "fighter", "anim", "move", "plyr", "npc", "roster", "stats")
    override val capabilities = listOf(
        EditorCapability(
            title = "Escaneo real en FST",
            detail = "Filtra paquetes candidatos de personajes, animaciones y tablas dentro de la ISO cargada.",
            isImplemented = true,
        ),
        EditorCapability(
            title = "Extracción binaria segura",
            detail = "Exporta cualquier archivo candidato desde el disco a tu almacenamiento vía SAF.",
            isImplemented = true,
        ),
        EditorCapability(
            title = "Editor de atributos (STR/POW/TOU/SPD)",
            detail = "Requiere parser/repacker verificado para las tablas internas de Aki/EA.",
            isImplemented = false,
        ),
        EditorCapability(
            title = "Inyección de mallas y movs",
            detail = "Pendiente de validación de offsets y reconstrucción FST/ISO.",
            isImplemented = false,
        ),
    )
    override val pendingTechnicalNote =
        "La modificación binaria de estadísticas y mallas permanece bloqueada hasta contar con el parser específico del formato interno de EA/AKI y rebuilder FST."
}
