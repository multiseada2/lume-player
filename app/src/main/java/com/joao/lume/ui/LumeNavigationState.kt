package com.joao.lume.ui

/**
 * Pure-JVM deterministic navigation & overlay back-stack reducer for Lume 3.1.
 *
 * Ensures:
 * - Overlays (ArtworkSearch -> MetadataEditor -> SettingsCategory -> SettingsRoot -> Enrichment -> NowPlaying)
 *   always pop ONE level at a time on Back press.
 * - Closing Settings or any overlay NEVER resets [selectedTabIndex] and NEVER closes the Activity.
 * - Both visual back arrow and Android system gesture/button back execute the exact same transition.
 */
data class LumeNavigationState(
    val selectedTabIndex: Int = 0,
    val isNowPlayingOpen: Boolean = false,
    val isSettingsOpen: Boolean = false,
    val activeSettingsCategoryName: String? = null,
    val isEnrichmentOpen: Boolean = false,
    val isMetadataEditorOpen: Boolean = false,
    val isArtworkSearchOpen: Boolean = false,
    val isSpotifyPreviewOpen: Boolean = false,
    val isHelpOpen: Boolean = false
) {
    val hasActiveOverlay: Boolean
        get() = isArtworkSearchOpen ||
            isMetadataEditorOpen ||
            isSpotifyPreviewOpen ||
            isHelpOpen ||
            isSettingsOpen ||
            isEnrichmentOpen ||
            isNowPlayingOpen

    fun selectTab(index: Int, tabCount: Int): LumeNavigationState {
        return copy(selectedTabIndex = index.coerceIn(0, (tabCount - 1).coerceAtLeast(0)))
    }

    fun openSettings(categoryName: String? = null): LumeNavigationState {
        return copy(
            isSettingsOpen = true,
            activeSettingsCategoryName = categoryName
        )
    }

    fun selectSettingsCategory(categoryName: String?): LumeNavigationState {
        return copy(activeSettingsCategoryName = categoryName)
    }

    fun closeSettingsCompletely(): LumeNavigationState {
        return copy(
            isSettingsOpen = false,
            activeSettingsCategoryName = null
        )
    }

    /**
     * Handles a single back action following strict overlay Z-order priority.
     * @return Pair(newState, consumed). If `consumed == false`, no overlay was open
     *         and Android should handle normal root-level back navigation.
     */
    fun handleBackPress(): Pair<LumeNavigationState, Boolean> {
        return when {
            isArtworkSearchOpen -> copy(isArtworkSearchOpen = false) to true
            isMetadataEditorOpen -> copy(isMetadataEditorOpen = false) to true
            isSpotifyPreviewOpen -> copy(isSpotifyPreviewOpen = false) to true
            isHelpOpen -> copy(isHelpOpen = false) to true
            isSettingsOpen && activeSettingsCategoryName != null ->
                copy(activeSettingsCategoryName = null) to true
            isSettingsOpen -> copy(isSettingsOpen = false, activeSettingsCategoryName = null) to true
            isEnrichmentOpen -> copy(isEnrichmentOpen = false) to true
            isNowPlayingOpen -> copy(isNowPlayingOpen = false) to true
            else -> this to false
        }
    }
}
