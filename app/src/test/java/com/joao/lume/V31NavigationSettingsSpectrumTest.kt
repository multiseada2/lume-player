package com.joao.lume

import com.joao.lume.data.settings.AccentPreset
import com.joao.lume.data.settings.LibraryLayout
import com.joao.lume.data.settings.LumeSettings
import com.joao.lume.data.settings.MiniPlayerStyle
import com.joao.lume.data.settings.NowPlayingStyle
import com.joao.lume.data.settings.SpectrumStyle
import com.joao.lume.data.settings.ThemeMode
import com.joao.lume.playback.AudioSpectrumEngine
import com.joao.lume.ui.LumeNavigationState
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V31NavigationSettingsSpectrumTest {

    @Test
    fun navigationBackStack_fromEveryTabIntoSettingsAndBack_preservesTabAndNeverExitsEarly() {
        for (tabIdx in 0..4) {
            var state = LumeNavigationState(selectedTabIndex = tabIdx)

            // Open Settings -> open Services category
            state = state.openSettings()
            assertTrue(state.isSettingsOpen)
            assertNull(state.activeSettingsCategoryName)

            state = state.selectSettingsCategory("SERVICES")
            assertEquals("SERVICES", state.activeSettingsCategoryName)

            // Back #1: leaves category -> returns to Settings root (consumed = true)
            val (afterBack1, consumed1) = state.handleBackPress()
            assertTrue(consumed1)
            assertTrue(afterBack1.isSettingsOpen)
            assertNull(afterBack1.activeSettingsCategoryName)
            assertEquals(tabIdx, afterBack1.selectedTabIndex)

            // Back #2: leaves Settings root -> returns to EXACT same tab (consumed = true)
            val (afterBack2, consumed2) = afterBack1.handleBackPress()
            assertTrue(consumed2)
            assertFalse(afterBack2.isSettingsOpen)
            assertEquals(tabIdx, afterBack2.selectedTabIndex)
            assertFalse(afterBack2.hasActiveOverlay)

            // Back #3: no overlay left -> lets Android handle root back (consumed = false)
            val (_, consumed3) = afterBack2.handleBackPress()
            assertFalse(consumed3)
        }
    }

    @Test
    fun navigationBackStack_strictOverlayPriorityOrder() {
        var state = LumeNavigationState(
            selectedTabIndex = 2,
            isNowPlayingOpen = true,
            isEnrichmentOpen = true,
            isSettingsOpen = true,
            activeSettingsCategoryName = "APPEARANCE",
            isMetadataEditorOpen = true,
            isArtworkSearchOpen = true
        )

        val steps = listOf(
            "artwork" to { s: LumeNavigationState -> !s.isArtworkSearchOpen && s.isMetadataEditorOpen },
            "editor" to { s: LumeNavigationState -> !s.isMetadataEditorOpen && s.activeSettingsCategoryName == "APPEARANCE" },
            "settings_cat" to { s: LumeNavigationState -> s.isSettingsOpen && s.activeSettingsCategoryName == null },
            "settings_root" to { s: LumeNavigationState -> !s.isSettingsOpen && s.isEnrichmentOpen },
            "enrichment" to { s: LumeNavigationState -> !s.isEnrichmentOpen && s.isNowPlayingOpen },
            "now_playing" to { s: LumeNavigationState -> !s.isNowPlayingOpen && !s.hasActiveOverlay }
        )

        for ((label, check) in steps) {
            val (next, consumed) = state.handleBackPress()
            assertTrue("Expected back consumed at $label", consumed)
            assertTrue("Expected invariant at $label", check(next))
            assertEquals(2, next.selectedTabIndex)
            state = next
        }
    }

    @Test
    fun lumeSettings_v2LegacyJsonLoadsWithSafeV31DefaultsAndRoundTrips() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        // Simulate legacy V2 SharedPreferences JSON without V3.1 Spectrum/haptics keys
        val legacyV2Json = """
            {
              "themeMode": "LIGHT",
              "accentPreset": "EMERALD",
              "miniPlayerStyle": "COMPACT",
              "nowPlayingStyle": "MINIMAL",
              "libraryLayout": "GRID",
              "glassOpacity": 0.65,
              "autoPlay": false
            }
        """.trimIndent()

        val migrated = json.decodeFromString<LumeSettings>(legacyV2Json)
        assertEquals(ThemeMode.LIGHT, migrated.themeMode)
        assertEquals(AccentPreset.EMERALD, migrated.accentPreset)
        assertEquals(MiniPlayerStyle.COMPACT, migrated.miniPlayerStyle)
        assertEquals(NowPlayingStyle.MINIMAL, migrated.nowPlayingStyle)
        assertEquals(LibraryLayout.GRID, migrated.libraryLayout)
        assertEquals(0.65f, migrated.glassOpacity, 0.001f)
        assertFalse(migrated.autoPlay)
        // New V3.1 defaults populated safely
        assertTrue(migrated.spectrumEnabled)
        assertEquals(SpectrumStyle.BARS, migrated.spectrumStyle)
        assertTrue(migrated.hapticsEnabled)

        // Round-trip V3.1 settings
        val customV31 = migrated.copy(
            spectrumStyle = SpectrumStyle.WAVEFORM,
            spectrumIntensity = 0.9f,
            spectrumHeightDp = 36,
            spectrumShowInSearch = true,
            hapticsEnabled = false
        )
        val decoded = json.decodeFromString<LumeSettings>(json.encodeToString(customV31))
        assertEquals(customV31, decoded)
    }

    @Test
    fun audioSpectrumEngine_normalizesFftSafelyWithoutNaNOrOverflow() {
        val silent = ByteArray(128) { 0 }
        val silentBands = AudioSpectrumEngine.computeNormalizedBands(silent, 24)
        assertEquals(24, silentBands.size)
        assertTrue(silentBands.all { it == 0f })

        val loud = ByteArray(128) { idx -> if (idx % 2 == 0) 100 else -80 }
        val loudBands = AudioSpectrumEngine.computeNormalizedBands(loud, 24)
        assertEquals(24, loudBands.size)
        assertTrue(loudBands.all { !it.isNaN() && it in 0f..1f })
        assertTrue(loudBands.any { it > 0.5f })
    }
}
