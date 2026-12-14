package com.joao.lume.benchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Generates an updated device-captured Baseline Profile for Lume Player.
 *
 * Run on a rooted/userdebug Android API 29+ device or API 33+ emulator:
 *   ./gradlew :benchmark:connectedBenchmarkAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.joao.lume.benchmark.BaselineProfileGenerator
 * Then pull the generated `baseline-prof.txt` into `app/src/main/baseline-prof.txt`.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val baselineProfileRule = BaselineProfileRule()

    @Test
    fun generateLumeBaselineProfile() {
        baselineProfileRule.collect(
            packageName = StartupBenchmark.TARGET_PACKAGE,
            includeInStartupProfile = true
        ) {
            pressHome()
            startActivityAndWait()
            device.wait(Until.hasObject(By.pkg(StartupBenchmark.TARGET_PACKAGE)), 5_000)

            val width = device.displayWidth
            val height = device.displayHeight

            // Exercise vertical scrolling
            device.swipe(width / 2, (height * 0.72f).toInt(), width / 2, (height * 0.25f).toInt(), 20)
            device.waitForIdle()

            // Exercise all main tabs via HorizontalPager
            repeat(4) {
                device.swipe((width * 0.85f).toInt(), height / 2, (width * 0.15f).toInt(), height / 2, 12)
                device.waitForIdle()
            }
            repeat(4) {
                device.swipe((width * 0.15f).toInt(), height / 2, (width * 0.85f).toInt(), height / 2, 12)
                device.waitForIdle()
            }

            // Open and close Settings
            device.findObject(By.desc("Configurações"))?.let { btn ->
                btn.click()
                device.waitForIdle()
                device.pressBack()
                device.waitForIdle()
            }
        }
    }
}
