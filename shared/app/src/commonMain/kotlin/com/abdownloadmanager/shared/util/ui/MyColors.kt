package com.abdownloadmanager.shared.util.ui

import androidx.compose.animation.animateColor
import com.abdownloadmanager.shared.util.darker
import com.abdownloadmanager.shared.util.div
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val LocalMyColors = compositionLocalOf<MyColors> { error("LocalMyColors not provided") }

val myColors
    @Composable
    get() = LocalMyColors.current

@Immutable
data class MyColors(
    val id: String,
    val name: String,


    val primary: Color,
    val primaryVariant: Color = primary,
    val onPrimary: Color,
    val secondary: Color,
    val secondaryVariant: Color = secondary,
    val onSecondary: Color,
    val background: Color,
    val onBackground: Color,
    val onSurface: Color,
    val surface: Color,
    val error: Color,
    val onError: Color,
    val success: Color,
    val onSuccess: Color,
    val warning: Color,
    val onWarning: Color,
    val info: Color,
    val onInfo: Color,
    val isLight: Boolean,

    // ===== Grabbo "Mojave Dark" design tokens =====
    // panels/lists, sidebars, toolbars, dividers and dim text
    val panel: Color = surface,
    val sidebar: Color = background,
    val toolbar: Color = surface,
    val divider: Color = onBackground / 0.15f,
    val dimText: Color = onBackground.copy(alpha = 0.62f),
    // inputs/selects/controls background ("--ctl" in the Grabbo theme)
    val control: Color = Color(0xFF1F1F1F),
    // table selection & rows
    val selectedRow: Color = primaryVariant,
    val selectedRowText: Color = Color.White,
    val selectedRowDimText: Color = Color.White.copy(alpha = 0.85f),
    val alternateRow: Color = Color.White.copy(alpha = 0.025f),
    // secondary button gradient stops
    val secondaryButtonTop: Color = surface,
    val secondaryButtonBottom: Color = surface,
    // base shadow color for elevated surfaces
    val shadowColor: Color = Color.Black.copy(alpha = 0.15f),
) {

    /**
     * Flat themes are a deliberately minimal 2D look: solid fills only, no gradients, no shadows
     * and no rounded corners. Components read these flags instead of hard coding decoration.
     */
    val isFlatTheme: Boolean get() = id == "flat_day" || id == "flat_dark" || id == "kuro_akane"

    /**
     * Anime HUD theme uses chamfered button silhouettes, hairline panel borders, and subtle
     * crimson focus/hover accents without altering flat-theme semantics.
     */
    val isAnimeTheme: Boolean get() = id == "kuro_akane"

    /**
     * Aero theme uses 3D glassy Windows 7 style with rounded corners, gradients, shadows,
     * glass transparency and strong highlights.
     */
    val isAeroTheme: Boolean get() = id == "aero_aqua" || id == "aero_aqua_dark"
    val isAeroDarkTheme: Boolean get() = id == "aero_aqua_dark"

    /** Soft macOS inspired surfaces, controls and elevation. */
    val isGrabboMacTheme: Boolean get() = id == "grabbo_mac_dark"

    /** Shadow elevation used by buttons - crisp subtle lift, no muddy halos. */
    val buttonElevation: Dp get() = when {
        isFlatTheme -> 0.dp
        isAeroTheme -> 2.dp
        isGrabboMacTheme -> 3.dp
        else -> 4.dp
    }

    /** Shadow elevation used by menus, tooltips and notifications. */
    val menuElevation: Dp get() = when {
        isFlatTheme -> 0.dp
        isAeroTheme -> 12.dp
        isGrabboMacTheme -> 18.dp
        else -> 16.dp
    }

    /** Glass overlay color for Aero theme - subtle icy tint. */
    val glassOverlayColor: Color get() = if (isAeroTheme) Color(0xFF2B95EB).copy(alpha = 0.10f) else Color.Transparent

    /** Glass highlight color for Aero theme - crisp top bevel reflection. */
    val glassHighlightColor: Color get() = if (isAeroTheme) Color.White.copy(alpha = 0.75f) else Color.Transparent

    /** Glass border color for Aero theme - sharp Aero chrome edge. */
    val glassBorderColor: Color get() = if (isAeroTheme) Color(0xFF9AC2E2) else Color.Transparent

    /** Glass panel inner shadow color for Aero theme. */
    val glassInnerShadow: Color get() = if (isAeroTheme) Color(0xFF0C365C).copy(alpha = 0.08f) else Color.Transparent

    /** Aero button highlight overlay - top half glass sheen. */
    val aeroButtonHighlight: Color get() = if (isAeroTheme) Color.White.copy(alpha = 0.45f) else Color.Transparent

    /** Aero button bottom shadow - subtle bottom bevel. */
    val aeroButtonBottomShadow: Color get() = if (isAeroTheme) Color(0xFF0C365C).copy(alpha = 0.14f) else Color.Transparent

    /** Authentic Windows 7 Explorer glossy icy-blue selection row gradient. */
    val aeroSelectionGradient: Brush by lazy {
        if (isAeroDarkTheme) {
            Brush.verticalGradient(
                0.0f to Color(0xFF446A8A),
                0.48f to Color(0xFF355B7B),
                0.52f to Color(0xFF284C6B),
                1.0f to Color(0xFF355B7B),
            )
        } else {
            Brush.verticalGradient(
                0.0f to Color(0xFFEDF7FF),
                0.48f to Color(0xFFD8EEFE),
                0.52f to Color(0xFFC4E4FC),
                1.0f to Color(0xFFD4ECFE)
            )
        }
    }

    /** Crisp sky-blue outer border for selected rows and focused Aero controls. */
    val aeroSelectionBorder: Color get() = Color(0xFF7DA2CE)

    val primaryButtonGradient: Brush by lazy {
        if (isFlatTheme) {
            SolidColor(primary)
        } else if (isAeroTheme) {
            Brush.verticalGradient(
                0.0f to Color(0xFF6BC4FF),
                0.48f to Color(0xFF2B95EB),
                0.50f to Color(0xFF1476D1),
                1.0f to Color(0xFF2693EB)
            )
        } else {
            Brush.verticalGradient(listOf(primaryVariant, primary))
        }
    }

    val secondaryButtonGradient: Brush by lazy {
        if (isFlatTheme) {
            SolidColor(secondaryButtonTop)
        } else if (isAeroTheme) {
            if (isAeroDarkTheme) {
                Brush.verticalGradient(
                    0.0f to Color(0xFF60788D),
                    0.48f to Color(0xFF4B6379),
                    0.50f to Color(0xFF354D63),
                    1.0f to Color(0xFF455D73),
                )
            } else {
                Brush.verticalGradient(
                    0.0f to Color(0xFFFFFFFF),
                    0.48f to Color(0xFFF1F7FC),
                    0.50f to Color(0xFFDCEBF7),
                    1.0f to Color(0xFFEAF4FC)
                )
            }
        } else {
            Brush.verticalGradient(listOf(secondaryButtonTop, secondaryButtonBottom))
        }
    }

    private fun statusGradient(color: Color): Brush =
        if (isFlatTheme) SolidColor(color) else Brush.linearGradient(listOf(color, color.darker()))

    val warningGradient: Brush by lazy { statusGradient(warning) }
    val errorGradient: Brush by lazy { statusGradient(error) }
    val successGradient: Brush by lazy { statusGradient(success) }
    val infoGradient: Brush by lazy { statusGradient(info) }

    /** Solid toolbar for flat themes, glass gradient for Aero themes. */
    val titleBarBackground: Brush by lazy {
        if (isFlatTheme) {
            SolidColor(toolbar)
        } else if (isAeroTheme) {
            if (isAeroDarkTheme) {
                Brush.verticalGradient(
                    0.0f to Color(0xFF344D63),
                    0.45f to Color(0xFF293F54),
                    0.55f to Color(0xFF1E3246),
                    1.0f to Color(0xFF2A4055),
                )
            } else {
                Brush.verticalGradient(
                    0.0f to Color(0xFFF3F9FE),
                    0.45f to Color(0xFFDFEFFC),
                    0.55f to Color(0xFFCFE6F9),
                    1.0f to Color(0xFFE1F0FC)
                )
            }
        } else {
            Brush.verticalGradient(listOf(toolbar, background))
        }
    }

    val menuGradientBackground = surface
    val menuBorderColor = onSurface / 0.1f
    val onMenuColor = onSurface

    val primaryGradientColors: List<Color>
        get() = if (isFlatTheme) listOf(primary, primary) else listOf(primary, secondary)
    val primaryGradient by lazy {
        if (isFlatTheme) {
            SolidColor(primary)
        } else if (isAeroTheme) {
            Brush.verticalGradient(
                0.0f to Color(0xFF6BC4FF),
                0.48f to Color(0xFF2B95EB),
                0.50f to Color(0xFF1476D1),
                1.0f to Color(0xFF2693EB)
            )
        } else {
            Brush.linearGradient(primaryGradientColors)
        }
    }
    val onPrimaryGradient = if (isFlatTheme) onPrimary else Color.White

    fun selectionGradient(
        startAlpha: Float = 1f, endAlpha: Float = 0f,
        color: Color = surface,
    ): Brush {
        return Brush.linearGradient(listOf(color / startAlpha, color / endAlpha))
    }

    val focusedBorderColor = primary


    fun getContentColorFor(color: Color): Color {
        return when (color) {
            primary, primaryVariant -> onPrimary
            secondary, secondaryVariant -> onSecondary
            error -> onError
            success -> onSuccess
            background -> onBackground
            surface -> onSurface
            else -> Color.Unspecified
        }
    }

    val contrast = if (isLight) Color.White else Color.Black
    val onContrast = if (isLight) Color.Black else Color.White
}

