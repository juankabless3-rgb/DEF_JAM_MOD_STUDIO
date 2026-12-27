package com.example.editors.contract

import com.example.editors.arena.ArenaFstEditorModule
import com.example.editors.character.CharacterEditorModule
import com.example.editors.graphics.GraphicsEngineModule
import com.example.editors.music.MusicStudioModule
import com.example.editors.style.StyleEditorModule

object EditorRegistry {
    val modules: List<ModEditorModule> = listOf(
        CharacterEditorModule(),
        MusicStudioModule(),
        StyleEditorModule(),
        GraphicsEngineModule(),
        ArenaFstEditorModule(),
    )

    fun byId(id: EditorModuleId): ModEditorModule =
        modules.first { it.id == id }

    fun byRouteKey(key: String?): ModEditorModule =
        modules.firstOrNull { it.id.routeKey == key } ?: modules.first()
}
