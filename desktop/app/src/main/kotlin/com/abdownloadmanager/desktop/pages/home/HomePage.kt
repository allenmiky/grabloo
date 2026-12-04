package com.abdownloadmanager.desktop.pages.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.*
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.awtTransferable
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.abdownloadmanager.shared.ui.theme.DefaultThemes
import com.abdownloadmanager.desktop.actions.gotoSettingsAction
import com.abdownloadmanager.desktop.actions.openQueuesAction
import com.abdownloadmanager.desktop.actions.openSchedulerAction
import com.abdownloadmanager.desktop.actions.stopAllAction
import com.abdownloadmanager.desktop.pages.home.sections.DownloadList
import com.abdownloadmanager.desktop.pages.home.sections.SearchBox
import com.abdownloadmanager.desktop.pages.home.sections.category.Categories
import com.abdownloadmanager.desktop.pages.home.sections.queue.QueuesSection
import com.abdownloadmanager.desktop.window.custom.TitlePosition
import com.abdownloadmanager.desktop.window.custom.WindowEnd
import com.abdownloadmanager.desktop.window.custom.WindowStart
import com.abdownloadmanager.desktop.window.custom.WindowTitlePosition
import com.abdownloadmanager.resources.Res
import com.abdownloadmanager.shared.pages.home.BaseHomeComponent
import com.abdownloadmanager.shared.pages.home.CategoryActions
import com.abdownloadmanager.shared.pages.home.CategoryDeletePromptState
import com.abdownloadmanager.shared.pages.home.ConfirmPromptState
import com.abdownloadmanager.shared.pages.home.DeletePromptState
import com.abdownloadmanager.shared.ui.widget.*
import com.abdownloadmanager.shared.ui.widget.menu.custom.MenuBar
import com.abdownloadmanager.shared.ui.widget.menu.custom.ShowOptionsInPopup
import com.abdownloadmanager.shared.ui.widget.menu.native.NativeMenuBar
import com.abdownloadmanager.shared.util.LocalSpeedUnit
import com.abdownloadmanager.shared.util.LocalSizeUnit
import com.abdownloadmanager.shared.util.TimeNames
import com.abdownloadmanager.shared.util.category.Category
import com.abdownloadmanager.shared.util.category.rememberIconPainter
import com.abdownloadmanager.shared.util.convertPositiveBytesToSizeUnit
import com.abdownloadmanager.shared.util.convertPositiveSizeToHumanReadable
import com.abdownloadmanager.shared.util.convertPositiveSpeedToHumanReadable
import com.abdownloadmanager.shared.util.convertTimeRemainingToHumanReadable
import com.abdownloadmanager.shared.util.div
import com.abdownloadmanager.shared.util.mvi.HandleEffects
import com.abdownloadmanager.shared.util.ui.WithContentAlpha
import com.abdownloadmanager.shared.util.ui.WithContentColor
import com.abdownloadmanager.shared.util.ui.WithTitleBarDirection
import com.abdownloadmanager.shared.util.ui.icon.MyIcons
import com.abdownloadmanager.shared.util.ui.myColors
import com.abdownloadmanager.shared.util.ui.theme.myShapes
import com.abdownloadmanager.shared.ui.modifier.aeroGlassButton
import com.abdownloadmanager.shared.ui.modifier.aeroWindowChrome
import com.abdownloadmanager.shared.util.ui.theme.myTextSizes
import com.abdownloadmanager.shared.util.ui.widget.MyIcon
import ir.amirab.downloader.downloaditem.DownloadJobStatus
import ir.amirab.downloader.monitor.ProcessingDownloadItemState
import ir.amirab.downloader.monitor.UiPart
import ir.amirab.util.compose.IconSource
import ir.amirab.util.compose.action.AnAction
import ir.amirab.util.compose.action.MenuItem
import ir.amirab.util.compose.asStringSource
import ir.amirab.util.compose.asStringSourceWithARgs
import ir.amirab.util.compose.localizationmanager.WithLanguageDirection
import ir.amirab.util.compose.resources.myStringResource
import ir.amirab.util.desktop.LocalFrameWindowScope
import ir.amirab.util.ifThen
import ir.amirab.util.platform.Platform
import ir.amirab.util.platform.isMac
import kotlinx.coroutines.launch
import java.awt.datatransfer.DataFlavor
import java.io.File


