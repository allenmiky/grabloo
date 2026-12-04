package com.abdownloadmanager.desktop.pages.singleDownloadPage

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import com.abdownloadmanager.desktop.pages.singleDownloadPage.SingleDownloadPageSections.*
import com.abdownloadmanager.resources.Res
import com.abdownloadmanager.shared.singledownloadpage.SingleDownloadPagePropertyItem
import com.abdownloadmanager.shared.ui.configurable.ConfigurableUiProps
import com.abdownloadmanager.shared.ui.configurable.RenderConfigurable
import com.abdownloadmanager.shared.ui.widget.*
import com.abdownloadmanager.shared.ui.widget.table.customtable.CellSize
import com.abdownloadmanager.shared.ui.widget.table.customtable.Table
import com.abdownloadmanager.shared.ui.widget.table.customtable.TableCell
import com.abdownloadmanager.shared.ui.widget.table.customtable.TableState
import com.abdownloadmanager.shared.util.LocalSizeUnit
import com.abdownloadmanager.shared.util.LocalSpeedUnit
import com.abdownloadmanager.shared.util.convertPositiveSizeToHumanReadable
import com.abdownloadmanager.shared.util.convertPositiveSpeedToHumanReadable
import com.abdownloadmanager.shared.util.div
import com.abdownloadmanager.shared.util.downloaderror.DownloadErrorReason
import com.abdownloadmanager.shared.util.ui.*
import com.abdownloadmanager.shared.util.ui.icon.MyIcons
import com.abdownloadmanager.shared.util.ui.theme.myShapes
import com.abdownloadmanager.shared.util.ui.theme.mySpacings
import com.abdownloadmanager.shared.util.ui.theme.myTextSizes
import com.abdownloadmanager.shared.ui.modifier.aeroRecessedField
import com.abdownloadmanager.shared.ui.modifier.aeroGlassPill
import com.abdownloadmanager.shared.util.ui.widget.MyIcon
import ir.amirab.downloader.downloaditem.DownloadJobStatus
import ir.amirab.downloader.monitor.*
import ir.amirab.downloader.part.PartDownloadStatus
import ir.amirab.downloader.utils.ExceptionUtils
import ir.amirab.util.compose.IconSource
import ir.amirab.util.compose.StringSource
import ir.amirab.util.compose.asStringSource
import ir.amirab.util.compose.resources.myStringResource
import ir.amirab.util.ifThen

enum class SingleDownloadPageSections(
    val title: StringSource,
    val icon: IconSource,
) {
    Info(
        Res.string.info.asStringSource(),
        MyIcons.info
    ),
    Settings(
        Res.string.speed.asStringSource(),
        MyIcons.fast,
    ),
    OnCompletion(
        Res.string.on_completion.asStringSource(),
        MyIcons.flag
    ),
}

private val tabs = entries.toList()

