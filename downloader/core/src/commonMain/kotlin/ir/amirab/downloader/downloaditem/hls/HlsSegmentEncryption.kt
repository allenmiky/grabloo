package ir.amirab.downloader.downloaditem.hls

import io.lindstrom.m3u8.model.KeyMethod
import io.lindstrom.m3u8.model.MediaPlaylist
import io.lindstrom.m3u8.model.SegmentKey
import ir.amirab.downloader.connection.HttpDownloaderClient
import ir.amirab.downloader.connection.response.expectSuccess
import ir.amirab.downloader.downloaditem.http.HttpDownloadCredentials
import ir.amirab.downloader.downloaditem.http.IHttpBasedDownloadCredentials
import ir.amirab.util.HttpUrlUtils
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import okio.Buffer
import okio.Source
import okio.Timeout
import java.io.IOException
import java.net.URLDecoder
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

internal const val AES_128_KEY_SIZE_BYTES = 16
private const val IDENTITY_KEY_FORMAT = "identity"
private const val MAX_KEY_RESPONSE_BYTES = 1024L
private const val DEFAULT_CIPHER_CHUNK_BYTES = 8192L

@Serializable
data class HlsSegmentEncryption(
    val keyUri: String,
    val ivHex: String? = null,
)

/**
 * Resolves the effective encryption specification for every media segment in [playlist]
 * according to RFC 8216 Section 4.3.2.4, where an `#EXT-X-KEY` tag applies to its
 * immediately following segment and all subsequent segments until overridden.
 */
fun resolveEffectiveSegmentEncryptions(
    playlist: MediaPlaylist,
    playlistUrl: String? = null,
): List<HlsSegmentEncryption?> {
    val activeKeysByFormat = linkedMapOf<String, SegmentKey>()
    val mediaSegments = playlist.mediaSegments()
    val resolved = ArrayList<HlsSegmentEncryption?>(mediaSegments.size)

    for (segment in mediaSegments) {
        for (key in segment.segmentKeys()) {
            if (key.method() == KeyMethod.NONE) {
                activeKeysByFormat.clear()
            } else {
                val keyFormat = key.keyFormat()
                    .orElse(IDENTITY_KEY_FORMAT)
                    .ifBlank { IDENTITY_KEY_FORMAT }
                    .lowercase()
                activeKeysByFormat[keyFormat] = key
            }
        }

        if (activeKeysByFormat.isEmpty()) {
            resolved.add(null)
            continue
        }

        val identityKey = activeKeysByFormat[IDENTITY_KEY_FORMAT]
        if (identityKey != null) {
            when (identityKey.method()) {
                KeyMethod.NONE -> resolved.add(null)
                KeyMethod.AES_128 -> {
                    val rawUri = identityKey.uri().orElse(null)?.trim()
                        ?.takeIf { it.isNotEmpty() }
                        ?: throw BadHLSResponseException("AES-128 HLS key is missing URI")
                    val resolvedUri = if (playlistUrl != null) {
                        resolveHlsKeyUri(rawUri, playlistUrl)
                    } else {
                        rawUri
                    }
                    val ivHex = identityKey.iv().orElse(null)?.trim()
                        ?.takeIf { it.isNotEmpty() }
                        ?.also { validateHlsIvHex(it) }
                    resolved.add(
                        HlsSegmentEncryption(
                            keyUri = resolvedUri,
                            ivHex = ivHex,
                        )
                    )
                }
                KeyMethod.SAMPLE_AES, KeyMethod.SAMPLE_AES_CTR -> {
                    throw UnsupportedOperationException(
                        "DRM / sample-encrypted HLS playlists (${identityKey.method()}) are not supported"
                    )
                }
            }
        } else {
            val summary = activeKeysByFormat.entries.joinToString { "${it.value.method()}(${it.key})" }
            throw UnsupportedOperationException(
                "DRM / unsupported key-format HLS playlists ($summary) are not supported"
            )
        }
    }

    return resolved
}

internal fun resolveHlsKeyUri(rawKeyUri: String, baseUrl: String): String {
    val trimmed = rawKeyUri.trim()
    if (trimmed.startsWith("data:", ignoreCase = true)) {
        return trimmed
    }
    if (HttpUrlUtils.isValidUrl(trimmed)) {
        return trimmed
    }
    val base = runCatching { HttpUrlUtils.createURL(baseUrl) }.getOrNull()
        ?: throw BadHLSResponseException("Cannot resolve relative HLS key URI '$trimmed' against invalid base '$baseUrl'")
    return base.resolve(trimmed)?.toString()
        ?: throw BadHLSResponseException("Invalid HLS key URI: '$trimmed'")
}

internal fun validateHlsIvHex(ivHex: String): ByteArray {
    val normalized = ivHex.trim()
        .removePrefix("0x")
        .removePrefix("0X")
    if (normalized.isEmpty() || normalized.length > 32 || !normalized.all { it.isHexDigit() }) {
        throw BadHLSResponseException("Invalid HLS IV format: '$ivHex'")
    }
    val padded = normalized.padStart(32, '0')
    return ByteArray(AES_128_KEY_SIZE_BYTES) { index ->
        padded.substring(index * 2, index * 2 + 2).toInt(16).toByte()
    }
}

private fun Char.isHexDigit(): Boolean =
    this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'

fun resolveSegmentIvBytes(ivHex: String?, segmentIndex: Long): ByteArray {
    if (!ivHex.isNullOrBlank()) {
        return validateHlsIvHex(ivHex)
    }
    require(segmentIndex >= 0) {
        "Media sequence index must be non-negative for implicit HLS IV, got $segmentIndex"
    }
    return ByteBuffer.allocate(AES_128_KEY_SIZE_BYTES).apply {
        putLong(8, segmentIndex)
    }.array()
}

