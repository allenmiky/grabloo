package ir.amirab.downloader.downloaditem.hls

import ir.amirab.downloader.connection.Connection
import ir.amirab.downloader.connection.HttpDownloaderClient
import ir.amirab.downloader.connection.response.HttpResponseInfo
import ir.amirab.downloader.destination.DestWriter
import ir.amirab.downloader.downloaditem.http.HttpDownloadCredentials
import ir.amirab.downloader.downloaditem.http.IHttpBasedDownloadCredentials
import ir.amirab.downloader.part.MediaSegment
import ir.amirab.downloader.part.PartDownloader
import ir.amirab.util.HttpUrlUtils
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import ir.amirab.downloader.utils.speedlimiter.SpeedLimiter
import kotlin.coroutines.cancellation.CancellationException

class HLSPartDownloader(
    part: MediaSegment,
    getDestWriter: () -> DestWriter,
    private val baseURL: String,
    private val client: HttpDownloaderClient,
    private val speedLimiters: List<SpeedLimiter>,
    private val downloadCredentials: IHttpBasedDownloadCredentials? = null,
    private val keyProvider: HlsAesKeyProvider? = null,
) : PartDownloader<
        MediaSegment
        >(
    part = part,
    getDestWriter = getDestWriter,
) {
    override fun howMuchCanRead(maxAllowed: Long): Long {
        return maxAllowed
    }

    override suspend fun connectAndVerify(): Connection<HttpResponseInfo> {
        val fullLink = part.link
            .takeIf { HttpUrlUtils.isValidUrl(it) }
            ?.let(HttpUrlUtils::createURL)
            ?: HttpUrlUtils.createURL(baseURL).resolve(part.link)
        requireNotNull(fullLink) {
            "link is incorrect! ${part.link}"
        }
        val credentials = HttpDownloadCredentials(
            link = fullLink.toString(),
            headers = downloadCredentials?.headers,
            username = downloadCredentials?.username,
            password = downloadCredentials?.password,
            userAgent = downloadCredentials?.userAgent,
            downloadPage = downloadCredentials?.downloadPage,
            browserProxy = downloadCredentials?.browserProxy,
        )
        val connect = client.connect(
            credentials,
            null, null,
        )
        if (stop || !currentCoroutineContext().isActive) {
            connect.close()
            throw CancellationException()
        }
        if (!connect.responseInfo.isSuccessFul) {
            connect.close()
            throw CancellationException()
        }
        val encryption = part.encryption
        val rateLimitedSource = speedLimiters.fold(connect.source) { acc, thr ->
            thr.source(acc)
        }
        val finalSource = if (encryption != null) {
            val provider = keyProvider ?: HlsAesKeyProvider(
                client = client,
                getBaseUrl = { baseURL },
                getCredentials = { downloadCredentials },
            )
            val keyBytes = try {
                provider.getKey(encryption.keyUri)
            } catch (e: Throwable) {
                connect.close()
                throw e
            }
            if (stop || !currentCoroutineContext().isActive) {
                connect.close()
                throw CancellationException()
            }
            val ivBytes = resolveSegmentIvBytes(
                ivHex = encryption.ivHex,
                segmentIndex = part.segmentIndex,
            )
            createAes128DecryptingSource(
                upstream = rateLimitedSource,
                keyBytes = keyBytes,
                ivBytes = ivBytes,
            )
        } else {
            rateLimitedSource
        }
        part.length = connect.responseInfo.contentLength
        return connect.copy(source = finalSource)
    }

    override fun onCanceled(e: Throwable) {
        if (!part.isCompleted) {
            // we should restart failed parts
            part.resetCurrent()
        }
        super.onCanceled(e)
    }

    override fun onFinish() {
        part.isCompleted = true
        super.onFinish()
    }
}
