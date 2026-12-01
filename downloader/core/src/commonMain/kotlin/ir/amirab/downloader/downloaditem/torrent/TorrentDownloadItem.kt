package ir.amirab.downloader.downloaditem.torrent

import arrow.core.Option
import arrow.core.getOrElse
import ir.amirab.downloader.downloaditem.DownloadStatus
import ir.amirab.downloader.downloaditem.IDownloadCredentials
import ir.amirab.downloader.downloaditem.IDownloadItem
import ir.amirab.downloader.downloaditem.IDownloadItem.Companion.LENGTH_UNKNOWN
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
@SerialName("torrent")
data class TorrentDownloadItem(
    override var id: Long,
    override var folder: String,
    override var name: String,
    override var link: String,
    override var contentLength: Long = LENGTH_UNKNOWN,
    override var downloadPage: String? = null,
    override var dateAdded: Long = 0,
    override var startTime: Long? = null,
    override var completeTime: Long? = null,
    override var status: DownloadStatus = DownloadStatus.Added,
    override var preferredConnectionCount: Int? = null,
    override var speedLimit: Long = 0,
    override var fileChecksum: String? = null,
    override var infoHash: String? = null,
    override var selectedFileIndices: List<Int> = emptyList(),
    override var seedRatioLimit: Float = TorrentDownloadCredentials.DEFAULT_SEED_RATIO,
    override var seedingTimeMinutes: Int = TorrentDownloadCredentials.DEFAULT_SEED_TIME_MINUTES,
    var totalUploaded: Long = 0,
) : IDownloadItem, ITorrentCredentials {
    override fun copy(
        id: Option<Long>,
        folder: Option<String>,
        name: Option<String>,
        link: Option<String>,
        contentLength: Option<Long>,
        downloadPage: Option<String?>,
        dateAdded: Option<Long>,
        startTime: Option<Long?>,
        completeTime: Option<Long?>,
        status: Option<DownloadStatus>,
        preferredConnectionCount: Option<Int?>,
        speedLimit: Option<Long>,
        fileChecksum: Option<String?>,
    ): IDownloadItem {
        return copy(
            id = id.getOrElse { this.id },
            folder = folder.getOrElse { this.folder },
            name = name.getOrElse { this.name },
            link = link.getOrElse { this.link },
            contentLength = contentLength.getOrElse { this.contentLength },
            downloadPage = downloadPage.getOrElse { this.downloadPage },
            dateAdded = dateAdded.getOrElse { this.dateAdded },
            startTime = startTime.getOrElse { this.startTime },
            completeTime = completeTime.getOrElse { this.completeTime },
            status = status.getOrElse { this.status },
            preferredConnectionCount = preferredConnectionCount.getOrElse { this.preferredConnectionCount },
            speedLimit = speedLimit.getOrElse { this.speedLimit },
            fileChecksum = fileChecksum.getOrElse { this.fileChecksum },
        )
    }

    override fun copy(
        link: Option<String>,
        downloadPage: Option<String?>,
    ): TorrentDownloadItem {
        return copy(
            link = link.getOrElse { this.link },
            downloadPage = downloadPage.getOrElse { this.downloadPage },
        )
    }

    override fun validateItem() {
        validateCredentials()
    }

    override fun validateCredentials() {
        require(TorrentDownloadCredentials.isTorrentOrMagnetLink(link)) {
            "Not a valid magnet URI or .torrent file/URL: $link"
        }
    }

    override fun withCredentials(credentials: IDownloadCredentials): TorrentDownloadItem {
        if (credentials !is ITorrentCredentials) return this
        return copy(
            link = credentials.link,
            downloadPage = credentials.downloadPage,
            infoHash = credentials.infoHash ?: this.infoHash,
            selectedFileIndices = credentials.selectedFileIndices.ifEmpty { this.selectedFileIndices },
            seedRatioLimit = credentials.seedRatioLimit,
            seedingTimeMinutes = credentials.seedingTimeMinutes,
        )
    }

    companion object {
        fun createWithCredentials(
            credentials: ITorrentCredentials,
            id: Long,
            folder: String,
            name: String,
            contentLength: Long = LENGTH_UNKNOWN,
            dateAdded: Long = 0,
            startTime: Long? = null,
            completeTime: Long? = null,
            status: DownloadStatus = DownloadStatus.Added,
            preferredConnectionCount: Int? = null,
            speedLimit: Long = 0,
            fileChecksum: String? = null,
        ): TorrentDownloadItem {
            return TorrentDownloadItem(
                id = id,
                folder = folder,
                name = name,
                link = credentials.link,
                contentLength = contentLength,
                downloadPage = credentials.downloadPage,
                dateAdded = dateAdded,
                startTime = startTime,
                completeTime = completeTime,
                status = status,
                preferredConnectionCount = preferredConnectionCount,
                speedLimit = speedLimit,
                fileChecksum = fileChecksum,
                infoHash = credentials.infoHash,
                selectedFileIndices = credentials.selectedFileIndices,
                seedRatioLimit = credentials.seedRatioLimit,
                seedingTimeMinutes = credentials.seedingTimeMinutes,
            )
        }
    }
}
