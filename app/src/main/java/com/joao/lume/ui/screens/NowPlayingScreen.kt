package com.joao.lume.ui.screens

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SpeakerGroup
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joao.lume.data.settings.NowPlayingStyle
import com.joao.lume.domain.model.PlaybackState
import com.joao.lume.domain.model.RepeatMode
import com.joao.lume.domain.model.Track
import com.joao.lume.ui.components.ArtworkThumbnail
import com.joao.lume.ui.components.DynamicMeshBackground
import com.joao.lume.ui.components.FavoriteBurstButton
import com.joao.lume.ui.components.InteractiveScrubberBar
import com.joao.lume.ui.components.LumeSpectrum
import com.joao.lume.ui.components.PlayPauseMorphButton
import com.joao.lume.ui.components.formatDurationMs
import com.joao.lume.ui.glass.liquidGlass
import com.joao.lume.ui.theme.LocalDynamicPalette
import com.joao.lume.ui.theme.LocalHapticsEnabled
import com.joao.lume.ui.theme.LocalLumeColors
import com.joao.lume.ui.theme.LocalLumeSettings
import com.joao.lume.ui.theme.LocalReducedMotion
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.launch

private val PlaybackSpeedSteps = listOf(0.75f, 1.0f, 1.25f, 1.5f)

/**
 * Full-screen "NOW PLAYING" experience for Lume 3.1:
 * - Implements ALL 3 user-selectable [NowPlayingStyle] layouts: IMMERSIVE, MINIMAL, CLASSIC
 * - Integrates global configurable [LumeSpectrum]
 * - Sleep Timer quick control using [settings.defaultSleepTimerMinutes]
 * - Shows verified file format badge ONLY when actual file extension/MIME is known (never fakes HI-RES)
 * - Uses [LocalLumeColors] (works seamlessly in AMOLED Dark and Warm-Paper Light themes)
 */
