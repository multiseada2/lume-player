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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder

/**
 * Contract for official Spotify OAuth 2.0 PKCE + Web API + App Links / App Remote control inside Lume.
 * Audio playback ALWAYS runs through the official Spotify app.
 * Lume NEVER downloads Spotify audio or circumvents DRM.
 */
interface SpotifyController {
    val status: StateFlow<SpotifyConnectionStatus>
    fun refreshEnvironmentStatus()
    fun requestConnect()
    suspend fun handleOAuthCallback(callbackUri: String): Boolean
    suspend fun refreshAccessTokenIfNeeded(): Boolean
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
    DISCONNECTED,
    AUTHORIZING,
    READY_AWAITING_APP_REMOTE_SDK,
    CONNECTED_WEB_API,
    TOKEN_EXPIRED,
    ERROR
}

data class SpotifyConnectionStatus(
    val availability: SpotifyAvailability,
    val isClientIdConfigured: Boolean,
    val isSpotifyAppInstalled: Boolean,
    val isOAuthAuthenticated: Boolean = false,
    val statusHeadline: String,
    val statusDetail: String,
    val lastError: String? = null
)

/**
 * Official Spotify controller & [MusicProvider] implementation for Lume 3.0:
 * - OAuth 2.0 Authorization Code with PKCE (S256) using encrypted [SecureTokenStore]
 * - Official Spotify Web API track search when authenticated
 * - Official App Links & Intents to open tracks/playlists in the Spotify app
 * - Honest reporting: background playback control inside Lume requires the official Spotify App Remote AAR.
 */
