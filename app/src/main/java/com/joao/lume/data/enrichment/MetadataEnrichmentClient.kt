package com.joao.lume.data.enrichment

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.joao.lume.domain.model.MetadataIssue
import com.joao.lume.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Queries official/public metadata catalogs without API keys:
 * 1. MusicBrainz + Cover Art Archive (primary, rate-limited to 1 req/s)
 * 2. iTunes Search API (fallback, upgraded to 1000x1000 artwork)
 * 3. Deezer Public Search API (secondary fallback, cover_xl)
 */
class MetadataEnrichmentClient(
    private val context: Context,
    private val okHttpClient: OkHttpClient = defaultClient()
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val mbRateLimitMutex = Mutex()
    private var lastMbRequestMs = 0L

    fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    sealed interface LookupResult {
        data object Offline : LookupResult
        data object NotFound : LookupResult
        data class Found(val proposal: EnrichmentProposal) : LookupResult
    }

    suspend fun lookupTrack(
        track: Track,
        onSourceChanged: (String) -> Unit
    ): LookupResult = withContext(Dispatchers.IO) {
        if (!isNetworkAvailable()) return@withContext LookupResult.Offline

        val issues = track.metadataIssues
        if (issues.isEmpty()) return@withContext LookupResult.NotFound

        val cleanTitle = cleanQueryText(track.displayTitle)
        val knownArtist = track.artist.takeUnless { Track.isUnknownMetadata(it) }?.let(::cleanQueryText)
        val needsArt = MetadataIssue.MISSING_ARTWORK in issues || MetadataIssue.LOW_RES_ARTWORK in issues
        val needsArtist = MetadataIssue.MISSING_ARTIST in issues
        val needsAlbum = MetadataIssue.MISSING_ALBUM in issues

        try {
            // 1. Primary: MusicBrainz + Cover Art Archive
            onSourceChanged("MusicBrainz")
            val mbCandidate = queryMusicBrainz(cleanTitle, knownArtist)
            var mbCoverUrl: String? = null
            if (mbCandidate?.releaseId != null && needsArt) {
                onSourceChanged("Cover Art Archive")
                mbCoverUrl = resolveCoverArtArchiveUrl(mbCandidate.releaseId)
            }

            // 2. Fallback: iTunes Search API (high-res 1000x1000 artwork + clean tags)
            val needMoreFromFallback = (needsArt && mbCoverUrl == null) ||
                (needsArtist && mbCandidate?.artist.isNullOrBlank()) ||
                (needsAlbum && mbCandidate?.album.isNullOrBlank())

            var itunesCandidate: FallbackCandidate? = null
            if (needMoreFromFallback) {
                onSourceChanged("iTunes Search")
                val searchTerm = listOfNotNull(knownArtist ?: mbCandidate?.artist, cleanTitle)
                    .joinToString(" ")
                itunesCandidate = queryItunes(searchTerm)
            }

            // 3. Secondary fallback: Deezer Search API
            val stillNeedsArt = needsArt && mbCoverUrl == null && itunesCandidate?.coverUrl == null
            val stillNeedsMeta = (needsArtist && mbCandidate?.artist == null && itunesCandidate?.artist == null) ||
                (needsAlbum && mbCandidate?.album == null && itunesCandidate?.album == null)

            var deezerCandidate: FallbackCandidate? = null
            if (stillNeedsArt || stillNeedsMeta) {
                onSourceChanged("Deezer")
                val searchTerm = listOfNotNull(knownArtist ?: mbCandidate?.artist, cleanTitle)
                    .joinToString(" ")
                deezerCandidate = queryDeezer(searchTerm)
            }

            val finalCover = if (needsArt) {
                mbCoverUrl ?: itunesCandidate?.coverUrl ?: deezerCandidate?.coverUrl
            } else {
                null
            }
            val finalArtist = if (needsArtist) {
                mbCandidate?.artist ?: itunesCandidate?.artist ?: deezerCandidate?.artist
            } else {
                null
            }
            val finalAlbum = if (needsAlbum) {
                mbCandidate?.album ?: itunesCandidate?.album ?: deezerCandidate?.album
            } else {
                null
            }

            val resolvedSource = when {
                mbCoverUrl != null || (finalCover == null && mbCandidate != null) -> EnrichmentSource.MUSICBRAINZ_CAA
                itunesCandidate != null && (finalCover == itunesCandidate.coverUrl || finalArtist == itunesCandidate.artist || finalAlbum == itunesCandidate.album) -> EnrichmentSource.ITUNES
                else -> EnrichmentSource.DEEZER
            }

            val addressed = buildSet {
                if (finalCover != null) {
                    if (MetadataIssue.MISSING_ARTWORK in issues) add(MetadataIssue.MISSING_ARTWORK)
                    if (MetadataIssue.LOW_RES_ARTWORK in issues) add(MetadataIssue.LOW_RES_ARTWORK)
                }
                if (finalArtist != null) add(MetadataIssue.MISSING_ARTIST)
                if (finalAlbum != null) add(MetadataIssue.MISSING_ALBUM)
            }

            val proposal = EnrichmentProposal(
                track = track,
                proposedCoverUrl = finalCover,
                proposedArtist = finalArtist,
                proposedAlbum = finalAlbum,
                musicBrainzReleaseId = mbCandidate?.releaseId,
                source = resolvedSource,
                issuesAddressed = addressed
            )

            if (proposal.hasChanges) LookupResult.Found(proposal) else LookupResult.NotFound
        } catch (_: IOException) {
            if (!isNetworkAvailable()) LookupResult.Offline else LookupResult.NotFound
        } catch (_: Throwable) {
            LookupResult.NotFound
        }
    }

    suspend fun downloadCoverToCache(imageUrl: String, trackId: String): File? = withContext(Dispatchers.IO) {
        try {
            val dir = File(context.filesDir, "enriched_covers").apply { mkdirs() }
            val safeName = trackId.replace(Regex("[^a-zA-Z0-9._-]"), "_") + ".jpg"
            val targetFile = File(dir, safeName)
            val tempFile = File(dir, "$safeName.tmp")

            val request = Request.Builder()
                .url(imageUrl)
                .header("User-Agent", USER_AGENT)
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val body = response.body ?: return@withContext null
                tempFile.outputStream().use { out ->
                    body.byteStream().copyTo(out)
                }
            }

            if (tempFile.length() > 1024L) {
                if (targetFile.exists()) targetFile.delete()
                if (tempFile.renameTo(targetFile)) targetFile else null
            } else {
                tempFile.delete()
                null
            }
        } catch (_: Throwable) {
            null
        }
    }

    private suspend fun queryMusicBrainz(title: String, artist: String?): MbCandidate? {
        if (title.isBlank()) return null
        mbRateLimitMutex.withLock {
            val elapsed = System.currentTimeMillis() - lastMbRequestMs
            if (elapsed < 1050L) {
                delay(1050L - elapsed)
            }
            lastMbRequestMs = System.currentTimeMillis()
        }

        val queryExpr = buildString {
            append("recording:\"")
            append(escapeLucene(title))
            append("\"")
            if (!artist.isNullOrBlank()) {
                append(" AND artist:\"")
                append(escapeLucene(artist))
                append("\"")
            }
        }

        val url = "https://musicbrainz.org/ws/2/recording/".toHttpUrl().newBuilder()
            .addQueryParameter("query", queryExpr)
            .addQueryParameter("fmt", "json")
            .addQueryParameter("limit", "3")
            .build()

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val bodyStr = response.body?.string().orEmpty()
            if (bodyStr.isBlank()) return null
            val parsed = json.decodeFromString<MbSearchResponse>(bodyStr)
            val best = parsed.recordings.firstOrNull { (it.score ?: 0) >= 70 } ?: return null
            val resolvedArtist = best.artistCredit.firstOrNull()?.name?.takeIf { it.isNotBlank() }
            val release = best.releases.firstOrNull()
            return MbCandidate(
                artist = resolvedArtist,
                album = release?.title?.takeIf { it.isNotBlank() },
                releaseId = release?.id?.takeIf { it.isNotBlank() }
            )
        }
    }

    private fun resolveCoverArtArchiveUrl(releaseMbid: String): String? {
        val candidateUrl = "https://coverartarchive.org/release/$releaseMbid/front-500"
        val request = Request.Builder()
            .url(candidateUrl)
            .head()
            .header("User-Agent", USER_AGENT)
            .build()

        return try {
            okHttpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) response.request.url.toString() else null
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun queryItunes(searchTerm: String): FallbackCandidate? {
        if (searchTerm.isBlank()) return null
        val url = "https://itunes.apple.com/search".toHttpUrl().newBuilder()
            .addQueryParameter("term", searchTerm)
            .addQueryParameter("media", "music")
            .addQueryParameter("entity", "song")
            .addQueryParameter("limit", "3")
            .build()

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val bodyStr = response.body?.string().orEmpty()
            if (bodyStr.isBlank()) return null
            val parsed = json.decodeFromString<ItunesSearchResponse>(bodyStr)
            val first = parsed.results.firstOrNull() ?: return null
            val hiResArt = first.artworkUrl100?.replace(ITUNES_SIZE_REGEX, "1000x1000bb.jpg")
            return FallbackCandidate(
                artist = first.artistName?.takeIf { it.isNotBlank() },
                album = first.collectionName?.takeIf { it.isNotBlank() },
                coverUrl = hiResArt
            )
        }
    }

    private fun queryDeezer(searchTerm: String): FallbackCandidate? {
        if (searchTerm.isBlank()) return null
        val url = "https://api.deezer.com/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", searchTerm)
            .addQueryParameter("limit", "3")
            .build()

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val bodyStr = response.body?.string().orEmpty()
            if (bodyStr.isBlank()) return null
            val parsed = json.decodeFromString<DeezerSearchResponse>(bodyStr)
            val first = parsed.data.firstOrNull() ?: return null
            val cover = first.album?.coverXl?.takeIf { it.isNotBlank() }
                ?: first.album?.coverBig?.takeIf { it.isNotBlank() }
            return FallbackCandidate(
                artist = first.artist?.name?.takeIf { it.isNotBlank() },
                album = first.album?.title?.takeIf { it.isNotBlank() },
                coverUrl = cover
            )
        }
    }

    private fun cleanQueryText(raw: String): String {
        return raw
            .replace(FILE_EXT_REGEX, "")
            .replace(LEADING_TRACK_NUM_REGEX, "")
            .replace(NOISE_BRACKETS_REGEX, " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun escapeLucene(text: String): String {
        return text.replace("\"", "").trim()
    }

    private data class MbCandidate(
        val artist: String?,
        val album: String?,
        val releaseId: String?
    )

    private data class FallbackCandidate(
        val artist: String?,
        val album: String?,
        val coverUrl: String?
    )

    @Serializable
    private data class MbSearchResponse(
        val recordings: List<MbRecording> = emptyList()
    )

    @Serializable
    private data class MbRecording(
        val id: String = "",
        val title: String = "",
        val score: Int? = null,
        @SerialName("artist-credit") val artistCredit: List<MbArtistCredit> = emptyList(),
        val releases: List<MbRelease> = emptyList()
    )

    @Serializable
    private data class MbArtistCredit(
        val name: String? = null
    )

    @Serializable
    private data class MbRelease(
        val id: String? = null,
        val title: String? = null
    )

    @Serializable
    private data class ItunesSearchResponse(
        val results: List<ItunesResult> = emptyList()
    )

    @Serializable
    private data class ItunesResult(
        val artistName: String? = null,
        val collectionName: String? = null,
        val artworkUrl100: String? = null
    )

    @Serializable
    private data class DeezerSearchResponse(
        val data: List<DeezerItem> = emptyList()
    )

    @Serializable
    private data class DeezerItem(
        val artist: DeezerArtist? = null,
        val album: DeezerAlbum? = null
    )

    @Serializable
    private data class DeezerArtist(
        val name: String? = null
    )

    @Serializable
    private data class DeezerAlbum(
        val title: String? = null,
        @SerialName("cover_big") val coverBig: String? = null,
        @SerialName("cover_xl") val coverXl: String? = null
    )

    companion object {
        private const val USER_AGENT = "LumeMusicPlayer/0.1.0 (https://github.com/joao/lume)"
        private val ITUNES_SIZE_REGEX = Regex("""\d+x\d+bb\.jpg""")
        private val FILE_EXT_REGEX = Regex("""\.(mp3|flac|m4a|wav|ogg|opus|aac)$""", RegexOption.IGNORE_CASE)
        private val LEADING_TRACK_NUM_REGEX = Regex("""^\d{1,3}\s*[-._)]\s*""")
        private val NOISE_BRACKETS_REGEX = Regex("""[\[(](official\s+(video|audio|lyric|music\s+video)|hd|4k|lyrics?|audio)[\])]""", RegexOption.IGNORE_CASE)

        fun defaultClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .followRedirects(true)
                .build()
        }
    }
}
