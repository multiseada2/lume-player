package com.joao.lume.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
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
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.joao.lume.domain.model.PlaybackState
import com.joao.lume.ui.glass.liquidGlass
import com.joao.lume.ui.theme.LocalDynamicPalette
import com.joao.lume.ui.theme.LocalReducedMotion
import com.joao.lume.ui.theme.LumePalette
import dev.chrisbanes.haze.HazeState

import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.lifecycle.compose.collectAsStateWithLifecycle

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
 * Floating Liquid Glass navigation pill with animated filled/outlined icons that smoothly
 * condenses when scrolling down and expands back when scrolling up or stopped.
 * Glass is applied ONLY to this floating chrome, never to content beneath it.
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

    val pillHorizontalPadding by animateDpAsState(
        targetValue = if (isCondensed) 10.dp else 12.dp,
        animationSpec = if (reducedMotion) snap() else spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "pillPadH"
    )
    val pillVerticalPadding by animateDpAsState(
        targetValue = if (isCondensed) 6.dp else 8.dp,
        animationSpec = if (reducedMotion) snap() else spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "pillPadV"
    )

    Row(
        modifier = modifier
            .liquidGlass(
                hazeState = hazeState,
                shape = RoundedCornerShape(999.dp),
                cornerRadius = 999.dp,
                accentTint = palette.accent,
                blurRadius = 26.dp,
                scrimAlpha = 0.56f
            )
            .padding(horizontal = pillHorizontalPadding, vertical = pillVerticalPadding),
        horizontalArrangement = Arrangement.spacedBy(if (isCondensed) 4.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LumeTab.entries.forEach { tab ->
            val selected = tab == selectedTab
            val iconScale by animateFloatAsState(
                targetValue = if (selected) 1.12f else 1.0f,
                animationSpec = if (reducedMotion) snap() else spring(
                    dampingRatio = 0.56f,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "tabScale_${tab.name}"
            )
            val tint by animateColorAsState(
                targetValue = if (selected) palette.accent else LumePalette.TextSecondary,
                animationSpec = if (reducedMotion) snap() else tween(200),
                label = "tabTint_${tab.name}"
            )
            val chipBg by animateColorAsState(
                targetValue = if (selected) palette.accent.copy(alpha = 0.16f) else Color.Transparent,
                animationSpec = if (reducedMotion) snap() else tween(220),
                label = "tabBg_${tab.name}"
            )

            Row(
                modifier = Modifier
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
                    .padding(
                        horizontal = if (isCondensed) 14.dp else 14.dp,
                        vertical = if (isCondensed) 9.dp else 10.dp
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = tab.label,
                    tint = tint,
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                        }
                )
                AnimatedVisibility(
                    visible = !isCondensed && selected,
                    enter = if (reducedMotion) fadeIn(snap()) else fadeIn(tween(180)) + expandHorizontally(
                        spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
                    ),
                    exit = if (reducedMotion) fadeOut(snap()) else fadeOut(tween(140)) + shrinkHorizontally(
                        tween(180)
                    )
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Spacer(modifier = Modifier.width(7.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = tint,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * Floating Liquid Glass mini-player anchored cleanly above the navigation pill (never overlapping
 * or nesting glass-on-glass). Expands smoothly into Now Playing via shared-element artwork bounds.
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
    onSkipNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val track = playbackState.currentTrack ?: return
    val palette = LocalDynamicPalette.current
    val currentPos by positionMsFlow.collectAsStateWithLifecycle()
    val progress = if (playbackState.durationMs > 0L) {
        (currentPos.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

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
                scrimAlpha = 0.58f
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
                .padding(start = 10.dp, end = 8.dp, top = 8.dp, bottom = 7.dp),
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

            PlayPauseMorphButton(
                isPlaying = playbackState.isPlaying,
                onClick = onTogglePlayPause,
                containerColor = palette.accent,
                contentColor = palette.onAccent,
                size = 40.dp,
                iconSize = 22.dp
            )

            IconButton(
                onClick = onSkipNext,
                modifier = Modifier.size(42.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Próxima faixa",
                    tint = LumePalette.TextPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        // Hairline dynamic progress indicator along the bottom edge of the mini-player
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(2.5.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.12f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .height(2.5.dp)
                    .clip(CircleShape)
                    .background(palette.accent)
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
    }
}
