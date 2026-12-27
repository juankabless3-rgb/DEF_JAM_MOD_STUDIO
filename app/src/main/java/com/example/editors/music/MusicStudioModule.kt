package com.example.editors.music

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import com.example.editors.contract.EditorCapability
import com.example.editors.contract.EditorModuleId
import com.example.editors.contract.EditorReadiness
import com.example.editors.contract.ModEditorModule

class MusicStudioModule : ModEditorModule {
    override val id = EditorModuleId.MUSIC
    override val title = "MUSIC STUDIO"
    override val subtitle = "Pistas ADX y loops"
    override val overview =
        "Módulo aislado para localizar, inspeccionar y extraer pistas de audio, bancos SFX y flujos streaming de GameCube."
    override val icon = Icons.Rounded.GraphicEq
    override val readiness = EditorReadiness.FST_INSPECTION_READY
    override val targetExtensions = setOf("adx", "ast", "dsp", "mus", "asf", "bnk", "sfx", "wav", "abk", "mpf")
    override val targetPathKeywords = setOf("audio", "music", "sound", "sfx", "voice", "stream", "track", "speech")
    override val capabilities = listOf(
        EditorCapability(
            title = "Localizador de audio en FST",
            detail = "Detecta archivos ADX, DSP, AST, MUS, ASF y bancos SFX reales en la tabla FST.",
            isImplemented = true,
        ),
        EditorCapability(
            title = "Extracción de pistas crudas",
            detail = "Copia el flujo binario exacto desde la ISO sin transcodificación ni pérdida.",
            isImplemented = true,
        ),
        EditorCapability(
            title = "Reproductor y decoder DSP/ADX",
            detail = "Pendiente de integrar codec ADPCM DSP/CRI ADX nativo para reproducción en app.",
            isImplemented = false,
        ),
        EditorCapability(
            title = "Reemplazo con loop automático",
            detail = "Requiere codificador ADX/DSP y verificador de tamaño en disco.",
            isImplemented = false,
        ),
    )
    override val pendingTechnicalNote =
        "La reproducción directa y el reemplazo con puntos de loop requieren integrar un decodificador/codificador ADX/GameCube DSP."
}
