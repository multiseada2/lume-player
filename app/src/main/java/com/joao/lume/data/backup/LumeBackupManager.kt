package com.joao.lume.data.backup

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.joao.lume.data.local.ArtistImageOverrideEntity
import com.joao.lume.data.local.FavoriteTrackEntity
import com.joao.lume.data.local.LocalPlaylistEntity
import com.joao.lume.data.local.LumeDao
import com.joao.lume.data.local.PlaybackHistoryEntity
import com.joao.lume.data.local.PlaylistTrackCrossRef
import com.joao.lume.data.local.TrackMetadataOverrideEntity
import com.joao.lume.data.local.YouTubeMusicLinkEntity
import com.joao.lume.data.settings.LumePreferencesRepository
import com.joao.lume.data.settings.LumeSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class BackupOptions(
    val includePlaylists: Boolean = true,
    val includeFavorites: Boolean = true,
    val includeHistory: Boolean = false,
    val includeMetadataOverrides: Boolean = true,
    val includeCustomCovers: Boolean = true,
    val includeSettings: Boolean = true,
    val includeYouTubeLinks: Boolean = true
)

@Serializable
data class LumeBackupDocument(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val appVersion: String = "2.0.0",
    val exportedAt: Long = System.currentTimeMillis(),
    val settings: LumeSettings? = null,
    val favorites: List<BackupFavorite> = emptyList(),
    val playlists: List<BackupPlaylist> = emptyList(),
    val history: List<BackupHistoryEntry> = emptyList(),
    val metadataOverrides: List<BackupMetadataOverride> = emptyList(),
    val artistImages: List<BackupArtistImage> = emptyList(),
    val youtubeLinks: List<BackupYouTubeLink> = emptyList()
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 2
    }
}

@Serializable
data class BackupFavorite(val trackId: String, val addedAt: Long)

@Serializable
data class BackupPlaylist(
    val name: String,
    val createdAt: Long,
    val trackIds: List<String>
)

@Serializable
data class BackupHistoryEntry(val trackId: String, val playedAt: Long)

