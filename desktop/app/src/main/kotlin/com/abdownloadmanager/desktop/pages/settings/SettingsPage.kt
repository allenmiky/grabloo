package com.abdownloadmanager.desktop.pages.settings

import com.abdownloadmanager.shared.util.ui.WithContentAlpha
import com.abdownloadmanager.desktop.window.custom.WindowIcon
import com.abdownloadmanager.desktop.window.custom.WindowTitle
import ir.amirab.util.compose.IconSource
import com.abdownloadmanager.shared.util.ui.widget.MyIcon
import com.abdownloadmanager.shared.util.ui.icon.MyIcons
import com.abdownloadmanager.shared.util.ui.myColors
import com.abdownloadmanager.shared.ui.widget.Handle
import com.abdownloadmanager.shared.ui.widget.Text
import com.abdownloadmanager.shared.ui.widget.ActionButton
import com.abdownloadmanager.shared.ui.widget.LoadingIndicator
import com.abdownloadmanager.shared.binarymanager.YtDlpUpdateState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.abdownloadmanager.shared.ui.configurable.RenderConfigurableGroup
import com.abdownloadmanager.resources.Res
import com.abdownloadmanager.shared.util.div
import com.abdownloadmanager.shared.util.ui.MultiplatformVerticalScrollbar
import com.abdownloadmanager.shared.util.ui.needScroll
import com.abdownloadmanager.shared.util.ui.theme.myShapes
import com.abdownloadmanager.shared.util.ui.theme.myTextSizes
import io.github.oikvpqya.compose.fastscroller.rememberScrollbarAdapter
import ir.amirab.util.compose.resources.myStringResource
import ir.amirab.util.ifThen
import com.abdownloadmanager.shared.ui.modifier.aeroSelectedRow
import com.abdownloadmanager.shared.ui.modifier.aeroGlassBevel

@Composable
private fun SideBar(
    settingsComponent: DesktopSettingsComponent,
    modifier: Modifier = Modifier,
) {
    val shape = myShapes.defaultRounded
    Column(
        modifier
            .fillMaxHeight()
            .border(1.dp, myColors.surface / 0.5f, shape)
            .clip(shape)
    ) {
//        var searchText by remember { mutableStateOf("") }
//        SearchBox(
//            searchText,
//            onTextChange = { searchText = it },
//            modifier = Modifier.height(38.dp),
//        )
        val collectAsState by settingsComponent.currentPage.collectAsState()
        for (i in settingsComponent.pages) {
            SideBarItem(
                icon = i.icon,
                name = i.name.rememberString(),
                isSelected = collectAsState == i,
                onClick = {
                    settingsComponent.setCurrentPage(i)
                }
            )
        }
    }
}

@Composable
private fun SideBarItem(icon: IconSource, name: String, isSelected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .height(IntrinsicSize.Max)
            .ifThen(isSelected) {
                if (myColors.isAeroTheme) aeroSelectedRow(myColors, RoundedCornerShape(4.dp))
                else background(myColors.onBackground / 0.05f)
            }
            .selectable(
                selected = isSelected,
                onClick = onClick
            )
    ) {
        Row(
            Modifier
                .padding(vertical = 8.dp)
                .padding(start = 16.dp)
                .padding(end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WithContentAlpha(if (isSelected) 1f else 0.75f) {
                MyIcon(
                    icon,
                    null,
                    Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    name,
                    Modifier.weight(1f),
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    fontSize = myTextSizes.lg,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 1,
                )
            }
        }
        AnimatedVisibility(
            isSelected,
            modifier = Modifier
                .align(Alignment.CenterStart),
            enter = scaleIn(),
            exit = scaleOut(),
        ) {
            Spacer(
                Modifier
                    .height(16.dp)
                    .width(3.dp)
                    .clip(
                        RoundedCornerShape(
                            topStart = 0.dp,
                            bottomStart = 0.dp,
                            bottomEnd = 12.dp,
                            topEnd = 12.dp,
                        )
                    )
                    .background(myColors.primary)
            )
        }
        if (isSelected) {
            listOf(
                Alignment.TopCenter,
                Alignment.BottomCenter,
            ).forEach {
                Spacer(
                    Modifier
                        .align(it)
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color.Transparent,
                                    myColors.onBackground / 0.1f,
                                    myColors.onBackground / 0.1f,
                                    Color.Transparent,
                                )
                            )
                        )
                )
            }
        }
    }
}

