package com.abdownloadmanager.desktop.pages.home.sections

import com.abdownloadmanager.shared.util.DOUBLE_CLICK_DELAY
import com.abdownloadmanager.shared.util.ui.WithContentAlpha
import com.abdownloadmanager.shared.util.ui.LocalContentColor
import com.abdownloadmanager.shared.util.ui.myColors
import com.abdownloadmanager.shared.ui.widget.CheckBox
import com.abdownloadmanager.shared.ui.widget.Text
import com.abdownloadmanager.shared.ui.widget.table.customtable.Table
import com.abdownloadmanager.shared.ui.widget.table.customtable.styled.MyStyledTableHeader
import com.abdownloadmanager.shared.ui.widget.menu.custom.LocalMenuDisabledItemBehavior
import com.abdownloadmanager.shared.ui.widget.menu.custom.MenuDisabledItemBehavior
import com.abdownloadmanager.shared.ui.widget.menu.custom.ShowOptionsInPopup
import ir.amirab.util.compose.action.MenuItem
import androidx.compose.foundation.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.draganddrop.dragAndDropSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropTransferAction
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import androidx.compose.ui.draganddrop.DragAndDropTransferable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abdownloadmanager.desktop.pages.home.DownloadItemTransferable
import com.abdownloadmanager.resources.Res
import com.abdownloadmanager.shared.ui.widget.table.customtable.CellSize
import com.abdownloadmanager.shared.ui.widget.table.customtable.CustomCellRenderer
import com.abdownloadmanager.shared.ui.widget.table.customtable.SortableCell
import com.abdownloadmanager.shared.ui.widget.table.customtable.TableCell
import com.abdownloadmanager.shared.ui.widget.table.customtable.TableState
import com.abdownloadmanager.shared.util.FileIconProvider
import com.abdownloadmanager.shared.util.category.CategoryManager
import com.abdownloadmanager.shared.util.category.rememberCategoryOf
import com.abdownloadmanager.shared.util.downloaderror.DownloadErrorReason
import com.abdownloadmanager.shared.util.ui.theme.myShapes
import com.abdownloadmanager.shared.ui.modifier.aeroSelectedRow
import ir.amirab.downloader.monitor.*
import ir.amirab.util.compose.resources.myStringResource
import ir.amirab.util.compose.StringSource
import ir.amirab.util.compose.asStringSource
import ir.amirab.util.desktop.isCtrlPressed
import ir.amirab.util.desktop.isShiftPressed
import ir.amirab.util.ifThen
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds


class DownloadListContext(
    val onNewSelection: (List<Long>) -> Unit,
    val downloadList: List<IDownloadItemState>,
    val isAllSelected: Boolean,
) {
    fun newSelection(ids: List<Long>, isSelected: Boolean) {
        onNewSelection(ids.filter { isSelected })
    }

    fun changeAllSelection(isSelected: Boolean) {
        newSelection(downloadList.map { it.id }, isSelected)
    }
}

private val LocalDownloadListContext = compositionLocalOf<DownloadListContext> {
    error("DownloadListContext not provided")
}