@Composable
fun HomePage(component: HomeComponent) {
    val listState by component.downloadList.collectAsState()
    var isDragging by remember { mutableStateOf(false) }

    var showDeletePromptState by remember {
        mutableStateOf(null as DeletePromptState?)
    }

    var showDeleteCategoryPromptState by remember {
        mutableStateOf(null as CategoryDeletePromptState?)
    }

    var showConfirmPrompt by remember {
        mutableStateOf(null as ConfirmPromptState?)
    }

    val coroutineScope = rememberCoroutineScope()
    val lazyListState = rememberLazyListState()
    val tableState = component.tableState

    HandleEffects(component) { effect ->
        when (effect) {
            is BaseHomeComponent.Effects.Common -> {
                when (effect) {
                    is BaseHomeComponent.Effects.Common.DeleteItems -> {
                        if (effect.list.isNotEmpty()) {
                            showDeletePromptState = DeletePromptState(
                                downloadList = effect.list,
                                finishedCount = effect.finishedCount,
                                unfinishedCount = effect.unfinishedCount,
                            )
                        }
                    }

                    is BaseHomeComponent.Effects.Common.DeleteCategory -> {
                        showDeleteCategoryPromptState = CategoryDeletePromptState(effect.category)
                    }

                    is BaseHomeComponent.Effects.Common.AutoCategorize -> {
                        showConfirmPrompt = ConfirmPromptState(
                            title = Res.string.confirm_auto_categorize_downloads_title.asStringSource(),
                            description = Res.string.confirm_auto_categorize_downloads_description.asStringSource(),
                            onConfirm = component::onConfirmAutoCategorize
                        )
                    }

                    is BaseHomeComponent.Effects.Common.ResetCategoriesToDefault -> {
                        showConfirmPrompt = ConfirmPromptState(
                            title = Res.string.confirm_reset_to_default_categories_title.asStringSource(),
                            description = Res.string.confirm_reset_to_default_categories_description.asStringSource(),
                            onConfirm = component::onConfirmResetCategories
                        )
                    }

                    is BaseHomeComponent.Effects.Common.ScrollToDownloadItem -> {
                        val id = effect.downloadId
                        val positionOrNull = tableState
                            .getItemPosition(listState) { it.id == id }
                            .takeIf { it != -1 }
                        positionOrNull?.let { index ->
                            if (effect.skipIfVisible) {
                                val isVisible = lazyListState.layoutInfo.visibleItemsInfo
                                    .any { it.index == index }
                                if (isVisible) {
                                    return@let
                                }
                            }
                            coroutineScope.launch {
                                lazyListState.scrollToItem(index)
                            }
                        }
                    }
                }
            }

            is HomeComponent.Effects -> {
                when (effect) {
                    HomeComponent.Effects.BringToFront -> {
                        // handled else where
                    }
                }
            }
            else -> {}
        }
    }
    showDeletePromptState?.let {
        ShowDeletePrompts(
            deletePromptState = it,
            onCancel = {
                showDeletePromptState = null
            },
            onConfirm = {
                showDeletePromptState = null
                component.confirmDelete(it)
            })
    }
    showDeleteCategoryPromptState?.let {
        ShowDeleteCategoryPrompt(
            deletePromptState = it,
            onCancel = {
                showDeleteCategoryPromptState = null
            },
            onConfirm = {
                showDeleteCategoryPromptState = null
                component.onConfirmDeleteCategory(it)
            })
    }
    showConfirmPrompt?.let {
        ShowConfirmPrompt(
            promptState = it,
            onCancel = {
                showConfirmPrompt = null
            },
            onConfirm = {
                showConfirmPrompt?.onConfirm?.invoke()
                showConfirmPrompt = null
            }
        )
    }
    val mergeTopBar = shouldMergeTopBarWithTitleBar(component)
    if (mergeTopBar) {
        WindowTitlePosition(
            TitlePosition(
                centered = true,
                afterStart = true,
                padding = PaddingValues(end = 32.dp)
            )
        )
        WindowStart {
            HomeMenuBar(component, Modifier.fillMaxHeight())
        }
    } else {
        WindowTitlePosition(
            TitlePosition(centered = false, afterStart = false)
        )
    }

    Box(
        Modifier
            .fillMaxSize()
            .dragAndDropTarget(
                shouldStartDragAndDrop = {
                    if (it.awtTransferable.isDataFlavorSupported(DownloadItemListDataFlavor)) {
                        // this item is ours we don't want to use our download item for import list usage
                        return@dragAndDropTarget false
                    } else it.awtTransferable.isDataFlavorSupported(DataFlavor.javaFileListFlavor) ||
                            it.awtTransferable.isDataFlavorSupported(DataFlavor.stringFlavor)
                },
                target = remember {
                    object : DragAndDropTarget {
                        private fun onDraggedIn(event: DragAndDropEvent) {
                            if (event.awtTransferable.isDataFlavorSupported(DataFlavor.stringFlavor)) {
                                component.onExternalTextDraggedIn {
                                    (event.awtTransferable.getTransferData(
                                        DataFlavor.stringFlavor
                                    ) as String)
                                }
                                return
                            }

                            if (event.awtTransferable.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                                component.onExternalFilesDraggedIn {
                                    (event.awtTransferable.getTransferData(DataFlavor.javaFileListFlavor) as List<*>).filterIsInstance<File>()
                                }
                                return
                            }
                        }

                        override fun onStarted(event: DragAndDropEvent) {
                            isDragging = true
                            onDraggedIn(event)
                        }

                        override fun onEnded(event: DragAndDropEvent) {
                            isDragging = false
                            component.onDragExit()
                        }

                        override fun onDrop(event: DragAndDropEvent): Boolean {
                            isDragging = false
                            if (Platform.isMac()) {
                                onDraggedIn(event)
                            }
                            component.onDropped()
                            return true
                        }
                    }
                }
            )
    ) {
        Column(
            Modifier.alpha(
                animateFloatAsState(if (isDragging) 0.2f else 1f).value
            )
        ) {
            IdmToolbar(component)
            Spacer(
                Modifier.fillMaxWidth()
                    .height(1.dp)
                    .background(myColors.divider)
            )
            Row(Modifier.weight(1f)) {
                val categoriesWidth by component.categoriesWidth.collectAsState()
                Box(
                    Modifier
                        .width(categoriesWidth)
                        .fillMaxHeight()
                        .background(myColors.sidebar)
                ) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .padding(top = 4.dp, bottom = 4.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Categories(
                            modifier = Modifier.fillMaxWidth(),
                            component = component,
                        )
                        Spacer(Modifier.size(8.dp))
                        QueuesSection(
                            modifier = Modifier.fillMaxWidth(),
                            component = component,
                        )
                    }
                }
                // Splitter handle
                Handle(
                    Modifier.width(1.dp)
                        .fillMaxHeight()
                        .background(myColors.divider)
                ) { delta ->
                    component.setCategoriesWidth { it + delta }
                }
                Column(Modifier.weight(1f)) {
                    var lastSelected by remember { mutableStateOf(null as Long?) }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        if (myColors.id == DefaultThemes.kuroAkane.id) {
                            KuroAkaneBackdrop(Modifier.matchParentSize())
                        }
                        DownloadList(
                            modifier = Modifier.fillMaxSize(),
                            downloadList = listState,
                        downloadOptions = component.downloadOptions.collectAsState().value,
                        onRequestCloseOption = {
                            component.onRequestCloseDownloadItemOption()
                        },
                        onRequestOpenOption = { itemState ->
                            component.onRequestOpenDownloadItemOption(itemState)
                        },
                        selectionList = component.selectionList.collectAsState().value,
                        onItemSelectionChange = { id, checked ->
                            lastSelected = id
                            component.onItemSelectionChange(id, checked)
                        },
                        onRequestOpenDownload = {
                            component.openFileOrShowProperties(it)
                        },
                        onNewSelection = {
                            component.newSelection(ids = it)
                        },
                        lastSelectedId = lastSelected,
                        tableState = tableState,
                        fileIconProvider = component.fileIconProvider,
                        categoryManager = component.categoryManager,
                        lazyListState = lazyListState,
                        failedDownloadReasons = component.failedDownloads.collectAsState().value,
                        )
                    }
                    Spacer(
                        Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(myColors.divider)
                    )
                    DownloadDetailsPanel(component)
                    Spacer(
                        Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(myColors.divider)
                    )
                    Footer(component)
                }
            }
        }
        NotificationArea(
            Modifier
                .width(310.dp)
                .padding(24.dp)
                .align(Alignment.BottomEnd)
        )
        AnimatedVisibility(
            visible = isDragging,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            DragWidget(
                Modifier.fillMaxSize()
                    .wrapContentSize(Alignment.Center),
                component.currentActiveDrops.value?.size,
            )
        }
    }
}

