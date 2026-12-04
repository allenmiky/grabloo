package com.abdownloadmanager.integration.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

@Serializable
sealed interface IDownloadCredentialsFromIntegration {
    val link: String
    val downloadPage: String?

    val suggestedName: String?
    val selectedFormatId: String?
    val selectedQualityId: String?
}

@SerialName("http")
@Serializable
data class BrowserProxyFromIntegration(
    /** "http" or "socks". */
    val type: String? = null,
    val host: String? = null,
    val port: Int? = null,
    val username: String? = null,
    val password: String? = null,
) {
    val isUsable: Boolean
        get() = !host.isNullOrBlank() && port != null && port in 1..65535
}

@Serializable
data class HttpDownloadCredentialsFromIntegration(
    override val link: String,
    val headers: Map<String, String>? = null,
    override val downloadPage: String? = null,
    override val suggestedName: String? = null,
    val browserProxy: BrowserProxyFromIntegration? = null,
    override val selectedFormatId: String? = null,
    override val selectedQualityId: String? = null,
) : IDownloadCredentialsFromIntegration

@SerialName("hls")
@Serializable
data class HLSDownloadCredentialsFromIntegration(
    override val link: String,
    val headers: Map<String, String>? = null,
    override val downloadPage: String? = null,
    override val suggestedName: String? = null,
    val browserProxy: BrowserProxyFromIntegration? = null,
    override val selectedFormatId: String? = null,
    override val selectedQualityId: String? = null,
) : IDownloadCredentialsFromIntegration

@SerialName("yt-dlp")
@Serializable
data class YtDlpDownloadCredentialsFromIntegration(
    override val link: String,
    val headers: Map<String, String>? = null,
    override val downloadPage: String? = null,
    override val suggestedName: String? = null,
    val title: String? = null,
    val thumbnailUrl: String? = null,
    val ytCookies: String? = null,
    val browserProxy: BrowserProxyFromIntegration? = null,
    override val selectedFormatId: String? = null,
    override val selectedQualityId: String? = null,
) : IDownloadCredentialsFromIntegration

@Serializable
data class ProbeQualitiesRequest(
    val link: String,
    val headers: Map<String, String>? = null,
    val ytCookies: String? = null,
    val browserProxy: BrowserProxyFromIntegration? = null,
)

@Serializable
data class ProbedQualityModel(
    val id: String,
    val label: String,
    val formatSelector: String? = null,
    val fileSizeBytes: Long? = null,
    val isAlternative: Boolean = false,
    val isAudioOnly: Boolean = false,
    val resolution: String? = null,
    val extension: String? = null,
)

@Serializable
data class ProbeQualitiesResponse(
    val title: String? = null,
    val qualities: List<ProbedQualityModel> = emptyList(),
    val variantUrls: List<String> = emptyList(),
)

@Serializable
data class AddDownloadOptionsFromIntegration(
    val silentAdd: Boolean = false,
    val silentStart: Boolean = false,
)

@Serializable
data class AddDownloadsFromIntegration(
    val items: List<IDownloadCredentialsFromIntegration>,
    val options: AddDownloadOptionsFromIntegration = AddDownloadOptionsFromIntegration()
) {
    companion object {
        fun createFromRequest(json: Json, jsonData: String): AddDownloadsFromIntegration {
            return try {
                json.decodeFromString<AddDownloadsFromIntegration>(jsonData)
            } catch (_: SerializationException) {
                // TODO Remove this after a while
                AddDownloadsFromIntegration(
                    items = json.decodeFromString<List<HttpDownloadCredentialsFromIntegration>>(jsonData),
                    AddDownloadOptionsFromIntegration(
                        silentAdd = false,
                        silentStart = false,
                    )
                )
            }
        }
    }
}