@Composable
fun DownloadList(
    modifier: Modifier,
    downloadList: List<IDownloadItemState>,
    downloadOptions: MenuItem.SubMenu?,
    onRequestOpenOption: (IDownloadItemState) -> Unit,
    tableState: TableState<IDownloadItemState, DownloadListCells>,
    onRequestCloseOption: () -> Unit,
    selectionList: List<Long>,
    onItemSelectionChange: (Long, Boolean) -> Unit,
    onRequestOpenDownload: (Long) -> Unit,
    onNewSelection: (List<Long>) -> Unit,
    lastSelectedId: Long?,
    fileIconProvider: FileIconProvider,
    categoryManager: CategoryManager,
    lazyListState: LazyListState,
    failedDownloadReasons: Map<Long, DownloadErrorReason>,
) {
    ShowDownloadOptions(
        downloadOptions, onRequestCloseOption
    )
    val isALlSelected by derivedStateOf {
        val list = downloadList
        if (list.isEmpty()) {
            false
        } else {
            list.map { it.id }.all {
                it in selectionList
            }
        }
    }

    val listToBeDragged by rememberUpdatedState(
        downloadList.filter { it.id in selectionList }
    )

    val tableInteractionSource = remember { MutableInteractionSource() }

    fun newSelection(ids: List<Long>, isSelected: Boolean) {
        onNewSelection(ids.filter { isSelected })
    }

    fun changeAllSelection(isSelected: Boolean) {
        newSelection(downloadList.map { it.id }, isSelected)
    }

    val windowInfo = LocalWindowInfo.current
    CompositionLocalProvider(
        LocalDownloadListContext provides DownloadListContext(
            onNewSelection,
            downloadList,
            isALlSelected,
        )
    ) {
        val itemHorizontalPadding = 16.dp
        Box(
            modifier.background(myColors.panel)
        ) {
            Table(
                tableState = tableState,
                listState = lazyListState,
                key = { it.id },
                list = downloadList,
                modifier = Modifier
                    .fillMaxSize()
                    .onKeyEvent {
                        if (it.key == Key.A && isCtrlPressed(windowInfo)) {
                            changeAllSelection(true)
                            true
                        } else {
                            false
                        }
                    }
                    .onKeyEvent {
                        if (it.key == Key.Escape) {
                            changeAllSelection(false)
                            true
                        } else {
                            false
                        }
                    }
                    .clickable(
                        indication = null,
                        interactionSource = tableInteractionSource,
                        onClick = {
                            //deselect all on click empty area
                            changeAllSelection(false)
                        },
                    ),
                drawOnEmpty = {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        EmptyDownloadsIcon()
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = myStringResource(Res.string.list_is_empty),
                            color = LocalContentColor.current.copy(alpha = 0.85f),
                            fontSize = 15.sp,
                        )
                        Text(
                            text = "Click Add URL to start downloading",
                            color = myColors.dimText,
                            fontSize = 12.sp,
                        )
                    }
                },
                wrapHeader = {
                    MyStyledTableHeader(itemHorizontalPadding = itemHorizontalPadding, content = it)
                },
                wrapItem = { index, item, rowContent ->
                    val isSelected = selectionList.contains(item.id)
                    var shouldWaitForSecondClick by remember {
                        mutableStateOf(false)
                    }
                    LaunchedEffect(shouldWaitForSecondClick) {
                        delay(DOUBLE_CLICK_DELAY.milliseconds)
                        if (shouldWaitForSecondClick) {
                            shouldWaitForSecondClick = false
                        }
                    }
                    val itemInteractionSource = remember { MutableInteractionSource() }
                    CompositionLocalProvider(
                        LocalDownloadItemProperties provides DownloadItemProperties(
                            isSelected,
                            item,
                        ),
                        LocalContentColor provides if (isSelected) {
                            myColors.selectedRowText
                        } else {
                            LocalContentColor.current
                        },
                    ) {
                        val windowInfo = LocalWindowInfo.current
                        WithContentAlpha(1f) {
                            val shape = myShapes.defaultRounded
                            Box(
                                Modifier
                                    .widthIn(min = getTableSize().visibleWidth)
                                    .ifThen(isSelected) {
                                        dragAndDropSource(
                                            drawDragDecoration = {},
                                            transferData = {
                                                val selectedDownloads = listToBeDragged
                                                if (selectedDownloads.isEmpty() || !isSelected) {
                                                    return@dragAndDropSource null
                                                }
                                                val shiftPressed = isShiftPressed(windowInfo)
                                                val supportedActions = listOf(
                                                    if (shiftPressed) {
                                                        DragAndDropTransferAction.Move
                                                    } else {
                                                        DragAndDropTransferAction.Copy
                                                    }
                                                )
                                                DragAndDropTransferData(
                                                    transferable = DragAndDropTransferable(
                                                        DownloadItemTransferable(selectedDownloads)
                                                    ),
                                                    supportedActions = supportedActions,
                                                )
                                            }
                                        )
                                    }
                                    .onClick(
                                        interactionSource = itemInteractionSource
                                    ) {
                                        if (shouldWaitForSecondClick) {
                                            onRequestOpenDownload(item.id)
                                            shouldWaitForSecondClick = false
                                        } else {
                                            if (isCtrlPressed(windowInfo)) {
                                                onItemSelectionChange(item.id, !isSelected)
                                            } else {
                                                changeAllSelection(false)
                                                onItemSelectionChange(item.id, true)
                                                shouldWaitForSecondClick = true
                                            }
                                        }
                                    }
                                    .onClick(
                                        matcher = PointerMatcher.mouse(PointerButton.Secondary),
                                    ) {
                                        onRequestOpenOption(item)
                                    }
                                    .onClick(
                                        enabled = lastSelectedId != null,
                                        keyboardModifiers = {
                                            this.isShiftPressed
                                        }
                                    ) {
                                        val lastSelected = lastSelectedId ?: return@onClick
                                        val currentId = item.id

                                        val ids = tableState.getARangeOfItems(
                                            list = downloadList,
                                            id = { it.id },
                                            fromItem = lastSelected,
                                            toItem = currentId,
                                        )
                                        newSelection(ids, true)
                                    }
                                    .padding(vertical = 1.dp)
                                    .clip(shape)
                                    .indication(
                                        interactionSource = itemInteractionSource,
                                        indication = LocalIndication.current
                                    )
                                    .hoverable(itemInteractionSource)
                                    .focusable(
                                        interactionSource = itemInteractionSource
                                    )
                                    .let {
                                        if (isSelected) {
                                            if (myColors.isAeroTheme) {
                                                it.aeroSelectedRow(myColors)
                                            } else {
                                                it.border(1.dp, myColors.primary.copy(alpha = 0.55f), shape)
                                                    .background(myColors.selectedRow)
                                            }
                                        } else {
                                            it.border(1.dp, Color.Transparent)
                                                .background(if (index % 2 == 1) myColors.alternateRow else Color.Transparent)
                                        }
                                    }
                                    .heightIn(min = 26.dp)
                                    .padding(vertical = 2.dp, horizontal = itemHorizontalPadding)
                            ) {
                                rowContent()
                            }
                        }
                    }
                }
            ) { cell, item ->
                when (cell) {
                    DownloadListCells.Check -> {
                        CheckCell(
                            onCheckedChange = { downloadId, isChecked ->
                                val currentSelection = selectionList.find {
                                    downloadId == it
                                }?.let { true } ?: false
                                onItemSelectionChange(downloadId, !currentSelection)
                            },
                            dItemState = item
                        )
                    }

                    DownloadListCells.Name -> {
                        NameCell(
                            itemState = item,
                            category = categoryManager.rememberCategoryOf(item.id),
                            fileIconProvider = fileIconProvider,
                        )
                    }

                    DownloadListCells.DateAdded -> {
                        DateAddedCell(item)
                    }

                    DownloadListCells.Size -> {
                        SizeCell(item)
                    }

                    DownloadListCells.Speed -> {
                        SpeedCell(item)
                    }

                    DownloadListCells.Status -> {
                        val reason = failedDownloadReasons[item.id]
                        StatusCell(item, reason)
                    }

                    DownloadListCells.TimeLeft -> {
                        TimeLeftCell(item)
                    }
                }
            }
        }
    }
}

