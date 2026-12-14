package com.joao.lume.benchmark

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Measures real-device FrameTimingMetric (P50 / P90 / P95 / P99 & frameOverrunMs) across
 * Lume's main interactive journeys: tab switching, library scroll, and settings navigation.
 */
@RunWith(AndroidJUnit4::class)
class ScrollAndNavigationBenchmark {

    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    @Test
    fun tabSwitchingAndScrollFrameTiming() {
        benchmarkRule.measureRepeated(
            packageName = StartupBenchmark.TARGET_PACKAGE,
            metrics = listOf(FrameTimingMetric()),
            compilationMode = CompilationMode.Partial(BaselineProfileMode.Require),
            iterations = 5,
            startupMode = StartupMode.WARM,
            setupBlock = {
                pressHome()
                startActivityAndWait()
                device.wait(Until.hasObject(By.pkg(StartupBenchmark.TARGET_PACKAGE)), 5_000)
            }
        ) {
            val width = device.displayWidth
            val height = device.displayHeight

            // Scroll vertical list
            device.swipe(width / 2, (height * 0.72f).toInt(), width / 2, (height * 0.28f).toInt(), 18)
            device.waitForIdle()
            device.swipe(width / 2, (height * 0.30f).toInt(), width / 2, (height * 0.72f).toInt(), 18)
            device.waitForIdle()

            // HorizontalPager tab swipes (Início -> Biblioteca -> Spotify -> YouTube Music -> voltar)
            repeat(3) {
                device.swipe((width * 0.85f).toInt(), height / 2, (width * 0.15f).toInt(), height / 2, 12)
                device.waitForIdle()
            }
            repeat(3) {
                device.swipe((width * 0.15f).toInt(), height / 2, (width * 0.85f).toInt(), height / 2, 12)
                device.waitForIdle()
            }

            // Tap Settings if visible
            device.findObject(By.desc("Configurações"))?.let { btn ->
                btn.click()
                device.waitForIdle()
                device.pressBack()
                device.waitForIdle()
            }
        }
    }
}
