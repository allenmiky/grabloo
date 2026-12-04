package com.abdownloadmanager.shared.ui.theme

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The rounded window frame is opt-in per theme because it forces a transparent native window. These
 * tests pin both halves of that contract: elevated themes are opted in, flat themes stay square and
 * unknown themes are not rounded by accident.
 */
class RoundedWindowFrameThemesTest {

    @Test
    fun everyElevatedThemeGetsARoundedFrame() {
        listOf(
            DefaultThemes.mojaveDark,
            DefaultThemes.dayWhite,
            DefaultThemes.graphite,
            DefaultThemes.oceanTeal,
            DefaultThemes.kuroAkane,
        ).forEach { theme ->
            assertTrue(
                theme in DefaultThemes.getAll(),
                "elevated theme ${theme.id} should be registered in DefaultThemes.getAll()",
            )
            assertTrue(
                theme.usesRoundedWindowFrame(),
                "elevated theme ${theme.id} (${theme.name}) should get a rounded window frame",
            )
        }
    }

    @Test
    fun flatThemesKeepSquareFrames() {
        listOf(
            DefaultThemes.flatDay,
            DefaultThemes.flatDark,
        ).forEach { theme ->
            assertFalse(
                theme.usesRoundedWindowFrame(),
                "flat theme ${theme.id} (${theme.name}) must keep square window corners",
            )
        }
    }

    @Test
    fun themeOutsideTheListDoesNotGetARoundedFrame() {
        // Also guards against "always true", which the tests above cannot catch on its own.
        assertFalse(
            DefaultThemes.oceanTeal.copy(id = "some_future_theme").usesRoundedWindowFrame(),
            "an unlisted theme must keep square corners",
        )
    }
}