class OfficialSpotifyController(
    private val context: Context,
    private val tokenStore: SecureTokenStore,
    private val httpClient: OkHttpClient = OkHttpClient()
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
        supportsOffline = false,
        canResolvePlaylists = false
    )

    private var pendingPkce: SpotifyPkceChallenge? = null
    private val _status = MutableStateFlow(computeStatus())
    override val status: StateFlow<SpotifyConnectionStatus> = _status.asStateFlow()

    override fun isAvailable(): Boolean = isPackageInstalled(SPOTIFY_PACKAGE) || hasValidAccessToken()

    override fun refreshEnvironmentStatus() {
        _status.value = computeStatus()
    }

    override fun requestConnect() {
        val clientId = tokenStore.getSpotifyClientId()
        if (clientId.isBlank()) {
            refreshEnvironmentStatus()
            return
        }
        val challenge = SpotifyOAuthPkce.generateChallenge()
        pendingPkce = challenge
        val authUrl = SpotifyOAuthPkce.buildAuthorizeUrl(clientId, challenge)
        _status.value = computeStatus(overrideAvailability = SpotifyAvailability.AUTHORIZING)

        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(authUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Throwable) {
            pendingPkce = null
            _status.value = computeStatus(
                overrideAvailability = SpotifyAvailability.ERROR,
                error = "Não foi possível abrir o navegador para autenticação OAuth do Spotify."
            )
        }
    }

    override suspend fun handleOAuthCallback(callbackUri: String): Boolean = withContext(Dispatchers.IO) {
        val pkce = pendingPkce ?: return@withContext false
        val clientId = tokenStore.getSpotifyClientId()
        if (clientId.isBlank()) return@withContext false

        when (val parsed = SpotifyOAuthPkce.parseCallbackUri(callbackUri, pkce.state)) {
            is SpotifyCallbackParseResult.Success -> {
                pendingPkce = null
                val form = FormBody.Builder()
                    .add("client_id", clientId)
                    .add("grant_type", "authorization_code")
                    .add("code", parsed.code)
                    .add("redirect_uri", SpotifyOAuthPkce.REDIRECT_URI)
                    .add("code_verifier", pkce.codeVerifier)
                    .build()
                val req = Request.Builder()
                    .url(SpotifyOAuthPkce.TOKEN_ENDPOINT)
                    .post(form)
                    .build()

                val ok = runCatching {
                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use false
                        val tokenResp = SpotifyOAuthPkce.parseTokenResponse(resp.body?.string().orEmpty())
                            ?: return@use false
                        persistTokens(tokenResp)
                        true
                    }
                }.getOrDefault(false)

                _status.value = if (ok) {
                    computeStatus()
                } else {
                    computeStatus(
                        overrideAvailability = SpotifyAvailability.ERROR,
                        error = "Falha ao trocar o código OAuth por token oficial do Spotify."
                    )
                }
                ok
            }
            is SpotifyCallbackParseResult.Denied -> {
                pendingPkce = null
                _status.value = computeStatus(
                    overrideAvailability = SpotifyAvailability.DISCONNECTED,
                    error = "Autorização cancelada ou negada (${parsed.error})."
                )
                false
            }
            is SpotifyCallbackParseResult.InvalidState, SpotifyCallbackParseResult.InvalidUri -> {
                pendingPkce = null
                _status.value = computeStatus(
                    overrideAvailability = SpotifyAvailability.ERROR,
                    error = "Resposta OAuth inválida ou estado de segurança divergente."
                )
                false
            }
        }
    }

    override suspend fun refreshAccessTokenIfNeeded(): Boolean = withContext(Dispatchers.IO) {
        if (hasValidAccessToken()) return@withContext true
        val refreshToken = tokenStore.getSecret(KEY_SPOTIFY_REFRESH_TOKEN)
        val clientId = tokenStore.getSpotifyClientId()
        if (refreshToken.isBlank() || clientId.isBlank()) {
            _status.value = computeStatus()
            return@withContext false
        }

        val form = FormBody.Builder()
            .add("client_id", clientId)
            .add("grant_type", "refresh_token")
            .add("refresh_token", refreshToken)
            .build()
        val req = Request.Builder()
            .url(SpotifyOAuthPkce.TOKEN_ENDPOINT)
            .post(form)
            .build()

        val ok = runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use false
                val tokenResp = SpotifyOAuthPkce.parseTokenResponse(resp.body?.string().orEmpty())
                    ?: return@use false
                persistTokens(tokenResp)
                true
            }
        }.getOrDefault(false)

        _status.value = computeStatus()
        ok
    }

    override fun reconnect() {
        refreshEnvironmentStatus()
    }

    override fun disconnect() {
        pendingPkce = null
        tokenStore.removeSecret(SecureTokenStore.KEY_SPOTIFY_ACCESS_TOKEN)
        tokenStore.removeSecret(KEY_SPOTIFY_REFRESH_TOKEN)
        tokenStore.removeSecret(KEY_SPOTIFY_EXPIRES_AT)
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

    override suspend fun search(query: String): List<ExternalMusicItem> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty()) return@withContext emptyList()
        if (!refreshAccessTokenIfNeeded()) return@withContext emptyList()

        val token = tokenStore.getSecret(SecureTokenStore.KEY_SPOTIFY_ACCESS_TOKEN)
        if (token.isBlank()) return@withContext emptyList()

        val encoded = URLEncoder.encode(clean, "UTF-8")
        val req = Request.Builder()
            .url("${SpotifyOAuthPkce.SEARCH_ENDPOINT}?type=track&limit=12&q=$encoded")
            .header("Authorization", "Bearer $token")
            .build()

        runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                SpotifyOAuthPkce.parseSearchTracksResponse(resp.body?.string().orEmpty())
            }
        }.getOrDefault(emptyList())
    }

    override fun togglePlayPause() = Unit
    override fun skipNext() = Unit
    override fun skipPrevious() = Unit
    override fun seekTo(positionMs: Long) = Unit

    private fun persistTokens(token: SpotifyTokenResponse) {
        tokenStore.putSecret(SecureTokenStore.KEY_SPOTIFY_ACCESS_TOKEN, token.accessToken)
        if (!token.refreshToken.isNullOrBlank()) {
            tokenStore.putSecret(KEY_SPOTIFY_REFRESH_TOKEN, token.refreshToken)
        }
        val expiresAt = System.currentTimeMillis() + (token.expiresInSec - 60L).coerceAtLeast(60L) * 1000L
        tokenStore.putSecret(KEY_SPOTIFY_EXPIRES_AT, expiresAt.toString())
    }

    private fun hasValidAccessToken(): Boolean {
        val token = tokenStore.getSecret(SecureTokenStore.KEY_SPOTIFY_ACCESS_TOKEN)
        if (token.isBlank()) return false
        val expiresAt = tokenStore.getSecret(KEY_SPOTIFY_EXPIRES_AT).toLongOrNull() ?: 0L
        return expiresAt == 0L || System.currentTimeMillis() < expiresAt
    }

    private fun hasExpiredToken(): Boolean {
        val token = tokenStore.getSecret(SecureTokenStore.KEY_SPOTIFY_ACCESS_TOKEN)
        if (token.isBlank()) return false
        val expiresAt = tokenStore.getSecret(KEY_SPOTIFY_EXPIRES_AT).toLongOrNull() ?: return false
        return System.currentTimeMillis() >= expiresAt
    }

    private fun computeStatus(
        overrideAvailability: SpotifyAvailability? = null,
        error: String? = null
    ): SpotifyConnectionStatus {
        val hasClientId = tokenStore.getSpotifyClientId().isNotBlank()
        val hasSpotifyApp = isPackageInstalled(SPOTIFY_PACKAGE)
        val hasToken = hasValidAccessToken()
        val expired = hasExpiredToken()

        if (overrideAvailability == SpotifyAvailability.AUTHORIZING) {
            return SpotifyConnectionStatus(
                availability = SpotifyAvailability.AUTHORIZING,
                isClientIdConfigured = hasClientId,
                isSpotifyAppInstalled = hasSpotifyApp,
                isOAuthAuthenticated = hasToken,
                statusHeadline = "Autorizando no Spotify...",
                statusDetail = "Conclua o login oficial OAuth 2.0 PKCE no navegador para retornar ao Lume."
            )
        }

        if (overrideAvailability == SpotifyAvailability.ERROR && error != null) {
            return SpotifyConnectionStatus(
                availability = SpotifyAvailability.ERROR,
                isClientIdConfigured = hasClientId,
                isSpotifyAppInstalled = hasSpotifyApp,
                isOAuthAuthenticated = hasToken,
                statusHeadline = "Erro na conexão com o Spotify",
                statusDetail = error,
                lastError = error
            )
        }

        return when {
            !hasClientId -> SpotifyConnectionStatus(
                availability = SpotifyAvailability.NOT_CONFIGURED,
                isClientIdConfigured = false,
                isSpotifyAppInstalled = hasSpotifyApp,
                statusHeadline = "Spotify ainda não configurado",
                statusDetail = "Configure seu Spotify Client ID nas Configurações (armazenado criptografado via Android Keystore) ou em local.properties, com Redirect URI lume://spotify-callback."
            )
            hasToken -> SpotifyConnectionStatus(
                availability = SpotifyAvailability.CONNECTED_WEB_API,
                isClientIdConfigured = true,
                isSpotifyAppInstalled = hasSpotifyApp,
                isOAuthAuthenticated = true,
                statusHeadline = "Conectado via Spotify Web API (OAuth PKCE)",
                statusDetail = "Busca oficial ativa. A reprodução de faixas delega ao app oficial do Spotify (controle em segundo plano exige o AAR do App Remote SDK)."
            )
            expired -> SpotifyConnectionStatus(
                availability = SpotifyAvailability.TOKEN_EXPIRED,
                isClientIdConfigured = true,
                isSpotifyAppInstalled = hasSpotifyApp,
                statusHeadline = "Sessão Spotify expirada",
                statusDetail = "Toque em Reconectar para renovar o token OAuth com segurança."
            )
            !hasSpotifyApp -> SpotifyConnectionStatus(
                availability = SpotifyAvailability.SPOTIFY_APP_NOT_INSTALLED,
                isClientIdConfigured = true,
                isSpotifyAppInstalled = false,
                statusHeadline = "App do Spotify não encontrado",
                statusDetail = "Você já pode conectar sua conta via OAuth PKCE para busca na Web API, ou instalar o app oficial do Spotify para reprodução."
            )
            else -> SpotifyConnectionStatus(
                availability = SpotifyAvailability.READY_AWAITING_APP_REMOTE_SDK,
                isClientIdConfigured = true,
                isSpotifyAppInstalled = true,
                statusHeadline = "Client ID ativo • Pronto para conectar OAuth PKCE",
                statusDetail = "Toque em Conectar para autenticar via OAuth 2.0 PKCE. A reprodução abre no app oficial do Spotify."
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
        const val KEY_SPOTIFY_REFRESH_TOKEN = "spotify_refresh_token"
        const val KEY_SPOTIFY_EXPIRES_AT = "spotify_token_expires_at"
    }
}

typealias StubSpotifyController = OfficialSpotifyController
