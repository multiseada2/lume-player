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
    suspend fun fetchUserLibrary(): SpotifyLibrarySnapshot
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
    val clientIdPreview: String = "",
    val isSpotifyAppInstalled: Boolean,
    val isOAuthAuthenticated: Boolean = false,
    val statusHeadline: String,
    val statusDetail: String,
    val lastError: String? = null
)

/**
 * Official Spotify controller & [MusicProvider] implementation for Lume 3.1:
 * - OAuth 2.0 Authorization Code with PKCE (S256) using [SecureTokenStore] with process-death recovery
 * - Official Spotify Web API profile, playlists, saved tracks, and search (2026 Personal tier limit=10)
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
        tokenStore.savePendingSpotifyPkce(challenge.codeVerifier, challenge.state)
        val authUrl = SpotifyOAuthPkce.buildAuthorizeUrl(clientId, challenge)
        _status.value = computeStatus(overrideAvailability = SpotifyAvailability.AUTHORIZING)

        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(authUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Throwable) {
            pendingPkce = null
            tokenStore.clearPendingSpotifyPkce()
            _status.value = computeStatus(
                overrideAvailability = SpotifyAvailability.ERROR,
                error = "Não foi possível abrir o navegador para autenticação OAuth do Spotify."
            )
        }
    }

    override suspend fun handleOAuthCallback(callbackUri: String): Boolean = withContext(Dispatchers.IO) {
        val pkce = pendingPkce ?: tokenStore.consumePendingSpotifyPkce()?.let { (state, verifier) ->
            SpotifyPkceChallenge(
                codeVerifier = verifier,
                codeChallenge = SpotifyOAuthPkce.computeS256Challenge(verifier),
                state = state
            )
        }
        if (pkce == null) {
            _status.value = computeStatus(
                overrideAvailability = SpotifyAvailability.ERROR,
                error = "Sessão OAuth expirada antes do retorno do navegador. Toque em Conectar novamente."
            )
            return@withContext false
        }
        val clientId = tokenStore.getSpotifyClientId()
        if (clientId.isBlank()) {
            _status.value = computeStatus(
                overrideAvailability = SpotifyAvailability.NOT_CONFIGURED,
                error = "Client ID do Spotify não encontrado ao concluir o login."
            )
            return@withContext false
        }

        when (val parsed = SpotifyOAuthPkce.parseCallbackUri(callbackUri, pkce.state)) {
            is SpotifyCallbackParseResult.Success -> {
                pendingPkce = null
                tokenStore.clearPendingSpotifyPkce()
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

                var failureMessage: String? = null
                val ok = runCatching {
                    httpClient.newCall(req).execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) {
                            val apiErr = SpotifyOAuthPkce.parseApiErrorMessage(body)
                            failureMessage = formatTokenExchangeError(resp.code, apiErr)
                            return@use false
                        }
                        val tokenResp = SpotifyOAuthPkce.parseTokenResponse(body)
                        if (tokenResp == null) {
                            failureMessage = "Resposta de token do Spotify em formato inesperado."
                            return@use false
                        }
                        val persisted = persistTokens(tokenResp)
                        if (!persisted) {
                            failureMessage = "Login autorizado, mas o Android Keystore falhou ao criptografar o token (${tokenStore.lastKeystoreError ?: "erro desconhecido"})."
                        }
                        persisted
                    }
                }.onFailure {
                    failureMessage = "Falha de rede ao trocar o código OAuth com accounts.spotify.com."
                }.getOrDefault(false)

                _status.value = if (ok) {
                    computeStatus()
                } else {
                    computeStatus(
                        overrideAvailability = SpotifyAvailability.ERROR,
                        error = failureMessage ?: "Falha ao trocar o código OAuth por token oficial do Spotify."
                    )
                }
                ok
            }
            is SpotifyCallbackParseResult.Denied -> {
                pendingPkce = null
                tokenStore.clearPendingSpotifyPkce()
                val detail = parsed.description?.takeIf { it.isNotBlank() }?.let { " — $it" }.orEmpty()
                _status.value = computeStatus(
                    overrideAvailability = SpotifyAvailability.DISCONNECTED,
                    error = "Autorização cancelada ou negada (${parsed.error}$detail)."
                )
                false
            }
            is SpotifyCallbackParseResult.InvalidState, SpotifyCallbackParseResult.InvalidUri -> {
                pendingPkce = null
                tokenStore.clearPendingSpotifyPkce()
                _status.value = computeStatus(
                    overrideAvailability = SpotifyAvailability.ERROR,
                    error = "Resposta OAuth inválida ou estado de segurança divergente. Tente conectar novamente."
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
            }
        }.getOrDefault(false)

        _status.value = computeStatus()
        ok
    }

    override suspend fun fetchUserLibrary(): SpotifyLibrarySnapshot = withContext(Dispatchers.IO) {
        if (!refreshAccessTokenIfNeeded()) {
            return@withContext SpotifyLibrarySnapshot(
                errorMessage = "Sessão OAuth do Spotify não conectada ou expirada."
            )
        }
        val token = tokenStore.getSecret(SecureTokenStore.KEY_SPOTIFY_ACCESS_TOKEN)
        if (token.isBlank()) {
            return@withContext SpotifyLibrarySnapshot(
                errorMessage = "Token de acesso do Spotify indisponível."
            )
        }

        var firstError: String? = null

        val profile = executeAuthedGet(SpotifyOAuthPkce.ME_ENDPOINT, token) { code, body ->
            if (code == 200) {
                SpotifyOAuthPkce.parseUserProfileResponse(body)
            } else {
                firstError = formatWebApiError(code, body)
                null
            }
        }

        val playlists = executeAuthedGet("${SpotifyOAuthPkce.ME_PLAYLISTS_ENDPOINT}?limit=20", token) { code, body ->
            if (code == 200) {
                SpotifyOAuthPkce.parseUserPlaylistsResponse(body)
            } else {
                if (firstError == null) firstError = formatWebApiError(code, body)
                emptyList()
            }
        }.orEmpty()

        val savedTracks = executeAuthedGet("${SpotifyOAuthPkce.ME_TRACKS_ENDPOINT}?limit=20", token) { code, body ->
            if (code == 200) {
                SpotifyOAuthPkce.parseSavedTracksResponse(body)
            } else {
                if (firstError == null) firstError = formatWebApiError(code, body)
                emptyList()
            }
        }.orEmpty()

        SpotifyLibrarySnapshot(
            profile = profile,
            playlists = playlists,
            savedTracks = savedTracks,
            errorMessage = if (profile == null && playlists.isEmpty() && savedTracks.isEmpty()) firstError else null
        )
    }

    private fun <T> executeAuthedGet(url: String, token: String, parser: (Int, String) -> T): T? {
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                parser(resp.code, resp.body?.string().orEmpty())
            }
        }.getOrNull()
    }

    override fun reconnect() {
        refreshEnvironmentStatus()
    }

    override fun disconnect() {
        pendingPkce = null
        tokenStore.clearPendingSpotifyPkce()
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
            .url("${SpotifyOAuthPkce.SEARCH_ENDPOINT}?type=track&limit=${SpotifyOAuthPkce.MAX_SEARCH_LIMIT}&q=$encoded")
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

    private fun persistTokens(token: SpotifyTokenResponse): Boolean {
        val accessSaved = tokenStore.putSecret(SecureTokenStore.KEY_SPOTIFY_ACCESS_TOKEN, token.accessToken)
        if (!accessSaved) return false
        if (!token.refreshToken.isNullOrBlank()) {
            tokenStore.putSecret(KEY_SPOTIFY_REFRESH_TOKEN, token.refreshToken)
        }
        val expiresAt = System.currentTimeMillis() + (token.expiresInSec - 60L).coerceAtLeast(60L) * 1000L
        tokenStore.putSecret(KEY_SPOTIFY_EXPIRES_AT, expiresAt.toString())
        return true
    }

    private fun formatTokenExchangeError(httpCode: Int, apiMessage: String?): String {
        val lower = apiMessage?.lowercase().orEmpty()
        return when {
            lower.contains("redirect") ->
                "Redirect URI divergente no Spotify Dashboard (HTTP $httpCode). Cadastre exatamente: ${SpotifyOAuthPkce.REDIRECT_URI}"
            lower.contains("client") ->
                "Client ID rejeitado pelo Spotify (HTTP $httpCode). Confira os 32 caracteres no Spotify Developer Dashboard."
            !apiMessage.isNullOrBlank() ->
                "Spotify recusou o token (HTTP $httpCode): $apiMessage"
            else ->
                "Falha ao trocar código OAuth (HTTP $httpCode). Verifique o Redirect URI ${SpotifyOAuthPkce.REDIRECT_URI}."
        }
    }

    private fun formatWebApiError(httpCode: Int, body: String): String {
        val apiMessage = SpotifyOAuthPkce.parseApiErrorMessage(body)
        return when (httpCode) {
            401 -> "Sessão Spotify expirada (HTTP 401). Toque em Renovar ou conecte novamente."
            403 -> "Acesso negado pela Spotify Web API (HTTP 403)${apiMessage?.let { ": $it" }.orEmpty()}. Em apps no modo Personal (2026), confirme que sua conta está autorizada em User Management no Developer Dashboard e possui Spotify Premium."
            429 -> "Limite de requisições da Spotify Web API atingido (HTTP 429). Tente novamente em instantes."
            else -> "Spotify Web API retornou HTTP $httpCode${apiMessage?.let { ": $it" }.orEmpty()}."
        }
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
        val clientId = tokenStore.getSpotifyClientId()
        val hasClientId = clientId.isNotBlank()
        val clientPreview = SecureTokenStore.maskCredentialPreview(clientId)
        val hasSpotifyApp = isPackageInstalled(SPOTIFY_PACKAGE)
        val hasToken = hasValidAccessToken()
        val expired = hasExpiredToken()

        if (overrideAvailability == SpotifyAvailability.AUTHORIZING) {
            return SpotifyConnectionStatus(
                availability = SpotifyAvailability.AUTHORIZING,
                isClientIdConfigured = hasClientId,
                clientIdPreview = clientPreview,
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
                clientIdPreview = clientPreview,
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
                clientIdPreview = "",
                isSpotifyAppInstalled = hasSpotifyApp,
                statusHeadline = "Spotify ainda não configurado",
                statusDetail = "Salve seu Spotify Client ID nas Configurações > Serviços e adicione o Redirect URI ${SpotifyOAuthPkce.REDIRECT_URI} no Spotify Developer Dashboard."
            )
            hasToken -> SpotifyConnectionStatus(
                availability = SpotifyAvailability.CONNECTED_WEB_API,
                isClientIdConfigured = true,
                clientIdPreview = clientPreview,
                isSpotifyAppInstalled = hasSpotifyApp,
                isOAuthAuthenticated = true,
                statusHeadline = "Conectado via Spotify Web API (OAuth PKCE)",
                statusDetail = "Perfil, playlists, curtidas e busca oficial ativos. A reprodução das faixas abre no app oficial do Spotify."
            )
            expired -> SpotifyConnectionStatus(
                availability = SpotifyAvailability.TOKEN_EXPIRED,
                isClientIdConfigured = true,
                clientIdPreview = clientPreview,
                isSpotifyAppInstalled = hasSpotifyApp,
                statusHeadline = "Sessão Spotify expirada",
                statusDetail = "Toque em Conectar ou Renovar para atualizar sua sessão OAuth com segurança."
            )
            !hasSpotifyApp -> SpotifyConnectionStatus(
                availability = SpotifyAvailability.SPOTIFY_APP_NOT_INSTALLED,
                isClientIdConfigured = true,
                clientIdPreview = clientPreview,
                isSpotifyAppInstalled = false,
                statusHeadline = "Client ID salvo ($clientPreview) • Pronto para conectar",
                statusDetail = "Toque em Conectar conta Spotify (OAuth PKCE) para carregar suas playlists e buscas. Instale o app oficial do Spotify para tocar as faixas."
            )
            else -> SpotifyConnectionStatus(
                availability = SpotifyAvailability.READY_AWAITING_APP_REMOTE_SDK,
                isClientIdConfigured = true,
                clientIdPreview = clientPreview,
                isSpotifyAppInstalled = true,
                statusHeadline = "Client ID salvo ($clientPreview) • Falta conectar sua conta",
                statusDetail = "Passo seguinte: confirme que ${SpotifyOAuthPkce.REDIRECT_URI} está no Spotify Developer Dashboard e toque em Conectar conta Spotify (OAuth PKCE)."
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
