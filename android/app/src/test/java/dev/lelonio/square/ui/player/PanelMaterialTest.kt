package dev.lelonio.square.ui.player

import dev.lelonio.square.data.GlassProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelMaterialTest {
    @Test fun lightAndLegacyNeverBlur() {
        for (profile in GlassProfile.entries) {
            assertEquals(PanelMaterial.Film, PanelMaterial.resolve(profile, 30))
        }
        assertEquals(PanelMaterial.Film, PanelMaterial.resolve(GlassProfile.Performance, 36))
        assertEquals(0, PanelMaterial.Film.landscapeDp)
        assertEquals(0, PanelMaterial.Film.step(1f))
    }

    @Test fun motionIsReversibleAndBoundedEvenWithOvershoot() {
        for (material in PanelMaterial.entries) {
            val frames = (-10..130).map { material.step(it / 120f) }
            assertEquals((0..material.steps).toList(), frames.distinct())
            assertTrue(frames.zipWithNext().all { (a, b) -> a <= b })
        }
    }

    @Test fun balancedReducesRadiusAndChanges() {
        val soft = PanelMaterial.resolve(GlassProfile.Balanced, 31)
        val full = PanelMaterial.resolve(GlassProfile.Quality, 31)
        assertTrue(soft.steps < full.steps && soft.blurDp < full.blurDp)
        assertEquals(26, full.blurDp)
    }
}
