package com.abdownloadmanager

import ir.amirab.util.logger.appLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

interface LastUpdateCheckStorage {
    suspend fun getLastSuccessfulCheckAtMillis(): Long?
    suspend fun setLastSuccessfulCheckAtMillis(timestampMillis: Long)
}

class InMemoryLastUpdateCheckStorage(
    private var lastCheckedAtMillis: Long? = null,
) : LastUpdateCheckStorage {
    override suspend fun getLastSuccessfulCheckAtMillis(): Long? = lastCheckedAtMillis

    override suspend fun setLastSuccessfulCheckAtMillis(timestampMillis: Long) {
        lastCheckedAtMillis = timestampMillis
    }
}

class FileLastUpdateCheckStorage(
    private val file: File,
) : LastUpdateCheckStorage {
    override suspend fun getLastSuccessfulCheckAtMillis(): Long? = withContext(Dispatchers.IO) {
        runCatching {
            if (!file.exists()) return@withContext null
            file.readText().trim().toLongOrNull()?.takeIf { it > 0L }
        }.onFailure {
            appLogger.w(it) { "[Updater] Failed reading last update check timestamp from ${file.path}" }
        }.getOrNull()
    }

    override suspend fun setLastSuccessfulCheckAtMillis(timestampMillis: Long) {
        withContext(Dispatchers.IO) {
            runCatching {
                file.parentFile?.mkdirs()
                file.writeText(timestampMillis.toString())
            }.onFailure {
                appLogger.w(it) { "[Updater] Failed saving last update check timestamp to ${file.path}" }
            }
        }
    }
}
