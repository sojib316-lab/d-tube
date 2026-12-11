package com.sojib.dtube.downloader

import android.content.Context
import com.sojib.dtube.database.DownloadMediaType
import com.sojib.dtube.utils.FormatUtils
import com.sojib.dtube.utils.NetworkUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.concurrent.TimeUnit

data class DetectedMediaOption(
    val url: String,
    val title: String,
    val fileName: String,
    val mimeType: String,
    val mediaType: DownloadMediaType,
    val qualityLabel: String,
    val contentLength: Long,
    val supportsResume: Boolean
)

sealed interface UrlAnalysisResult {
    data class DirectMedia(
        val primary: DetectedMediaOption,
        val variants: List<DetectedMediaOption>
    ) : UrlAnalysisResult

    data class DiscoveredPageMedia(
        val pageTitle: String,
        val pageUrl: String,
        val options: List<DetectedMediaOption>
    ) : UrlAnalysisResult

    data class RestrictedPlatform(
        val platformName: String,
        val originalUrl: String,
        val officialPackage: String?,
        val explanation: String
    ) : UrlAnalysisResult

    data class NoDirectMedia(
        val url: String,
        val pageTitle: String?,
        val reason: String
    ) : UrlAnalysisResult

    data class Error(val message: String) : UrlAnalysisResult
}

