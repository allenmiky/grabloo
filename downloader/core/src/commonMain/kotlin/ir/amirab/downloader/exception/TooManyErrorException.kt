package ir.amirab.downloader.exception

class TooManyErrorException(
    override val cause: Throwable
) : Exception(
    "Download is stopped because all parts exceeds max retries",
) {
    fun findActualDownloadErrorCause(): Throwable {
        var current: Throwable = cause
        val seen = mutableSetOf<Throwable>()
        while (seen.add(current)) {
            current = when (current) {
                is TooManyErrorException -> current.cause
                is PartTooManyErrorException -> current.cause
                else -> return current
            }
        }
        return current
    }
}