fun decodeDataUriKey(dataUri: String): ByteArray {
    val commaIndex = dataUri.indexOf(',')
    if (commaIndex == -1 || !dataUri.startsWith("data:", ignoreCase = true)) {
        throw IOException("Malformed data URI for HLS AES-128 key")
    }
    val meta = dataUri.substring(5, commaIndex)
    val payload = dataUri.substring(commaIndex + 1)
    val isBase64 = meta.split(';').any { it.equals("base64", ignoreCase = true) }
    val keyBytes = if (isBase64) {
        try {
            Base64.getDecoder().decode(payload.trim())
        } catch (e: IllegalArgumentException) {
            throw IOException("Invalid base64 HLS key data URI: ${e.message}", e)
        }
    } else {
        URLDecoder.decode(payload, Charsets.UTF_8).toByteArray(Charsets.ISO_8859_1)
    }
    if (keyBytes.size != AES_128_KEY_SIZE_BYTES) {
        throw IOException(
            "Invalid AES-128 key size in data URI: ${keyBytes.size} bytes (expected $AES_128_KEY_SIZE_BYTES)"
        )
    }
    return keyBytes
}

/**
 * Wraps [upstream] so encrypted AES-128-CBC PKCS#5/PKCS#7 HLS segment bytes are
 * transparently decrypted as they are streamed to disk.
 */
fun createAes128DecryptingSource(
    upstream: Source,
    keyBytes: ByteArray,
    ivBytes: ByteArray,
): Source {
    require(keyBytes.size == AES_128_KEY_SIZE_BYTES) {
        "AES-128 key must be $AES_128_KEY_SIZE_BYTES bytes, got ${keyBytes.size}"
    }
    require(ivBytes.size == AES_128_KEY_SIZE_BYTES) {
        "AES-128 IV must be $AES_128_KEY_SIZE_BYTES bytes, got ${ivBytes.size}"
    }
    val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding").apply {
        init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(ivBytes))
    }
    return object : Source {
        private val encryptedBuffer = Buffer()
        private val decryptedBuffer = Buffer()
        private var upstreamEof = false

        override fun read(sink: Buffer, byteCount: Long): Long {
            require(byteCount >= 0L) { "byteCount < 0: $byteCount" }
            if (byteCount == 0L) return 0L

            while (decryptedBuffer.size == 0L && !upstreamEof) {
                val readCount = upstream.read(encryptedBuffer, DEFAULT_CIPHER_CHUNK_BYTES)
                if (readCount == -1L) {
                    upstreamEof = true
                    val finalBytes = try {
                        cipher.doFinal()
                    } catch (e: GeneralSecurityException) {
                        throw IOException("Failed to decrypt HLS AES-128 segment: ${e.message}", e)
                    }
                    if (finalBytes.isNotEmpty()) {
                        decryptedBuffer.write(finalBytes)
                    }
                } else if (readCount > 0L) {
                    val encryptedChunk = encryptedBuffer.readByteArray()
                    val plainChunk = cipher.update(encryptedChunk)
                    if (plainChunk != null && plainChunk.isNotEmpty()) {
                        decryptedBuffer.write(plainChunk)
                    }
                }
            }

            if (decryptedBuffer.size == 0L) {
                return -1L
            }
            val toEmit = minOf(byteCount, decryptedBuffer.size)
            sink.write(decryptedBuffer, toEmit)
            return toEmit
        }

        override fun timeout(): Timeout = upstream.timeout()

        override fun close() {
            encryptedBuffer.clear()
            decryptedBuffer.clear()
            upstream.close()
        }
    }
}

class HlsAesKeyProvider(
    private val client: HttpDownloaderClient,
    private val getBaseUrl: () -> String,
    private val getCredentials: () -> IHttpBasedDownloadCredentials?,
) {
    private val cache = ConcurrentHashMap<String, ByteArray>()
    private val fetchMutex = Mutex()

    fun clear() {
        cache.clear()
    }

    suspend fun getKey(rawKeyUri: String): ByteArray {
        val resolvedUri = resolveHlsKeyUri(rawKeyUri, getBaseUrl())
        cache[resolvedUri]?.let { return it }
        return fetchMutex.withLock {
            cache[resolvedUri]?.let { return@withLock it }
            val fetched = if (resolvedUri.startsWith("data:", ignoreCase = true)) {
                decodeDataUriKey(resolvedUri)
            } else {
                fetchRemoteKey(resolvedUri)
            }
            cache[resolvedUri] = fetched
            fetched
        }
    }

    private suspend fun fetchRemoteKey(resolvedUrl: String): ByteArray {
        val creds = getCredentials()
        val keyCredentials = HttpDownloadCredentials(
            link = resolvedUrl,
            headers = creds?.headers,
            username = creds?.username,
            password = creds?.password,
            userAgent = creds?.userAgent,
            downloadPage = creds?.downloadPage,
            browserProxy = creds?.browserProxy,
        )
        return client.connect(keyCredentials, null, null).use { connection ->
            connection.responseInfo.expectSuccess()
            val buffer = Buffer()
            while (buffer.size <= MAX_KEY_RESPONSE_BYTES) {
                val read = connection.source.read(buffer, MAX_KEY_RESPONSE_BYTES + 1L - buffer.size)
                if (read == -1L) break
            }
            val bytes = buffer.readByteArray()
            if (bytes.size != AES_128_KEY_SIZE_BYTES) {
                throw IOException(
                    "Invalid AES-128 HLS key response from '$resolvedUrl': got ${bytes.size} bytes (expected $AES_128_KEY_SIZE_BYTES)"
                )
            }
            bytes
        }
    }
}
