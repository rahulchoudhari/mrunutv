package com.mrunutv.player.ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** A background palette. All skins are dark: light screens glare on a TV in a dim room. */
@Immutable
data class Skin(
    val id: String,
    val name: String,
    val bgTop: Color,
    val bgBottom: Color,
    val card: Color,
    val cardFocused: Color,
    val pane: Color,
    val border: Color,
    val muted: Color,
    val defaultAccent: Color
)

@Immutable
data class AccentChoice(val id: String, val name: String, val color: Color?)

/** What the UI reads: the chosen skin plus the resolved highlight color. */
@Immutable
data class AppLook(val skin: Skin, val accent: Color) {
    /** Text drawn on top of the accent color. All accents are bright, so dark ink reads well. */
    val onAccent: Color get() = Color(0xFF061022)
}

object Looks {
    val skins = listOf(
        Skin(
            id = "midnight", name = "Midnight",
            bgTop = Color(0xFF0E1428), bgBottom = Color(0xFF080C1A),
            card = Color(0xFF151C36), cardFocused = Color(0xFF232F59),
            pane = Color(0xFF0C1226), border = Color(0xFF33406A),
            muted = Color(0xFF93A0C8), defaultAccent = Color(0xFF00E5C4)
        ),
        Skin(
            id = "black", name = "True Black",
            bgTop = Color(0xFF000000), bgBottom = Color(0xFF000000),
            card = Color(0xFF141414), cardFocused = Color(0xFF2A2A2A),
            pane = Color(0xFF0A0A0A), border = Color(0xFF3A3A3A),
            muted = Color(0xFFA3A3A3), defaultAccent = Color(0xFFFFC24B)
        ),
        Skin(
            id = "royal", name = "Royal Purple",
            bgTop = Color(0xFF130A2E), bgBottom = Color(0xFF070418),
            card = Color(0xFF1C1240), cardFocused = Color(0xFF2F1E66),
            pane = Color(0xFF120B2C), border = Color(0xFF3D2C72),
            muted = Color(0xFFADA2D3), defaultAccent = Color(0xFFA77BFF)
        ),
        Skin(
            id = "ocean", name = "Ocean",
            bgTop = Color(0xFF06242D), bgBottom = Color(0xFF03141A),
            card = Color(0xFF0D3542), cardFocused = Color(0xFF165262),
            pane = Color(0xFF072029), border = Color(0xFF256272),
            muted = Color(0xFF9CC4CD), defaultAccent = Color(0xFF4FC3F7)
        )
    )

    val accents = listOf(
        AccentChoice("auto", "Skin default", null),
        AccentChoice("teal", "Teal", Color(0xFF00E5C4)),
        AccentChoice("gold", "Gold", Color(0xFFFFC24B)),
        AccentChoice("coral", "Coral", Color(0xFFFF7A8A)),
        AccentChoice("violet", "Violet", Color(0xFFC77DFF)),
        AccentChoice("sky", "Sky", Color(0xFF4FC3F7))
    )

    fun resolve(skinId: String, accentId: String): AppLook {
        val skin = skins.firstOrNull { it.id == skinId } ?: skins.first()
        val accent = accents.firstOrNull { it.id == accentId }?.color ?: skin.defaultAccent
        return AppLook(skin, accent)
    }
}

val LocalLook = staticCompositionLocalOf { Looks.resolve("royal", "auto") }
