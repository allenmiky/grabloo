package ir.amirab.downloader.downloaditem.yt_dlp

import java.net.URI

/**
 * Bilibili serves locale-prefixed page URLs such as `/<lang>/video/BV...`.
 *
 * yt-dlp's BiliBili extractor only matches the canonical `/video/BV...` path. On a
 * prefixed URL it silently falls back to the generic extractor, which returns the
 * HTML player page (`https://player.bilibili.com/player.html?...`) as the only
 * "format". The download engine then fetches that page and reports
 * `GotAWebPage` instead of downloading the video.
 *
 * Dropping the locale segment before extraction keeps the real extractor in charge.
 */
private val bilibiliLocalePath = Regex(
    """^/[a-z]{2}(?:-[a-z]{2})?/(video|bangumi|list|medialist|read|space|popular|anime|movie|tv|documentary|variety|live|cheese|festival)(/.*)?$""",
    RegexOption.IGNORE_CASE,
)

fun normalizeYtDlpLink(link: String): String {
    val uri = runCatching { URI(link) }.getOrNull() ?: return link
    val host = uri.host?.lowercase() ?: return link
    if (host != "bilibili.com" && !host.endsWith(".bilibili.com")) return link
    val path = uri.rawPath ?: return link
    val match = bilibiliLocalePath.matchEntire(path) ?: return link
    val canonicalPath = "/" + match.groupValues[1].lowercase() + match.groupValues[2]
    val query = uri.rawQuery?.let { "?$it" }.orEmpty()
    val fragment = uri.rawFragment?.let { "#$it" }.orEmpty()
    return "${uri.scheme}://${uri.rawAuthority}$canonicalPath$query$fragment"
}
