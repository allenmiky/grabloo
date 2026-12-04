package com.abdownloadmanager.shared.downloaderinui.hls

import ir.amirab.downloader.connection.Connection
import ir.amirab.downloader.connection.response.HttpResponseInfo
import ir.amirab.downloader.downloaditem.hls.HLSResponseInfo
import ir.amirab.downloader.downloaditem.hls.createAes128DecryptingSource
import ir.amirab.downloader.downloaditem.hls.decodeDataUriKey
import ir.amirab.downloader.downloaditem.hls.resolveSegmentIvBytes
import ir.amirab.downloader.part.MediaSegment
import kotlinx.serialization.json.Json
import okio.Buffer
import okio.Source
import okio.Timeout
import java.io.IOException
import java.nio.ByteBuffer
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class HlsEncryptionTest {
    private fun hlsResponseInfo(requestUrl: String) = HttpResponseInfo(
        statusCode = 200,
        message = "OK",
        requestUrl = requestUrl,
        responseHeaders = mapOf("content-type" to "application/vnd.apple.mpegurl"),
    )

    private fun parseHls(m3u8: String, requestUrl: String = "https://cdn.example.com/videos/playlist.m3u8"): HLSResponseInfo {
        return HLSResponseInfo.fromConnection(
            Connection(
                source = Buffer().writeUtf8(m3u8),
                contentLength = m3u8.length.toLong(),
                responseInfo = hlsResponseInfo(requestUrl),
            )
        )
    }

    @Test
    fun aes128KeyPropagatesAcrossSegmentsAndSupportsRotationAndNone() {
        val m3u8 = """
            #EXTM3U
            #EXT-X-VERSION:3
            #EXT-X-MEDIA-SEQUENCE:10
            #EXT-X-TARGETDURATION:10
            #EXT-X-KEY:METHOD=AES-128,URI="keys/first.key?token=1",IV=0x47db1735bdd3f33255e3b31c6425af87
            #EXTINF:10.0,
            seg10.ts
            #EXTINF:10.0,
            seg11.ts
            #EXT-X-KEY:METHOD=NONE
            #EXTINF:10.0,
            seg12.ts
            #EXT-X-KEY:METHOD=AES-128,URI="https://keys.other.test/second.key"
            #EXTINF:10.0,
            seg13.ts
        """.trimIndent()

        val info = parseHls(m3u8)
        assertEquals(4, info.segmentEncryptions.size)
        assertEquals("https://cdn.example.com/videos/keys/first.key?token=1", info.segmentEncryptions[0]?.keyUri)
        assertEquals("0x47db1735bdd3f33255e3b31c6425af87", info.segmentEncryptions[0]?.ivHex)
        assertEquals(info.segmentEncryptions[0], info.segmentEncryptions[1])
        assertNull(info.segmentEncryptions[2])
        assertEquals("https://keys.other.test/second.key", info.segmentEncryptions[3]?.keyUri)
        assertNull(info.segmentEncryptions[3]?.ivHex)
    }

    @Test
    fun dualKeyPlaylistPrefersIdentityAes128OverFairPlayDrmKey() {
        val m3u8 = """
            #EXTM3U
            #EXT-X-VERSION:5
            #EXT-X-TARGETDURATION:6
            #EXT-X-KEY:METHOD=SAMPLE-AES,URI="skd://fairplay.example/key",KEYFORMAT="com.apple.streamingkeydelivery"
            #EXT-X-KEY:METHOD=AES-128,URI="https://cdn.example.com/clear.key",IV=0x00000000000000000000000000000001
            #EXTINF:6.0,
            seg0.ts
        """.trimIndent()

        val info = parseHls(m3u8)
        assertEquals("https://cdn.example.com/clear.key", info.segmentEncryptions.single()?.keyUri)
    }

    @Test
    fun sampleAesDrmWithoutIdentityAes128IsRejected() {
        val m3u8 = """
            #EXTM3U
            #EXT-X-VERSION:5
            #EXT-X-TARGETDURATION:6
            #EXT-X-KEY:METHOD=SAMPLE-AES,URI="skd://fairplay.example/key",KEYFORMAT="com.apple.streamingkeydelivery"
            #EXTINF:6.0,
            seg0.ts
        """.trimIndent()

        assertFailsWith<UnsupportedOperationException> {
            parseHls(m3u8)
        }
    }

    @Test
    fun sampleAesCtrDrmIsRejected() {
        val m3u8 = """
            #EXTM3U
            #EXT-X-VERSION:6
            #EXT-X-TARGETDURATION:6
            #EXT-X-KEY:METHOD=SAMPLE-AES-CTR,URI="urn:uuid:edef8ba9-79d6-4ace-a3c8-27dcd51d21ed"
            #EXTINF:6.0,
            seg0.ts
        """.trimIndent()

        assertFailsWith<UnsupportedOperationException> {
            parseHls(m3u8)
        }
    }

    @Test
    fun ivResolvesExplicitHexOrBigEndianMediaSequence() {
        val explicit = resolveSegmentIvBytes("0x0102", segmentIndex = 99L)
        assertEquals(16, explicit.size)
        assertEquals(0x01.toByte(), explicit[14])
        assertEquals(0x02.toByte(), explicit[15])

        val implicit = resolveSegmentIvBytes(null, segmentIndex = 0x123456L)
        val expected = ByteBuffer.allocate(16).putLong(8, 0x123456L).array()
        assertContentEquals(expected, implicit)
    }

    @Test
    fun decryptsAes128CbcStreamAccuratelyAcrossArbitraryChunkReads() {
        val key = ByteArray(16) { (it + 1).toByte() }
        val iv = ByteArray(16) { (0xA0 + it).toByte() }
        val plaintext = ByteArray(4099) { ((it * 31) % 251).toByte() }

        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding").apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        }
        val encrypted = cipher.doFinal(plaintext)

        // Simulate trickling 13-byte network reads from upstream
        val trickleUpstream = object : Source {
            private val backing = Buffer().write(encrypted)
            override fun read(sink: Buffer, byteCount: Long): Long {
                return backing.read(sink, minOf(byteCount, 13L))
            }
            override fun timeout(): Timeout = Timeout.NONE
            override fun close() = backing.clear()
        }

        val decryptingSource = createAes128DecryptingSource(trickleUpstream, key, iv)
        val out = Buffer()
        val readChunk = Buffer()
        while (true) {
            val n = decryptingSource.read(readChunk, 7L)
            if (n == -1L) break
            out.write(readChunk, n)
        }
        decryptingSource.close()

        assertContentEquals(plaintext, out.readByteArray())
    }

    @Test
    fun truncatedEncryptedSegmentThrowsIoExceptionInsteadOfCorruptOutput() {
        val key = ByteArray(16) { 0x11 }
        val iv = ByteArray(16) { 0x22 }
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding").apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        }
        val encrypted = cipher.doFinal("hello encrypted hls stream".encodeToByteArray())
        val truncated = encrypted.copyOf(encrypted.size - 3)

        val decryptingSource = createAes128DecryptingSource(Buffer().write(truncated), key, iv)
        val sink = Buffer()
        assertFailsWith<IOException> {
            while (decryptingSource.read(sink, 1024L) != -1L) {
                sink.clear()
            }
        }
    }

    @Test
    fun dataUriAesKeyDecodesSixteenBytes() {
        val expected = ByteArray(16) { (it * 7).toByte() }
        val b64 = Base64.getEncoder().encodeToString(expected)
        val decoded = decodeDataUriKey("data:application/octet-stream;base64,$b64")
        assertContentEquals(expected, decoded)
    }

    @Test
    fun mediaSegmentDeserializesLegacyJsonWithoutEncryptionField() {
        val json = """{"segmentIndex":5,"link":"seg5.ts","duration":6.0,"isCompleted":true}"""
        val segment = Json.decodeFromString(MediaSegment.serializer(), json)
        assertEquals(5L, segment.segmentIndex)
        assertNull(segment.encryption)
    }
}