@Composable
fun ProgressDownloadPage(
    singleDownloadComponent: DesktopSingleDownloadComponent,
    itemState: ProcessingDownloadItemState
) {
    var selectedTab by remember { mutableStateOf(Info) }
    val showPartInfo by singleDownloadComponent.showPartInfo.collectAsState()
    val setShowPartInfo = singleDownloadComponent::setShowPartInfo
    val downloadHasError by singleDownloadComponent.lastError.collectAsState()
    val resizingState = LocalSingleDownloadPageSizing.current
    val horizontalPadding = 16.dp

    LaunchedEffect(resizingState.resizingPartInfo) {
        if (resizingState.partInfoHeight <= 0.dp) {
            setShowPartInfo(false)
        }
    }
    Column(
        Modifier.fillMaxSize()
    ) {
        Column(
            Modifier
                .clip(myShapes.defaultRounded)
                .padding(1.dp),
        ) {
            //tabs
            MyTabRow {
                for (tab in tabs) {
                    MyTab(
                        selected = tab == selectedTab,
                        onClick = {
                            selectedTab = tab
                        },
                        icon = tab.icon,
                        title = tab.title,
                    )
                }
            }
            val scrollState = rememberScrollState()
            //info / settings ...
            val tabContentModifier = Modifier

            Spacer(Modifier.fillMaxWidth().height(1.dp).background(myColors.surface))
            Box(
                Modifier
                    .height(150.dp)
                    .background(myColors.background)
                    .verticalScroll(scrollState)
            ) {
                when (selectedTab) {
                    Info -> RenderInfo(
                        tabContentModifier,
                        horizontalPadding,
                        singleDownloadComponent,
                    )

                    Settings -> RenderSettings(
                        modifier = tabContentModifier.padding(end = 12.dp),
                        horizontalPadding = horizontalPadding,
                        singleDownloadComponent = singleDownloadComponent,
                    )

                    OnCompletion -> RenderOnCompletion(
                        modifier = tabContentModifier.padding(end = 12.dp),
                        horizontalPadding = horizontalPadding,
                        singleDownloadComponent = singleDownloadComponent,
                    )
                }
                MultiplatformVerticalScrollbar(
                    adapter = rememberScrollbarAdapter(scrollState),
                    modifier = Modifier.matchParentSize().wrapContentWidth(Alignment.End),
                )
            }
        }
        Spacer(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(myColors.onBackground / 0.15f)
        )
        Column(
            Modifier
                .weight(1f)
                .background(myColors.surface / 0.5f)
        ) {
            Column(
                Modifier
                    .padding(horizontal = horizontalPadding)
            ) {
                val isConnecting = isConnectingStage(itemState)
                Spacer(Modifier.size(8.dp))
                DownloadStatusTagRow(itemState)
                Spacer(Modifier.size(6.dp))
                if (isConnecting) {
                    RenderConnectingBar(itemState)
                }
                if (!isConnecting || (itemState.percent ?: 0) > 0) {
                    if (isConnecting) {
                        Spacer(Modifier.size(4.dp))
                    }
                    RenderProgressBar(itemState)
                }
                if (itemState.parts.isNotEmpty()) {
                    Spacer(Modifier.size(3.dp))
                    RenderParts(
                        itemState.parts,
                        Modifier
                            .height(if (myColors.isAeroTheme) 5.dp else 3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(myColors.onBackground / 15)
                    )
                }
                Spacer(Modifier.size(8.dp))
                RenderActions(
                    itemState = itemState,
                    singleDownloadComponent = singleDownloadComponent,
                    showingPartInfo = showPartInfo,
                    onRequestShowPartInfo = setShowPartInfo,
                    downloadErrorReason = downloadHasError,
                    onRequestShowDownloadError = singleDownloadComponent::openDownloadErrorPage
                )
                Spacer(Modifier.size(8.dp))
            }
            if (showPartInfo) {
                RenderPartInfo(
                    modifier = Modifier.weight(1f),
                    itemState = itemState,
                    horizontalPadding = horizontalPadding,
                )
            }
        }
    }
}


@Composable
private fun RenderSettings(
    modifier: Modifier,
    horizontalPadding: Dp,
    singleDownloadComponent: DesktopSingleDownloadComponent,
) {
    Column(modifier) {
        for (configurable in singleDownloadComponent.settings) {
            RenderConfigurable(
                configurable,
                ConfigurableUiProps(
                    modifier = Modifier
                        // I'm using Configurable object which their renderer by default uses 8.dp, we want 16.dp, so I only add 8.dp here 16-8 == 8
                        // I may improve this later
                        .padding(horizontal = (horizontalPadding - 8.dp).coerceAtLeast(0.dp))
                )
            )
        }
    }
}

@Composable
private fun RenderOnCompletion(
    modifier: Modifier,
    horizontalPadding: Dp,
    singleDownloadComponent: DesktopSingleDownloadComponent,
) {
    Column(modifier) {
        for (configurable in singleDownloadComponent.onCompletion) {
            RenderConfigurable(
                configurable, ConfigurableUiProps(
                    modifier = Modifier
                        // I'm using Configurable object which their renderer by default uses 8.dp, we want 16.dp, so I only add 8.dp here 16-8 == 8
                        // I may improve this later
                        .padding(horizontal = (horizontalPadding - 8.dp).coerceAtLeast(0.dp))
                )
            )
        }
    }
}


private data class DownloadStageTag(
    val label: String,
    val color: Color,
)

private fun isConnectingStage(itemState: ProcessingDownloadItemState): Boolean {
    if (itemState.status !is DownloadJobStatus.IsActive) return false
    if (itemState.status is DownloadJobStatus.PreparingFile) return false
    val processText = itemState.processStatusText
    if (processText != null && processText.startsWith("Seeding", ignoreCase = true)) return false
    val hasReceivingPart = itemState.parts.any { it.status == PartDownloadStatus.ReceivingData }
    return itemState.speed <= 0L && !hasReceivingPart
}

@Composable
private fun resolveDownloadStageTag(itemState: ProcessingDownloadItemState): DownloadStageTag {
    val status = itemState.status
    val processText = itemState.processStatusText
    val hasReceivingPart = itemState.parts.any { it.status == PartDownloadStatus.ReceivingData }
    return when (status) {
        is DownloadJobStatus.Finished -> DownloadStageTag(
            label = myStringResource(Res.string.finished),
            color = myColors.success,
        )
        is DownloadJobStatus.PreparingFile -> DownloadStageTag(
            label = "Preparing",
            color = myColors.info,
        )
        is DownloadJobStatus.Retrying -> DownloadStageTag(
            label = "Retrying",
            color = myColors.error,
        )
        is DownloadJobStatus.Canceled -> if (ExceptionUtils.isNormalCancellation(status.e)) {
            DownloadStageTag(
                label = "Paused",
                color = myColors.warning,
            )
        } else {
            DownloadStageTag(
                label = "Error",
                color = myColors.error,
            )
        }
        DownloadJobStatus.IDLE -> DownloadStageTag(
            label = if (itemState.isWaiting) "Waiting" else myStringResource(Res.string.idle),
            color = myColors.warning,
        )
        DownloadJobStatus.Resuming,
        DownloadJobStatus.Downloading -> when {
            processText != null && processText.startsWith("Seeding", ignoreCase = true) -> DownloadStageTag(
                label = "Seeding",
                color = myColors.info,
            )
            itemState.speed > 0L || hasReceivingPart -> DownloadStageTag(
                label = myStringResource(Res.string.downloading),
                color = myColors.success,
            )
            processText != null && processText.contains("Fetching", ignoreCase = true) -> DownloadStageTag(
                label = "Fetching Metadata",
                color = myColors.warning,
            )
            processText != null && processText.startsWith("Loading", ignoreCase = true) -> DownloadStageTag(
                label = "Loading",
                color = myColors.warning,
            )
            else -> DownloadStageTag(
                label = myStringResource(Res.string.connecting),
                color = myColors.warning,
            )
        }
    }
}

@Composable
private fun RenderConnectingBar(itemState: ProcessingDownloadItemState) {
    val processText = itemState.processStatusText
    val hasConnectingPart = itemState.parts.any { it.status == PartDownloadStatus.Connecting }
    val stageFraction = when {
        processText?.startsWith("Loading", ignoreCase = true) == true -> 0.25f
        processText?.contains("Fetching", ignoreCase = true) == true -> 0.45f
        hasConnectingPart -> 0.70f
        else -> 0.35f
    }
    val animatedFraction by animateFloatAsState(
        targetValue = stageFraction,
        animationSpec = tween(300, easing = FastOutSlowInEasing),
    )
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(3.dp))
            .height(4.dp)
            .background(myColors.warning / 20)
    ) {
        Box(
            Modifier
                .background(myColors.warningGradient)
                .fillMaxHeight()
                .fillMaxWidth(animatedFraction)
        )
    }
}