@Composable
private fun shouldMergeTopBarWithTitleBar(component: HomeComponent): Boolean {
    val mergeTopBarWithTitleBarInSettings = component.mergeTopBarWithTitleBar.collectAsState().value
    if (!mergeTopBarWithTitleBarInSettings) return false
    val density = LocalDensity.current
    val widthDp = density.run {
        LocalWindowInfo.current.containerSize.width.toDp()
    }
    return widthDp > 700.dp
}


@Composable
private fun ShowDeletePrompts(
    deletePromptState: DeletePromptState,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    val shape = myShapes.defaultRounded
    Dialog(onDismissRequest = onCancel) {
        Column(
            Modifier
                .clip(shape)
                .border(1.dp, myColors.divider, shape)
                .background(myColors.sidebar)
                .padding(14.dp)
                .width(IntrinsicSize.Max)
                .widthIn(max = 460.dp)
        ) {
            Text(
                myStringResource(Res.string.confirm_delete_download_items_title),
                fontWeight = FontWeight.SemiBold,
                fontSize = myTextSizes.xl,
                color = myColors.onBackground,
            )
            Spacer(Modifier.height(12.dp))
            val finishedCount = deletePromptState.finishedCount
            val unfinishedCount = deletePromptState.unfinishedCount
            Text(
                when {
                    deletePromptState.hasBothFinishedAndUnfinished() -> {
                        Res.string.confirm_delete_download_finished_and_unfinished_items_description.asStringSourceWithARgs(
                            Res.string.confirm_delete_download_finished_and_unfinished_items_description_createArgs(
                                finishedCount = finishedCount.toString(),
                                unfinishedCount = unfinishedCount.toString(),
                            )
                        )
                    }

                    deletePromptState.hasUnfinishedDownloads -> {
                        Res.string.confirm_delete_download_unfinished_items_description.asStringSourceWithARgs(
                            Res.string.confirm_delete_download_unfinished_items_description_createArgs(
                                count = unfinishedCount.toString(),
                            )
                        )
                    }

                    else -> {
                        Res.string.confirm_delete_download_items_description.asStringSourceWithARgs(
                            Res.string.confirm_delete_download_items_description_createArgs(
                                count = finishedCount.toString()
                            ),
                        )
                    }
                }.rememberString(),
                fontSize = myTextSizes.base,
                color = myColors.dimText,
            )
            Spacer(Modifier.height(12.dp))
                LabeledCheckbox(
                    value = deletePromptState.alsoDeleteFile,
                    enabled = deletePromptState.hasFinishedDownloads,
                    onValueChange = {
                        deletePromptState.alsoDeleteFile = it
                    },
                    description = myStringResource(Res.string.also_delete_file_from_disk),
                )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val confirmFocusRequester = remember { FocusRequester() }
                LaunchedEffect(Unit) {
                    confirmFocusRequester.requestFocus()
                }
                Spacer(Modifier.weight(1f))
                ActionButton(
                    text = myStringResource(Res.string.cancel),
                    modifier = Modifier.defaultMinSize(minWidth = 76.dp),
                    onClick = onCancel
                )
                Spacer(Modifier.width(8.dp))
                DangerActionButton(
                    text = myStringResource(Res.string.delete),
                    onClick = onConfirm,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 76.dp)
                        .focusRequester(confirmFocusRequester)
                )
            }
        }
    }
}

