package com.abdownloadmanager.shared.ui.widget

import com.abdownloadmanager.shared.util.ui.myColors
import ir.amirab.util.ifThen
import com.abdownloadmanager.shared.util.div
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

import androidx.compose.ui.graphics.SolidColor
import com.abdownloadmanager.shared.ui.modifier.aeroGlassBevel

@Composable
fun Switch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier.width(32.dp).height(18.dp),
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    if (myColors.isAeroTheme) {
        val switchShape = CircleShape
        val track = if (checked) {
            myColors.primaryButtonGradient
        } else if (myColors.isAeroDarkTheme) {
            Brush.verticalGradient(listOf(Color(0xFF34495D), Color(0xFF202F3F)))
        } else {
            Brush.verticalGradient(listOf(Color(0xFFEAF2F8), Color(0xFFBFCFDC)))
        }
        Box(
            modifier
                .clip(switchShape)
                .background(track)
                .border(1.dp, Color(0xFF8CA8C4), switchShape)
                .ifThen(!enabled) { alpha(0.5f) }
                .toggleable(
                    value = checked,
                    onValueChange = onCheckedChange,
                    enabled = enabled,
                    role = Role.Switch,
                    interactionSource = interactionSource,
                    indication = null,
                )
                .padding(2.dp)
                .fillMaxSize()
        ) {
            val knobAlignment by animateFloatAsState(if (checked) 1f else -1f)
            Box(
                Modifier
                    .fillMaxHeight()
                    .aspectRatio(1f, true)
                    .align(BiasAlignment(knobAlignment, 0f))
                    .shadow(2.dp, CircleShape, ambientColor = myColors.shadowColor, spotColor = myColors.shadowColor)
                    .clip(CircleShape)
                    .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFDCE7EF))))
                    .border(1.dp, Color(0xFF9AAEBF), CircleShape)
                    .aeroGlassBevel(CircleShape)
            )
        }
        return
    }
    val trackBrush = if (checked) {
        SolidColor(myColors.primary)
    } else {
        SolidColor(if (myColors.isLight) Color(0xFFD1D1D6) else Color(0xFF5A5A5A))
    }
    Box(
        modifier
            .clip(CircleShape)
            .ifThen(!enabled) {
                alpha(0.5f)
            }
            .background(trackBrush)
            .toggleable(
                value = checked,
                onValueChange = onCheckedChange,
                enabled = enabled,
                role = Role.Switch,
                interactionSource = interactionSource,
                indication = null
            )
            .padding(2.dp)
            .fillMaxSize()
    ) {
        val knobAlignment by animateFloatAsState(if (checked) 1f else -1f)
        Box(
            Modifier
                .fillMaxHeight()
                .aspectRatio(1f, true)
                .align(BiasAlignment(knobAlignment, 0f))
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}
