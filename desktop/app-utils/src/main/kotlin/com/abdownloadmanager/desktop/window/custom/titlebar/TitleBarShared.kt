package com.abdownloadmanager.desktop.window.custom.titlebar

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.onClick
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.abdownloadmanager.desktop.window.custom.TitlePosition
import com.abdownloadmanager.desktop.window.custom.isWindowFocused
import com.abdownloadmanager.desktop.window.custom.titlebar.windows.WindowsSystemButtons
import com.abdownloadmanager.shared.ui.widget.Text
import com.abdownloadmanager.shared.util.ui.WithContentAlpha
import com.abdownloadmanager.shared.util.ui.WithContentColor
import com.abdownloadmanager.shared.util.ui.myColors
import com.abdownloadmanager.shared.util.ui.theme.myTextSizes
import ir.amirab.util.ifThen

@Composable
internal fun CommonTitleBarContent(
    modifier: Modifier,
    title: String,
    windowIcon: Painter?,
    titlePosition: TitlePosition,
    start: @Composable (() -> Unit)?,
    end: @Composable (() -> Unit)?
) {
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .onClick {
//                         capture pointer
                }
                .fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.width(16.dp))
            windowIcon?.let {
                WithContentAlpha(1f) {
                    Image(it, null, Modifier.size(16.dp))
                }
                Spacer(Modifier.width(8.dp))
            }
        }
        if (!titlePosition.afterStart) {
            Title(
                modifier = Modifier
                    .ifThen(titlePosition.centered) {
                        weight(1f)
                            .ifThen(start == null) {
                                wrapContentWidth()
                            }
                    }
                    .padding(titlePosition.padding),
                title = title
            )
        }
        start?.let {
            Row(
                Modifier
            ) {
                start()
                Spacer(Modifier.width(8.dp))
            }
        }
        if (titlePosition.afterStart) {
            Title(
                modifier = Modifier
                    .weight(1f)
                    .ifThen(titlePosition.centered) {
                        wrapContentWidth()
                    }
                    .padding(titlePosition.padding),
                title = title
            )
        }
        if (!titlePosition.centered && !titlePosition.afterStart) {
            Spacer(Modifier.weight(1f))
        }
        end?.let {
            Row(
                Modifier
            ) {
                end()
                Spacer(Modifier.width(8.dp))
            }
        }
    }
}

@Composable
fun Title(
    modifier: Modifier, title: String,
) {
    val isWindowFocused = isWindowFocused()
    WithContentColor(myColors.onBackground) {
        WithContentAlpha(
            animateFloatAsState(
                if (isWindowFocused) 1f else 0.5f
            ).value
        ) {
            Text(
                title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = myTextSizes.base,
                modifier = Modifier
                    .then(modifier)
            )
        }
    }
}

@Composable
internal fun CommonRenderTitleBar(
    modifier: Modifier,
    titleBar: TitleBar,
    title: String,
    windowIcon: Painter? = null,
    titlePosition: TitlePosition,
    start: (@Composable () -> Unit)?,
    end: (@Composable () -> Unit)?,
    onRequestClose: () -> Unit,
    onRequestMinimize: (() -> Unit)?,
    onRequestToggleMaximize: (() -> Unit)?,
) {
    // Flat themes and Kuro Akane drop the platform (mac style) traffic lights and use the square
    // Windows 10 controls on the right, matching their sharp surfaces.
    val useWindowsButtons = myColors.isFlatTheme || myColors.isAnimeTheme
    val systemButtonsAtFirst = if (useWindowsButtons) false else titleBar.systemButtonsPosition.isLeft

    Row(
        modifier
            .height(titleBar.titleBarHeight)
            .background(myColors.titleBarBackground),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (systemButtonsAtFirst) {
            RenderTitleBarSystemButtons(
                titleBar = titleBar,
                useWindowsButtons = useWindowsButtons,
                onRequestClose = onRequestClose,
                onRequestMinimize = onRequestMinimize,
                onRequestToggleMaximize = onRequestToggleMaximize,
            )
        }
        titleBar.RenderTitleBarContent(
            title = title,
            titlePosition = titlePosition,
            modifier = Modifier.weight(1f),
            windowIcon = windowIcon,
            start = start,
            end = end
        )
        if (!systemButtonsAtFirst) {
            RenderTitleBarSystemButtons(
                titleBar = titleBar,
                useWindowsButtons = useWindowsButtons,
                onRequestClose = onRequestClose,
                onRequestMinimize = onRequestMinimize,
                onRequestToggleMaximize = onRequestToggleMaximize,
            )
        }
    }
}

@Composable
private fun RenderTitleBarSystemButtons(
    titleBar: TitleBar,
    useWindowsButtons: Boolean,
    onRequestClose: () -> Unit,
    onRequestMinimize: (() -> Unit)?,
    onRequestToggleMaximize: (() -> Unit)?,
) {
    if (useWindowsButtons) {
        WindowsSystemButtons(
            onRequestClose = onRequestClose,
            onRequestMinimize = onRequestMinimize,
            onToggleMaximize = onRequestToggleMaximize,
            buttons = listOf(
                SystemButtonType.Minimize,
                SystemButtonType.Maximize,
                SystemButtonType.Close,
            ),
        )
    } else {
        titleBar.RenderSystemButtons(
            onRequestClose = onRequestClose,
            onRequestMinimize = onRequestMinimize,
            onToggleMaximize = onRequestToggleMaximize,
        )
    }
}
