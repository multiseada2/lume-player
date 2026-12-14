package com.joao.lume.spotify

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.joao.lume.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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
    fun disconnect()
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
 * Stage 1 honest stub implementation.
 * Reads `spotify.client.id` strictly from `local.properties` via BuildConfig (empty by default).
 * Never hardcodes or invents a Spotify client ID.
 */
class StubSpotifyController(
    private val context: Context
) : SpotifyController {

    private val _status = MutableStateFlow(computeStatus())
    override val status: StateFlow<SpotifyConnectionStatus> = _status.asStateFlow()

    override fun refreshEnvironmentStatus() {
        _status.value = computeStatus()
    }

    override fun requestConnect() {
        refreshEnvironmentStatus()
    }

    override fun disconnect() {
        refreshEnvironmentStatus()
    }

    override fun togglePlayPause() = Unit
    override fun skipNext() = Unit
    override fun skipPrevious() = Unit
    override fun seekTo(positionMs: Long) = Unit

    private fun computeStatus(): SpotifyConnectionStatus {
        val hasClientId = BuildConfig.SPOTIFY_CLIENT_ID.isNotBlank()
        val hasSpotifyApp = isPackageInstalled(SPOTIFY_PACKAGE)

        return when {
            !hasClientId -> SpotifyConnectionStatus(
                availability = SpotifyAvailability.NOT_CONFIGURED,
                isClientIdConfigured = false,
                isSpotifyAppInstalled = hasSpotifyApp,
                statusHeadline = "Spotify ainda não configurado",
                statusDetail = "Adicione seu spotify.client.id no arquivo local.properties e gere um novo build para habilitar a conexão com a sua conta."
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
                statusHeadline = "Client ID detectado, aguardando vínculo do App Remote SDK",
                statusDetail = "O módulo de interface e o client ID estão prontos. Na próxima etapa, o AAR oficial do Spotify App Remote SDK e o fluxo OAuth PKCE serão vinculados aqui."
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
        } catch (_: PackageManager.NameNotFoundException) {
            false
        } catch (_: Throwable) {
            false
        }
    }

    companion object {
        const val SPOTIFY_PACKAGE = "com.spotify.music"
    }
}
