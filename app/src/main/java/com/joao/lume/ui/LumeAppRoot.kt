package com.joao.lume.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joao.lume.data.repository.LibraryLoadState
import com.joao.lume.data.settings.LibraryLayout
import com.joao.lume.data.settings.MiniPlayerStyle
import com.joao.lume.domain.model.ExternalMusicItem
import com.joao.lume.domain.model.Track
import com.joao.lume.domain.model.TrackSource
import com.joao.lume.ui.components.ExternalItemOptionsBottomSheet
import com.joao.lume.ui.components.LumeFloatingTabBar
import com.joao.lume.ui.components.LumeGlassToast
import com.joao.lume.ui.components.LumeMiniPlayer
import com.joao.lume.ui.components.LumeTab
import com.joao.lume.ui.components.TrackOptionsBottomSheet
import com.joao.lume.ui.screens.ArtworkSearchScreen
import com.joao.lume.ui.screens.AudioPermissionScreen
import com.joao.lume.ui.screens.EnrichmentScreen
import com.joao.lume.ui.screens.HelpTutorialsScreen
import com.joao.lume.ui.screens.HomeScreen
import com.joao.lume.ui.screens.LibraryScreen
import com.joao.lume.ui.screens.MetadataEditorScreen
import com.joao.lume.ui.screens.NowPlayingScreen
import com.joao.lume.ui.screens.SearchScreen
import com.joao.lume.ui.screens.SettingsCategory
import com.joao.lume.ui.screens.SettingsScreen
import com.joao.lume.ui.screens.SpotifyPreviewScreen
import com.joao.lume.ui.screens.SpotifyScreen
import com.joao.lume.ui.screens.YouTubeMusicScreen
import com.joao.lume.ui.theme.LocalLumeColors
import com.joao.lume.ui.theme.LumeTheme
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun LumeAppRoot(
    viewModel: LumeViewModel,
    isPermissionPermanentlyDenied: Boolean,
    showPermissionRationale: Boolean,
    onRequestAudioPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onRequestNotificationPermissionIfNeeded: () -> Unit
) {
    val context = LocalContext.current
    val dynamicPalette by viewModel.dynamicPalette.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    LumeTheme(dynamicPalette = dynamicPalette, settings = settings) {
        val colors = LocalLumeColors.current
        val loadState by viewModel.libraryLoadState.collectAsStateWithLifecycle()
        val libraryError by viewModel.libraryErrorMessage.collectAsStateWithLifecycle()
        val allTracks by viewModel.allTracks.collectAsStateWithLifecycle()
        val sortedTracks by viewModel.sortedTracks.collectAsStateWithLifecycle()
        val albums by viewModel.albums.collectAsStateWithLifecycle()
        val artists by viewModel.artists.collectAsStateWithLifecycle()
        val playlists by viewModel.playlists.collectAsStateWithLifecycle()
        val favorites by viewModel.favoriteTracks.collectAsStateWithLifecycle()
        val recents by viewModel.recentTracks.collectAsStateWithLifecycle()
        val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
        val sortOption by viewModel.sortOption.collectAsStateWithLifecycle()
        val librarySection by viewModel.selectedLibrarySection.collectAsStateWithLifecycle()
        val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
        val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
        val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
        val spotifyStatus by viewModel.spotifyStatus.collectAsStateWithLifecycle()
        val spotifyLibrary by viewModel.spotifyLibrary.collectAsStateWithLifecycle()
        val isLoadingSpotifyLibrary by viewModel.isLoadingSpotifyLibrary.collectAsStateWithLifecycle()
        val spotifyPreviewState by viewModel.spotifyPreviewState.collectAsStateWithLifecycle()
        val spotifySearchResults by viewModel.spotifySearchResults.collectAsStateWithLifecycle()
        val isSpotifySearching by viewModel.isSpotifySearching.collectAsStateWithLifecycle()
        val youtubeStatus by viewModel.youtubeStatus.collectAsStateWithLifecycle()
        val youtubeSearchResults by viewModel.youtubeSearchResults.collectAsStateWithLifecycle()
        val youtubeSavedLinks by viewModel.youtubeSavedLinks.collectAsStateWithLifecycle()
        val isYoutubeSearching by viewModel.isYoutubeSearching.collectAsStateWithLifecycle()
        val youtubeActivePlaylist by viewModel.youtubeActivePlaylist.collectAsStateWithLifecycle()
        val isLoadingYoutubePlaylist by viewModel.isLoadingYoutubePlaylist.collectAsStateWithLifecycle()
        val storageUsage by viewModel.storageUsage.collectAsStateWithLifecycle()
        val sleepTimerRemainingMs by viewModel.sleepTimerRemainingMs.collectAsStateWithLifecycle()
        val auditSummary by viewModel.auditSummary.collectAsStateWithLifecycle()
        val enrichmentState by viewModel.enrichmentState.collectAsStateWithLifecycle()
        val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
        val navState by viewModel.navState.collectAsStateWithLifecycle()
        val credentialStatus by viewModel.credentialStatus.collectAsStateWithLifecycle()
        val apiTestResults by viewModel.apiTestResults.collectAsStateWithLifecycle()
        val isTestingApi by viewModel.isTestingApi.collectAsStateWithLifecycle()
        val editorTracks by viewModel.editorTracks.collectAsStateWithLifecycle()
        val editorPendingCover by viewModel.editorPendingCoverPath.collectAsStateWithLifecycle()
        val editorPendingArtistImg by viewModel.editorPendingArtistImagePath.collectAsStateWithLifecycle()
        val isSavingMetadata by viewModel.isSavingMetadata.collectAsStateWithLifecycle()
        val artworkSearchSession by viewModel.artworkSearchSession.collectAsStateWithLifecycle()

        if (loadState == LibraryLoadState.PERMISSION_REQUIRED) {
            AudioPermissionScreen(
                isPermanentlyDenied = isPermissionPermanentlyDenied,
                showRationale = showPermissionRationale,
                onRequestPermission = onRequestAudioPermission,
                onOpenSettings = onOpenAppSettings
            )
            return@LumeTheme
        }

        val pagerState = rememberPagerState(
            initialPage = navState.selectedTabIndex.coerceIn(0, LumeTab.entries.lastIndex),
            pageCount = { LumeTab.entries.size }
        )
        val scope = rememberCoroutineScope()
        val hazeState = rememberHazeState()

        // Keep ViewModel selectedTabIndex in sync with user swipes
        LaunchedEffect(pagerState.currentPage) {
            viewModel.selectTab(pagerState.currentPage, LumeTab.entries.size)
        }

        var isTabBarCondensed by remember { mutableStateOf(false) }
        var scrollResetNonce by remember { mutableStateOf(0) }
        var selectedTrackForOptions by remember { mutableStateOf<Track?>(null) }
        var selectedExternalForOptions by remember { mutableStateOf<ExternalMusicItem?>(null) }

        LaunchedEffect(scrollResetNonce) {
            if (isTabBarCondensed) {
                delay(1100L)
                isTabBarCondensed = false
            }
        }

        val scrollConnection = remember {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (available.y < -6f) {
                        isTabBarCondensed = true
                        scrollResetNonce++
                    } else if (available.y > 6f) {
                        isTabBarCondensed = false
                    }
                    return Offset.Zero
                }
            }
        }

        val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val hasMiniPlayer = playbackState.currentTrack != null
        val miniPlayerExtra = when (settings.miniPlayerStyle) {
            MiniPlayerStyle.COMPACT -> 154.dp
            MiniPlayerStyle.DOCKED_BAR -> 160.dp
            MiniPlayerStyle.FLOATING_GLASS -> 168.dp
        }
        val contentBottomPadding = navBarInset + if (hasMiniPlayer) miniPlayerExtra else 98.dp
        val searchBarBottomPadding = navBarInset + if (hasMiniPlayer) 154.dp else 88.dp

        val playTracksWithNotificationCheck: (List<Track>, Int) -> Unit = { list, idx ->
            onRequestNotificationPermissionIfNeeded()
            viewModel.playTracks(list, idx)
        }

        // Root Box keeps main HorizontalPager permanently mounted beneath overlays so tab & scroll survive!
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
        ) {
            SharedTransitionLayout(
                modifier = Modifier.fillMaxSize()
            ) {
                AnimatedContent(
                    targetState = navState.isNowPlayingOpen && playbackState.currentTrack != null,
                    transitionSpec = {
                        if (targetState) {
                            (fadeIn(tween(220)) + slideInVertically(tween(260)) { it / 6 })
                                .togetherWith(fadeOut(tween(180)))
                        } else {
                            fadeIn(tween(200))
                                .togetherWith(fadeOut(tween(200)) + slideOutVertically(tween(240)) { it / 6 })
                        }
                    },
                    label = "nowPlayingTransition"
                ) { expanded ->
                    if (expanded) {
                        NowPlayingScreen(
                            playbackState = playbackState,
                            positionMsFlow = viewModel.playbackPositionMs,
                            sleepTimerRemainingMs = sleepTimerRemainingMs,
                            sharedTransitionScope = this@SharedTransitionLayout,
                            animatedVisibilityScope = this@AnimatedContent,
                            onDismiss = viewModel::closeNowPlaying,
                            onTogglePlayPause = viewModel::togglePlayPause,
                            onSkipNext = viewModel::skipNext,
                            onSkipPrevious = viewModel::skipPrevious,
                            onSeek = viewModel::seekTo,
                            onToggleShuffle = viewModel::toggleShuffle,
                            onCycleRepeat = viewModel::cycleRepeatMode,
                            onToggleFavorite = viewModel::toggleFavorite,
                            onSetPlaybackSpeed = viewModel::setPlaybackSpeed,
                            onToggleSleepTimer = {
                                if (sleepTimerRemainingMs != null) {
                                    viewModel.cancelSleepTimer()
                                } else {
                                    viewModel.scheduleSleepTimer(settings.defaultSleepTimerMinutes)
                                }
                            },
                            onRemoveFromQueue = viewModel::removeFromQueue,
                            onMoveQueueItem = viewModel::moveQueueItem,
                            onSkipToQueueIndex = viewModel::skipToQueueIndex,
                            onTrackOptions = { selectedTrackForOptions = it }
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .nestedScroll(scrollConnection)
                        ) {
                            HorizontalPager(
                                state = pagerState,
                                beyondViewportPageCount = 1,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .hazeSource(state = hazeState)
                            ) { page ->
                                when (LumeTab.entries[page]) {
                                    LumeTab.HOME -> HomeScreen(
                                        tracks = allTracks,
                                        recentTracks = recents,
                                        favoriteTracks = favorites,
                                        playbackState = playbackState,
                                        loadState = loadState,
                                        errorMessage = libraryError,
                                        auditSummary = auditSummary,
                                        topInset = topInset,
                                        bottomInset = contentBottomPadding,
                                        onPlayTracks = playTracksWithNotificationCheck,
                                        onShuffleAll = {
                                            onRequestNotificationPermissionIfNeeded()
                                            viewModel.shuffleAll(allTracks)
                                        },
                                        onTrackOptions = { selectedTrackForOptions = it },
                                        onOpenEnrichment = viewModel::openEnrichmentWizard,
                                        onOpenSettings = { viewModel.openSettings() },
                                        onOpenLibraryRecents = {
                                            viewModel.setLibrarySection(LibrarySection.RECENTS)
                                            scope.launch { pagerState.animateScrollToPage(LumeTab.LIBRARY.ordinal) }
                                        },
                                        onRefresh = viewModel::refreshLibrary
                                    )

                                    LumeTab.LIBRARY -> LibraryScreen(
                                        tracks = sortedTracks,
                                        albums = albums,
                                        artists = artists,
                                        playlists = playlists,
                                        favoriteTracks = favorites,
                                        recentTracks = recents,
                                        selectedSection = librarySection,
                                        sortOption = sortOption,
                                        loadState = loadState,
                                        playbackState = playbackState,
                                        auditSummary = auditSummary,
                                        topInset = topInset,
                                        bottomInset = contentBottomPadding,
                                        onSelectSection = viewModel::setLibrarySection,
                                        onSelectSort = viewModel::setSortOption,
                                        onToggleLibraryLayout = {
                                            viewModel.updateSettings { cur ->
                                                cur.copy(
                                                    libraryLayout = if (cur.libraryLayout == LibraryLayout.LIST) {
                                                        LibraryLayout.GRID
                                                    } else {
                                                        LibraryLayout.LIST
                                                    }
                                                )
                                            }
                                        },
                                        onPlayTracks = playTracksWithNotificationCheck,
                                        onShuffleTracks = { list ->
                                            onRequestNotificationPermissionIfNeeded()
                                            viewModel.shuffleAll(list)
                                        },
                                        onTrackOptions = { selectedTrackForOptions = it },
                                        onCreatePlaylist = { name -> viewModel.createPlaylist(name) },
                                        onDeletePlaylist = viewModel::deletePlaylist,
                                        onOpenEnrichment = viewModel::openEnrichmentWizard,
                                        onBatchEditTracks = viewModel::openMetadataEditor
                                    )

                                    LumeTab.SPOTIFY -> SpotifyScreen(
                                        status = spotifyStatus,
                                        library = spotifyLibrary,
                                        isLoadingLibrary = isLoadingSpotifyLibrary,
                                        playbackState = playbackState,
                                        searchResults = spotifySearchResults,
                                        isSearching = isSpotifySearching,
                                        topInset = topInset,
                                        bottomInset = contentBottomPadding,
                                        onRefreshStatus = { viewModel.refreshSpotifyStatus(silent = false) },
                                        onRequestConnect = viewModel::requestSpotifyConnect,
                                        onDisconnect = viewModel::disconnectSpotify,
                                        onOpenSpotifyApp = viewModel::openSpotifyApp,
                                        onOpenServicesSettings = { viewModel.openSettings(SettingsCategory.SERVICES.name) },
                                        onSearchSpotify = viewModel::searchSpotify,
                                        onOpenSpotifyUrl = viewModel::openSpotifyUrl,
                                        onPreviewSpotifyLink = viewModel::openSpotifyLink,
                                        onOpenHelp = viewModel::openHelp,
                                        onNotify = viewModel::showToast
                                    )

                                    LumeTab.YOUTUBE_MUSIC -> YouTubeMusicScreen(
                                        status = youtubeStatus,
                                        playbackState = playbackState,
                                        searchResults = youtubeSearchResults,
                                        savedLinks = youtubeSavedLinks,
                                        localTracks = allTracks,
                                        isSearching = isYoutubeSearching,
                                        activePlaylist = youtubeActivePlaylist,
                                        isLoadingPlaylist = isLoadingYoutubePlaylist,
                                        topInset = topInset,
                                        bottomInset = contentBottomPadding,
                                        onOpenYouTubeMusicApp = viewModel::openYouTubeMusicApp,
                                        onOpenServicesSettings = { viewModel.openSettings(SettingsCategory.SERVICES.name) },
                                        onSearch = viewModel::searchYouTubeMusic,
                                        onSearchInOfficialApp = viewModel::openYouTubeMusicSearch,
                                        onOpenExternalUrl = viewModel::openYouTubeMusicUrl,
                                        onSaveLink = viewModel::saveYouTubeMusicLink,
                                        onRemoveSavedLink = viewModel::removeYouTubeMusicLink,
                                        onOpenPlaylist = viewModel::openYouTubePlaylist,
                                        onLoadMorePlaylist = viewModel::loadMoreYouTubePlaylistItems,
                                        onClosePlaylist = viewModel::closeYouTubePlaylist,
                                        onOpenExternalItemOptions = { selectedExternalForOptions = it }
                                    )

                                    LumeTab.SEARCH -> SearchScreen(
                                        query = searchQuery,
                                        results = searchResults,
                                        recentSearches = recentSearches,
                                        topArtists = artists,
                                        youtubeResults = youtubeSearchResults,
                                        spotifyResults = spotifySearchResults,
                                        playbackState = playbackState,
                                        topInset = topInset,
                                        bottomChromeHeight = searchBarBottomPadding,
                                        onQueryChange = viewModel::updateSearchQuery,
                                        onSearchYouTube = viewModel::searchYouTubeMusic,
                                        onSearchYouTubeExternal = viewModel::openYouTubeMusicSearch,
                                        onSearchSpotify = viewModel::searchSpotify,
                                        onSearchSpotifyExternal = viewModel::openSpotifySearch,
                                        onOpenExternalUrl = { item ->
                                            when (item.source) {
                                                TrackSource.SPOTIFY -> viewModel.openSpotifyUrl(item.externalUrl)
                                                else -> viewModel.openYouTubeMusicUrl(item.externalUrl)
                                            }
                                        },
                                        onPlayTracks = playTracksWithNotificationCheck,
                                        onTrackOptions = { selectedTrackForOptions = it }
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(topInset + 14.dp)
                                    .align(Alignment.TopCenter)
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                colors.background.copy(alpha = 0.88f),
                                                Color.Transparent
                                            )
                                        )
                                    )
                            )

                            val horizontalChromePad = if (settings.miniPlayerStyle == MiniPlayerStyle.DOCKED_BAR) 10.dp else 16.dp
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .padding(
                                        start = horizontalChromePad,
                                        end = horizontalChromePad,
                                        bottom = navBarInset + 10.dp
                                    ),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                if (hasMiniPlayer) {
                                    LumeMiniPlayer(
                                        playbackState = playbackState,
                                        positionMsFlow = viewModel.playbackPositionMs,
                                        hazeState = hazeState,
                                        sharedTransitionScope = this@SharedTransitionLayout,
                                        animatedVisibilityScope = this@AnimatedContent,
                                        onExpand = viewModel::openNowPlaying,
                                        onTogglePlayPause = viewModel::togglePlayPause,
                                        onSkipPrevious = viewModel::skipPrevious,
                                        onSkipNext = viewModel::skipNext
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                }

                                LumeFloatingTabBar(
                                    selectedTab = LumeTab.entries[pagerState.currentPage],
                                    isCondensed = isTabBarCondensed,
                                    hazeState = hazeState,
                                    onTabSelected = { tab ->
                                        isTabBarCondensed = false
                                        scope.launch {
                                            pagerState.animateScrollToPage(tab.ordinal)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Authoritative overlay BackHandler positioned AFTER HorizontalPager (LIFO priority over Library drilldown)
            // and BEFORE ArtworkSearchScreen so inner crop preview can still intercept Back first.
            BackHandler(enabled = navState.hasActiveOverlay) {
                viewModel.handleOverlayBack()
            }

            // Layered Full-Screen Overlays (NEVER unmount pagerState beneath them!)
            if (navState.isEnrichmentOpen) {
                OverlayTouchBarrier {
                    EnrichmentScreen(
                        state = enrichmentState,
                        onClose = viewModel::closeEnrichmentWizard,
                        onStartSearch = viewModel::startEnrichmentSearch,
                        onToggleProposal = viewModel::toggleEnrichmentProposal,
                        onSetAllSelected = viewModel::setAllEnrichmentProposalsSelected,
                        onApplySelected = viewModel::applyEnrichmentProposals,
                        onCancelWork = viewModel::cancelEnrichmentOperation
                    )
                }
            }

            if (navState.isSettingsOpen) {
                val activeCat = SettingsCategory.entries.firstOrNull { it.name == navState.activeSettingsCategoryName }
                OverlayTouchBarrier {
                    SettingsScreen(
                        settings = settings,
                        activeCategory = activeCat,
                        storageUsage = storageUsage,
                        spotifyStatus = spotifyStatus,
                        youtubeStatus = youtubeStatus,
                        credentialStatus = credentialStatus,
                        apiTestResults = apiTestResults,
                        isTestingApi = isTestingApi,
                        sleepTimerRemainingMs = sleepTimerRemainingMs,
                        isKeystoreBacked = viewModel.isKeystoreBacked(),
                        hasAudioPermission = viewModel.hasAudioPermission(),
                        hasGoogleCseConfigured = viewModel.isGoogleCseConfigured(),
                        onSelectCategory = { cat -> viewModel.selectSettingsCategory(cat?.name) },
                        onNavigateBack = viewModel::navigateBackInSettings,
                        onUpdateSettings = viewModel::updateSettings,
                        onResetSettingsToDefaults = viewModel::resetSettingsToDefaults,
                        onRefreshStorage = viewModel::refreshStorageUsage,
                        onClearImageCache = viewModel::clearImageCache,
                        onClearTempCache = viewModel::clearTempCache,
                        onClearCustomCovers = viewModel::clearCustomCoversCache,
                        onRefreshLibrary = viewModel::refreshLibrary,
                        onRestoreHiddenTracks = viewModel::restoreHiddenTracks,
                        onRestoreAllMetadata = viewModel::restoreAllMetadata,
                        onScheduleSleepTimer = viewModel::scheduleSleepTimer,
                        onCancelSleepTimer = viewModel::cancelSleepTimer,
                        onOpenSpotifyApp = viewModel::openSpotifyApp,
                        onConnectSpotify = viewModel::requestSpotifyConnect,
                        onReconnectSpotify = viewModel::reconnectSpotify,
                        onDisconnectSpotify = viewModel::disconnectSpotify,
                        onOpenYouTubeMusicApp = viewModel::openYouTubeMusicApp,
                        onSaveEncryptedSecret = viewModel::saveEncryptedSecret,
                        onRemoveEncryptedSecret = viewModel::removeEncryptedSecret,
                        onTestSpotifyConfig = viewModel::testSpotifyConfiguration,
                        onTestYouTubeApiKey = viewModel::testYouTubeApiKey,
                        onTestGoogleCse = viewModel::testGoogleCseCredentials,
                        onClearHistory = viewModel::clearPlaybackHistory,
                        onClearRecentSearches = viewModel::clearRecentSearches,
                        onResetPrivacy = viewModel::resetPrivacySettings,
                        onOpenAppSystemSettings = onOpenAppSettings,
                        onExportBackup = viewModel::requestBackupExport,
                        onImportBackup = viewModel::requestBackupImport,
                        onOpenHelp = viewModel::openHelp,
                        onNotify = viewModel::showToast
                    )
                }
            }

            if (navState.isHelpOpen) {
                OverlayTouchBarrier {
                    HelpTutorialsScreen(
                        settings = settings,
                        spotifyStatus = spotifyStatus,
                        youtubeStatus = youtubeStatus,
                        hasAudioPermission = viewModel.hasAudioPermission(),
                        onBack = viewModel::closeHelp,
                        onSaveSpotifyClientId = { clientId ->
                            viewModel.saveEncryptedSecret(
                                com.joao.lume.data.settings.SecureTokenStore.KEY_SPOTIFY_CLIENT_ID,
                                clientId
                            )
                        },
                        onConnectSpotify = viewModel::requestSpotifyConnect,
                        onTestSpotifyLink = viewModel::openSpotifyLink,
                        onSaveTutorialVideoUrl = viewModel::saveTutorialVideoUrl,
                        onNotify = viewModel::showToast
                    )
                }
            }

            if (navState.isSpotifyPreviewOpen) {
                OverlayTouchBarrier {
                    SpotifyPreviewScreen(
                        state = spotifyPreviewState,
                        findLocalMatch = viewModel::findLocalTrackMatch,
                        onBack = viewModel::closeSpotifyPreview,
                        onRetry = viewModel::openSpotifyLink,
                        onLoadMore = viewModel::loadMoreSpotifyPreviewTracks,
                        onOpenInSpotify = viewModel::openSpotifyUrl,
                        onPlayLocalMatch = { track ->
                            playTracksWithNotificationCheck(listOf(track), 0)
                            viewModel.showToast("Tocando correspondência local: ${track.displayTitle}")
                        },
                        onOpenSpotifySetup = {
                            viewModel.closeSpotifyPreview()
                            viewModel.openHelp()
                        }
                    )
                }
            }

            if (navState.isMetadataEditorOpen && editorTracks.isNotEmpty()) {
                OverlayTouchBarrier {
                    MetadataEditorScreen(
                        tracks = editorTracks,
                        detectedFormat = viewModel.detectAudioFormat(editorTracks.first()),
                        pendingCoverPath = editorPendingCover,
                        pendingArtistImagePath = editorPendingArtistImg,
                        isSaving = isSavingMetadata,
                        onClose = viewModel::closeMetadataEditor,
                        onOpenArtworkSearch = { query, forArtist ->
                            viewModel.openArtworkSearch(query, forArtist)
                        },
                        onPickCoverFromGallery = { forArtist ->
                            viewModel.requestGalleryCoverPicker(forArtist)
                        },
                        onSave = viewModel::saveMetadataEdit,
                        onRestoreOriginal = viewModel::restoreOriginalMetadata
                    )
                }
            }

            if (navState.isArtworkSearchOpen && artworkSearchSession != null) {
                val session = artworkSearchSession!!
                OverlayTouchBarrier {
                    ArtworkSearchScreen(
                        initialQuery = session.initialQuery,
                        suggestions = session.suggestions,
                        forArtist = session.forArtist,
                        searchClient = viewModel.artworkSearchClient,
                        filePrefix = session.filePrefix,
                        onClose = viewModel::closeArtworkSearch,
                        onPickFromGallery = {
                            viewModel.requestGalleryCoverPicker(
                                forArtist = session.forArtist,
                                directApplyTracks = session.directApplyTracks
                            )
                        },
                        onArtworkConfirmed = viewModel::onArtworkSelectedFromSearch
                    )
                }
            }

            // Global toast rendered ABOVE all full-screen overlays (Settings, Editor, Now Playing, Tabs)
            val isOverlayVisible = navState.hasActiveOverlay || (navState.isNowPlayingOpen && hasMiniPlayer)
            val toastBottomPadding = if (isOverlayVisible) {
                navBarInset + 22.dp
            } else {
                navBarInset + if (hasMiniPlayer) 154.dp else 88.dp
            }
            LumeGlassToast(
                message = toastMessage,
                hazeState = if (isOverlayVisible) null else hazeState,
                accentColor = colors.accent,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 20.dp, vertical = 0.dp)
                    .padding(bottom = toastBottomPadding)
            )
        }

        selectedTrackForOptions?.let { track ->
            TrackOptionsBottomSheet(
                track = track,
                playlists = playlists,
                onDismiss = { selectedTrackForOptions = null },
                onPlayNow = { playTracksWithNotificationCheck(listOf(track), 0) },
                onPlayNext = { viewModel.playNext(track) },
                onAddToQueue = { viewModel.addToQueue(track) },
                onToggleFavorite = { viewModel.toggleFavorite(track) },
                onAddToPlaylist = { playlist -> viewModel.addTrackToPlaylist(playlist, track) },
                onCreatePlaylistWithTrack = { name -> viewModel.createPlaylist(name, track) },
                onEditMetadata = { viewModel.openMetadataEditor(listOf(track)) },
                onChangeCoverGallery = {
                    viewModel.requestGalleryCoverPicker(forArtist = false, directApplyTracks = listOf(track))
                },
                onSearchCoverGoogle = {
                    val query = "${track.displayArtist} ${track.displayAlbum}".trim()
                    viewModel.openArtworkSearch(
                        initialQuery = query,
                        forArtist = false,
                        directApplyTracks = listOf(track)
                    )
                },
                onOpenFolder = {
                    viewModel.showToast("Pasta: ${track.folderPath}")
                },
                onShareTrack = {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = track.mimeType ?: "audio/*"
                        putExtra(Intent.EXTRA_STREAM, track.contentUri)
                        putExtra(Intent.EXTRA_TEXT, "${track.displayTitle} — ${track.displayArtist}")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    runCatching { context.startActivity(Intent.createChooser(shareIntent, "Compartilhar música")) }
                },
                onOpenOrLinkYouTubeMusic = {
                    if (!track.youtubeMusicUrl.isNullOrBlank()) {
                        viewModel.openYouTubeMusicUrl(track.youtubeMusicUrl)
                    } else {
                        viewModel.openYouTubeMusicSearch("${track.displayArtist} ${track.displayTitle}")
                    }
                },
                onExcludeFromLibrary = { viewModel.hideTrackFromLibrary(track) },
                onDeleteOriginalFile = { viewModel.requestDeleteOriginalFile(track) }
            )
        }

        selectedExternalForOptions?.let { ext ->
            ExternalItemOptionsBottomSheet(
                item = ext,
                onDismiss = { selectedExternalForOptions = null },
                onOpenInService = {
                    when (ext.source) {
                        TrackSource.SPOTIFY -> viewModel.openSpotifyUrl(ext.externalUrl)
                        else -> viewModel.openYouTubeMusicUrl(ext.externalUrl)
                    }
                },
                onShareLink = {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "${ext.title} — ${ext.artist}\n${ext.externalUrl}")
                    }
                    runCatching { context.startActivity(Intent.createChooser(shareIntent, "Compartilhar link")) }
                }
            )
        }
    }
}

@Composable
private fun OverlayTouchBarrier(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        content()
    }
}
