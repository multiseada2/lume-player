package com.joao.lume.di

import android.content.Context
import coil3.ImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.joao.lume.data.enrichment.MetadataEnrichmentClient
import com.joao.lume.data.local.LumeDatabase
import com.joao.lume.data.mediastore.MediaStoreMusicScanner
import com.joao.lume.data.repository.MusicRepository
import com.joao.lume.playback.PlaybackController
import com.joao.lume.spotify.SpotifyController
import com.joao.lume.spotify.StubSpotifyController
import com.joao.lume.ui.theme.ArtworkPaletteExtractor
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import java.io.File
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    val imageLoader: ImageLoader = ImageLoader.Builder(appContext)
        .components {
            add(OkHttpNetworkFetcherFactory(callFactory = { okHttpClient }))
        }
        .memoryCache {
            MemoryCache.Builder()
                .maxSizePercent(appContext, 0.22)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(File(appContext.cacheDir, "coil_art_cache").toOkioPath())
                .maxSizeBytes(64L * 1024L * 1024L)
                .build()
        }
        .build()

    val database: LumeDatabase = LumeDatabase.create(appContext)
    val scanner: MediaStoreMusicScanner = MediaStoreMusicScanner(appContext)
    val musicRepository: MusicRepository = MusicRepository(scanner, database.lumeDao())
    val playbackController: PlaybackController = PlaybackController(appContext, musicRepository)
    val paletteExtractor: ArtworkPaletteExtractor = ArtworkPaletteExtractor(appContext, imageLoader)
    val enrichmentClient: MetadataEnrichmentClient = MetadataEnrichmentClient(appContext, okHttpClient)
    val spotifyController: SpotifyController = StubSpotifyController(appContext)
}
