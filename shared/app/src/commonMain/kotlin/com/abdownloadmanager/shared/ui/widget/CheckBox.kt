package com.abdownloadmanager.shared.ui.widget

import com.abdownloadmanager.shared.util.ui.LocalContentColor
import com.abdownloadmanager.shared.util.ui.widget.MyIcon
import com.abdownloadmanager.shared.util.ui.icon.MyIcons
import com.abdownloadmanager.shared.util.ui.myColors
import ir.amirab.util.ifThen
import com.abdownloadmanager.shared.util.div
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.abdownloadmanager.resources.Res
import com.abdownloadmanager.shared.util.ui.WithContentAlpha
import com.abdownloadmanager.shared.util.ui.theme.mySpacings
import ir.amirab.util.compose.modifiers.silentClickable
import ir.amirab.util.compose.resources.myStringResource
import com.abdownloadmanager.shared.ui.modifier.aeroGlassBevel

@Composable
fun CheckBox(
    value: Boolean,
    onValueChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    uncheckedAlpha: Float = 0.25f,
    shape: Shape = if (myColors.isFlatTheme) RectangleShape else RoundedCornerShape(25)
) {
    val isFocused by interactionSource.collectIsFocusedAsState()
    val checkboxShape = if (myColors.isAeroTheme) RoundedCornerShape(3.dp) else shape
    Box(
        modifier
            .ifThen(!enabled) {
                alpha(0.5f)
            }
            .size(size)
            .clip(checkboxShape)
            .ifThen(myColors.isAeroTheme) {
                background(
                    if (value) Brush.verticalGradient(
                        0.0f to Color(0xFF6BC4FF),
                        0.48f to Color(0xFF2B95EB),
                        0.50f to Color(0xFF1476D1),
                        1.0f to Color(0xFF2693EB),
                    ) else if (myColors.isAeroDarkTheme) {
                        Brush.verticalGradient(listOf(Color(0xFF2A3E51), Color(0xFF1C2D3D)))
                    } else Brush.verticalGradient(listOf(Color.White, Color(0xFFEAF4FC)))
                )
            }
            .triStateToggleable(
                state = ToggleableState(value),
                enabled = enabled,
                role = Role.Checkbox,
                interactionSource = interactionSource,
                indication = null,
                onClick = { onValueChange(!value) },
            )
    ) {
        val borderColor = if (isFocused) {
                    if (myColors.isAeroTheme) Color(0xFF6A94BD) else myColors.focusedBorderColor
        } else {
                    if (myColors.isAeroTheme) Color(0xFF6A94BD) else LocalContentColor.current / uncheckedAlpha
        }
        Spacer(
            Modifier.matchParentSize()
                .border(1.dp, borderColor, checkboxShape)
        )
        AnimatedContent(
            value,
            transitionSpec = {
                val tween = tween<Float>(220)
                fadeIn(tween) togetherWith fadeOut(tween)
            }
        ) {
            val m = Modifier
                .fillMaxSize()
                .alpha(animateFloatAsState(if (value) 1f else 0f).value)
                .background(
                    if (myColors.isAeroTheme && value) Brush.verticalGradient(
                        0.0f to Color(0xFF6BC4FF),
                        0.48f to Color(0xFF2B95EB),
                        0.50f to Color(0xFF1476D1),
                        1.0f to Color(0xFF2693EB),
                    ) else if (myColors.isAeroTheme && myColors.isAeroDarkTheme) Brush.verticalGradient(listOf(Color(0xFF2A3E51), Color(0xFF1C2D3D)))
                    else if (myColors.isAeroTheme) Brush.verticalGradient(listOf(Color.White, Color(0xFFEAF4FC)))
                    else myColors.primaryGradient
                )
                .ifThen(myColors.isAeroTheme && value) { aeroGlassBevel(checkboxShape) }
            if (it) {
                MyIcon(
                    MyIcons.check,
                    contentDescription = null,
                    modifier = m,
                    tint = myColors.onPrimaryGradient,
                )
            } else {
                Spacer(m)
            }
        }
    }
}

@Composable
fun LabeledCheckbox(
    value: Boolean,
    onValueChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    description: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .silentClickable(
                enabled = enabled,
            ) {
                onValueChange(!value)
            }
            .heightIn(min = mySpacings.thumbSize),
    ) {
        CheckBox(
            size = mySpacings.iconSize,
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
        )
        Spacer(Modifier.width(mySpacings.mediumSpace))
        WithContentAlpha(
            if (enabled) 1f else 0.5f,
        ) {
            Text(description)
        }
    }
}
