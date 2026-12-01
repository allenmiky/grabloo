package ir.amirab.downloader.downloaditem.torrent

import ir.amirab.downloader.connection.IResponseInfo

data class TorrentFileEntry(
    val index: Int,
    val path: String,
    val size: Long,
)

data class TorrentResponseInfo(
    val name: String,
    val totalSize: Long,
    val infoHash: String,
    val files: List<TorrentFileEntry>,
    val isMagnet: Boolean,
) : IResponseInfo {
    override val isSuccessFul: Boolean = true
    override val requiresAuth: Boolean = false
    override val requireBasicAuth: Boolean = false
    override val resumeSupport: Boolean = true
    override val isWebPage: Boolean = false
    override val unsuccessFullException: Throwable? = null
}