@Composable
private fun ShowConfirmPrompt(
    promptState: ConfirmPromptState,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    val shape = myShapes.defaultRounded
    Dialog(onDismissRequest = onCancel) {
        Column(
            Modifier
                .clip(shape)
                .border(1.dp, myColors.divider, shape)
                .background(myColors.sidebar)
                .padding(14.dp)
                .width(IntrinsicSize.Max)
                .widthIn(max = 360.dp)
        ) {
            Text(
                text = promptState.title.rememberString(),
                fontWeight = FontWeight.SemiBold,
                fontSize = myTextSizes.xl,
                color = myColors.onBackground,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = promptState.description.rememberString(),
                fontSize = myTextSizes.base,
                color = myColors.dimText,
            )
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val confirmFocusRequester = remember { FocusRequester() }
                LaunchedEffect(Unit) {
                    confirmFocusRequester.requestFocus()
                }
                Spacer(Modifier.weight(1f))
                ActionButton(
                    text = myStringResource(Res.string.cancel),
                    modifier = Modifier.defaultMinSize(minWidth = 76.dp),
                    onClick = onCancel,
                )
                Spacer(Modifier.width(8.dp))
                PrimaryMainActionButton(
                    text = myStringResource(Res.string.ok),
                    modifier = Modifier
                        .defaultMinSize(minWidth = 76.dp)
                        .focusRequester(confirmFocusRequester),
                    onClick = onConfirm,
                )
            }
        }
    }
}

@Composable
private fun ShowDeleteCategoryPrompt(
    deletePromptState: CategoryDeletePromptState,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    val shape = myShapes.defaultRounded
    Dialog(onDismissRequest = onCancel) {
        Column(
            Modifier
                .clip(shape)
                .border(1.dp, myColors.divider, shape)
                .background(myColors.sidebar)
                .padding(14.dp)
                .width(IntrinsicSize.Max)
                .widthIn(max = 360.dp)
        ) {
            Text(
                myStringResource(
                    Res.string.confirm_delete_category_item_title,
                    Res.string.confirm_delete_category_item_title_createArgs(
                        name = deletePromptState.category.name
                    ),
                ),
                fontWeight = FontWeight.SemiBold,
                fontSize = myTextSizes.xl,
                color = myColors.onBackground,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                myStringResource(
                    Res.string.confirm_delete_category_item_description,
                    Res.string.confirm_delete_category_item_description_createArgs(
                        value = deletePromptState.category.name
                    ),
                ),
                fontSize = myTextSizes.base,
                color = myColors.dimText,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                myStringResource(Res.string.your_download_will_not_be_deleted),
                fontSize = myTextSizes.base,
                color = myColors.dimText,
            )
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val confirmFocusRequester = remember { FocusRequester() }
                LaunchedEffect(Unit) {
                    confirmFocusRequester.requestFocus()
                }
                Spacer(Modifier.weight(1f))
                ActionButton(
                    text = myStringResource(Res.string.cancel),
                    modifier = Modifier.defaultMinSize(minWidth = 76.dp),
                    onClick = onCancel,
                )
                Spacer(Modifier.width(8.dp))
                DangerActionButton(
                    text = myStringResource(Res.string.delete),
                    onClick = onConfirm,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 76.dp)
                        .focusRequester(confirmFocusRequester),
                )
            }
        }
    }
}

