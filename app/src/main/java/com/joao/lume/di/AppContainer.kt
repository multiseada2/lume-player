package com.joao.lume.di

import android.content.Context
import coil3.ImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.joao.lume.data.artwork.ArtworkSearchClient
import com.joao.lume.data.backup.LumeBackupManager
import com.joao.lume.data.enrichment.MetadataEnrichmentClient
import com.joao.lume.data.local.LumeDatabase
import com.joao.lume.data.mediastore.MediaStoreMusicScanner
import com.joao.lume.data.metadata.AudioTagWriter
import com.joao.lume.data.provider.LocalMusicProvider
import com.joao.lume.data.repository.MusicRepository
import com.joao.lume.data.settings.LumePreferencesRepository
import com.joao.lume.data.settings.SecureTokenStore
import com.joao.lume.data.settings.StorageManagerHelper
import com.joao.lume.data.youtube.YouTubeMusicProvider
import com.joao.lume.domain.provider.MultiSourceMusicHub
import com.joao.lume.playback.PlaybackController
import com.joao.lume.spotify.OfficialSpotifyController
import com.joao.lume.spotify.SpotifyController
import com.joao.lume.ui.theme.ArtworkPaletteExtractor
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import java.io.File
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    val imageLoader: ImageLoader by lazy {
        ImageLoader.Builder(appContext)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { okHttpClient }))
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(appContext, 0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(appContext.cacheDir, "coil_art_cache").toOkioPath())
                    .maxSizeBytes(64L * 1024L * 1024L)
                    .build()
            }
            .build()
    }

    val preferencesRepository: LumePreferencesRepository by lazy { LumePreferencesRepository(appContext) }
    val secureTokenStore: SecureTokenStore by lazy { SecureTokenStore(appContext) }
    val database: LumeDatabase by lazy { LumeDatabase.create(appContext) }
    val scanner: MediaStoreMusicScanner by lazy { MediaStoreMusicScanner(appContext) }
    val musicRepository: MusicRepository by lazy {
        MusicRepository(
            context = appContext,
            scanner = scanner,
            dao = database.lumeDao(),
            preferencesRepository = preferencesRepository
        )
    }
    val playbackController: PlaybackController by lazy {
        PlaybackController(
            context = appContext,
            musicRepository = musicRepository,
            preferencesRepository = preferencesRepository
        )
    }
    val paletteExtractor: ArtworkPaletteExtractor by lazy { ArtworkPaletteExtractor(appContext, imageLoader) }
    val enrichmentClient: MetadataEnrichmentClient by lazy { MetadataEnrichmentClient(appContext, okHttpClient) }
    val audioTagWriter: AudioTagWriter by lazy { AudioTagWriter(appContext) }
    val artworkSearchClient: ArtworkSearchClient by lazy { ArtworkSearchClient(appContext, okHttpClient, secureTokenStore) }
    val storageManager: StorageManagerHelper by lazy { StorageManagerHelper(appContext, imageLoader) }
    val backupManager: LumeBackupManager by lazy { LumeBackupManager(appContext, database.lumeDao(), preferencesRepository) }

    val spotifyController: OfficialSpotifyController by lazy {
        OfficialSpotifyController(appContext, secureTokenStore, okHttpClient)
    }
    val spotifyPreviewClient: com.joao.lume.spotify.SpotifyPreviewClient by lazy {
        com.joao.lume.spotify.SpotifyPreviewClient(okHttpClient)
    }
    val youtubeMusicProvider: YouTubeMusicProvider by lazy {
        YouTubeMusicProvider(
            context = appContext,
            httpClient = okHttpClient,
            dao = database.lumeDao(),
            tokenStore = secureTokenStore,
            preferencesRepository = preferencesRepository
        )
    }
    val localMusicProvider: LocalMusicProvider by lazy { LocalMusicProvider(musicRepository) }

    val musicHub: MultiSourceMusicHub by lazy {
        MultiSourceMusicHub(
            localProvider = localMusicProvider,
            spotifyProvider = spotifyController,
            youtubeMusicProvider = youtubeMusicProvider
        )
    }
}
