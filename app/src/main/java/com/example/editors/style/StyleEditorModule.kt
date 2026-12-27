package com.example.editors.style

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Checkroom
import com.example.editors.contract.EditorCapability
import com.example.editors.contract.EditorModuleId
import com.example.editors.contract.EditorReadiness
import com.example.editors.contract.ModEditorModule

class StyleEditorModule : ModEditorModule {
    override val id = EditorModuleId.STYLE
    override val title = "STYLE EDITOR"
    override val subtitle = "Ropa, chains y DDS"
    override val overview =
        "Módulo aislado para localizar archivos de vestuario, accesorios, joyas y contenedores de texturas FSH/DDS/TPL."
    override val icon = Icons.Rounded.Checkroom
    override val readiness = EditorReadiness.WRITE_PENDING
    override val targetExtensions = setOf("dds", "fsh", "tpl", "txd", "tex", "gct", "viv", "big")
    override val targetPathKeywords = setOf("cloth", "outfit", "style", "bling", "chain", "hair", "shoe", "gear", "tex", "skin", "ward")
    override val capabilities = listOf(
        EditorCapability(
            title = "Detección de paquetes y texturas",
            detail = "Muestra los archivos reales del FST relacionados con ropa, accesorios y texturas.",
            isImplemented = true,
        ),
        EditorCapability(
            title = "Exportación para edición externa",
            detail = "Extrae contenedores originales para editarlos en herramientas compatibles.",
            isImplemented = true,
        ),
        EditorCapability(
            title = "Visor de texturas DDS/FSH/TPL",
            detail = "Pendiente de decodificador CMPR/DXT1/DXT5 optimizado para Android.",
            isImplemented = false,
        ),
        EditorCapability(
            title = "Reempaquetado de atuendos y chains",
            detail = "Pendiente de compresor RefPack/EA VIV y rebuild seguro de ISO.",
            isImplemented = false,
        ),
    )
    override val pendingTechnicalNote =
        "El visor e inyector de texturas DDS/FSH/TPL y compresor de archivos VIV/BIG están planificados para la siguiente fase nativa."
}
