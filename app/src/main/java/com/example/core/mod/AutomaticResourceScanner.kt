package com.example.core.mod

import com.example.core.model.FstEntry
import com.example.core.model.FstParseResult

/**
 * Conservative, offline catalog builder for GameCube FST resources.
 * It identifies candidate resources by path, extension and known container formats.
 * It does not claim that a resource is editable or that a patch is safe until a
 * format-specific editor and a validated patch definition are available.
 */
object AutomaticResourceScanner {
    enum class Category(val label: String) {
        EXECUTABLE("Ejecutable"),
        CONTAINER("Contenedores BIG/VIV"),
        TEXTURE("Texturas"),
        AUDIO("Audio"),
        VIDEO("Video"),
        CHARACTER("Personajes"),
        STAGE("Escenarios"),
        DATA("Datos del juego"),
        OTHER("Otros recursos"),
    }

    enum class Readiness(val label: String) {
        VERIFIED("Formato identificado"),
        NEEDS_VALIDATION("Candidato por analizar"),
        UNSUPPORTED("Sin editor compatible"),
    }

    data class Candidate(
        val entryIndex: Int,
        val name: String,
        val path: String,
        val sizeBytes: Long,
        val category: Category,
        val format: String,
        val readiness: Readiness,
        val reason: String,
    )

    data class Report(
        val totalFiles: Int,
        val candidates: List<Candidate>,
        val countsByCategory: Map<Category, Int>,
        val warnings: List<String>,
    )

    fun scan(fst: FstParseResult): Report {
        val files = fst.entries.filterNot { it.isDirectory }
        val candidates = files.mapNotNull(::classify)
        val counts = Category.entries.associateWith { category ->
            candidates.count { it.category == category }
        }
        val warnings = buildList {
            addAll(fst.warnings)
            if (files.isEmpty()) add("La FST no contiene archivos para analizar.")
            if (candidates.isEmpty() && files.isNotEmpty()) {
                add("No se reconocieron formatos conocidos; los archivos permanecen intactos.")
            }
            add("La clasificación automática identifica candidatos; no demuestra por sí sola que puedan modificarse.")
        }
        return Report(files.size, candidates, counts, warnings)
    }

    private fun classify(entry: FstEntry): Candidate? {
        val path = entry.fullPath.lowercase()
        val name = entry.name.lowercase()
        val ext = entry.extension
        val pair = when {
            name == "main.dol" || ext == "dol" || ext == "rel" ->
                Category.EXECUTABLE to "DOL/REL"
            ext in setOf("viv", "big", "bigf", "big4") ->
                Category.CONTAINER to ext.uppercase()
            ext in setOf("tpl", "tex", "txtr", "bti", "png", "dds") ->
                Category.TEXTURE to ext.uppercase()
            ext in setOf("adx", "wav", "mp3", "ast", "dsp", "hps", "brstm") ->
                Category.AUDIO to ext.uppercase()
            ext in setOf("mth", "thp", "m1v", "mpg", "mpeg") ->
                Category.VIDEO to ext.uppercase()
            path.contains("char") || path.contains("fighter") || path.contains("player") ||
                path.contains("wrestler") || path.contains("model") ->
                Category.CHARACTER to (ext.ifBlank { "SIN EXTENSIÓN" }.uppercase())
            path.contains("stage") || path.contains("arena") || path.contains("venue") ||
                path.contains("level") ->
                Category.STAGE to (ext.ifBlank { "SIN EXTENSIÓN" }.uppercase())
            ext in setOf("xml", "bin", "dat", "pak", "cfg", "ini", "txt") ->
                Category.DATA to ext.uppercase()
            else -> return null
        }

        val (category, format) = pair
        val readiness = when (category) {
            Category.EXECUTABLE, Category.CONTAINER -> Readiness.VERIFIED
            Category.TEXTURE, Category.AUDIO, Category.VIDEO, Category.DATA -> Readiness.NEEDS_VALIDATION
            Category.CHARACTER, Category.STAGE -> Readiness.NEEDS_VALIDATION
            Category.OTHER -> Readiness.UNSUPPORTED
        }
        val reason = when (category) {
            Category.EXECUTABLE -> "Ejecutable detectado; requiere parche específico para esta revisión."
            Category.CONTAINER -> "Contenedor reconocido por extensión; se debe validar su tabla interna antes de editar."
            Category.TEXTURE -> "Posible recurso gráfico; falta confirmar el códec y la estructura."
            Category.AUDIO -> "Posible recurso de sonido; falta confirmar códec y empaquetado."
            Category.VIDEO -> "Posible recurso de vídeo; falta confirmar formato."
            Category.CHARACTER -> "Ruta asociada a personajes/modelos; contenido interno pendiente de identificar."
            Category.STAGE -> "Ruta asociada a escenarios; contenido interno pendiente de identificar."
            Category.DATA -> "Archivo de datos reconocido por extensión; requiere analizador específico."
            Category.OTHER -> "Formato sin soporte."
        }
        return Candidate(
            entryIndex = entry.index,
            name = entry.name,
            path = entry.fullPath,
            sizeBytes = entry.sizeBytes,
            category = category,
            format = format,
            readiness = readiness,
            reason = reason,
        )
    }
}
