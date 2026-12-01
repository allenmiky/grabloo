package ir.amirab.downloader.downloaditem.torrent

import arrow.core.Option
import arrow.core.getOrElse
import ir.amirab.downloader.downloaditem.IDownloadCredentials
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.io.File

@Serializable
@SerialName("torrent")
data class TorrentDownloadCredentials(
    override val link: String,
    override val downloadPage: String? = null,
    override val infoHash: String? = null,
    override val selectedFileIndices: List<Int> = emptyList(),
    override val seedRatioLimit: Float = DEFAULT_SEED_RATIO,
    override val seedingTimeMinutes: Int = DEFAULT_SEED_TIME_MINUTES,
) : ITorrentCredentials {
    override fun copy(
        link: Option<String>,
        downloadPage: Option<String?>,
    ): IDownloadCredentials {
        return copy(
            link = link.getOrElse { this.link },
            downloadPage = downloadPage.getOrElse { this.downloadPage },
        )
    }

    override fun validateCredentials() {
        require(isTorrentOrMagnetLink(link)) {
            "Not a valid magnet URI or .torrent file/URL: $link"
        }
    }

    companion object {
        const val DEFAULT_SEED_RATIO = 0.0f
        const val DEFAULT_SEED_TIME_MINUTES = 0

        fun empty() = TorrentDownloadCredentials(link = "")

        fun isMagnetLink(link: String): Boolean =
            link.trim().startsWith("magnet:?", ignoreCase = true)

        fun isTorrentFileOrUrl(link: String): Boolean {
            val trimmed = link.trim()
            if (trimmed.isEmpty()) return false
            val lower = trimmed.substringBefore('?').substringBefore('#').lowercase()
            if (lower.endsWith(".torrent")) return true
            val file = runCatching { File(trimmed) }.getOrNull()
            return file != null && file.isFile && file.extension.equals("torrent", ignoreCase = true)
        }

        fun isTorrentOrMagnetLink(link: String): Boolean =
            isMagnetLink(link) || isTorrentFileOrUrl(link)
    }
}

interface ITorrentCredentials : IDownloadCredentials {
    val infoHash: String?
    val selectedFileIndices: List<Int>
    val seedRatioLimit: Float
    val seedingTimeMinutes: Int
}
