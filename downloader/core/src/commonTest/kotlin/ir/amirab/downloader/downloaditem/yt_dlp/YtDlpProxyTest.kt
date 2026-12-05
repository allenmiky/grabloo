package ir.amirab.downloader.downloaditem.yt_dlp

import ir.amirab.downloader.connection.proxy.Proxy
import ir.amirab.downloader.connection.proxy.ProxyType
import kotlin.test.Test
import kotlin.test.assertEquals

class YtDlpProxyTest {
    @Test
    fun buildsPlainHttpProxyUrl() {
        val proxy = Proxy(
            type = ProxyType.HTTP,
            host = "127.0.0.1",
            port = 8080,
            username = null,
            password = null,
        )

        assertEquals("http://127.0.0.1:8080", proxy.toYtDlpProxyUrl())
    }

    @Test
    fun buildsSocksProxyUrlWithEncodedCredentials() {
        val proxy = Proxy(
            type = ProxyType.SOCKS,
            host = "proxy.example",
            port = 1080,
            username = "user name",
            password = "p@ss:word",
        )

        assertEquals(
            "socks5://user+name:p%40ss%3Aword@proxy.example:1080",
            proxy.toYtDlpProxyUrl(),
        )
    }
}
