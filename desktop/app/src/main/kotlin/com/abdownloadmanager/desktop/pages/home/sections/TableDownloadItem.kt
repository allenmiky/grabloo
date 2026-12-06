package com.abdownloadmanager.desktop.pages.home.sections

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.abdownloadmanager.resources.Res
import com.abdownloadmanager.shared.ui.widget.CheckBox
import com.abdownloadmanager.shared.ui.widget.Text
import com.abdownloadmanager.shared.util.*
import com.abdownloadmanager.shared.util.category.Category
import com.abdownloadmanager.shared.util.downloaderror.DownloadErrorReason
import com.abdownloadmanager.shared.util.ui.LocalContentColor
import com.abdownloadmanager.shared.util.ui.myColors
import com.abdownloadmanager.shared.util.ui.theme.myTextSizes
import com.abdownloadmanager.shared.util.ui.widget.MyIcon
import ir.amirab.downloader.downloaditem.DownloadJobStatus
import ir.amirab.downloader.monitor.CompletedDownloadItemState
import ir.amirab.downloader.monitor.IDownloadItemState
import ir.amirab.downloader.monitor.ProcessingDownloadItemState
import ir.amirab.downloader.utils.ExceptionUtils
import ir.amirab.util.compose.resources.MyStringResource
import ir.amirab.util.compose.resources.myStringResource
import ir.amirab.util.ifThen
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.periodUntil
import kotlinx.datetime.toLocalDateTime
import com.abdownloadmanager.shared.ui.modifier.aeroGlassPill
import com.abdownloadmanager.shared.ui.modifier.aeroRecessedField
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

val LocalDownloadItemProperties =
    compositionLocalOf<DownloadItemProperties> { error("not provided download properties") }


data class DownloadItemProperties(
    val isSelected: Boolean,
    val iDownloadItemState: IDownloadItemState,
)


@Composable
private fun isSelected(): Boolean {
    return LocalDownloadItemProperties.current.isSelected
}


@Composable
fun CheckCell(
    onCheckedChange: (Long, Boolean) -> Unit,
    dItemState: IDownloadItemState,
) {
    val isChecked = isSelected()
    CheckBox(
        value = isChecked,
        onValueChange = {
            onCheckedChange(dItemState.id, it)
        },
        modifier = Modifier.focusProperties {
            canFocus = false
        },
        size = 12.dp,
    )
}

@Composable
fun NameCell(
    itemState: IDownloadItemState,
    category: Category?,
    fileIconProvider: FileIconProvider,
) {
    val fileIcon = fileIconProvider.rememberIcon(itemState.name)
    Row(
        verticalAlignment = Alignment.CenterVertically
    ) {
        MyIcon(
            icon = fileIcon,
            modifier = Modifier.size(16.dp),
            contentDescription = null,
//            tint = LocalContentColor.current / 75
        )
        Spacer(Modifier.width(6.dp))
        Column {
            Text(
                text = itemState.name,
                maxLines = 1,
                fontSize = myTextSizes.base,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                category?.name ?: myStringResource(Res.string.general), maxLines = 1, fontSize = myTextSizes.xs,
                color = LocalContentColor.current / 50
            )
        }
    }

}

