package com.abdownloadmanager.shared.ui.theme

import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Flat themes are a 2D look built from solid fills only. These tests guard the shared flags that
 * drive that look so a future theme tweak cannot silently reintroduce gradients or shadows there.
 */
class FlatThemesTest {

    private val flatThemes = listOf(DefaultThemes.flatDay, DefaultThemes.flatDark)

    @Test
    fun flatThemesAreFlaggedAsFlat() {
        flatThemes.forEach { theme ->
            assertTrue(theme.isFlatTheme, "${theme.id} should be treated as a flat theme")
        }
        listOf(
            DefaultThemes.mojaveDark,
            DefaultThemes.dayWhite,
            DefaultThemes.graphite,
            DefaultThemes.oceanTeal,
            DefaultThemes.kuroAkane,
        ).forEach { theme ->
            assertFalse(theme.isFlatTheme, "${theme.id} must keep its decorated look")
        }
        assertTrue(DefaultThemes.kuroAkane.isAnimeTheme)
        assertFalse(DefaultThemes.mojaveDark.isAnimeTheme)
        assertFalse(DefaultThemes.flatDark.isAnimeTheme)
    }

    @Test
    fun flatThemesPaintSolidFillsAndNoShadows() {
        flatThemes.forEach { theme ->
            assertTrue(
                theme.primaryButtonGradient is SolidColor,
                "${theme.id} primary buttons must not use a gradient",
            )
            assertTrue(
                theme.secondaryButtonGradient is SolidColor,
                "${theme.id} secondary buttons must not use a gradient",
            )
            assertTrue(
                theme.primaryGradient is SolidColor,
                "${theme.id} primary accents must not use a gradient",
            )
            assertTrue(
                theme.titleBarBackground is SolidColor,
                "${theme.id} title bar must not use a gradient",
            )
            assertEquals(0.dp, theme.buttonElevation, "${theme.id} buttons must not cast a shadow")
            assertEquals(0.dp, theme.menuElevation, "${theme.id} menus must not cast a shadow")
        }
    }

    @Test
    fun elevatedThemesKeepTheirDecoration() {
        val theme = DefaultThemes.mojaveDark
        assertFalse(theme.isFlatTheme)
        assertTrue(theme.buttonElevation > 0.dp)
        assertTrue(theme.menuElevation > 0.dp)
    }
}