@Composable
private fun DownloadStatusTagRow(itemState: ProcessingDownloadItemState) {
    val tag = resolveDownloadStageTag(itemState)
    val tagShape = RoundedCornerShape(4.dp)
    val speedUnit = LocalSpeedUnit.current
    val summaryText = buildString {
        itemState.percent?.let {
            append("$it%")
        }
        if (itemState.status is DownloadJobStatus.IsActive) {
            if (isNotEmpty()) append(" · ")
            append(convertPositiveSpeedToHumanReadable(itemState.speed, speedUnit))
        }
    }
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .ifThen(myColors.isAeroTheme) { aeroGlassPill(myColors, tag.color, tagShape) }
                .ifThen(!myColors.isAeroTheme) {
                    clip(tagShape)
                        .background(tag.color / 14)
                        .border(1.dp, tag.color / 35, tagShape)
                }
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val isError = tag.color == myColors.error
            val dotColor = if (isError) {
                if (myColors.isLight) Color(0xFFD93025) else Color(0xFFFF5C66)
            } else {
                tag.color
            }
            val textColor = if (isError) {
                if (myColors.isLight) Color(0xFF8A1C1C) else Color(0xFFFFD6D9)
            } else {
                tag.color
            }
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = tag.label,
                fontSize = myTextSizes.xs,
                fontWeight = FontWeight.Medium,
                color = textColor,
                maxLines = 1,
            )
        }
        Spacer(Modifier.weight(1f))
        if (summaryText.isNotEmpty()) {
            Text(
                text = summaryText,
                fontSize = myTextSizes.xs,
                color = myColors.dimText,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun RenderProgressBar(itemState: IDownloadItemState) {
    val progress = when (itemState) {
        is CompletedDownloadItemState -> 100
        is ProcessingDownloadItemState -> when (val status = itemState.status) {
            is DownloadJobStatus.PreparingFile -> status.percent
            else -> itemState.percent
        }
    }?.let {
        (it / 100f).coerceIn(0f, 1f)
    }

    val status = itemState.statusOrFinished()
    val processingState = itemState as? ProcessingDownloadItemState
    val hasReceivingPart = processingState?.parts?.any {
        it.status == PartDownloadStatus.ReceivingData
    } == true
    val isReceivingData = status is DownloadJobStatus.IsActive &&
        ((processingState?.speed ?: 0L) > 0L || hasReceivingPart)
    val isSeeding = processingState?.processStatusText?.startsWith("Seeding", ignoreCase = true) == true

    val background = when (status) {
        is DownloadJobStatus.Finished -> myColors.successGradient
        is DownloadJobStatus.Canceled -> if (ExceptionUtils.isNormalCancellation(status.e)) {
            myColors.warningGradient
        } else {
            myColors.errorGradient
        }

        DownloadJobStatus.IDLE -> myColors.warningGradient
        is DownloadJobStatus.Retrying -> myColors.errorGradient
        DownloadJobStatus.Finished -> myColors.successGradient
        is DownloadJobStatus.PreparingFile -> myColors.infoGradient
        DownloadJobStatus.Resuming,
        DownloadJobStatus.Downloading -> when {
            progress == 1f -> myColors.successGradient
            isSeeding -> myColors.infoGradient
            isReceivingData -> myColors.primaryGradient
            else -> myColors.warningGradient
        }
    }

    val aeroProgressFill = if (myColors.isAeroTheme) {
        when (status) {
            is DownloadJobStatus.Finished -> Brush.verticalGradient(
                0.0f to Color(0xFF6BE57E),
                0.48f to Color(0xFF2EB844),
                0.50f to Color(0xFF1E9B33),
                1.0f to Color(0xFF3AD152)
            )
            is DownloadJobStatus.Canceled -> if (ExceptionUtils.isNormalCancellation(status.e)) {
                myColors.warningGradient
            } else {
                myColors.errorGradient
            }
            DownloadJobStatus.IDLE -> myColors.warningGradient
            is DownloadJobStatus.Retrying -> myColors.errorGradient
            DownloadJobStatus.Finished -> Brush.verticalGradient(
                0.0f to Color(0xFF6BE57E),
                0.48f to Color(0xFF2EB844),
                0.50f to Color(0xFF1E9B33),
                1.0f to Color(0xFF3AD152)
            )
            is DownloadJobStatus.PreparingFile -> myColors.infoGradient
            DownloadJobStatus.Resuming,
            DownloadJobStatus.Downloading -> when {
                progress == 1f -> Brush.verticalGradient(
                    0.0f to Color(0xFF6BE57E),
                    0.48f to Color(0xFF2EB844),
                    0.50f to Color(0xFF1E9B33),
                    1.0f to Color(0xFF3AD152)
                )
                isSeeding -> myColors.infoGradient
                isReceivingData -> myColors.primaryGradient
                else -> myColors.warningGradient
            }
        }
    } else {
        background
    }

    Box(
        Modifier
            .fillMaxWidth()
            .height(if (myColors.isAeroTheme) 8.dp else 5.dp)
            .let {
                if (myColors.isAeroTheme) it.aeroRecessedField(myColors, RoundedCornerShape(3.dp))
                else it.clip(RoundedCornerShape(3.dp)).background(myColors.onBackground / 15)
            }
    ) {
        if (progress != null && progress > 0f) {
            Box(
                Modifier
                    .background(aeroProgressFill)
                    .fillMaxHeight()
                    .fillMaxWidth(
                        animateFloatAsState(
                            progress,
                            tween(300, easing = FastOutSlowInEasing)
                        ).value
                    )
            ) {
                if (progress == 1f) {
                    MyIcon(
                        MyIcons.check,
                        null,
                        Modifier
                            .padding(1.dp)
                            .clip(CircleShape)
                            .background(myColors.onBackground)
                            .padding(1.dp)
                            .fillMaxHeight()
                            .align(Alignment.CenterEnd),
                        tint = myColors.background,
                    )
                }
            }
        }
    }
}

@Composable
private fun RenderPartInfo(
    modifier: Modifier,
    itemState: ProcessingDownloadItemState,
    horizontalPadding: Dp,
) {
    Column(modifier) {
        val singleDownloadPageSizing = LocalSingleDownloadPageSizing.current
        val mutableInteractionSource = remember { MutableInteractionSource() }
        val isDraggingHandle by mutableInteractionSource.collectIsDraggedAsState()
        LaunchedEffect(isDraggingHandle) {
            singleDownloadPageSizing.resizingPartInfo = isDraggingHandle
        }
        Column(
            Modifier.weight(1f)
        ) {
            Box(
                Modifier.weight(1f)
            ) {
                val (onlyActiveParts, setOnlyActiveParts) = rememberSaveable {
                    mutableStateOf(true)
                }
                val listToShow = remember(itemState, onlyActiveParts) {
                    itemState.parts
                        .let { parts ->
                            if (onlyActiveParts) {
                                parts.filter {
                                    when (it.status) {
                                        is PartDownloadStatus.Canceled -> true
                                        PartDownloadStatus.Completed -> false
                                        PartDownloadStatus.IDLE -> false
                                        PartDownloadStatus.ReceivingData -> true
                                        PartDownloadStatus.Connecting -> true
                                    }
                                }
                            } else {
                                parts
                            }
                        }
                        .withIndex()
                        .toList()
                }
                val processStatusText = itemState.processStatusText
                if (processStatusText != null && itemState.parts.isEmpty()) {
                    ProcessStatusPanel(
                        processStatusText = processStatusText,
                        itemState = itemState,
                        horizontalPadding = horizontalPadding,
                    )
                } else {
                    Table(
                        list = listToShow,
                        key = {
                            it.value.id
                        },
                        modifier = Modifier
                            .fillMaxSize(),
                        wrapHeader = {
                            WithContentAlpha(0.75f) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = horizontalPadding)
                                        .padding(vertical = 4.dp)
                                ) {
                                    it()
                                }
                            }
                        },
                        tableState = remember {
                            TableState(
                                cells = PartInfoCells.all()
                            )
                        },
                        wrapItem = { _, _, content ->
                            WithContentAlpha(1f) {
                                val interactionSource = remember { MutableInteractionSource() }
                                val isHovered by interactionSource.collectIsHoveredAsState()
                                Box(
                                    Modifier
                                        .padding(horizontal = horizontalPadding)
                                        .hoverable(interactionSource)
                                        .background(
                                            if (isHovered) myColors.onSurface / 10
                                            else Color.Transparent
                                        )
                                ) {
                                    content()
                                }
                            }
                        }
                    ) { cell, it ->
                        when (cell) {
                            PartInfoCells.Number -> {
                                SimpleCellText("${it.index + 1}")
                            }
    
                            PartInfoCells.Status -> {
                                SimpleCellText(prettifyStatus(it.value.status).rememberString())
                            }
    
                            PartInfoCells.Downloaded -> {
                                SimpleCellText(
                                    convertPositiveSizeToHumanReadable(
                                        it.value.howMuchProceed,
                                        LocalSizeUnit.current
                                    ).rememberString()
                                )
                            }
    
                            PartInfoCells.Total -> {
                                SimpleCellText(
                                    it.value.length?.let { length ->
                                        convertPositiveSizeToHumanReadable(length, LocalSizeUnit.current).rememberString()
                                    } ?: myStringResource(Res.string.unknown),
                                )
                            }
                        }
                    }
                    if (listToShow.isEmpty()) {
                        val emptyHint = when {
                            itemState.parts.isEmpty() && itemState.status is DownloadJobStatus.IsActive ->
                                "${myStringResource(Res.string.connecting)}..."
                            onlyActiveParts && itemState.parts.isNotEmpty() -> {
                                val allDone = itemState.parts.all { it.status == PartDownloadStatus.Completed }
                                val label = if (allDone) Res.string.finished else Res.string.idle
                                "${itemState.parts.size} · ${myStringResource(label)}"
                            }
                            else -> null
                        }
                        if (emptyHint != null) {
                            WithContentAlpha(0.55f) {
                                Text(
                                    text = emptyHint,
                                    fontSize = myTextSizes.sm,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .padding(horizontal = horizontalPadding),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    if (useIsInDebugMode()) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(bottom = 8.dp, end = 8.dp)
                                .onClick { setOnlyActiveParts(!onlyActiveParts) },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Only Actives")
                            Spacer(Modifier.width(4.dp))
                            CheckBox(onlyActiveParts, { setOnlyActiveParts(it) })
                        }
                    }
                }
            }
        }
        Handle(
            Modifier.fillMaxWidth().height(8.dp),
            orientation = Orientation.Vertical,
            interactionSource = mutableInteractionSource
        ) {
            singleDownloadPageSizing.partInfoHeight += it
        }
    }
}

private fun prettifyStatus(status: PartDownloadStatus): StringSource {
    return when (status) {
        is PartDownloadStatus.Canceled -> Res.string.disconnected
        PartDownloadStatus.IDLE -> Res.string.idle
        PartDownloadStatus.Completed -> Res.string.finished
        PartDownloadStatus.ReceivingData -> Res.string.downloading
        PartDownloadStatus.Connecting -> Res.string.connecting
    }.asStringSource()
}

@Composable
private fun SimpleCellText(text: String) {
    Text(text, fontSize = myTextSizes.base, maxLines = 1)
}

/**
 * yt-dlp runs as an external process and never reports parts, so the parts table is nothing but an
 * empty header for the whole download. this fills that area with the stage the process is in plus
 * the overall numbers, so the panel shows what is happening instead of looking stuck.
 */
@Composable
private fun ProcessStatusPanel(
    processStatusText: String,
    itemState: ProcessingDownloadItemState,
    horizontalPadding: Dp,
) {
    val sizeUnit = LocalSizeUnit.current
    val total = itemState.contentLength.takeIf { it > 0 }
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = horizontalPadding)
            .padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            processStatusText,
            fontSize = myTextSizes.base,
            maxLines = 1,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            buildString {
                append(convertPositiveSizeToHumanReadable(itemState.progress, sizeUnit).getString())
                if (total != null) {
                    append(" / ")
                    append(convertPositiveSizeToHumanReadable(total, sizeUnit).getString())
                }
                if (itemState.percent != null) {
                    append(" (${itemState.percent}%)")
                }
            },
            fontSize = myTextSizes.sm,
            maxLines = 1,
            color = myColors.dimText,
        )
        Spacer(Modifier.height(10.dp))
        StageProgressBar(itemState.percent)
    }
}