class MediaUrlAnalyzer(
    private val context: Context,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
) {
    data class PlatformRule(
        val hosts: List<String>,
        val name: String,
        val packageName: String?,
        val explanation: String
    )

    private val restrictedPlatforms = listOf(
        PlatformRule(
            hosts = listOf("youtube.com", "youtu.be", "m.youtube.com", "music.youtube.com"),
            name = "YouTube",
            packageName = "com.google.android.youtube",
            explanation = "Direct downloading from YouTube is unavailable. YouTube content is protected by platform terms and requires official playback."
        ),
        PlatformRule(
            hosts = listOf("instagram.com", "www.instagram.com"),
            name = "Instagram",
            packageName = "com.instagram.android",
            explanation = "Direct downloading from Instagram is unavailable due to platform access restrictions."
        ),
        PlatformRule(
            hosts = listOf("facebook.com", "www.facebook.com", "m.facebook.com", "fb.watch"),
            name = "Facebook",
            packageName = "com.facebook.katana",
            explanation = "Direct downloading from Facebook is unavailable due to platform access restrictions."
        ),
        PlatformRule(
            hosts = listOf("tiktok.com", "www.tiktok.com", "vm.tiktok.com"),
            name = "TikTok",
            packageName = "com.zhiliaoapp.musically",
            explanation = "Direct downloading from TikTok is unavailable due to platform access restrictions."
        ),
        PlatformRule(
            hosts = listOf("netflix.com", "www.netflix.com"),
            name = "Netflix",
            packageName = "com.netflix.mediaclient",
            explanation = "Netflix streams are DRM-protected and cannot be downloaded outside the official app."
        ),
        PlatformRule(
            hosts = listOf("spotify.com", "open.spotify.com"),
            name = "Spotify",
            packageName = "com.spotify.music",
            explanation = "Spotify audio is DRM-protected and can only be downloaded offline inside the official Spotify app."
        )
    )

    fun detectRestrictedPlatform(rawUrl: String): PlatformRule? {
        val host = runCatching { URI(rawUrl).host?.lowercase()?.removePrefix("www.") }.getOrNull() ?: return null
        return restrictedPlatforms.firstOrNull { rule ->
            rule.hosts.any { h ->
                val clean = h.removePrefix("www.")
                host == clean || host.endsWith(".$clean")
            }
        }
    }

    suspend fun analyze(rawInput: String, skipNetworkCheck: Boolean = false): UrlAnalysisResult = withContext(Dispatchers.IO) {
        val url = rawInput.trim()
        if (!NetworkUtils.isValidHttpUrl(url)) {
            return@withContext UrlAnalysisResult.Error("Invalid URL. Please enter a valid http:// or https:// link.")
        }

        detectRestrictedPlatform(url)?.let { rule ->
            return@withContext UrlAnalysisResult.RestrictedPlatform(
                platformName = rule.name,
                originalUrl = url,
                officialPackage = rule.packageName,
                explanation = rule.explanation
            )
        }

        if (!skipNetworkCheck && !NetworkUtils.isNetworkAvailable(context)) {
            return@withContext UrlAnalysisResult.Error("Network unavailable. Please check your internet connection and try again.")
        }

        try {
            val headReq = Request.Builder()
                .url(url)
                .head()
                .header("User-Agent", USER_AGENT)
                .build()

            val headResult = runCatching {
                client.newCall(headReq).execute().use { resp ->
                    Triple(
                        resp.code,
                        resp.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase() ?: "",
                        HeaderMeta(
                            contentLength = resp.header("Content-Length")?.toLongOrNull() ?: -1L,
                            contentDisposition = resp.header("Content-Disposition"),
                            acceptRanges = resp.header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true,
                            finalUrl = resp.request.url.toString()
                        )
                    )
                }
            }.getOrNull()

            if (headResult != null && headResult.first in 200..299 && !headResult.second.contains("text/html")) {
                val option = buildOption(
                    url = headResult.third.finalUrl,
                    mimeType = headResult.second.ifBlank { NetworkUtils.guessMimeType(headResult.third.finalUrl) },
                    contentLength = headResult.third.contentLength,
                    contentDisposition = headResult.third.contentDisposition,
                    supportsResume = headResult.third.acceptRanges
                )
                if (option != null) {
                    return@withContext UrlAnalysisResult.DirectMedia(primary = option, variants = listOf(option))
                }
            }

            // Fallback GET request (handles servers that reject HEAD or return HTML page metadata)
            val getReq = Request.Builder()
                .url(url)
                .get()
                .header("User-Agent", USER_AGENT)
                .header("Range", "bytes=0-262143")
                .build()

            client.newCall(getReq).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 206) {
                    return@withContext UrlAnalysisResult.Error("Server returned HTTP ${resp.code}. Content may be unavailable or restricted.")
                }
                val finalUrl = resp.request.url.toString()
                val contentType = resp.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase() ?: ""
                val contentLength = parseContentLength(resp.header("Content-Range"), resp.header("Content-Length"))
                val acceptRanges = resp.code == 206 || resp.header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true
                val disposition = resp.header("Content-Disposition")

                if (!contentType.contains("text/html")) {
                    val option = buildOption(
                        url = finalUrl,
                        mimeType = contentType.ifBlank { NetworkUtils.guessMimeType(finalUrl) },
                        contentLength = contentLength,
                        contentDisposition = disposition,
                        supportsResume = acceptRanges
                    )
                    if (option != null) {
                        return@withContext UrlAnalysisResult.DirectMedia(primary = option, variants = listOf(option))
                    }
                    return@withContext UrlAnalysisResult.Error("Unsupported media format ($contentType).")
                }

                // Parse public HTML tags for directly embedded <video>, <audio>, <source>, og:video
                val htmlBytes = resp.body?.source()?.let { source ->
                    source.request(262_144)
                    val buffer = source.buffer
                    buffer.readByteArray(minOf(buffer.size, 262_144L))
                } ?: ByteArray(0)
                val html = htmlBytes.toString(Charsets.UTF_8)
                val pageTitle = extractHtmlTitle(html) ?: URI(finalUrl).host ?: "Web Page"
                val discovered = extractPublicMediaLinks(html, finalUrl)
                if (discovered.isNotEmpty()) {
                    return@withContext UrlAnalysisResult.DiscoveredPageMedia(
                        pageTitle = pageTitle,
                        pageUrl = finalUrl,
                        options = discovered
                    )
                }

                return@withContext UrlAnalysisResult.NoDirectMedia(
                    url = finalUrl,
                    pageTitle = pageTitle,
                    reason = "No directly accessible video or audio streams were found on this page. You can browse it safely inside D Tube Browser."
                )
            }
        } catch (e: Exception) {
            return@withContext UrlAnalysisResult.Error(
                e.localizedMessage?.takeIf { it.isNotBlank() } ?: "Unable to reach URL."
            )
        }
    }

    private fun buildOption(
        url: String,
        mimeType: String,
        contentLength: Long,
        contentDisposition: String?,
        supportsResume: Boolean
    ): DetectedMediaOption? {
        val mediaType = classifyMediaType(mimeType, url)
        val rawName = extractFileNameFromDisposition(contentDisposition)
            ?: url.substringBefore('?').substringBefore('#').substringAfterLast('/')
        val cleanName = FormatUtils.sanitizeFileName(rawName, defaultFileNameForType(mediaType))
        val finalFileName = ensureExtension(cleanName, mimeType, mediaType)
        val title = finalFileName.substringBeforeLast('.').replace('_', ' ').ifBlank { "Media File" }
        val quality = when {
            mediaType == DownloadMediaType.AUDIO -> "Audio (${finalFileName.substringAfterLast('.').uppercase()})"
            finalFileName.contains("1080") -> "1080p HD"
            finalFileName.contains("720") -> "720p HD"
            finalFileName.contains("480") -> "480p SD"
            else -> "Direct (${finalFileName.substringAfterLast('.').uppercase()})"
        }
        return DetectedMediaOption(
            url = url,
            title = title,
            fileName = finalFileName,
            mimeType = mimeType,
            mediaType = mediaType,
            qualityLabel = quality,
            contentLength = contentLength,
            supportsResume = supportsResume
        )
    }

    private fun classifyMediaType(mimeType: String, url: String): DownloadMediaType {
        val lowerUrl = url.substringBefore('?').lowercase()
        return when {
            mimeType.startsWith("video/") ||
                lowerUrl.endsWith(".mp4") || lowerUrl.endsWith(".webm") ||
                lowerUrl.endsWith(".mkv") || lowerUrl.endsWith(".mov") -> DownloadMediaType.VIDEO
            mimeType.startsWith("audio/") ||
                lowerUrl.endsWith(".mp3") || lowerUrl.endsWith(".m4a") ||
                lowerUrl.endsWith(".aac") || lowerUrl.endsWith(".ogg") ||
                lowerUrl.endsWith(".flac") || lowerUrl.endsWith(".wav") -> DownloadMediaType.AUDIO
            else -> DownloadMediaType.OTHER
        }
    }

    private fun defaultFileNameForType(type: DownloadMediaType): String = when (type) {
        DownloadMediaType.VIDEO -> "dtube_video_${System.currentTimeMillis()}.mp4"
        DownloadMediaType.AUDIO -> "dtube_audio_${System.currentTimeMillis()}.mp3"
        DownloadMediaType.OTHER -> "dtube_file_${System.currentTimeMillis()}"
    }

    private fun ensureExtension(name: String, mimeType: String, mediaType: DownloadMediaType): String {
        if (name.contains('.') && name.substringAfterLast('.').length in 2..5) return name
        val ext = when {
            mimeType == "video/mp4" -> "mp4"
            mimeType == "video/webm" -> "webm"
            mimeType == "video/x-matroska" -> "mkv"
            mimeType == "audio/mpeg" -> "mp3"
            mimeType == "audio/mp4" -> "m4a"
            mimeType == "audio/aac" -> "aac"
            mimeType == "audio/ogg" -> "ogg"
            mimeType == "audio/flac" -> "flac"
            mimeType == "audio/wav" -> "wav"
            mediaType == DownloadMediaType.VIDEO -> "mp4"
            mediaType == DownloadMediaType.AUDIO -> "mp3"
            else -> "bin"
        }
        return "$name.$ext"
    }

    private fun extractFileNameFromDisposition(disposition: String?): String? {
        if (disposition.isNullOrBlank()) return null
        val match = Regex("""filename\*?=(?:UTF-8'')?"?([^";]+)"?""", RegexOption.IGNORE_CASE).find(disposition)
        return match?.groupValues?.getOrNull(1)?.trim()
    }

    private fun parseContentLength(contentRange: String?, contentLength: String?): Long {
        if (!contentRange.isNullOrBlank()) {
            val total = contentRange.substringAfter('/', "").trim().toLongOrNull()
            if (total != null && total > 0L) return total
        }
        return contentLength?.toLongOrNull() ?: -1L
    }

    private fun extractHtmlTitle(html: String): String? {
        val m = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)
        return m?.groupValues?.getOrNull(1)?.replace(Regex("\\s+"), " ")?.trim()?.take(80)
    }

    internal fun extractPublicMediaLinks(html: String, baseUrl: String): List<DetectedMediaOption> {
        val foundUrls = LinkedHashSet<String>()
        val patterns = listOf(
            Regex("""<meta[^>]+property=["']og:(?:video|audio)(?::secure_url|:url)?["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE),
            Regex("""<(?:video|audio|source)[^>]+src=["']([^"']+)["']""", RegexOption.IGNORE_CASE),
            Regex("""href=["']([^"']+\.(?:mp4|webm|mp3|m4a|ogg|aac|flac|wav)(?:\?[^"']*)?)["']""", RegexOption.IGNORE_CASE)
        )
        val baseUri = runCatching { URI(baseUrl) }.getOrNull()
        patterns.forEach { regex ->
            regex.findAll(html).forEach { match ->
                val raw = match.groupValues.getOrNull(1)?.trim().orEmpty()
                if (raw.isNotBlank() && !raw.startsWith("blob:") && !raw.startsWith("data:")) {
                    val resolved = runCatching {
                        if (raw.startsWith("http://", true) || raw.startsWith("https://", true)) raw
                        else baseUri?.resolve(raw)?.toString()
                    }.getOrNull()
                    if (resolved != null && NetworkUtils.isValidHttpUrl(resolved)) {
                        foundUrls.add(resolved)
                    }
                }
            }
        }
        return foundUrls.take(8).mapNotNull { mediaUrl ->
            val mime = NetworkUtils.guessMimeType(mediaUrl)
            buildOption(
                url = mediaUrl,
                mimeType = mime,
                contentLength = -1L,
                contentDisposition = null,
                supportsResume = true
            )
        }
    }

    private data class HeaderMeta(
        val contentLength: Long,
        val contentDisposition: String?,
        val acceptRanges: Boolean,
        val finalUrl: String
    )

    companion object {
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) DTube/1.0 Mobile Safari/537.36"
    }
}