@Composable
fun DragWidget(
    modifier: Modifier,
    linkCount: Int?,
) {
    val shape = myShapes.defaultRounded
    val background = myColors.onBackground / 10
    Column(
        modifier
            .clip(shape)
            .background(background)
            .padding(8.dp)
            .dashedBorder(
                shape = shape,
                width = 2.dp,
                color = myColors.onBackground,
                on = 1.dp,
                off = 4.dp
            )
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MyIcon(
            MyIcons.download,
            null,
            Modifier.size(36.dp),
        )
        Text(
            text = myStringResource(Res.string.drop_link_or_file_here),
            fontSize = myTextSizes.xl
        )
        if (linkCount != null && Platform.isMac().not()) {
            when {
                linkCount > 0 -> {
                    Text(
                        myStringResource(
                            Res.string.n_links_will_be_imported,
                            Res.string.n_links_will_be_imported_createArgs(
                                count = linkCount.toString()
                            )
                        ),
                        fontSize = myTextSizes.base,
                        color = myColors.success,
                    )
                }

                linkCount == 0 -> {
                    Text(myStringResource(Res.string.nothing_will_be_imported))
                }
            }
        }
    }
}


@Composable
private fun HomeMenuBar(
    component: HomeComponent,
    modifier: Modifier,
) {
    val nativeMenuBarWithTitleBarInSettings by component.useNativeMenuBar.collectAsState()
    val menu = component.menu
    if (nativeMenuBarWithTitleBarInSettings) {
        val scope = LocalFrameWindowScope.current
        NativeMenuBar(scope, menu)
    } else {
        MenuBar(
            modifier,
            menu
        )
    }
}

@Composable
private fun IdmToolbar(component: HomeComponent) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(myColors.toolbar)
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .let { if (myColors.isAeroTheme) it.aeroWindowChrome(myColors) else it },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PrimaryToolbarButton(
            icon = MyIcons.add,
            title = "Add URL",
            onClick = { component.requestEnterNewURL() },
        )
        ToolbarAction(component.resumeAction, "Resume")
        ToolbarAction(component.pauseAction, "Pause")
        ToolbarAction(stopAllAction, "Stop all")
        ToolbarAction(component.deleteAction, "Delete")
        ToolbarAction(openQueuesAction, "Queues")
        ToolbarAction(openSchedulerAction, "Scheduler")
        ToolbarAction(gotoSettingsAction, "Options")
        Spacer(Modifier.weight(1f))
        HomeSearch(
            component = component,
            modifier = Modifier.height(26.dp)
        )
    }
}

