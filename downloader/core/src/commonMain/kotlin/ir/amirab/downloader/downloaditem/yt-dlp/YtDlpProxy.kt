package ir.amirab.downloader.downloaditem.yt_dlp

import ir.amirab.downloader.connection.proxy.Proxy
import ir.amirab.downloader.connection.proxy.ProxyType
import java.net.URLEncoder

/**
 * Converts a browser-captured proxy into the URL syntax yt-dlp expects for `--proxy`.
 *
 * Signed CDN URLs are often bound to the browser's egress IP, so extraction and the
 * actual media requests must both use the same proxy.
 */
fun Proxy.toYtDlpProxyUrl(): String {
    val scheme = if (type == ProxyType.SOCKS) "socks5" else "http"
    val user = username?.takeIf { it.isNotBlank() }
    val auth = if (user != null) {
        val encodedUser = URLEncoder.encode(user, "UTF-8")
        val encodedPass = URLEncoder.encode(password.orEmpty(), "UTF-8")
        "$encodedUser:$encodedPass@"
    } else {
        ""
    }
    return "$scheme://$auth$host:$port"
}
