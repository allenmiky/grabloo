package ir.amirab.downloader.downloaditem.yt_dlp

import java.net.URI

internal object YtDlpStreamHeaders {
    fun forHttpStream(
        streamUrl: String,
        pageUrl: String,
        formatHeaders: Map<String, String>,
        pageHeaders: Map<String, String>?,
        ytCookies: String?,
    ): Map<String, String> {
        val result = linkedMapOf<String, String>()
        formatHeaders.forEach { (name, value) ->
            if (!name.equals("host", ignoreCase = true) && !name.equals("cookie", ignoreCase = true)) {
                putHeader(result, name, value)
            }
        }
        pageHeaders.orEmpty().forEach { (name, value) ->
            if (!name.equals("host", ignoreCase = true) && !name.equals("cookie", ignoreCase = true)) {
                putHeader(result, name, value)
            }
        }

        val streamHost = parseUrl(streamUrl)?.host
        val pageHost = parseUrl(pageUrl)?.host
        val cookies = linkedMapOf<String, String>()
        formatHeaders.headerValue("cookie")?.let { addCookiePairsTo(cookies, it) }
        if (streamHost != null && streamHost == pageHost) {
            pageHeaders?.headerValue("cookie")?.let { addCookiePairsTo(cookies, it) }
        }
        matchingCookies(ytCookies, streamUrl).forEach { (name, value) ->
            cookies[name] = value
        }
        if (cookies.isNotEmpty()) {
            result["Cookie"] = cookies.entries.joinToString("; ") { (name, value) -> "$name=$value" }
        }

        if (result.keys.none { it.equals("referer", ignoreCase = true) }) {
            result["Referer"] = pageUrl
        }
        return result
    }

    private fun matchingCookies(cookieFile: String?, url: String): List<Pair<String, String>> {
        val request = parseUrl(url) ?: return emptyList()
        val now = System.currentTimeMillis() / 1000
        return cookieFile.orEmpty().lineSequence().mapNotNull { line ->
            val isHttpOnly = line.startsWith("#HttpOnly_")
            if (line.startsWith("#") && !isHttpOnly) return@mapNotNull null
            val fields = line.removePrefix("#HttpOnly_").split('\t')
            if (fields.size < 7) return@mapNotNull null

            val domain = fields[0].trim().removePrefix(".").lowercase()
            val includeSubdomains = fields[1].equals("TRUE", ignoreCase = true)
            val cookiePath = fields[2].ifBlank { "/" }
            val secureOnly = fields[3].equals("TRUE", ignoreCase = true)
            val expiry = fields[4].toLongOrNull() ?: return@mapNotNull null
            val name = fields[5].trim()
            val value = fields.drop(6).joinToString("\t")
            if (domain.isBlank() || name.isBlank()) return@mapNotNull null

            val domainMatches = request.host == domain ||
                (includeSubdomains && request.host.endsWith(".$domain"))
            val pathMatches = request.path == cookiePath ||
                request.path.startsWith(if (cookiePath.endsWith('/')) cookiePath else "$cookiePath/")
            val secureMatches = !secureOnly || request.scheme == "https"
            val expiryMatches = expiry == 0L || expiry > now
            if (domainMatches && pathMatches && secureMatches && expiryMatches) name to value else null
        }.toList()
    }

    private fun addCookiePairsTo(cookieMap: MutableMap<String, String>, header: String) {
        header.split(';').forEach { pair ->
            val separator = pair.indexOf('=')
            if (separator <= 0) return@forEach
            val name = pair.substring(0, separator).trim()
            if (name.isNotEmpty()) cookieMap[name] = pair.substring(separator + 1).trim()
        }
    }

    private fun Map<String, String>.headerValue(name: String): String? =
        entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value

    private fun putHeader(headers: MutableMap<String, String>, name: String, value: String) {
        headers.keys.filter { it.equals(name, ignoreCase = true) }.forEach(headers::remove)
        headers[name] = value
    }

    private fun parseUrl(value: String): ParsedUrl? = runCatching {
        val uri = URI(value)
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        val host = uri.host?.lowercase() ?: return null
        ParsedUrl(host, uri.rawPath?.ifBlank { "/" } ?: "/", scheme)
    }.getOrNull()

    private data class ParsedUrl(
        val host: String,
        val path: String,
        val scheme: String,
    )
}