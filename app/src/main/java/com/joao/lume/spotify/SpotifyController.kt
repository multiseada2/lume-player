package com.joao.lume.spotify

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.joao.lume.data.settings.SecureTokenStore
import com.joao.lume.domain.model.ExternalMusicItem
import com.joao.lume.domain.model.TrackSource
import com.joao.lume.domain.provider.MusicProvider
import com.joao.lume.domain.provider.ProviderCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URLEncoder

/**
 * Contract for Spotify App Remote + Web API playback control inside Lume.
 * Audio playback always runs through the official Spotify app in the background
 * (requires Spotify Premium + official Spotify app installed and logged in).
 * Lume NEVER downloads Spotify audio or circumvents DRM.
 */
interface SpotifyController {
    val status: StateFlow<SpotifyConnectionStatus>
    fun refreshEnvironmentStatus()
    fun requestConnect()
    fun reconnect()
    fun disconnect()
    fun openSpotifyApp(): Boolean
    fun openSpotifySearch(query: String): Boolean
    fun openSpotifyUrl(urlOrUri: String): Boolean
    fun togglePlayPause()
    fun skipNext()
    fun skipPrevious()
    fun seekTo(positionMs: Long)
}

enum class SpotifyAvailability {
    NOT_CONFIGURED,
    SPOTIFY_APP_NOT_INSTALLED,
    READY_AWAITING_APP_REMOTE_SDK,
    CONNECTED
}

data class SpotifyConnectionStatus(
    val availability: SpotifyAvailability,
    val isClientIdConfigured: Boolean,
    val isSpotifyAppInstalled: Boolean,
    val statusHeadline: String,
    val statusDetail: String
)

/**
 * Honest Spotify controller & [MusicProvider] implementation.
 * Reads `spotify.client.id` from encrypted [SecureTokenStore] (falling back to BuildConfig).
 * Provides official App Launch & Spotify URI/URL intents while transparently reporting
 * App Remote SDK connection status.
 */
class StubSpotifyController(
    private val context: Context,
    private val tokenStore: SecureTokenStore
) : SpotifyController, MusicProvider {

    override val source: TrackSource = TrackSource.SPOTIFY
    override val displayName: String = "Spotify"

    override val capabilities: ProviderCapabilities = ProviderCapabilities(
        canPlayInApp = false,
        canQueueInApp = false,
        canEditMetadata = false,
        canSearch = true,
        canOpenExternal = true,
        supportsAudioEffects = false,
        supportsOffline = false
    )

    private val _status = MutableStateFlow(computeStatus())
    override val status: StateFlow<SpotifyConnectionStatus> = _status.asStateFlow()

    override fun isAvailable(): Boolean = isPackageInstalled(SPOTIFY_PACKAGE)

    override fun refreshEnvironmentStatus() {
        _status.value = computeStatus()
    }

    override fun requestConnect() {
        refreshEnvironmentStatus()
        if (_status.value.isSpotifyAppInstalled) {
            openSpotifyApp()
        }
    }

    override fun reconnect() {
        refreshEnvironmentStatus()
    }

    override fun disconnect() {
        tokenStore.removeSecret(SecureTokenStore.KEY_SPOTIFY_ACCESS_TOKEN)
        refreshEnvironmentStatus()
    }

    override fun openSpotifyApp(): Boolean {
        return try {
            val launch = context.packageManager.getLaunchIntentForPackage(SPOTIFY_PACKAGE)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launch)
                true
            } else {
                openExternally("https://open.spotify.com")
            }
        } catch (_: Throwable) {
            openExternally("https://open.spotify.com")
        }
    }

    override fun openSpotifySearch(query: String): Boolean {
        val clean = query.trim()
        if (clean.isEmpty()) return openSpotifyApp()
        val encoded = URLEncoder.encode(clean, "UTF-8")
        return openExternally("https://open.spotify.com/search/$encoded")
    }

    override fun openSpotifyUrl(urlOrUri: String): Boolean = openExternally(urlOrUri)

    override fun openExternally(urlOrId: String): Boolean {
        val trimmed = urlOrId.trim()
        if (trimmed.isEmpty()) return false
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(trimmed)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (isPackageInstalled(SPOTIFY_PACKAGE)) {
                    setPackage(SPOTIFY_PACKAGE)
                }
            }
            try {
                context.startActivity(intent)
            } catch (_: Throwable) {
                val fallback = Intent(Intent.ACTION_VIEW, Uri.parse(trimmed)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    override suspend fun search(query: String): List<ExternalMusicItem> = emptyList()

    override fun togglePlayPause() = Unit
    override fun skipNext() = Unit
    override fun skipPrevious() = Unit
    override fun seekTo(positionMs: Long) = Unit

    private fun computeStatus(): SpotifyConnectionStatus {
        val hasClientId = tokenStore.getSpotifyClientId().isNotBlank()
        val hasSpotifyApp = isPackageInstalled(SPOTIFY_PACKAGE)

        return when {
            !hasClientId -> SpotifyConnectionStatus(
                availability = SpotifyAvailability.NOT_CONFIGURED,
                isClientIdConfigured = false,
                isSpotifyAppInstalled = hasSpotifyApp,
                statusHeadline = "Spotify ainda não configurado",
                statusDetail = "Configure seu Spotify Client ID nas Configurações (armazenado criptografado via Android Keystore) ou em local.properties."
            )
            !hasSpotifyApp -> SpotifyConnectionStatus(
                availability = SpotifyAvailability.SPOTIFY_APP_NOT_INSTALLED,
                isClientIdConfigured = true,
                isSpotifyAppInstalled = false,
                statusHeadline = "App do Spotify não encontrado",
                statusDetail = "Instale o aplicativo oficial do Spotify neste aparelho e faça login em uma conta Spotify Premium."
            )
            else -> SpotifyConnectionStatus(
                availability = SpotifyAvailability.READY_AWAITING_APP_REMOTE_SDK,
                isClientIdConfigured = true,
                isSpotifyAppInstalled = true,
                statusHeadline = "Client ID ativo • App oficial detectado",
                statusDetail = "Você pode abrir buscas e links diretamente no Spotify oficial. O controle remoto interno exige o AAR oficial do Spotify App Remote SDK."
            )
        }
    }

    private fun isPackageInstalled(packageName: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(packageName, 0)
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    companion object {
        const val SPOTIFY_PACKAGE = "com.spotify.music"
    }
}