@Composable
fun NowPlayingScreen(
    playbackState: PlaybackState,
    positionMsFlow: kotlinx.coroutines.flow.StateFlow<Long>,
    sleepTimerRemainingMs: Long?,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onDismiss: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onSetPlaybackSpeed: (Float) -> Unit,
    onToggleSleepTimer: () -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onSkipToQueueIndex: (Int) -> Unit,
    onTrackOptions: (Track) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val track = playbackState.currentTrack
    if (track == null) {
        onDismiss()
        return
    }

    val palette = LocalDynamicPalette.current
    val colors = LocalLumeColors.current
    val settings = LocalLumeSettings.current
    val reducedMotion = LocalReducedMotion.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val nowPlayingHazeState = rememberHazeState()
    val npStyle = settings.nowPlayingStyle

    var showQueueSheet by remember { mutableStateOf(false) }
    val dragOffsetY = remember { Animatable(0f) }

    val coverScale by animateFloatAsState(
        targetValue = if (playbackState.isPlaying || npStyle == NowPlayingStyle.MINIMAL) 1f else 0.94f,
        animationSpec = if (reducedMotion) snap() else spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "coverAliveScale"
    )

    // Verified format badge ONLY from real file extension or MIME (never invents HI-RES)
    val verifiedFormatBadge = remember(track.mimeType, track.filePath) {
        val ext = track.filePath?.substringAfterLast('.', "")?.uppercase().orEmpty()
        when {
            ext == "FLAC" || track.mimeType?.contains("flac", ignoreCase = true) == true -> "FLAC"
            ext == "WAV" -> "WAV"
            ext == "MP3" || track.mimeType?.contains("mpeg", ignoreCase = true) == true -> "MP3"
            ext == "M4A" || ext == "AAC" -> "AAC"
            ext == "OGG" || ext == "OPUS" -> "OGG"
            else -> null
        }
    }

    fun performTickHaptic() {
        if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .graphicsLayer {
                translationY = dragOffsetY.value.coerceAtLeast(0f)
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onVerticalDrag = { _, dragAmount ->
                        val next = (dragOffsetY.value + dragAmount).coerceAtLeast(0f)
                        scope.launch { dragOffsetY.snapTo(next) }
                    },
                    onDragEnd = {
                        if (dragOffsetY.value > 220f) {
                            onDismiss()
                        } else {
                            scope.launch {
                                dragOffsetY.animateTo(
                                    0f,
                                    spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium)
                                )
                            }
                        }
                    },
                    onDragCancel = {
                        scope.launch { dragOffsetY.animateTo(0f) }
                    }
                )
            }
    ) {
        // Background reacts directly to NowPlayingStyle + ThemeMode
        if (npStyle == NowPlayingStyle.IMMERSIVE && colors.isDark) {
            DynamicMeshBackground(
                palette = palette,
                isPlaying = playbackState.isPlaying,
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(state = nowPlayingHazeState)
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.background)
                    .hazeSource(state = nowPlayingHazeState)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar: dismiss, context header, track options
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Minimizar player",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "NOW PLAYING",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.6.sp,
                        color = colors.textSecondary
                    )
                    Text(
                        text = "Lume Player",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(onClick = { onTrackOptions(track) }, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = "Opções da faixa",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.weight(0.5f))

            // Cover art adapted by NowPlayingStyle
            val coverFraction = when (npStyle) {
                NowPlayingStyle.IMMERSIVE -> 0.86f
                NowPlayingStyle.MINIMAL -> 0.78f
                NowPlayingStyle.CLASSIC -> 0.80f
            }
            val coverCorner = when (npStyle) {
                NowPlayingStyle.IMMERSIVE -> 24.dp
                NowPlayingStyle.MINIMAL -> 16.dp
                NowPlayingStyle.CLASSIC -> 20.dp
            }

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                if (npStyle == NowPlayingStyle.IMMERSIVE) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.95f)
                            .aspectRatio(1f)
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        colors.accent.copy(alpha = if (colors.isDark) 0.24f else 0.14f),
                                        palette.ambientPrimary.copy(alpha = if (colors.isDark) 0.12f else 0.05f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                }

                with(sharedTransitionScope) {
                    ArtworkThumbnail(
                        model = track.effectiveArtworkModel,
                        contentDescription = "Capa de ${track.displayTitle}",
                        shape = RoundedCornerShape(coverCorner),
                        iconSize = 68.dp,
                        decodeSizePx = 768,
                        modifier = Modifier
                            .fillMaxWidth(coverFraction)
                            .aspectRatio(1f)
                            .graphicsLayer {
                                scaleX = coverScale
                                scaleY = coverScale
                            }
                            .then(
                                if (npStyle != NowPlayingStyle.MINIMAL) {
                                    Modifier.shadow(
                                        elevation = 22.dp,
                                        shape = RoundedCornerShape(coverCorner),
                                        ambientColor = colors.accent.copy(alpha = 0.35f),
                                        spotColor = Color.Black
                                    )
                                } else {
                                    Modifier.border(1.dp, colors.divider, RoundedCornerShape(coverCorner))
                                }
                            )
                            .sharedElement(
                                sharedContentState = rememberSharedContentState(key = "artwork_${track.id}"),
                                animatedVisibilityScope = animatedVisibilityScope
                            )
                    )
                }
            }

            Spacer(modifier = Modifier.weight(0.55f))

            // Track title, artist • album, verified format badge & favorite button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.displayTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${track.displayArtist} • ${track.displayAlbum}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (verifiedFormatBadge != null) {
                            Text(
                                text = verifiedFormatBadge,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.6.sp,
                                color = colors.accent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(colors.accent.copy(alpha = 0.14f))
                                    .border(1.dp, colors.accent.copy(alpha = 0.32f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                FavoriteBurstButton(
                    isFavorite = track.isFavorite,
                    onToggle = { onToggleFavorite(track) },
                    accentColor = colors.accent,
                    inactiveColor = colors.textSecondary
                )
            }

            // Global configurable Spectrum inside Now Playing
            if (settings.isSpectrumActive && settings.spectrumShowInNowPlaying) {
                Spacer(modifier = Modifier.height(10.dp))
                LumeSpectrum(
                    isPlaying = playbackState.isPlaying,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Scrubber (isolated 250ms recomposition scope)
            LiveNowPlayingScrubber(
                positionMsFlow = positionMsFlow,
                durationMs = playbackState.durationMs,
                accentColor = colors.accent,
                onSeek = onSeek
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Transport controls adapted by NowPlayingStyle
            val transportModifier = when (npStyle) {
                NowPlayingStyle.IMMERSIVE -> Modifier
                    .fillMaxWidth()
                    .liquidGlass(
                        hazeState = nowPlayingHazeState,
                        shape = RoundedCornerShape(999.dp),
                        cornerRadius = 999.dp,
                        accentTint = colors.accent,
                        blurRadius = 24.dp,
                        scrimAlpha = 0.56f
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                NowPlayingStyle.CLASSIC -> Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(colors.surface)
                    .border(1.dp, colors.divider, RoundedCornerShape(22.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                NowPlayingStyle.MINIMAL -> Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp)
            }

            Row(
                modifier = transportModifier,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = { performTickHaptic(); onToggleShuffle() },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = "Embaralhar",
                        tint = if (playbackState.shuffleEnabled) colors.accent else colors.textSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }

                IconButton(
                    onClick = { performTickHaptic(); onSkipPrevious() },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Faixa anterior",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(32.dp)
                    )
                }

                Box(
                    modifier = Modifier.then(
                        if (npStyle == NowPlayingStyle.IMMERSIVE) {
                            Modifier.shadow(
                                elevation = 16.dp,
                                shape = CircleShape,
                                ambientColor = colors.accent,
                                spotColor = colors.accent
                            )
                        } else {
                            Modifier
                        }
                    )
                ) {
                    PlayPauseMorphButton(
                        isPlaying = playbackState.isPlaying,
                        onClick = onTogglePlayPause,
                        containerColor = colors.accent,
                        contentColor = colors.onAccent,
                        size = 64.dp,
                        iconSize = 32.dp
                    )
                }

                IconButton(
                    onClick = { performTickHaptic(); onSkipNext() },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Próxima faixa",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(32.dp)
                    )
                }

                IconButton(
                    onClick = { performTickHaptic(); onCycleRepeat() },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (playbackState.repeatMode == RepeatMode.ONE) {
                            Icons.Rounded.RepeatOne
                        } else {
                            Icons.Rounded.Repeat
                        },
                        contentDescription = "Repetir",
                        tint = if (playbackState.repeatMode != RepeatMode.OFF) colors.accent else colors.textSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Bottom utility row: Engine status + Sleep Timer + Speed + Queue
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SpeakerGroup,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Local • Media3",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Quick Sleep Timer button (wired to settings.defaultSleepTimerMinutes)
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (sleepTimerRemainingMs != null) colors.accent.copy(alpha = 0.16f) else colors.surface)
                            .border(1.dp, if (sleepTimerRemainingMs != null) colors.accent.copy(alpha = 0.4f) else colors.divider, RoundedCornerShape(999.dp))
                            .clickable {
                                performTickHaptic()
                                onToggleSleepTimer()
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bedtime,
                            contentDescription = "Temporizador de desligamento",
                            tint = if (sleepTimerRemainingMs != null) colors.accent else colors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        if (sleepTimerRemainingMs != null) {
                            Text(
                                text = formatDurationMs(sleepTimerRemainingMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.accent
                            )
                        }
                    }

                    val speedLabel = if (playbackState.playbackSpeed == 1.0f) "1x" else "${playbackState.playbackSpeed}x"
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(colors.surface)
                            .border(1.dp, colors.divider, RoundedCornerShape(999.dp))
                            .clickable {
                                performTickHaptic()
                                val idx = PlaybackSpeedSteps.indexOfFirst { it == playbackState.playbackSpeed }
                                val next = PlaybackSpeedSteps[(idx + 1) % PlaybackSpeedSteps.size]
                                onSetPlaybackSpeed(next)
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = "Velocidade",
                            tint = if (playbackState.playbackSpeed != 1.0f) colors.accent else colors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = speedLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textPrimary
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(colors.surface)
                            .border(1.dp, colors.divider, RoundedCornerShape(999.dp))
                            .clickable {
                                performTickHaptic()
                                showQueueSheet = true
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = "Abrir fila",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            text = "Fila (${playbackState.queue.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textPrimary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }

    if (showQueueSheet) {
        EditableQueueSheet(
            playbackState = playbackState,
            onDismiss = { showQueueSheet = false },
            onSelectIndex = { idx -> onSkipToQueueIndex(idx) },
            onRemoveIndex = onRemoveFromQueue,
            onMoveItem = onMoveQueueItem
        )
    }
}

@Composable
private fun EditableQueueSheet(
    playbackState: PlaybackState,
    onDismiss: () -> Unit,
    onSelectIndex: (Int) -> Unit,
    onRemoveIndex: (Int) -> Unit,
    onMoveItem: (Int, Int) -> Unit
) {
    val colors = LocalLumeColors.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val haptics = LocalHapticFeedback.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        contentColor = colors.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            Text(
                text = "Fila de reprodução",
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
            Text(
                text = "Deslize para a esquerda para remover ou use as setas para reordenar.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                itemsIndexed(
                    items = playbackState.queue,
                    key = { index, item -> "q_${index}_${item.id}" },
                    contentType = { _, _ -> "queue_row" }
                ) { index, item ->
                    val isCurrent = index == playbackState.currentIndex
                    val dismissState = rememberSwipeToDismissBoxState(
                        confirmValueChange = { value ->
                            if (value == SwipeToDismissBoxValue.EndToStart && playbackState.queue.size > 1) {
                                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onRemoveIndex(index)
                                true
                            } else {
                                false
                            }
                        }
                    )

                    SwipeToDismissBox(
                        state = dismissState,
                        enableDismissFromStartToEnd = false,
                        enableDismissFromEndToStart = playbackState.queue.size > 1,
                        backgroundContent = {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(colors.error.copy(alpha = 0.20f))
                                    .padding(horizontal = 24.dp),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Remover da fila",
                                    tint = colors.error
                                )
                            }
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.surface)
                                .clickable { onSelectIndex(index) }
                                .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ArtworkThumbnail(
                                model = item.effectiveArtworkModel,
                                contentDescription = null,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.displayTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isCurrent) colors.accent else colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = item.displayArtist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (index > 0) {
                                        if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onMoveItem(index, index - 1)
                                    }
                                },
                                enabled = index > 0,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowUp,
                                    contentDescription = "Subir na fila",
                                    tint = if (index > 0) colors.textSecondary else colors.textMuted.copy(alpha = 0.35f)
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (index < playbackState.queue.lastIndex) {
                                        if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onMoveItem(index, index + 1)
                                    }
                                },
                                enabled = index < playbackState.queue.lastIndex,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Descer na fila",
                                    tint = if (index < playbackState.queue.lastIndex) colors.textSecondary else colors.textMuted.copy(alpha = 0.35f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveNowPlayingScrubber(
    positionMsFlow: kotlinx.coroutines.flow.StateFlow<Long>,
    durationMs: Long,
    accentColor: Color,
    onSeek: (Long) -> Unit
) {
    val positionMs by positionMsFlow.collectAsStateWithLifecycle()
    InteractiveScrubberBar(
        positionMs = positionMs,
        durationMs = durationMs,
        accentColor = accentColor,
        onSeek = onSeek
    )
}
