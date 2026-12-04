package com.abdownloadmanager.shared.ui.modifier

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.abdownloadmanager.shared.util.ui.MyColors

fun Modifier.aeroGlassButton(
    isPrimary: Boolean,
    colors: MyColors,
    shape: Shape = RoundedCornerShape(4.dp),
    enabled: Boolean = true,
    hovered: Boolean = false,
): Modifier = this
    .heightIn(min = 32.dp)
    .clip(shape)
    .background(if (isPrimary) colors.primaryButtonGradient else colors.secondaryButtonGradient)
    .alpha(if (enabled) 1f else 0.55f)
    .drawBehind {
        if (hovered && enabled) drawRect(Color.White.copy(alpha = 0.12f))
    }
    .drawWithContent {
        drawContent()
        val inset = 1.dp.toPx()
        drawRoundRect(
            color = Color.White.copy(alpha = if (isPrimary) 0.35f else 0.75f),
            topLeft = Offset(inset, inset),
            size = Size(size.width - inset * 2, size.height - inset * 2),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            style = Stroke(width = inset),
        )
    }
    .border(1.dp, if (isPrimary) Color(0xFF105A9E) else Color(0xFF8CA8C4), shape)

fun Modifier.aeroRecessedField(
    colors: MyColors,
    shape: Shape = RoundedCornerShape(4.dp),
): Modifier = this
    .clip(shape)
    .background(
        if (colors.isAeroDarkTheme) {
            Brush.verticalGradient(listOf(Color(0xFF263A4D), Color(0xFF1B2B3A)))
        } else {
            Brush.verticalGradient(listOf(Color.White, Color(0xFFEAF4FC)))
        }
    )
    .drawWithContent {
        drawContent()
        drawLine(
            color = Color(0xFF0C365C).copy(alpha = 0.12f),
            start = Offset(1.dp.toPx(), 1.dp.toPx()),
            end = Offset(size.width - 1.dp.toPx(), 1.dp.toPx()),
            strokeWidth = 1.dp.toPx(),
        )
    }
    .border(1.dp, Color(0xFF8CA8C4), shape)

fun Modifier.aeroGlassPill(
    colors: MyColors,
    tint: Color,
    shape: Shape = RoundedCornerShape(4.dp),
    gradient: Brush? = null,
    borderColor: Color = tint.copy(alpha = 0.85f),
): Modifier = this
    .clip(shape)
    .background(gradient ?: Brush.verticalGradient(listOf(tint.copy(alpha = 0.40f), tint, tint.copy(alpha = 0.82f))))
    .drawBehind {
        // Top-half soft gloss sheen (fill only, no stroke) — drawn BEFORE content
        val topHalfHeight = (size.height * 0.5f).coerceAtLeast(0f)
        drawRoundRect(
            brush = Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.04f))
            ),
            topLeft = Offset.Zero,
            size = Size(size.width, topHalfHeight),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
        )
        // Subtle inner bevel stroke around outer edge only (inset by 1dp), never cutting across center
        val inset = 1.dp.toPx()
        drawRoundRect(
            color = Color.White.copy(alpha = 0.25f),
            topLeft = Offset(inset, inset),
            size = Size(size.width - inset * 2, size.height - inset * 2),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            style = Stroke(width = inset),
        )
    }
    .drawWithContent {
        drawContent()
    }
    .border(1.dp, borderColor, shape)

fun Modifier.aeroGlassBevel(shape: Shape = RoundedCornerShape(4.dp)): Modifier =
    drawWithContent {
        drawContent()
        drawRoundRect(
            color = Color.White.copy(alpha = 0.55f),
            topLeft = Offset(1.dp.toPx(), 1.dp.toPx()),
            size = Size(size.width - 2.dp.toPx(), size.height - 2.dp.toPx()),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            style = Stroke(1.dp.toPx()),
        )
    }

fun Modifier.aeroSelectedRow(
    colors: MyColors,
    shape: Shape = RoundedCornerShape(4.dp),
): Modifier = this
    .clip(shape)
    .background(colors.aeroSelectionGradient)
    .aeroGlassBevel(shape)
    .border(1.dp, colors.aeroSelectionBorder, shape)

fun Modifier.aeroWindowChrome(colors: MyColors): Modifier =
    background(colors.titleBarBackground)
        .border(1.dp, colors.aeroSelectionBorder, RectangleShape)
        .aeroGlassBevel(RectangleShape)