/** A clean, theme-aware 2D download mark for the empty state. */
@Composable
private fun EmptyDownloadsIcon() {
    val accent = myColors.primary
    val muted = myColors.dimText
    Canvas(Modifier.size(104.dp)) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.048f

        // Soft outer & inner ring
        drawCircle(color = accent.copy(alpha = 0.08f), radius = w * 0.48f)
        drawCircle(
            color = accent.copy(alpha = 0.22f),
            radius = w * 0.42f,
            style = Stroke(width = stroke * 0.55f)
        )

        // Download arrow
        drawLine(
            color = accent,
            start = Offset(w * 0.5f, h * 0.24f),
            end = Offset(w * 0.5f, h * 0.56f),
            strokeWidth = stroke * 1.25f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = accent,
            start = Offset(w * 0.36f, h * 0.44f),
            end = Offset(w * 0.5f, h * 0.58f),
            strokeWidth = stroke * 1.25f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = accent,
            start = Offset(w * 0.64f, h * 0.44f),
            end = Offset(w * 0.5f, h * 0.58f),
            strokeWidth = stroke * 1.25f,
            cap = StrokeCap.Round
        )

        // Clean tray
        drawLine(
            color = muted.copy(alpha = 0.75f),
            start = Offset(w * 0.28f, h * 0.62f),
            end = Offset(w * 0.28f, h * 0.72f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = muted.copy(alpha = 0.75f),
            start = Offset(w * 0.28f, h * 0.72f),
            end = Offset(w * 0.72f, h * 0.72f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = muted.copy(alpha = 0.75f),
            start = Offset(w * 0.72f, h * 0.72f),
            end = Offset(w * 0.72f, h * 0.62f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

sealed interface DownloadListCells : TableCell<IDownloadItemState> {
    data object Check : DownloadListCells,
        CustomCellRenderer {
        override val id: String = "#"
        override val name: StringSource = "#".asStringSource()
        override val size: CellSize = CellSize.Fixed(26.dp)

        @Composable
        override fun drawHeader() {
            val c = LocalDownloadListContext.current
            CheckBox(
                c.isAllSelected,
                {
                    c.changeAllSelection(it)
                },
                modifier = Modifier.size(12.dp)
            )
        }
    }

    data object Name : DownloadListCells,
        SortableCell<IDownloadItemState> {
        override fun comparator(): Comparator<IDownloadItemState> = compareBy { it.name }

        override val id: String = "Name"
        override val name: StringSource = Res.string.name.asStringSource()
        override val size: CellSize = CellSize.Resizeable(50.dp..1000.dp, 200.dp)
    }

    data object Status : DownloadListCells,
        SortableCell<IDownloadItemState> {
        override fun comparator(): Comparator<IDownloadItemState> = compareBy(
            {
                it.statusOrFinished().order
            }, {
                when (it) {
                    is CompletedDownloadItemState -> 100
                    is ProcessingDownloadItemState -> it.percent ?: 0
                }
            }
        )

        override val id: String = "Status"
        override val name: StringSource = Res.string.status.asStringSource()
        override val size: CellSize = CellSize.Resizeable(100.dp..140.dp, 120.dp)
    }

    data object Size : DownloadListCells,
        SortableCell<IDownloadItemState> {
        override fun comparator(): Comparator<IDownloadItemState> = compareBy { it.contentLength }

        override val id: String = "Size"
        override val name: StringSource = Res.string.size.asStringSource()
        override val size: CellSize = CellSize.Resizeable(70.dp..110.dp, 70.dp)
    }

    data object Speed : DownloadListCells,
        SortableCell<IDownloadItemState> {
        override fun comparator(): Comparator<IDownloadItemState> = compareBy { it.speedOrNull() ?: 0L }

        override val id: String = "Speed"
        override val name: StringSource = Res.string.speed.asStringSource()
        override val size: CellSize = CellSize.Resizeable(70.dp..110.dp, 80.dp)
    }

    data object TimeLeft : DownloadListCells,
        SortableCell<IDownloadItemState> {
        override fun comparator(): Comparator<IDownloadItemState> = compareBy { it.remainingOrNull() ?: Long.MAX_VALUE }

        override val id: String = "Time Left"
        override val name: StringSource = Res.string.time_left.asStringSource()
        override val size: CellSize = CellSize.Resizeable(70.dp..150.dp, 100.dp)
    }

    data object DateAdded : DownloadListCells,
        SortableCell<IDownloadItemState> {
        override fun comparator(): Comparator<IDownloadItemState> = compareBy { it.dateAdded }

        override val id: String = "Date Added"
        override val name: StringSource = Res.string.date_added.asStringSource()
        override val size: CellSize = CellSize.Resizeable(90.dp..150.dp, 100.dp)
    }
}

@Composable
fun ShowDownloadOptions(
    options: MenuItem.SubMenu?,
    onDismiss: () -> Unit,
) {
    if (options != null) {
        CompositionLocalProvider(
            LocalMenuDisabledItemBehavior provides MenuDisabledItemBehavior.LowerOpacity
        ) {
            ShowOptionsInPopup(options, onDismiss)
        }
    }
}