@Composable
private fun StageProgressBar(percent: Int?) {
    if (percent != null && percent > 0) {
        Box(
            Modifier
                .fillMaxWidth(0.9f)
                .height(if (myColors.isAeroTheme) 8.dp else 6.dp)
                .let {
                    if (myColors.isAeroTheme) it.aeroRecessedField(myColors, RoundedCornerShape(3.dp))
                    else it.clip(RoundedCornerShape(3.dp)).background(myColors.onBackground / 15)
                }
        ) {
            val animatedProgress by animateFloatAsState(
                targetValue = (percent / 100f).coerceIn(0f, 1f),
                animationSpec = tween(150, easing = LinearEasing),
            )
            Box(
                Modifier
                    .background(
                        if (myColors.isAeroTheme) {
                            Brush.verticalGradient(
                                0.0f to Color(0xFF6BE57E),
                                0.48f to Color(0xFF2EB844),
                                0.50f to Color(0xFF1E9B33),
                                1.0f to Color(0xFF3AD152)
                            )
                        } else {
                            myColors.primaryGradient
                        }
                    )
                    .fillMaxHeight()
                    .fillMaxWidth(animatedProgress)
            )
        }
    } else {
        IndeterminateStageBar()
    }
}

@Composable
private fun IndeterminateStageBar() {
    Box(
        Modifier
            .fillMaxWidth(0.9f)
            .height(if (myColors.isAeroTheme) 8.dp else 6.dp)
            .let {
                if (myColors.isAeroTheme) it.aeroRecessedField(myColors, RoundedCornerShape(3.dp))
                else it.clip(RoundedCornerShape(3.dp)).background(myColors.onBackground / 15)
            }
    )
}