@Composable
fun TimeLeftCell(
    itemState: IDownloadItemState,
) {
    (itemState as? ProcessingDownloadItemState)?.remainingTime?.let { remaining ->
        Text(
            text = convertTimeRemainingToHumanReadable(remaining, TimeNames.ShortNames),
            maxLines = 1,
            fontSize = myTextSizes.base,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun DateAddedCell(
    itemState: IDownloadItemState,
) {
    var dateAddedString by remember { mutableStateOf("") }
    val useRelativeDateTime = LocalUseRelativeDateTime.current

    LaunchedEffect(
        itemState.dateAdded,
        useRelativeDateTime,
    ) {
        val instant = Instant.fromEpochMilliseconds(itemState.dateAdded)
        if (useRelativeDateTime) {
            while (isActive) {
                val now = Clock.System.now()
                val period = now.periodUntil(instant, TimeZone.UTC)
                val relativeTime = prettifyRelativeTime(period)
                dateAddedString = relativeTime
                delay(1.seconds)
            }
        } else {
            val dateTime = instant.toLocalDateTime(TimeZone.currentSystemDefault())
            dateAddedString = dateTime.format(MyDateAndTimeFormats.fullDateTime)
        }
    }
    Text(
        text = dateAddedString,
        maxLines = 1,
        fontSize = myTextSizes.base,
        overflow = TextOverflow.Ellipsis,
    )

}

@Composable
fun SpeedCell(
    itemState: IDownloadItemState,
) {
    (itemState as? ProcessingDownloadItemState)?.speed?.let { remaining ->
        if (itemState.status == DownloadJobStatus.Downloading) {
            Text(
                text = convertPositiveSpeedToHumanReadable(
                    remaining,
                    LocalSpeedUnit.current,
                ),
                maxLines = 1,
                fontSize = myTextSizes.base,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun SizeCell(
    item: IDownloadItemState,
) {
    item.contentLength.let {
        Text(
            convertPositiveSizeToHumanReadable(
                it,
                LocalSizeUnit.current
            ).rememberString(),
            maxLines = 1,
            fontSize = myTextSizes.base,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun StatusCell(
    itemState: IDownloadItemState,
    errorReason: DownloadErrorReason?,
) {
    when (itemState) {
        is ProcessingDownloadItemState -> {
            when (val status = itemState.status) {
                is DownloadJobStatus.Canceled -> {
                    ProgressAndPercent(
                        percent = itemState.percent,
                        status = if (ExceptionUtils.isNormalCancellation(status.e)) {
                            if (!itemState.gotAnyProgress) {
                                DownloadProgressStatus.Added
                            } else {
                                DownloadProgressStatus.Paused
                            }
                        } else {
                            DownloadProgressStatus.Error
                        },
                        gotAnyProgress = itemState.gotAnyProgress,
                        isWaiting = itemState.isWaiting,
                        errorReason = errorReason,
                    )
                }

                DownloadJobStatus.IDLE -> {
                    ProgressAndPercent(
                        percent = itemState.percent,
                        status = if (!itemState.gotAnyProgress) {
                            DownloadProgressStatus.Added
                        } else {
                            DownloadProgressStatus.Paused
                        },
                        gotAnyProgress = itemState.gotAnyProgress,
                        isWaiting = itemState.isWaiting,
                    )
                }

                DownloadJobStatus.Downloading -> {
                    ProgressAndPercent(
                        percent = itemState.percent,
                        status = DownloadProgressStatus.Downloading,
                        gotAnyProgress = itemState.gotAnyProgress,
                        isWaiting = itemState.isWaiting,
                    )
                }

                is DownloadJobStatus.PreparingFile -> {
                    ProgressAndPercent(
                        percent = status.percent,
                        status = DownloadProgressStatus.CreatingFile,
                        gotAnyProgress = itemState.gotAnyProgress,
                        isWaiting = itemState.isWaiting,
                    )
                }

                is DownloadJobStatus.Resuming -> {
                    ProgressAndPercent(
                        percent = itemState.percent,
                        status = DownloadProgressStatus.Resuming,
                        gotAnyProgress = itemState.gotAnyProgress,
                        isWaiting = itemState.isWaiting,
                    )
                }

                is DownloadJobStatus.Retrying -> {
                    ProgressAndPercent(
                        percent = itemState.percent,
                        status = DownloadProgressStatus.Retrying,
                        gotAnyProgress = itemState.gotAnyProgress,
                        isWaiting = itemState.isWaiting,
                    )
                }

                DownloadJobStatus.Finished,
                    -> Column {
                    SimpleStatus(
                        myStringResource(itemState.status.toStringResource()),
                        if (myColors.isFlatTheme && isSelected()) LocalContentColor.current else myColors.success,
                        aeroStyle = AeroStatusPillStyle.Finished,
                    )
                    Spacer(Modifier.height(2.dp))
                    ProgressStatus(
                        100,
                        if (myColors.isFlatTheme && isSelected()) SolidColor(Color.White) else myColors.successGradient,
                    )
                }
            }
        }

        is CompletedDownloadItemState -> {
            Column {
                SimpleStatus(
                    myStringResource(Res.string.finished),
                    if (myColors.isFlatTheme && isSelected()) LocalContentColor.current else myColors.success,
                    aeroStyle = AeroStatusPillStyle.Finished,
                )
                Spacer(Modifier.height(2.dp))
                ProgressStatus(
                    100,
                    if (myColors.isFlatTheme && isSelected()) SolidColor(Color.White) else myColors.successGradient,
                )
            }
        }
    }

}

@Composable
private fun DownloadJobStatus.toStringResource(): MyStringResource {
    return when (this) {
        is DownloadJobStatus.Canceled -> {
            Res.string.canceled
        }

        DownloadJobStatus.Downloading -> {
            Res.string.downloading
        }

        DownloadJobStatus.Finished -> {
            Res.string.finished
        }

        DownloadJobStatus.IDLE -> {
            Res.string.idle
        }

        is DownloadJobStatus.PreparingFile -> {
            Res.string.preparing_file
        }

        DownloadJobStatus.Resuming -> {
            Res.string.resuming
        }

        is DownloadJobStatus.Retrying -> {
            Res.string.retrying
        }
    }
}

private fun DownloadProgressStatus.toStringResource(): MyStringResource {
    return when (this) {
        DownloadProgressStatus.Added -> {
            Res.string.added
        }

        DownloadProgressStatus.Error -> {
            Res.string.error
        }

        DownloadProgressStatus.Paused -> {
            Res.string.paused
        }

        DownloadProgressStatus.CreatingFile -> {
            Res.string.creating_file
        }

        DownloadProgressStatus.Resuming -> {
            Res.string.resuming
        }

        DownloadProgressStatus.Downloading -> {
            Res.string.downloading
        }

        DownloadProgressStatus.Retrying -> {
            Res.string.retrying
        }
    }
}

private enum class AeroStatusPillStyle {
    Finished, Paused, Active, Added, Error
}

@Composable
private fun SimpleStatus(
    string: String,
    color: Color = LocalContentColor.current,
    aeroStyle: AeroStatusPillStyle = AeroStatusPillStyle.Active,
) {
    val (pillGradient, pillBorder, pillText) = when (aeroStyle) {
        AeroStatusPillStyle.Finished -> Triple(
            Brush.verticalGradient(if (myColors.isAeroDarkTheme) listOf(Color(0xFF264B34), Color(0xFF1E3A29)) else listOf(Color(0xFFE6F9EC), Color(0xFFC5F0D2))),
            if (myColors.isAeroDarkTheme) Color(0xFF5BAD75) else Color(0xFF6AC986),
            if (myColors.isAeroDarkTheme) Color(0xFFB5F0C4) else Color(0xFF135D29),
        )
        AeroStatusPillStyle.Paused -> Triple(
            Brush.verticalGradient(if (myColors.isAeroDarkTheme) listOf(Color(0xFF514021), Color(0xFF433217)) else listOf(Color(0xFFFFF4E0), Color(0xFFFFE0A8))),
            if (myColors.isAeroDarkTheme) Color(0xFFD6A347) else Color(0xFFE5A94C),
            if (myColors.isAeroDarkTheme) Color(0xFFFFE0A3) else Color(0xFF7A4500),
        )
        AeroStatusPillStyle.Active -> Triple(
            Brush.verticalGradient(if (myColors.isAeroDarkTheme) listOf(Color(0xFF21425E), Color(0xFF19364E)) else listOf(Color(0xFFE5F3FF), Color(0xFFC2E2FF))),
            if (myColors.isAeroDarkTheme) Color(0xFF5A9ED5) else Color(0xFF6BB0EB),
            if (myColors.isAeroDarkTheme) Color(0xFFB9DEFF) else Color(0xFF0D4C8A),
        )
        AeroStatusPillStyle.Added -> Triple(
            Brush.verticalGradient(if (myColors.isAeroDarkTheme) listOf(Color(0xFF354452), Color(0xFF2B3946)) else listOf(Color(0xFFF2F6FA), Color(0xFFE2EAF2))),
            if (myColors.isAeroDarkTheme) Color(0xFF8296A9) else Color(0xFFB5C7D9),
            if (myColors.isAeroDarkTheme) Color(0xFFD7E2ED) else Color(0xFF3B4D61),
        )
        AeroStatusPillStyle.Error -> Triple(
            Brush.verticalGradient(if (myColors.isAeroDarkTheme) listOf(Color(0xFF4A151B), Color(0xFF2E0D11)) else listOf(Color(0xFFFDECEC), Color(0xFFF9CACA))),
            if (myColors.isAeroDarkTheme) Color(0xFFC94A53) else Color(0xFFE07A7A),
            if (myColors.isAeroDarkTheme) Color(0xFFFFD6D9) else Color(0xFF8A1C1C),
        )
    }
    Text(
        text = string,
        modifier = if (myColors.isAeroTheme) {
            Modifier
                .aeroGlassPill(
                    colors = myColors,
                    tint = pillBorder,
                    shape = RoundedCornerShape(4.dp),
                    gradient = pillGradient,
                    borderColor = pillBorder,
                )
                .padding(horizontal = 5.dp, vertical = 1.dp)
        } else Modifier,
        maxLines = 1,
        fontSize = myTextSizes.base,
        overflow = TextOverflow.Ellipsis,
        color = if (myColors.isAeroTheme) pillText else color,
    )
}

private enum class DownloadProgressStatus {
    Added, Error, Paused, CreatingFile, Resuming, Downloading, Retrying
}

@Composable
private fun ProgressAndPercent(
    percent: Int?,
    status: DownloadProgressStatus,
    gotAnyProgress: Boolean,
    isWaiting: Boolean,
    errorReason: DownloadErrorReason? = null,
) {
    var isError = false
    val background = when (status) {
        DownloadProgressStatus.Error -> {
            isError = true
            myColors.errorGradient
        }

        DownloadProgressStatus.Paused, DownloadProgressStatus.Added -> myColors.warningGradient
        DownloadProgressStatus.CreatingFile -> myColors.infoGradient
        DownloadProgressStatus.Resuming -> myColors.infoGradient
        DownloadProgressStatus.Downloading -> myColors.primaryButtonGradient
        DownloadProgressStatus.Retrying -> myColors.errorGradient
    }
    val progressBackground = if (
        myColors.isFlatTheme && isSelected() && status == DownloadProgressStatus.Downloading
    ) {
        if (myColors.isLight) {
            Brush.linearGradient(listOf(Color(0xFF14532D), Color(0xFF14532D)))
        } else {
            Brush.linearGradient(listOf(Color(0xFFDCFCE7), Color(0xFFDCFCE7)))
        }
    } else {
        background
    }
    val progressFillColor = if (
        myColors.isFlatTheme && isSelected() && status == DownloadProgressStatus.Downloading
    ) {
        Color.White
    } else {
        null
    }
    val aeroFill = if (myColors.isAeroTheme) when (status) {
        DownloadProgressStatus.Paused, DownloadProgressStatus.Added -> Brush.verticalGradient(
            0.0f to Color(0xFFFFD166), 0.48f to Color(0xFFF59E0B),
            0.50f to Color(0xFFD97706), 1.0f to Color(0xFFFBBF24),
        )
        DownloadProgressStatus.Downloading, DownloadProgressStatus.Resuming -> Brush.verticalGradient(
            0.0f to Color(0xFF6BC4FF), 0.48f to Color(0xFF2B95EB),
            0.50f to Color(0xFF1476D1), 1.0f to Color(0xFF2693EB),
        )
        else -> background
    } else background
    val aeroStyle = when (status) {
        DownloadProgressStatus.Error, DownloadProgressStatus.Retrying -> AeroStatusPillStyle.Error
        DownloadProgressStatus.Paused -> AeroStatusPillStyle.Paused
        DownloadProgressStatus.Added -> AeroStatusPillStyle.Added
        DownloadProgressStatus.CreatingFile, DownloadProgressStatus.Resuming, DownloadProgressStatus.Downloading -> AeroStatusPillStyle.Active
    }

    var statusString = myStringResource(
        if (isWaiting) {
            Res.string.waiting
        } else {
            status.toStringResource()
        }
    )
    if (isError && errorReason != null) {
        statusString = errorReason.title
    }
    Column {
        val statusText = if (gotAnyProgress) {
            "${percent ?: "."}% $statusString"
        } else {
            statusString
        }
        SimpleStatus(
            string = statusText,
            color = if (isError) {
                myColors.error
            } else {
                LocalContentColor.current
            },
            aeroStyle = aeroStyle,
        )
        if (status != DownloadProgressStatus.Added) {
            Spacer(Modifier.height(2.dp))
            ProgressStatus(
                percent, if (myColors.isAeroTheme) aeroFill else progressBackground, progressFillColor
            )
        }
    }
}

@Composable
private fun ProgressStatus(
    percent: Int?,
    background: Brush = myColors.primaryButtonGradient,
    fillColor: Color? = null,
) {
    val shape = RoundedCornerShape(2.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .height(if (myColors.isAeroTheme) 7.dp else 4.dp)
            .ifThen(myColors.isAeroTheme) { aeroRecessedField(myColors, shape) }
            .ifThen(!myColors.isAeroTheme) { clip(shape).background(myColors.divider) }
        ) {
            if (percent != null) {
                val w = (percent / 100f).coerceIn(0f..1f)
                Spacer(
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(
                            animateFloatAsState(
                                w,
                                tween(100)
                            ).value
                        )
                        .clip(shape)
                        .background(fillColor?.let { SolidColor(it) } ?: background)
                        .ifThen(myColors.isAeroTheme) {
                            border(1.dp, Color(0xFF8CA8C4), shape)
                        }
                    )
        }
    }
}
