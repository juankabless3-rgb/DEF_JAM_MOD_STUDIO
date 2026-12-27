package com.example.editors.contract

import androidx.compose.ui.graphics.vector.ImageVector
import com.example.core.model.FstEntry

enum class EditorModuleId(val routeKey: String) {
    CHARACTER("character"),
    MUSIC("music"),
    STYLE("style"),
    GRAPHICS("graphics"),
    ARENA("arena"),
}

enum class EditorReadiness(val badgeLabel: String) {
    FST_INSPECTION_READY("LECTURA FST"),
    WRITE_PENDING("PARCHEO PEND."),
    NATIVE_PENDING("NATIVO PEND."),
}

data class EditorCapability(
    val title: String,
    val detail: String,
    val isImplemented: Boolean,
)

/**
 * Clean modular plugin contract for every editor inside Def Jam Mod Studio.
 * Each editor filters real GameCube FST entries without duplicating disc I/O or UI shell logic.
 */
interface ModEditorModule {
    val id: EditorModuleId
    val title: String
    val subtitle: String
    val overview: String
    val icon: ImageVector
    val readiness: EditorReadiness
    val targetExtensions: Set<String>
    val targetPathKeywords: Set<String>
    val capabilities: List<EditorCapability>
    val pendingTechnicalNote: String

    fun matchEntries(allEntries: List<FstEntry>): List<FstEntry> {
        if (allEntries.isEmpty()) return emptyList()
        return allEntries.filter { entry ->
            if (entry.isDirectory) return@filter false
            val extMatch = targetExtensions.isNotEmpty() && entry.extension in targetExtensions
            val lowerPath = entry.fullPath.lowercase()
            val keywordMatch = targetPathKeywords.isNotEmpty() &&
                targetPathKeywords.any { kw -> lowerPath.contains(kw) }
            extMatch || keywordMatch
        }
    }
}
