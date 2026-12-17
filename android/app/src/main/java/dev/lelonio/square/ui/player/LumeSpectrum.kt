package dev.lelonio.square.ui.player

import android.animation.ValueAnimator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.lelonio.square.playback.LumeBands

@Composable
internal fun LumeSpectrum(playing: Boolean, ink: Color) {
    val shown by remember { derivedStateOf { PlayerMorph.progress() > .96f } }
    val enabled = shown && playing && ValueAnimator.areAnimatorsEnabled()
    if (enabled) {
        LifecycleStartEffect(Unit) {
            LumeBands.listen(true)
            onStopOrDispose { LumeBands.listen(false) }
        }
    }
    if (!enabled) {
        androidx.compose.foundation.layout.Spacer(Modifier.height(18.dp))
        return
    }
    val levels = LumeBands.levels.collectAsStateWithLifecycle()
    Canvas(Modifier.fillMaxWidth().height(18.dp)) {
        val bands = levels.value
        val step = size.width / bands.size
        val width = minOf(3.dp.toPx(), step * .55f)
        val radius = CornerRadius(width / 2)
        for (i in bands.indices) {
            val strength = bands[i]
            val height = width + strength * (size.height - width)
            drawRoundRect(ink.copy(alpha = .40f + .60f * strength),
                Offset(step * (i + .5f) - width / 2, (size.height - height) / 2),
                Size(width, height), radius)
        }
    }
}