sealed class PartInfoCells : TableCell<IndexedValue<UiPart>> {
    data object Number : PartInfoCells() {
        override val id: String = "#"
        override val name: StringSource = "#".asStringSource()
        override val size: CellSize = CellSize.Fixed(32.dp)
    }

    data object Status : PartInfoCells() {
        override val id: String = "Status"
        override val name: StringSource = Res.string.status.asStringSource()
        override val size: CellSize = CellSize.Resizeable(100.dp..200.dp)
    }

    data object Downloaded : PartInfoCells() {
        override val id: String = "Downloaded"
        override val name: StringSource = Res.string.parts_info_downloaded_size.asStringSource()
        override val size: CellSize = CellSize.Resizeable(90.dp..200.dp)
    }

    data object Total : PartInfoCells() {
        override val id: String = "Total"
        override val name: StringSource = Res.string.parts_info_total_size.asStringSource()
        override val size: CellSize = CellSize.Resizeable(90.dp..200.dp)
    }

    companion object {
        fun all(): List<PartInfoCells> {
            return listOf(
                Number,
                Status,
                Downloaded,
                Total,
            )
        }
    }
}


@Composable
private fun RenderPropertyItem(propertyItem: SingleDownloadPagePropertyItem) {
    val title = propertyItem.name
    val value = propertyItem.value
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        WithContentAlpha(0.75f) {
            Text(
                text = "${title.rememberString()}:",
                modifier = Modifier.weight(0.3f),
                maxLines = 1,
                fontSize = myTextSizes.base
            )
        }
        WithContentAlpha(1f) {
            Text(
                text = value.rememberString(),
                modifier = Modifier
                    .basicMarquee(
                        iterations = Int.MAX_VALUE
                    )
                    .weight(0.7f),
                maxLines = 1,
                fontSize = myTextSizes.base,
                color = when (propertyItem.valueState) {
                    SingleDownloadPagePropertyItem.ValueType.Normal -> LocalContentColor.current
                    SingleDownloadPagePropertyItem.ValueType.Error -> myColors.error
                    SingleDownloadPagePropertyItem.ValueType.Success -> myColors.success
                }
            )
        }
    }
}

