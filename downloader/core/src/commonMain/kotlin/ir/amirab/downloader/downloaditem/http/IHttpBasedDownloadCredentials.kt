package ir.amirab.downloader.downloaditem.http

import ir.amirab.downloader.connection.proxy.Proxy
import ir.amirab.downloader.downloaditem.IDownloadCredentials

interface IHttpBasedDownloadCredentials : IDownloadCredentials {
    val headers: Map<String, String>?
    val username: String?
    val password: String?
    val userAgent: String?

    /**
     * Proxy captured from the browser that initiated this download. Signed CDN
     * URLs are often bound to the browser's egress IP, so the app must use the
     * same proxy while downloading them.
     */
    val browserProxy: Proxy?
}
