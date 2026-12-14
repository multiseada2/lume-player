package com.joao.lume.data.mediastore

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.joao.lume.data.settings.LumeSettings
import com.joao.lume.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext

/**
 * Reads real local audio files from Android MediaStore.
 * Respects V2 user library settings (monitored folders, ignored folders, min duration, hidden files)
 * and avoids redundant artwork inspection per album.
 */
class MediaStoreMusicScanner(private val context: Context) {

    fun requiredAudioPermission(): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }

    fun hasAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            requiredAudioPermission()
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun observeMediaStoreChanges(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        try {
            context.contentResolver.registerContentObserver(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                true,
                observer
            )
        } catch (_: SecurityException) {
            // Permission may not be granted yet
        }
        awaitClose {
            try {
                context.contentResolver.unregisterContentObserver(observer)
            } catch (_: Throwable) {
                // Ignore cleanup failure
            }
        }
    }

    suspend fun scanTracks(settings: LumeSettings = LumeSettings()): ScanResult = withContext(Dispatchers.IO) {
        if (!hasAudioPermission()) {
            return@withContext ScanResult.PermissionRequired
        }

        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projectionList = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.COMPOSER,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.DISPLAY_NAME
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projectionList.add(MediaStore.Audio.Media.RELATIVE_PATH)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            projectionList.add(MediaStore.Audio.Media.ALBUM_ARTIST)
            projectionList.add(MediaStore.Audio.Media.GENRE)
            projectionList.add(MediaStore.Audio.Media.DISC_NUMBER)
        }

        val minDurationMs = (settings.minTrackDurationSec.coerceAtLeast(1) * 1000L).toString()
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= ?"
        val selectionArgs = arrayOf(minDurationMs)
        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        val tracks = mutableListOf<Track>()
        // Keyed by albumId when > 0, or negative mediaId when albumId == 0 (fixes V1 collision bug)
        val albumArtBoundsCache = HashMap<Long, ArtInspection>()
        val ignoredLower = settings.ignoredFolders.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        val monitoredLower = settings.monitoredFolders.map { it.trim().lowercase() }.filter { it.isNotEmpty() }

        try {
            context.contentResolver.query(
                collection,
                projectionList.toTypedArray(),
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val trackCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
                val yearCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
                val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val composerCol = cursor.getColumnIndex(MediaStore.Audio.Media.COMPOSER)
                val mimeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
                val displayNameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else -1
                val albumArtistCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ARTIST)
                } else -1
                val genreCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.GENRE)
                } else -1
                val discCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.DISC_NUMBER)
                } else -1

                while (cursor.moveToNext()) {
                    val mediaId = cursor.getLong(idCol)
                    val displayName = if (displayNameCol >= 0) cursor.getString(displayNameCol).orEmpty() else ""
                    val relativePath = if (relPathCol >= 0) cursor.getString(relPathCol).orEmpty() else ""
                    val fullPath = "$relativePath$displayName".trim()

                    // Hidden files filter
                    if (!settings.showHiddenFiles) {
                        if (displayName.startsWith(".") || relativePath.split('/').any { it.startsWith(".") }) {
                            continue
                        }
                    }

                    // Ignored & monitored folder filters
                    val pathLower = relativePath.lowercase()
                    if (ignoredLower.any { pathLower.contains(it) }) continue
                    if (monitoredLower.isNotEmpty() && monitoredLower.none { pathLower.contains(it) }) continue

                    val title = cursor.getString(titleCol).orEmpty().trim()
                    val artist = cursor.getString(artistCol).orEmpty().trim()
                    val album = cursor.getString(albumCol).orEmpty().trim()
                    val albumId = cursor.getLong(albumIdCol)
                    val durationMs = cursor.getLong(durationCol).coerceAtLeast(0L)
                    val rawTrack = cursor.getInt(trackCol)
                    val trackNum = rawTrack % 1000
                    val discFromTrack = rawTrack / 1000
                    val discNum = if (discCol >= 0) {
                        cursor.getString(discCol)?.substringBefore('/')?.toIntOrNull() ?: discFromTrack
                    } else {
                        discFromTrack
                    }
                    val year = cursor.getInt(yearCol).coerceAtLeast(0)
                    val dateAdded = cursor.getLong(dateAddedCol).coerceAtLeast(0L)
                    val composer = if (composerCol >= 0) cursor.getString(composerCol).orEmpty().trim() else ""
                    val mimeType = if (mimeCol >= 0) cursor.getString(mimeCol) else null
                    val albumArtist = if (albumArtistCol >= 0) cursor.getString(albumArtistCol).orEmpty().trim() else ""
                    val genre = if (genreCol >= 0) cursor.getString(genreCol).orEmpty().trim() else ""

                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        mediaId
                    )
                    val albumArtUri = if (albumId > 0L) {
                        ContentUris.withAppendedId(ALBUM_ART_BASE_URI, albumId)
                    } else {
                        null
                    }

                    val cacheKey = if (albumId > 0L) albumId else -mediaId
                    val artInspection = albumArtBoundsCache.getOrPut(cacheKey) {
                        inspectArtwork(albumArtUri, contentUri)
                    }

                    tracks += Track(
                        id = "local:$mediaId",
                        mediaStoreId = mediaId,
                        contentUri = contentUri,
                        title = title,
                        artist = artist,
                        album = album,
                        albumArtist = albumArtist,
                        genre = genre,
                        composer = composer,
                        albumId = albumId,
                        durationMs = durationMs,
                        trackNumber = trackNum,
                        discNumber = discNum.coerceAtLeast(0),
                        year = year,
                        dateAddedSec = dateAdded,
                        albumArtUri = albumArtUri,
                        artworkWidth = artInspection.width,
                        artworkHeight = artInspection.height,
                        hasValidArt = artInspection.hasArt,
                        filePath = fullPath.ifBlank { null },
                        mimeType = mimeType
                    )
                }
            }
            ScanResult.Success(tracks)
        } catch (se: SecurityException) {
            ScanResult.PermissionRequired
        } catch (t: Throwable) {
            ScanResult.Error(t.message ?: "Não foi possível ler os arquivos de áudio do aparelho.")
        }
    }

    private fun inspectArtwork(albumArtUri: Uri?, trackUri: Uri): ArtInspection {
        if (albumArtUri != null) {
            try {
                context.contentResolver.openInputStream(albumArtUri)?.use { stream ->
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeStream(stream, null, opts)
                    if (opts.outWidth > 0 && opts.outHeight > 0) {
                        return ArtInspection(hasArt = true, width = opts.outWidth, height = opts.outHeight)
                    }
                }
            } catch (_: Throwable) {
                // Fall through to embedded tag check
            }
        }

        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, trackUri)
            val embedded = retriever.embeddedPicture
            if (embedded != null && embedded.isNotEmpty()) {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(embedded, 0, embedded.size, opts)
                if (opts.outWidth > 0 && opts.outHeight > 0) {
                    ArtInspection(hasArt = true, width = opts.outWidth, height = opts.outHeight)
                } else {
                    ArtInspection(hasArt = false, width = 0, height = 0)
                }
            } else {
                ArtInspection(hasArt = false, width = 0, height = 0)
            }
        } catch (_: Throwable) {
            ArtInspection(hasArt = false, width = 0, height = 0)
        } finally {
            try {
                retriever.release()
            } catch (_: Throwable) {
                // Ignore
            }
        }
    }

    private data class ArtInspection(
        val hasArt: Boolean,
        val width: Int,
        val height: Int
    )

    sealed interface ScanResult {
        data object PermissionRequired : ScanResult
        data class Success(val tracks: List<Track>) : ScanResult
        data class Error(val message: String) : ScanResult
    }

    companion object {
        private val ALBUM_ART_BASE_URI: Uri = Uri.parse("content://media/external/audio/albumart")
    }
}