private object AnimateMyColors {
    @Composable
    fun animatedColors(
        toBeAnimated: MyColors,
        spec: FiniteAnimationSpec<Color> = tween(500),
    ): MyColors {
        val primary by animated(toBeAnimated.primary, spec)
        val primaryVariant by animated(toBeAnimated.primaryVariant, spec)
        val onPrimary by animated(toBeAnimated.onPrimary, spec)

        val secondary by animated(toBeAnimated.secondary, spec)
        val secondaryVariant by animated(toBeAnimated.secondaryVariant, spec)
        val onSecondary by animated(toBeAnimated.onSecondary, spec)

        val background by animated(toBeAnimated.background, spec)
        val onBackground by animated(toBeAnimated.onBackground, spec)

        val surface by animated(toBeAnimated.surface, spec)
        val onSurface by animated(toBeAnimated.onSurface, spec)

        val success by animated(toBeAnimated.success, spec)
        val onSuccess by animated(toBeAnimated.onSuccess, spec)

        val error by animated(toBeAnimated.error, spec)
        val onError by animated(toBeAnimated.onError, spec)

        val warning by animated(toBeAnimated.warning, spec)
        val onWarning by animated(toBeAnimated.onWarning, spec)

        val info by animated(toBeAnimated.info, spec)
        val onInfo by animated(toBeAnimated.onInfo, spec)

        val panel by animated(toBeAnimated.panel, spec)
        val sidebar by animated(toBeAnimated.sidebar, spec)
        val toolbar by animated(toBeAnimated.toolbar, spec)
        val divider by animated(toBeAnimated.divider, spec)
        val dimText by animated(toBeAnimated.dimText, spec)
        val control by animated(toBeAnimated.control, spec)
        val selectedRow by animated(toBeAnimated.selectedRow, spec)
        val selectedRowText by animated(toBeAnimated.selectedRowText, spec)
        val selectedRowDimText by animated(toBeAnimated.selectedRowDimText, spec)
        val alternateRow by animated(toBeAnimated.alternateRow, spec)
        val secondaryButtonTop by animated(toBeAnimated.secondaryButtonTop, spec)
        val secondaryButtonBottom by animated(toBeAnimated.secondaryButtonBottom, spec)
        val shadowColor by animated(toBeAnimated.shadowColor, spec)

        val isLight = toBeAnimated.isLight

        return MyColors(
            primary = primary,
            primaryVariant = primaryVariant,
            onPrimary = onPrimary,
            secondary = secondary,
            secondaryVariant = secondaryVariant,
            onSecondary = onSecondary,
            background = background,
            onBackground = onBackground,
            onSurface = onSurface,
            surface = surface,
            error = error,
            onError = onError,
            success = success,
            onSuccess = onSuccess,
            warning = warning,
            onWarning = onWarning,
            info = info,
            onInfo = onInfo,
            isLight = isLight,
            name = toBeAnimated.name,
            id = toBeAnimated.id,
            panel = panel,
            sidebar = sidebar,
            toolbar = toolbar,
            divider = divider,
            dimText = dimText,
            control = control,
            selectedRow = selectedRow,
            selectedRowText = selectedRowText,
            selectedRowDimText = selectedRowDimText,
            alternateRow = alternateRow,
            secondaryButtonTop = secondaryButtonTop,
            secondaryButtonBottom = secondaryButtonBottom,
            shadowColor = shadowColor,
        )
    }