@Serializable
data class BackupMetadataOverride(
    val trackId: String,
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val albumArtist: String? = null,
    val genre: String? = null,
    val year: Int? = null,
    val trackNumber: Int? = null,
    val discNumber: Int? = null,
    val composer: String? = null,
    val source: String = "manual",
    val coverFilePath: String? = null,
    val coverBase64: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
data class BackupArtistImage(
    val artistKey: String,
    val artistName: String,
    val imageBase64: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
data class BackupYouTubeLink(
    val id: String,
    val title: String,
    val artist: String,
    val url: String,
    val thumbnailUrl: String? = null,
    val isPlaylist: Boolean = false,
    val linkedLocalTrackId: String? = null,
    val addedAt: Long = System.currentTimeMillis()
)

data class BackupResult(
    val success: Boolean,
    val message: String,
    val playlistsCount: Int = 0,
    val favoritesCount: Int = 0,
    val metadataCount: Int = 0,
    val coversCount: Int = 0
)

/**
 * Documented JSON backup & restore system for Lume V2.
 * Never exports encrypted credentials/tokens; exports only user library data and preferences.
 */
class LumeBackupManager(
    private val context: Context,
    private val dao: LumeDao,
    private val preferencesRepository: LumePreferencesRepository
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun createBackupJson(options: BackupOptions): Pair<String, BackupResult> = withContext(Dispatchers.IO) {
        val favorites = if (options.includeFavorites) {
            dao.getAllFavorites().map { BackupFavorite(it.trackId, it.addedAt) }
        } else {
            emptyList()
        }

        val playlists = if (options.includePlaylists) {
            val pls = dao.getAllPlaylists()
            val entries = dao.getAllPlaylistEntries().groupBy { it.playlistId }
            pls.map { pl ->
                val trackIds = entries[pl.id].orEmpty().sortedBy { it.position }.map { it.trackId }
                BackupPlaylist(name = pl.name, createdAt = pl.createdAt, trackIds = trackIds)
            }
        } else {
            emptyList()
        }

        val history = if (options.includeHistory) {
            dao.getRecentHistoryEntries(200).map { BackupHistoryEntry(it.trackId, it.playedAt) }
        } else {
            emptyList()
        }

        var coversEmbedded = 0
        val overrides = if (options.includeMetadataOverrides) {
            dao.getAllMetadataOverrides().map { ov ->
                val encodedCover = if (options.includeCustomCovers && !ov.coverFilePath.isNullOrBlank()) {
                    encodeFileToBase64(File(ov.coverFilePath))?.also { coversEmbedded++ }
                } else {
                    null
                }
                BackupMetadataOverride(
                    trackId = ov.trackId,
                    title = ov.title,
                    artist = ov.artist,
                    album = ov.album,
                    albumArtist = ov.albumArtist,
                    genre = ov.genre,
                    year = ov.year,
                    trackNumber = ov.trackNumber,
                    discNumber = ov.discNumber,
                    composer = ov.composer,
                    source = ov.source,
                    coverFilePath = ov.coverFilePath,
                    coverBase64 = encodedCover,
                    updatedAt = ov.updatedAt
                )
            }
        } else {
            emptyList()
        }

        val artistImages = if (options.includeCustomCovers) {
            dao.getAllArtistImageOverrides().map { ai ->
                BackupArtistImage(
                    artistKey = ai.artistKey,
                    artistName = ai.artistName,
                    imageBase64 = encodeFileToBase64(File(ai.imageFilePath)),
                    updatedAt = ai.updatedAt
                )
            }
        } else {
            emptyList()
        }

        val ytLinks = if (options.includeYouTubeLinks) {
            dao.getAllYouTubeMusicLinks().map {
                BackupYouTubeLink(
                    id = it.id,
                    title = it.title,
                    artist = it.artist,
                    url = it.url,
                    thumbnailUrl = it.thumbnailUrl,
                    isPlaylist = it.isPlaylist,
                    linkedLocalTrackId = it.linkedLocalTrackId,
                    addedAt = it.addedAt
                )
            }
        } else {
            emptyList()
        }

        val doc = LumeBackupDocument(
            settings = if (options.includeSettings) preferencesRepository.settings.value else null,
            favorites = favorites,
            playlists = playlists,
            history = history,
            metadataOverrides = overrides,
            artistImages = artistImages,
            youtubeLinks = ytLinks
        )

        val payload = json.encodeToString(doc)
        payload to BackupResult(
            success = true,
            message = "Backup gerado com sucesso",
            playlistsCount = playlists.size,
            favoritesCount = favorites.size,
            metadataCount = overrides.size,
            coversCount = coversEmbedded + artistImages.size
        )
    }

    suspend fun exportToUri(uri: Uri, options: BackupOptions): BackupResult = withContext(Dispatchers.IO) {
        try {
            val (payload, summary) = createBackupJson(options)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(payload.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: return@withContext BackupResult(false, "Não foi possível abrir o arquivo de destino.")
            summary
        } catch (t: Throwable) {
            BackupResult(false, "Erro ao exportar backup: ${t.message ?: "falha desconhecida"}")
        }
    }

    suspend fun restoreFromJson(rawJson: String): BackupResult = withContext(Dispatchers.IO) {
        try {
            val doc = json.decodeFromString<LumeBackupDocument>(rawJson)
            if (doc.schemaVersion > LumeBackupDocument.CURRENT_SCHEMA_VERSION) {
                return@withContext BackupResult(
                    false,
                    "Versão de backup (${doc.schemaVersion}) mais recente que este Lume."
                )
            }

            doc.settings?.let { preferencesRepository.replace(it) }

            if (doc.favorites.isNotEmpty()) {
                dao.addFavorites(doc.favorites.map { FavoriteTrackEntity(it.trackId, it.addedAt) })
            }

            val existingPlaylists = dao.getAllPlaylists().map { it.name.lowercase() }.toHashSet()
            var restoredPlaylists = 0
            doc.playlists.forEach { pl ->
                if (pl.name.isNotBlank() && pl.name.lowercase() !in existingPlaylists) {
                    val plId = dao.insertPlaylist(LocalPlaylistEntity(name = pl.name, createdAt = pl.createdAt))
                    pl.trackIds.forEachIndexed { idx, trackId ->
                        dao.addTrackToPlaylist(
                            PlaylistTrackCrossRef(
                                playlistId = plId,
                                trackId = trackId,
                                position = idx,
                                addedAt = pl.createdAt
                            )
                        )
                    }
                    existingPlaylists.add(pl.name.lowercase())
                    restoredPlaylists++
                }
            }

            if (doc.history.isNotEmpty()) {
                doc.history.forEach { h ->
                    dao.insertHistory(PlaybackHistoryEntity(trackId = h.trackId, playedAt = h.playedAt))
                }
                dao.trimHistory()
            }

            val coversDir = File(context.filesDir, "custom_covers").apply { mkdirs() }
            var restoredCovers = 0
            if (doc.metadataOverrides.isNotEmpty()) {
                val entities = doc.metadataOverrides.map { ov ->
                    val coverPath = if (!ov.coverBase64.isNullOrBlank()) {
                        val safeName = ov.trackId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
                        val target = File(coversDir, "${safeName}_restored.jpg")
                        if (decodeBase64ToFile(ov.coverBase64, target)) {
                            restoredCovers++
                            target.absolutePath
                        } else {
                            ov.coverFilePath
                        }
                    } else {
                        ov.coverFilePath
                    }
                    TrackMetadataOverrideEntity(
                        trackId = ov.trackId,
                        coverFilePath = coverPath,
                        artist = ov.artist,
                        album = ov.album,
                        title = ov.title,
                        albumArtist = ov.albumArtist,
                        genre = ov.genre,
                        year = ov.year,
                        trackNumber = ov.trackNumber,
                        discNumber = ov.discNumber,
                        composer = ov.composer,
                        source = ov.source,
                        updatedAt = ov.updatedAt
                    )
                }
                dao.upsertMetadataOverrides(entities)
            }

            val artistDir = File(context.filesDir, "artist_images").apply { mkdirs() }
            doc.artistImages.forEach { ai ->
                if (!ai.imageBase64.isNullOrBlank()) {
                    val safeName = ai.artistKey.replace(Regex("[^a-zA-Z0-9_-]"), "_")
                    val target = File(artistDir, "${safeName}_restored.jpg")
                    if (decodeBase64ToFile(ai.imageBase64, target)) {
                        restoredCovers++
                        dao.upsertArtistImageOverride(
                            ArtistImageOverrideEntity(
                                artistKey = ai.artistKey,
                                artistName = ai.artistName,
                                imageFilePath = target.absolutePath,
                                updatedAt = ai.updatedAt
                            )
                        )
                    }
                }
            }

            doc.youtubeLinks.forEach { yt ->
                dao.upsertYouTubeMusicLink(
                    YouTubeMusicLinkEntity(
                        id = yt.id,
                        title = yt.title,
                        artist = yt.artist,
                        url = yt.url,
                        thumbnailUrl = yt.thumbnailUrl,
                        isPlaylist = yt.isPlaylist,
                        linkedLocalTrackId = yt.linkedLocalTrackId,
                        addedAt = yt.addedAt
                    )
                )
            }

            BackupResult(
                success = true,
                message = "Backup restaurado com sucesso",
                playlistsCount = restoredPlaylists,
                favoritesCount = doc.favorites.size,
                metadataCount = doc.metadataOverrides.size,
                coversCount = restoredCovers
            )
        } catch (t: Throwable) {
            BackupResult(false, "Arquivo de backup inválido: ${t.message ?: "erro ao ler JSON"}")
        }
    }

    suspend fun importFromUri(uri: Uri): BackupResult = withContext(Dispatchers.IO) {
        try {
            val raw = context.contentResolver.openInputStream(uri)?.use { input ->
                input.bufferedReader(Charsets.UTF_8).readText()
            } ?: return@withContext BackupResult(false, "Não foi possível ler o arquivo selecionado.")
            restoreFromJson(raw)
        } catch (t: Throwable) {
            BackupResult(false, "Erro ao importar backup: ${t.message ?: "falha desconhecida"}")
        }
    }

    private fun encodeFileToBase64(file: File): String? {
        if (!file.exists() || file.length() <= 0L || file.length() > MAX_EMBEDDED_IMAGE_BYTES) return null
        return try {
            Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
        } catch (_: Throwable) {
            null
        }
    }

    private fun decodeBase64ToFile(encoded: String, target: File): Boolean {
        return try {
            val bytes = Base64.decode(encoded, Base64.NO_WRAP)
            if (bytes.size < 256) return false
            val tmp = File(target.parentFile, "${target.name}.tmp")
            tmp.writeBytes(bytes)
            tmp.renameTo(target)
        } catch (_: Throwable) {
            false
        }
    }

    companion object {
        private const val MAX_EMBEDDED_IMAGE_BYTES = 1_500_000L
    }
}
