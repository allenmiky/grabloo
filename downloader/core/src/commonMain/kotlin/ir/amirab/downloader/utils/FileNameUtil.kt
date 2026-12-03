package ir.amirab.downloader.utils

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import java.io.File

object FileNameUtil {
    /**
     * make sure to validate name before using this function
     */
    fun getExtensionOrNull(filename: String): String? {
        return filename
            .substringAfterLast('.', "")
            .takeIf { it.isNotEmpty() }
    }

    fun numberedIfExists(filename: File): Flow<File> {
        return flow {
            if (!filename.exists()) {
                emit(filename)
            }
            val ext = filename.extension
                .takeIf { it.isNotEmpty() }
                ?.let { ".$it" }.orEmpty()
            val name = filename.nameWithoutExtension
            var counter = 1
            while (currentCoroutineContext().isActive) {
                val newFile = filename.parentFile.resolve(
                    "${name}_${counter}${ext}"
                )
                if (!newFile.exists()) {
                    emit(newFile)
                }
                counter++
            }
        }
    }

    fun replaceExtension(filename: String, newExtension: String, appendIfNotExists: Boolean = true): String {
        val ext = getExtensionOrNull(filename) ?: if (appendIfNotExists) {
            return "$filename.$newExtension"
        } else {
            return filename
        }
        val filenameWithoutExtension = filename.dropLast(ext.length)
        return "$filenameWithoutExtension$newExtension"
    }

    private val GENERIC_MEDIA_NAMES = setOf(
        "download", "watch", "video", "audio", "media", "stream", "play",
        "player", "video player", "audio player", "media player", "html5 video player",
        "html5 player", "embed", "embedded video", "videoplayback", "playlist",
        "master", "manifest", "index", "init", "seg", "segment", "chunk",
        "frag", "fragment", "part", "file", "blob", "live", "clip",
        "short", "shorts", "untitled", "untitled video", "unknown", "unnamed media",
    )

    private val INDEXED_GENERIC_REGEX =
        Regex("^(?:playlist|master|manifest|index|init|seg|segment|chunk|frag|fragment|part|video|audio|stream)[-_.]?\\d*$")

    private val OPAQUE_ID_REGEX = Regex("^[a-f0-9_-]{16,}$")

    /**
     * Returns true when [name] is blank, a raw URL, or a generic placeholder/manifest/segment/ID
     * rather than a human-meaningful media title.
     */
    fun isGenericMediaName(name: String?): Boolean {
        val trimmed = name?.trim().orEmpty()
        if (trimmed.isEmpty()) return true
        val lower = trimmed.lowercase()
        if (lower.startsWith("http://")
            || lower.startsWith("https://")
            || lower.startsWith("http___")
            || lower.startsWith("https___")
        ) {
            return true
        }
        val base = lower.substringBeforeLast('.', lower).trim()
        if (base.isEmpty()) return true
        if (base in GENERIC_MEDIA_NAMES) return true
        if (INDEXED_GENERIC_REGEX.matches(base)) return true
        if (base.all { it.isDigit() }) return true
        if (OPAQUE_ID_REGEX.matches(base)) return true
        return false
    }
}