@Composable
fun SettingsPage(
    settingsComponent: DesktopSettingsComponent,
    onDismissRequest: () -> Unit,
) {
    WindowTitle(myStringResource(Res.string.settings))
//    WindowIcon(MyIcons.settings)
    WindowIcon(MyIcons.appIcon)
    Column {
        Spacer(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(myColors.surface)
        )
        Row {
            var sideBarWidth by remember { mutableStateOf(250.dp) }
            SideBar(
                settingsComponent,
                Modifier
                    .fillMaxHeight()
                    .width(sideBarWidth)
                    .padding(8.dp)
            )
            val currentConfigurables by settingsComponent.configurables.collectAsState()
            val currentSection by settingsComponent.currentPage.collectAsState()
            val ytDlpUpdateState by settingsComponent.ytDlpUpdateState.collectAsState()
            LaunchedEffect(currentSection) {
                if (currentSection == SettingSection.VideoEngine && ytDlpUpdateState == YtDlpUpdateState.Idle) {
                    settingsComponent.checkYtDlpUpdate()
                }
            }
            Handle(
                Modifier.width(5.dp).fillMaxHeight(),
                orientation = Orientation.Horizontal
            ) {
                sideBarWidth = (sideBarWidth + it).coerceIn(150.dp..300.dp)
            }
            AnimatedContent(currentSection) { section ->
                val scrollState = rememberScrollState()
                val scrollbarAdapter = rememberScrollbarAdapter(scrollState)
                Row {
                    Column(
                        Modifier
                            .weight(1f)
                            .verticalScroll(scrollState)
                            .padding(
                                horizontal = 8.dp,
                                vertical = 8.dp
                            ),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        if (section == SettingSection.VideoEngine) {
                            YtDlpSettingsPanel(settingsComponent, ytDlpUpdateState)
                        } else {
                            for (cfgGroup in currentConfigurables) {
                                RenderConfigurableGroup(
                                    cfgGroup,
                                    Modifier,
                                    itemPadding = PaddingValues(
                                        vertical = 8.dp,
                                        horizontal = 16.dp
                                    )
                                )
                            }
                        }
                    }
                    if (scrollbarAdapter.needScroll()) {
                        MultiplatformVerticalScrollbar(
                            adapter = scrollbarAdapter,
                            modifier = Modifier
                                .padding(vertical = 8.dp)
                                .padding(end = 2.dp),
                        )
                    }
                }
            }

        }
    }
}

@Composable
private fun YtDlpSettingsPanel(
    component: DesktopSettingsComponent,
    state: YtDlpUpdateState,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("yt-dlp Media Engine", fontSize = myTextSizes.xl)
        Text("Keeps video site support up to date.", color = myColors.dimText)

        when (state) {
            YtDlpUpdateState.Idle -> Text("Check for the installed and latest versions.")
            YtDlpUpdateState.Checking -> Row(verticalAlignment = Alignment.CenterVertically) {
                LoadingIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("Checking for updates…")
            }
            is YtDlpUpdateState.UpToDate -> Text("Installed: ${state.version} · Up to date", color = myColors.success)
            is YtDlpUpdateState.UpdateAvailable -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Installed: ${state.currentVersion}")
                Text("Latest: ${state.latestVersion}", color = myColors.primary)
            }
            is YtDlpUpdateState.Updating -> {
                val progress = state.progress
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (progress != null && progress.totalBytes > 0) {
                        LoadingIndicator(Modifier.size(20.dp), progress = progress.percent / 100f)
                    } else {
                        LoadingIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if ((progress?.totalBytes ?: 0L) > 0L) "Downloading yt-dlp… ${progress?.percent}%"
                        else "Preparing yt-dlp update…"
                    )
                }
            }
            is YtDlpUpdateState.Success -> Text("Updated successfully: ${state.version}", color = myColors.success)
            is YtDlpUpdateState.Error -> Text("Update failed: ${state.message}", color = myColors.error)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val isBusy = state == YtDlpUpdateState.Checking || state is YtDlpUpdateState.Updating
            ActionButton(
                text = "Check for Updates",
                onClick = component::checkYtDlpUpdate,
                enabled = !isBusy,
            )
            if (state is YtDlpUpdateState.UpdateAvailable || state is YtDlpUpdateState.Error) {
                ActionButton(
                    text = "Update Now",
                    onClick = component::updateYtDlp,
                    enabled = !isBusy,
                )
            }
        }
    }
}



