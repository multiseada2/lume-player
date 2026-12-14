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
import androidx.compose.foundation.border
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
import com.joao.lume.data.settings.MiniPlayerStyle
import com.joao.lume.domain.model.PlaybackState
import com.joao.lume.ui.glass.liquidGlass
import com.joao.lume.ui.theme.LocalHapticsEnabled
import com.joao.lume.ui.theme.LocalLumeColors
import com.joao.lume.ui.theme.LocalLumeSettings
import com.joao.lume.ui.theme.LocalReducedMotion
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
 * Floating Liquid Glass navigation pill with 5 consistent icon+label tabs.
 * Reacts live to ThemeMode (Dark AMOLED / Warm-Paper Light), AccentPreset, GlassOpacity, and Haptics.
 */
@Composable
fun LumeFloatingTabBar(
    selectedTab: LumeTab,
    isCondensed: Boolean,
    hazeState: HazeState,
    onTabSelected: (LumeTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalLumeColors.current
    val reducedMotion = LocalReducedMotion.current
    val hapticsEnabled = LocalHapticsEnabled.current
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
                accentTint = colors.accent,
                blurRadius = 24.dp,
                scrimAlpha = 0.64f
            )
            .padding(horizontal = 8.dp, vertical = pillVerticalPadding),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        LumeTab.entries.forEach { tab ->
            val selected = tab == selectedTab
            val iconScale by animateFloatAsState(
                targetValue = if (selected) 1.07f else 1.0f,
                animationSpec = if (reducedMotion) snap() else spring(
                    dampingRatio = 0.62f,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "tabScale_${tab.name}"
            )
            val tint by animateColorAsState(
                targetValue = if (selected) colors.accent else colors.textSecondary,
                animationSpec = if (reducedMotion) snap() else tween(180),
                label = "tabTint_${tab.name}"
            )
            val chipBg by animateColorAsState(
                targetValue = if (selected) colors.accent.copy(alpha = 0.14f) else Color.Transparent,
                animationSpec = if (reducedMotion) snap() else tween(180),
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
                            if (!selected && hapticsEnabled) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onTabSelected(tab)
                        }
                    )
                    .padding(vertical = if (isCondensed) 7.dp else 8.dp, horizontal = 2.dp),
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
 * Floating/Docked mini-player implementing ALL 3 user-selectable [MiniPlayerStyle] modes
 * (FLOATING_GLASS, COMPACT, DOCKED_BAR) with live GlassOpacity & ThemeMode reactivity.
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
    val colors = LocalLumeColors.current
    val settings = LocalLumeSettings.current
    val style = settings.miniPlayerStyle

    val cornerRadius = when (style) {
        MiniPlayerStyle.FLOATING_GLASS -> 22.dp
        MiniPlayerStyle.COMPACT -> 18.dp
        MiniPlayerStyle.DOCKED_BAR -> 12.dp
    }
    val shape = RoundedCornerShape(cornerRadius)
    val artSize = when (style) {
        MiniPlayerStyle.FLOATING_GLASS -> 46.dp
        MiniPlayerStyle.COMPACT -> 38.dp
        MiniPlayerStyle.DOCKED_BAR -> 42.dp
    }

    val containerModifier = when (style) {
        MiniPlayerStyle.DOCKED_BAR -> modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.divider, shape)
        else -> modifier
            .fillMaxWidth()
            .liquidGlass(
                hazeState = hazeState,
                shape = shape,
                cornerRadius = cornerRadius,
                accentTint = colors.accent,
                blurRadius = if (style == MiniPlayerStyle.COMPACT) 18.dp else 24.dp,
                scrimAlpha = 0.64f
            )
    }

    Column(
        modifier = containerModifier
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
                .padding(
                    start = if (style == MiniPlayerStyle.COMPACT) 8.dp else 10.dp,
                    end = 6.dp,
                    top = if (style == MiniPlayerStyle.COMPACT) 6.dp else 8.dp,
                    bottom = if (style == MiniPlayerStyle.COMPACT) 5.dp else 7.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            with(sharedTransitionScope) {
                ArtworkThumbnail(
                    model = track.effectiveArtworkModel,
                    contentDescription = "Capa de ${track.displayTitle}",
                    shape = RoundedCornerShape(if (style == MiniPlayerStyle.COMPACT) 10.dp else 13.dp),
                    iconSize = 18.dp,
                    modifier = Modifier
                        .size(artSize)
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
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.displayArtist,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (style != MiniPlayerStyle.COMPACT) {
                IconButton(
                    onClick = onSkipPrevious,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Faixa anterior",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            PlayPauseMorphButton(
                isPlaying = playbackState.isPlaying,
                onClick = onTogglePlayPause,
                containerColor = colors.accent,
                contentColor = colors.onAccent,
                size = if (style == MiniPlayerStyle.COMPACT) 36.dp else 40.dp,
                iconSize = if (style == MiniPlayerStyle.COMPACT) 19.dp else 21.dp
            )

            IconButton(
                onClick = onSkipNext,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Próxima faixa",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        MiniPlayerProgressBar(
            positionMsFlow = positionMsFlow,
            durationMs = playbackState.durationMs,
            accentColor = colors.accent,
            trackColor = colors.divider,
            horizontalPadding = if (style == MiniPlayerStyle.DOCKED_BAR) 0.dp else 14.dp
        )
        if (style != MiniPlayerStyle.DOCKED_BAR) {
            Spacer(modifier = Modifier.height(5.dp))
        }
    }
}

@Composable
private fun MiniPlayerProgressBar(
    positionMsFlow: kotlinx.coroutines.flow.StateFlow<Long>,
    durationMs: Long,
    accentColor: Color,
    trackColor: Color,
    horizontalPadding: androidx.compose.ui.unit.Dp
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
            .padding(horizontal = horizontalPadding)
            .height(2.5.dp)
            .clip(CircleShape)
            .background(trackColor.copy(alpha = 0.55f))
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