@Composable
private fun PrimaryToolbarButton(
    icon: IconSource,
    title: String,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val buttonShape = myShapes.defaultRounded
    Tooltip(title.asStringSource()) {
        Row(
            Modifier
                .padding(vertical = 2.dp)
                .ifThen(!myColors.isAeroTheme) { height(26.dp) }
                .clip(buttonShape)
                .let { base ->
                    if (myColors.isAeroTheme) {
                        base.aeroGlassButton(isPrimary = true, colors = myColors, hovered = isHovered)
                    } else if (myColors.isAnimeTheme) {
                        base.border(1.dp, myColors.primaryVariant, buttonShape)
                    } else {
                        base
                    }
                }
                .let { base ->
                    if (myColors.isAeroTheme) base else base.background(if (isHovered) myColors.primaryVariant else myColors.primary)
                }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick
                )
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            WithContentColor(myColors.onPrimary) {
                MyIcon(icon, null, Modifier.size(13.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    text = title,
                    maxLines = 1,
                    fontSize = 11.5.sp,
                    color = myColors.onPrimary,
                    fontWeight = if (myColors.isAnimeTheme) FontWeight.SemiBold else FontWeight.Medium,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun ToolbarAction(action: AnAction, customTitle: String? = null) {
    val icon by action.icon.collectAsState()
    val title by action.title.collectAsState()
    val enabled by action.isEnabled.collectAsState()
    val displayTitle = customTitle ?: title.rememberString()
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val buttonShape = myShapes.defaultRounded
    Tooltip(displayTitle.asStringSource()) {
        Row(
            Modifier
                .padding(vertical = 2.dp)
                .ifThen(!myColors.isAeroTheme) { height(26.dp) }
                .clip(buttonShape)
                .let { base ->
                    if (myColors.isAeroTheme) {
                        base.aeroGlassButton(isPrimary = false, colors = myColors, enabled = enabled, hovered = isHovered)
                    } else if (myColors.isAnimeTheme) {
                        val borderTint = if (isHovered && enabled) {
                            myColors.primary / 0.7f
                        } else {
                            myColors.divider
                        }
                        base.border(1.dp, borderTint, buttonShape)
                    } else {
                        base
                    }
                }
                .let { base ->
                    if (myColors.isAeroTheme) base
                    else base.background(
                        when {
                            myColors.isAnimeTheme && isHovered && enabled -> myColors.control
                            myColors.isAnimeTheme -> myColors.surface
                            isHovered && enabled -> myColors.onBackground / 0.094f
                            myColors.isLight -> myColors.onBackground / 0.04f
                            else -> myColors.contrast / 0.2f
                        }
                    )
                }
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = null,
                ) { action() }
                .ifThen(!enabled && !myColors.isAeroTheme) { alpha(0.4f) }
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            WithContentAlpha(1f) {
                icon?.let {
                    MyIcon(it, null, Modifier.size(13.dp))
                    Spacer(Modifier.width(5.dp))
                }
                Text(
                    text = displayTitle,
                    maxLines = 1,
                    fontSize = 11.5.sp,
                    color = myColors.onBackground,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun DownloadDetailsPanel(component: HomeComponent) {
    val selection by component.selectionList.collectAsState()
    val list by component.downloadList.collectAsState()
    val item = selection.singleOrNull()?.let { id -> list.find { it.id == id } }
    if (item == null) {
        Box(
            Modifier
                .fillMaxWidth()
                .background(myColors.sidebar)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                "Select a download to see its connections.",
                fontSize = myTextSizes.sm,
                color = myColors.dimText,
            )
        }
        return
    }
    Row(
        Modifier
            .fillMaxWidth()
            .background(myColors.sidebar)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (item is ProcessingDownloadItemState) {
            ConnectionSegments(
                parts = item.parts,
                completed = item.status == DownloadJobStatus.Finished,
                modifier = Modifier
                    .width(200.dp)
                    .height(14.dp),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                item.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = myTextSizes.base,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(2.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val totalSize = convertPositiveSizeToHumanReadable(
                    item.contentLength,
                    LocalSizeUnit.current,
                ).rememberString()
                if (item is ProcessingDownloadItemState && item.hasProgress) {
                    DetailsLabeled(
                        myStringResource(Res.string.size),
                        "${convertPositiveSizeToHumanReadable(item.progress, LocalSizeUnit.current).rememberString()} / $totalSize",
                    )
                    DetailsLabeled(
                        myStringResource(Res.string.speed),
                        if (item.status == DownloadJobStatus.Downloading && item.speed > 0) {
                            convertPositiveSpeedToHumanReadable(item.speed, LocalSpeedUnit.current)
                        } else {
                            "--"
                        },
                    )
                    DetailsLabeled(
                        myStringResource(Res.string.time_left),
                        item.remainingTime?.let {
                            convertTimeRemainingToHumanReadable(it, TimeNames.ShortNames)
                        } ?: "--",
                    )
                } else {
                    DetailsLabeled(myStringResource(Res.string.size), totalSize)
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val pauseEnabled by component.pauseAction.isEnabled.collectAsState()
            val deleteEnabled by component.deleteAction.isEnabled.collectAsState()
            ActionButton(
                text = myStringResource(Res.string.cancel),
                onClick = { component.deleteAction() },
                enabled = deleteEnabled,
                backgroundColor = myColors.secondaryButtonGradient,
                contentColor = myColors.onBackground,
            )
            ActionButton(
                text = myStringResource(Res.string.pause),
                onClick = { component.pauseAction() },
                enabled = pauseEnabled,
                backgroundColor = myColors.secondaryButtonGradient,
                contentColor = myColors.onBackground,
            )
            ActionButton(
                text = myStringResource(Res.string.open_folder),
                onClick = { component.openFolder(item.id) },
                backgroundColor = myColors.secondaryButtonGradient,
                contentColor = myColors.onBackground,
            )
            Spacer(Modifier.width(4.dp))
            SpeedLimitSwitch(component)
        }
    }
}

@Composable
private fun DetailsLabeled(label: String, value: String) {
    Column {
        Text(label, fontSize = myTextSizes.xs, color = myColors.dimText, maxLines = 1)
        Text(value, fontSize = myTextSizes.sm, maxLines = 1)
    }
}

@Composable
private fun ConnectionSegments(
    parts: List<UiPart>,
    completed: Boolean,
    modifier: Modifier = Modifier,
) {
    val segments = remember(parts) {
        val n = parts.size
        if (n == 0) {
            emptyList()
        } else if (n <= 8) {
            parts.map { it.percent ?: 0 }
        } else {
            val bucketSize = (n + 7) / 8
            parts.chunked(bucketSize).take(8).map { chunk ->
                val weight = chunk.sumOf { it.partSpace.toDouble() }.coerceAtLeast(0.0)
                val avg = if (weight == 0.0) {
                    chunk.map { it.percent ?: 0 }.average()
                } else {
                    chunk.sumOf { it.partSpace.toDouble() * (it.percent ?: 0) } / weight
                }
                avg.toInt()
            }
        }
    }
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(8) { i ->
            val percent = if (completed) 100 else segments.getOrNull(i) ?: 0
            val shape = myShapes.defaultRounded
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(shape)
                    .background(myColors.divider)
            ) {
                if (percent > 0) {
                    Spacer(
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(percent / 100f)
                            .background(if (completed) myColors.successGradient else myColors.primaryButtonGradient)
                    )
                }
            }
        }
    }
}

@Composable
private fun SpeedLimitSwitch(component: HomeComponent) {
    val speedLimit by component.globalSpeedLimit.collectAsState()
    var lastLimit by remember { mutableStateOf(0L) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column {
            Text(
                myStringResource(Res.string.settings_global_speed_limiter),
                fontSize = myTextSizes.xs,
                color = myColors.dimText,
                maxLines = 1,
            )
            Text(
                if (speedLimit > 0) {
                    convertPositiveSpeedToHumanReadable(speedLimit, LocalSpeedUnit.current)
                } else {
                    myStringResource(Res.string.unlimited)
                },
                fontSize = myTextSizes.sm,
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = speedLimit > 0,
            onCheckedChange = { on ->
                if (on) {
                    val restore = lastLimit.takeIf { it > 0 } ?: (1024L * 1024L)
                    component.globalSpeedLimit.value = restore
                } else {
                    if (speedLimit > 0) {
                        lastLimit = speedLimit
                    }
                    component.globalSpeedLimit.value = 0L
                }
            }
        )
    }
}

@Composable
private fun Footer(component: HomeComponent) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(myColors.toolbar)
            .padding(vertical = 4.dp, horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val activeCount by component.activeDownloadCountFlow.collectAsState()
        val listState by component.downloadList.collectAsState()
        val totalCount = listState.size
        val size by component.globalSpeedFlow.collectAsState(0)
        val speed = convertPositiveBytesToSizeUnit(size, LocalSpeedUnit.current)
        val speedText = if (speed != null && size > 0) "${speed.formatedValue()} ${speed.unit}/s" else "0 B/s"

        Text(
            "$activeCount active  ·  $speedText  ·  $totalCount total",
            fontSize = myTextSizes.sm,
            color = myColors.dimText,
        )
        Spacer(Modifier.weight(1f))
        val speedLimit by component.globalSpeedLimit.collectAsState()
        val speedLimitText = if (speedLimit > 0) {
            convertPositiveSpeedToHumanReadable(speedLimit, LocalSpeedUnit.current)
        } else {
            "off"
        }
        Text(
            "Speed limit: $speedLimitText",
            fontSize = myTextSizes.sm,
            color = myColors.dimText,
            modifier = Modifier.clickable {
                if (speedLimit > 0) {
                    component.globalSpeedLimit.value = 0L
                } else {
                    component.globalSpeedLimit.value = 1024L * 1024L
                }
            }
        )
    }
}

@Composable
fun HomeSearch(
    component: HomeComponent,
    modifier: Modifier,
    textPadding: PaddingValues = PaddingValues(horizontal = 6.dp),
) {
    val searchBoxInteractionSource = remember { MutableInteractionSource() }
    val isFocused by searchBoxInteractionSource.collectIsFocusedAsState()
    WithLanguageDirection {
        SearchBox(
            text = component.filterState.textToSearch,
            onTextChange = {
                component.filterState.textToSearch = it
            },
            textPadding = textPadding,
            interactionSource = searchBoxInteractionSource,
            placeholder = "Search downloads",
            modifier = modifier
                .width(
                    animateDpAsState(
                        if (isFocused) 220.dp else 170.dp
                    ).value
                )
        )
    }
}

@Composable
private fun KuroAkaneBackdrop(modifier: Modifier = Modifier) {
    val accent = myColors.primary
    val surfaceInk = myColors.surface
    val highlight = myColors.onBackground
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // Subtle halftone grid on the bottom-right anime zone.
        val step = 22.dp.toPx()
        val startX = (w * 0.45f).coerceAtLeast(0f)
        val startY = (h * 0.35f).coerceAtLeast(0f)
        var x = startX
        while (x < w) {
            var y = startY
            while (y < h) {
                val fx = (x - startX) / (w - startX).coerceAtLeast(1f)
                val fy = (y - startY) / (h - startY).coerceAtLeast(1f)
                val fade = (fx * fy).coerceIn(0f, 1f)
                if (fade > 0.08f) {
                    drawCircle(
                        color = accent.copy(alpha = 0.06f * fade),
                        radius = 1.2.dp.toPx(),
                        center = Offset(x, y),
                    )
                }
                y += step
            }
            x += step
        }

        // Geometric HUD orbital rings in bottom-right corner.
        val scale = (minOf(w, h) / 480f).coerceIn(0.65f, 1.35f)
        val cx = w - 130f * scale
        val cy = h - 115f * scale

        drawCircle(
            color = accent.copy(alpha = 0.13f),
            radius = 128f * scale,
            center = Offset(cx, cy),
            style = Stroke(
                width = 1.4.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f * scale, 8f * scale)),
            ),
        )
        drawCircle(
            color = highlight.copy(alpha = 0.05f),
            radius = 98f * scale,
            center = Offset(cx, cy),
            style = Stroke(width = 1.dp.toPx()),
        )

        // Minimal anime silhouette & collar/visor accents scaled around (cx, cy).
        fun px(dx: Float, dy: Float) = Offset(cx + dx * scale, cy + dy * scale)

        val silhouette = Path().apply {
            moveTo(px(-14f, -110f).x, px(-14f, -110f).y)
            cubicTo(
                px(-54f, -110f).x, px(-54f, -110f).y,
                px(-82f, -82f).x, px(-82f, -82f).y,
                px(-88f, -42f).x, px(-88f, -42f).y,
            )
            cubicTo(
                px(-93f, -10f).x, px(-93f, -10f).y,
                px(-84f, 18f).x, px(-84f, 18f).y,
                px(-96f, 48f).x, px(-96f, 48f).y,
            )
            cubicTo(
                px(-104f, 72f).x, px(-104f, 72f).y,
                px(-118f, 92f).x, px(-118f, 92f).y,
                px(-124f, 108f).x, px(-124f, 108f).y,
            )
            cubicTo(
                px(-98f, 102f).x, px(-98f, 102f).y,
                px(-78f, 88f).x, px(-78f, 88f).y,
                px(-66f, 72f).x, px(-66f, 72f).y,
            )
            lineTo(px(-78f, 160f).x, px(-78f, 160f).y)
            lineTo(px(95f, 160f).x, px(95f, 160f).y)
            lineTo(px(74f, 84f).x, px(74f, 84f).y)
            cubicTo(
                px(64f, 58f).x, px(64f, 58f).y,
                px(50f, 38f).x, px(50f, 38f).y,
                px(30f, 26f).x, px(30f, 26f).y,
            )
            cubicTo(
                px(38f, 10f).x, px(38f, 10f).y,
                px(42f, -8f).x, px(42f, -8f).y,
                px(40f, -24f).x, px(40f, -24f).y,
            )
            cubicTo(
                px(48f, -56f).x, px(48f, -56f).y,
                px(28f, -104f).x, px(28f, -104f).y,
                px(-14f, -110f).x, px(-14f, -110f).y,
            )
            close()
        }
        drawPath(silhouette, color = surfaceInk.copy(alpha = 0.72f))

        // Visor gleam & high-collar line.
        val collar = Path().apply {
            val p1 = px(-48f, 26f)
            val p2 = px(-14f, 74f)
            val p3 = px(36f, 34f)
            moveTo(p1.x, p1.y)
            lineTo(p2.x, p2.y)
            lineTo(p3.x, p3.y)
        }
        drawPath(
            collar,
            color = accent.copy(alpha = 0.28f),
            style = Stroke(width = 1.6.dp.toPx(), join = StrokeJoin.Round),
        )
        val visor = Path().apply {
            val v1 = px(-36f, -38f)
            val v2 = px(10f, -44f)
            val v3 = px(18f, -36f)
            val v4 = px(-28f, -30f)
            moveTo(v1.x, v1.y)
            lineTo(v2.x, v2.y)
            lineTo(v3.x, v3.y)
            lineTo(v4.x, v4.y)
            close()
        }
        drawPath(visor, color = accent.copy(alpha = 0.34f))

        val hairStrand = Path().apply {
            moveTo(px(-82f, -60f).x, px(-82f, -60f).y)
            cubicTo(
                px(-104f, -32f).x, px(-104f, -32f).y,
                px(-114f, 6f).x, px(-114f, 6f).y,
                px(-108f, 44f).x, px(-108f, 44f).y,
            )
        }
        drawPath(
            hairStrand,
            color = accent.copy(alpha = 0.22f),
            style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round),
        )

        // Drifting minimal sakura petals.
        val petals = listOf(
            Offset(-152f, -72f),
            Offset(76f, -96f),
            Offset(-168f, 26f),
            Offset(92f, 42f),
        )
        for (p in petals) {
            val petalCenter = px(p.x, p.y)
            val petal = Path().apply {
                moveTo(petalCenter.x, petalCenter.y)
                cubicTo(
                    petalCenter.x + 8f * scale, petalCenter.y - 7f * scale,
                    petalCenter.x + 17f * scale, petalCenter.y - 3f * scale,
                    petalCenter.x + 18f * scale, petalCenter.y + 4f * scale,
                )
                cubicTo(
                    petalCenter.x + 11f * scale, petalCenter.y + 10f * scale,
                    petalCenter.x + 3f * scale, petalCenter.y + 7f * scale,
                    petalCenter.x, petalCenter.y,
                )
                close()
            }
            drawPath(petal, color = accent.copy(alpha = 0.28f))
        }
    }
}





