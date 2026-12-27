package com.example.editors.graphics

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ViewInAr
import com.example.editors.contract.EditorCapability
import com.example.editors.contract.EditorModuleId
import com.example.editors.contract.EditorReadiness
import com.example.editors.contract.ModEditorModule

class GraphicsEngineModule : ModEditorModule {
    override val id = EditorModuleId.GRAPHICS
    override val title = "GRAPHICS ENGINE"
    override val subtitle = "Shaders, 16:9 y HD"
    override val overview =
        "Módulo aislado para localizar ejecutables DOL, fuentes, HUD, menús, películas y perfiles gráficos del disco."
    override val icon = Icons.Rounded.ViewInAr
    override val readiness = EditorReadiness.NATIVE_PENDING
    override val targetExtensions = setOf("dol", "rel", "thp", "mv", "vp6", "m2v", "fsh", "tpl", "dds")
    override val targetPathKeywords = setOf("ui", "hud", "menu", "font", "video", "movie", "fmv", "fx", "shader", "boot")
    override val capabilities = listOf(
        EditorCapability(
            title = "Auditoría de assets visuales y DOL",
            detail = "Ubica archivos THP/VP6/UI/HUD/DOL reales y sus offsets exactos en la ISO.",
            isImplemented = true,
        ),
        EditorCapability(
            title = "Extracción directa de recursos",
            detail = "Permite respaldar y extraer vídeos, menús y archivos UI vía SAF.",
            isImplemented = true,
        ),
        EditorCapability(
            title = "Parches 16:9 Widescreen en DOL",
            detail = "Pendiente de verificación de firmas PowerPC específicas por Game ID y revisión.",
            isImplemented = false,
        ),
        EditorCapability(
            title = "Generador de packs de texturas HD",
            detail = "Requiere mapeo hash de texturas Dolphin (XXH64/TPL).",
            isImplemented = false,
        ),
    )
    override val pendingTechnicalNote =
        "Los parches panorámicos 16:9 requieren validar la firma exacta del binario main.dol por Game ID/Rev antes de escribir un solo byte."
}