@Composable
private fun RenderInfo(
    modifier: Modifier,
    horizontalPadding: Dp,
    singleDownloadComponent: DesktopSingleDownloadComponent,
) {
    Column(
        modifier
            .padding(horizontal = horizontalPadding)
            .padding(top = 8.dp)
    ) {
        for (propertyItem in singleDownloadComponent.extraDownloadProgressInfo.collectAsState().value) {
            Spacer(Modifier.height(2.dp))
            RenderPropertyItem(propertyItem)
        }
    }
}

@Composable
private fun RenderActions(
    itemState: ProcessingDownloadItemState,
    singleDownloadComponent: DesktopSingleDownloadComponent,
    showingPartInfo: Boolean,
    onRequestShowPartInfo: (show: Boolean) -> Unit,
    downloadErrorReason: DownloadErrorReason?,
    onRequestShowDownloadError: () -> Unit,
) {
    Row {
        PartInfoButton(showingPartInfo, onRequestShowPartInfo)
        downloadErrorReason?.let {
            Spacer(Modifier.width(mySpacings.smallSpace))
            DownloadErrorInfoButton(
                downloadErrorReason = it,
                onClick = onRequestShowDownloadError,
            )
        }
        Spacer(Modifier.weight(1f))
        ToggleButton(
            itemState = itemState,
            toggle = singleDownloadComponent::toggle,
            pause = singleDownloadComponent::pause,
        )
        Spacer(Modifier.width(8.dp))
        CancelButton(
            cancel = singleDownloadComponent::cancel,
            icon = if (singleDownloadComponent.deletePartialFileOnDownloadCancellation.collectAsState().value) {
                MyIcons.stop
            } else {
                null
            },
        )
    }
}