    @Composable
    private fun animated(
        color: Color,
        animationSpec: AnimationSpec<Color> = tween(500),
    ): State<Color> {
        return animateColorAsState(color, animationSpec = animationSpec)
    }
}

// it seems this method is more laggy! even though it uses single transition!
private object AnimateMyColorsWithSingleTransition {
    @Composable
    fun animatedColors(
        toBeAnimated: MyColors,
        spec: FiniteAnimationSpec<Color> = tween(500)
    ): MyColors {
        val spec: @Composable Transition.Segment<MyColors>.() -> FiniteAnimationSpec<Color> = { spec }
        val transition = updateTransition(toBeAnimated, "animateMyColors")

        val primary by transition.animateColor(spec, "primary") { it.primary }
        val primaryVariant by transition.animateColor(spec, "primaryVariant") { it.primaryVariant }
        val onPrimary by transition.animateColor(spec, "onPrimary") { it.onPrimary }

        val secondary by transition.animateColor(spec, "secondary") { it.secondary }
        val secondaryVariant by transition.animateColor(spec, "secondaryVariant") { it.secondaryVariant }
        val onSecondary by transition.animateColor(spec, "onSecondary") { it.onSecondary }

        val background by transition.animateColor(spec, "background") { it.background }
        val onBackground by transition.animateColor(spec, "onBackground") { it.onBackground }

        val surface by transition.animateColor(spec, "surface") { it.surface }
        val onSurface by transition.animateColor(spec, "onSurface") { it.onSurface }

        val success by transition.animateColor(spec, "success") { it.success }
        val onSuccess by transition.animateColor(spec, "onSuccess") { it.onSuccess }

        val error by transition.animateColor(spec, "error") { it.error }
        val onError by transition.animateColor(spec, "onError") { it.onError }

        val warning by transition.animateColor(spec, "warning") { it.warning }
        val onWarning by transition.animateColor(spec, "onWarning") { it.onWarning }

        val info by transition.animateColor(spec, "info") { it.info }
        val onInfo by transition.animateColor(spec, "onInfo") { it.onInfo }
        val shadowColor by transition.animateColor(spec, "shadowColor") { it.shadowColor }

        return MyColors(
            primary = primary,
            primaryVariant = primaryVariant,
            onPrimary = onPrimary,
            secondary = secondary,
            secondaryVariant = secondaryVariant,
            onSecondary = onSecondary,
            background = background,
            onBackground = onBackground,
            onSurface = onSurface,
            surface = surface,
            error = error,
            onError = onError,
            success = success,
            onSuccess = onSuccess,
            warning = warning,
            onWarning = onWarning,
            info = info,
            onInfo = onInfo,
            isLight = toBeAnimated.isLight,
            name = toBeAnimated.name,
            id = toBeAnimated.id,
            shadowColor = shadowColor,
        )
    }
}

@Composable
fun animatedColors(
    toBeAnimated: MyColors,
    spec: FiniteAnimationSpec<Color> = tween(500),
): MyColors {
    return AnimateMyColors.animatedColors(
        toBeAnimated = toBeAnimated,
        spec = spec,
    )
}
