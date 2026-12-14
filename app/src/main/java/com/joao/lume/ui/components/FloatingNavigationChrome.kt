package com.joao.lume.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joao.lume.domain.model.PlaybackState
import com.joao.lume.ui.glass.liquidGlass
import com.joao.lume.ui.theme.LocalDynamicPalette
import com.joao.lume.ui.theme.LocalReducedMotion
import com.joao.lume.ui.theme.LumePalette
import dev.chrisbanes.haze.HazeState

enum class LumeTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("Início", Icons.Rounded.Home, Icons.Outlined.Home),
    LIBRARY("Biblioteca", Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic),
    SPOTIFY("Spotify", Icons.Rounded.Radio, Icons.Outlined.Radio),
    YOUTUBE_MUSIC("YT Music", Icons.Rounded.PlayCircle, Icons.Outlined.PlayCircle),
    SEARCH("Busca", Icons.Rounded.Search, Icons.Outlined.Search)
}

/**
 * Floating Liquid Glass navigation pill with 5 icon+label tabs matching Lume 3.0 design.md.
 * Active tab glows in soft amber; condenses smoothly while scrolling down.
 */
@Composable
fun LumeFloatingTabBar(
    selectedTab: LumeTab,
    isCondensed: Boolean,
    hazeState: HazeState,
    onTabSelected: (LumeTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalDynamicPalette.current
    val reducedMotion = LocalReducedMotion.current
    val haptics = LocalHapticFeedback.current

    val pillVerticalPadding by animateDpAsState(
        targetValue = if (isCondensed) 5.dp else 7.dp,
        animationSpec = if (reducedMotion) snap() else spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "pillPadV"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlass(
                hazeState = hazeState,
                shape = RoundedCornerShape(999.dp),
                cornerRadius = 999.dp,
                accentTint = palette.accent,
                blurRadius = 26.dp,
                scrimAlpha = 0.64f
            )
            .padding(horizontal = 8.dp, vertical = pillVerticalPadding),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        LumeTab.entries.forEach { tab ->
            val selected = tab == selectedTab
            val iconScale by animateFloatAsState(
                targetValue = if (selected) 1.08f else 1.0f,
                animationSpec = if (reducedMotion) snap() else spring(
                    dampingRatio = 0.62f,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "tabScale_${tab.name}"
            )
            val tint by animateColorAsState(
                targetValue = if (selected) palette.accent else LumePalette.TextSecondary,
                animationSpec = if (reducedMotion) snap() else tween(180),
                label = "tabTint_${tab.name}"
            )
            val chipBg by animateColorAsState(
                targetValue = if (selected) palette.accent.copy(alpha = 0.14f) else Color.Transparent,
                animationSpec = if (reducedMotion) snap() else tween(200),
                label = "tabBg_${tab.name}"
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(999.dp))
                    .background(chipBg)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClickLabel = tab.label,
                        onClick = {
                            if (!selected) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onTabSelected(tab)
                        }
                    )
                    .padding(vertical = if (isCondensed) 6.dp else 7.dp, horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = tab.label,
                    tint = tint,
                    modifier = Modifier
                        .size(21.dp)
                        .graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                        }
                )
                if (!isCondensed) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = tab.label,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = tint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Floating Liquid Glass mini-player with prev | play/pause | next controls and thin amber progress bar.
 */
@Composable
fun LumeMiniPlayer(
    playbackState: PlaybackState,
    positionMsFlow: kotlinx.coroutines.flow.StateFlow<Long>,
    hazeState: HazeState,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipPrevious: () -> Unit = {},
    onSkipNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val track = playbackState.currentTrack ?: return
    val palette = LocalDynamicPalette.current
    val shape = RoundedCornerShape(22.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlass(
                hazeState = hazeState,
                shape = shape,
                cornerRadius = 22.dp,
                accentTint = palette.accent,
                blurRadius = 24.dp,
                scrimAlpha = 0.64f
            )
            .pointerInput(Unit) {
                var accumulatedY = 0f
                detectVerticalDragGestures(
                    onDragStart = { accumulatedY = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        accumulatedY += dragAmount
                        if (accumulatedY < -44f) {
                            accumulatedY = 0f
                            onExpand()
                        }
                    }
                )
            }
            .clickable(onClickLabel = "Abrir tocando agora", onClick = onExpand)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            with(sharedTransitionScope) {
                ArtworkThumbnail(
                    model = track.effectiveArtworkModel,
                    contentDescription = "Capa de ${track.displayTitle}",
                    shape = RoundedCornerShape(13.dp),
                    iconSize = 20.dp,
                    modifier = Modifier
                        .size(46.dp)
                        .sharedElement(
                            sharedContentState = rememberSharedContentState(key = "artwork_${track.id}"),
                            animatedVisibilityScope = animatedVisibilityScope
                        )
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.displayTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = LumePalette.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.displayArtist,
                    style = MaterialTheme.typography.bodySmall,
                    color = LumePalette.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onSkipPrevious,
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = "Faixa anterior",
                    tint = LumePalette.TextPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }

            PlayPauseMorphButton(
                isPlaying = playbackState.isPlaying,
                onClick = onTogglePlayPause,
                containerColor = palette.accent,
                contentColor = palette.onAccent,
                size = 38.dp,
                iconSize = 21.dp
            )

            IconButton(
                onClick = onSkipNext,
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Próxima faixa",
                    tint = LumePalette.TextPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Isolated progress bar scope so 250ms ticker never recomposes the whole mini-player
        MiniPlayerProgressBar(
            positionMsFlow = positionMsFlow,
            durationMs = playbackState.durationMs,
            accentColor = palette.accent
        )
        Spacer(modifier = Modifier.height(5.dp))
    }
}

@Composable
private fun MiniPlayerProgressBar(
    positionMsFlow: kotlinx.coroutines.flow.StateFlow<Long>,
    durationMs: Long,
    accentColor: Color
) {
    val currentPos by positionMsFlow.collectAsStateWithLifecycle()
    val progress = if (durationMs > 0L) {
        (currentPos.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .height(2.5.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.12f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress)
                .height(2.5.dp)
                .clip(CircleShape)
                .background(accentColor)
        )
    }
}