@Composable
private fun PartInfoButton(
    showing: Boolean,
    onClick: (Boolean) -> Unit,
) {
    val partsInfoTitle = Res.string.parts_info.asStringSource()
    Tooltip(partsInfoTitle) {
        IconActionButton(
            onClick = {
                onClick(!showing)
            },
            contentDescription = partsInfoTitle,
            icon = if (showing) {
                MyIcons.up
            } else {
                MyIcons.down
            }
        )
    }
}

@Composable
private fun DownloadErrorInfoButton(
    downloadErrorReason: DownloadErrorReason,
    onClick: () -> Unit,
) {
    val description = downloadErrorReason.title.asStringSource()
    Tooltip(description) {
        IconActionButton(
            onClick = {
                onClick()
            },
            contentDescription = description,
            icon = MyIcons.question,
            contentColor = myColors.error,
        )
    }
}

@Composable
private fun SingleDownloadPageButton(
    onClick: () -> Unit,
    text: String,
    color: Color = LocalContentColor.current,
    icon: IconSource? = null,
) {
    ActionButton(
        text = text,
        modifier = Modifier.defaultMinSize(minWidth = 76.dp),
        start = {
            icon?.let {
                Row {
                    MyIcon(it, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                }
            }
        },
        contentPadding = PaddingValues(vertical = 4.dp, horizontal = 12.dp),
        contentColor = color,
        onClick = onClick,
    )
}

@Composable
private fun CancelButton(
    cancel: () -> Unit,
    icon: IconSource?,
) {
    SingleDownloadPageButton(
        {
            cancel()
        },
        icon = icon,
        text = myStringResource(Res.string.cancel)
    )
}

@Composable
private fun ToggleButton(
    itemState: ProcessingDownloadItemState,
    toggle: () -> Unit,
    pause: () -> Unit,
) {
    var showPromptOnNonePresumablePause by remember(itemState.status is DownloadJobStatus.IsActive) {
        mutableStateOf(false)
    }

    val isResumeSupported = itemState.supportResume == true
    val (icon, text) = when {
        itemState.canBeResumed() -> {
            MyIcons.resume to Res.string.resume
        }

        itemState.canBePaused() -> {
            MyIcons.pause to Res.string.pause
        }

        else -> return
    }

    Box {
        SingleDownloadPageButton(
            {
                if (isResumeSupported) {
                    toggle()
                } else {
                    if (itemState.status is DownloadJobStatus.IsActive) {
                        showPromptOnNonePresumablePause = true
                    } else {
                        toggle()
                    }
                }
            },
            icon = icon,
            text = myStringResource(text),
            color = if (isResumeSupported) {
                LocalContentColor.current
            } else {
                if (itemState.status is DownloadJobStatus.IsActive) {
                    myColors.error
                } else {
                    LocalContentColor.current
                }
            },
        )
        if (showPromptOnNonePresumablePause) {
            val shape = myShapes.defaultRounded
            val closePopup = {
                showPromptOnNonePresumablePause = false
            }
            Popup(
                popupPositionProvider = rememberMyComponentRectPositionProvider(
                    offset = DpOffset.Zero,
                    anchor = Alignment.TopEnd,
                    alignment = Alignment.TopStart,
                ),
                onDismissRequest = closePopup
            ) {
                Column(
                    Modifier
                        .clip(shape)
                        .border(2.dp, myColors.onBackground / 10, shape)
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    myColors.surface,
                                    myColors.background,
                                )
                            )
                        )
                        .padding(16.dp)
                        .widthIn(max = 140.dp)
                ) {
                    Text(buildAnnotatedString {
                        withStyle(SpanStyle(color = myColors.warning)) {
                            append("${myStringResource(Res.string.warning)}:\n")
                        }
                        append(myStringResource(Res.string.unsupported_resume_warning))
                    })
                    Spacer(Modifier.height(8.dp))
                    ActionButton(
                        myStringResource(Res.string.stop_anyway),
                        onClick = {
                            closePopup()
                            pause()
                        },
                        contentColor = myColors.error
                    )
                }
            }
        }
    }
}

@Composable
private fun RenderParts(parts: List<UiPart>, modifier: Modifier) {
    Row(
        modifier
            .fillMaxWidth()
    ) {
        if (parts.isNotEmpty()) {
            val sortedParts = remember(parts) {
                parts.sortedBy {
                    it.id
                }
            }
            for (p in sortedParts) {
                val partSpace = p.partSpace
                if (partSpace <= 0f) continue
                key(p.id) {
                    RenderPart(
                        p,
                        Modifier
                            .fillMaxHeight()
                            .weight(partSpace)
                    )
                }
            }
        }
    }
}

@Composable
private fun RenderPart(part: UiPart, modifier: Modifier) {
    val partProgress = part.percent?.let {
        it / 100f
    } ?: 0f

    val foregroundColor = when (part.status) {
        is PartDownloadStatus.Canceled -> myColors.error
        PartDownloadStatus.Completed -> myColors.info
        PartDownloadStatus.IDLE -> myColors.info / 25
        PartDownloadStatus.ReceivingData -> myColors.success
        PartDownloadStatus.Connecting -> myColors.warning
    }
    val aeroPartBrush = when (part.status) {
        is PartDownloadStatus.Canceled -> myColors.errorGradient
        PartDownloadStatus.Completed, PartDownloadStatus.ReceivingData -> Brush.verticalGradient(
            0.0f to Color(0xFF74ED87), 0.48f to Color(0xFF2EC446),
            0.50f to Color(0xFF1C9E32), 1.0f to Color(0xFF42D95B),
        )
        PartDownloadStatus.IDLE, PartDownloadStatus.Connecting -> Brush.verticalGradient(
            0.0f to Color(0xFFFFD166), 0.48f to Color(0xFFF59E0B),
            0.50f to Color(0xFFD97706), 1.0f to Color(0xFFFBBF24),
        )
    }
    Row(modifier) {
        Box(
            Modifier
                .fillMaxSize()
                .let {
                    if (myColors.isAeroTheme) it.aeroRecessedField(myColors, RoundedCornerShape(3.dp))
                    else it
                }
        ) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .fillMaxWidth(partProgress)
                    .background(if (myColors.isAeroTheme) aeroPartBrush else Brush.verticalGradient(listOf(foregroundColor, foregroundColor)))
            )
        }
    }
}
