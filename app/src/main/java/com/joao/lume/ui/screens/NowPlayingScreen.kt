package com.joao.lume.ui.screens

import androidx.activity.compose.BackHandler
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
import com.joao.lume.domain.model.PlaybackState
import com.joao.lume.domain.model.RepeatMode
import com.joao.lume.domain.model.Track
import com.joao.lume.ui.components.ArtworkThumbnail
import com.joao.lume.ui.components.DynamicMeshBackground
import com.joao.lume.ui.components.FavoriteBurstButton
import com.joao.lume.ui.components.InteractiveScrubberBar
import com.joao.lume.ui.components.PlayPauseMorphButton
import com.joao.lume.ui.glass.liquidGlass
import com.joao.lume.ui.theme.LocalDynamicPalette
import com.joao.lume.ui.theme.LocalReducedMotion
import com.joao.lume.ui.theme.LumePalette
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.launch

private val PlaybackSpeedSteps = listOf(0.75f, 1.0f, 1.25f, 1.5f)

/**
 * Full-screen "NOW PLAYING" experience for Lume 3.0:
 * - Subtle amber radial halo behind large rounded album artwork
 * - Top bar with chevron-down, "NOW PLAYING / Lume Player", track options & queue trigger
 * - Bold track title, "Artist • Album" + audio quality badge, amber favorite burst button
 * - Thick amber scrubber with isolated 250ms recomposition scope
 * - Liquid Glass floating transport pill with glowing amber Play/Pause
 * - Honest bottom row showing real local Media3 engine, playback speed, and editable queue
 */
@Composable
fun NowPlayingScreen(
    playbackState: PlaybackState,
    positionMsFlow: kotlinx.coroutines.flow.StateFlow<Long>,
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
    val reducedMotion = LocalReducedMotion.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val nowPlayingHazeState = rememberHazeState()

    var showQueueSheet by remember { mutableStateOf(false) }
    val dragOffsetY = remember { Animatable(0f) }

    BackHandler(onBack = onDismiss)

    val coverScale by animateFloatAsState(
        targetValue = if (playbackState.isPlaying) 1f else 0.94f,
        animationSpec = if (reducedMotion) snap() else spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "coverAliveScale"
    )

    val formatBadge = remember(track.mimeType, track.filePath) {
        val ext = track.filePath?.substringAfterLast('.', "")?.uppercase().orEmpty()
        when {
            ext == "FLAC" || track.mimeType?.contains("flac", ignoreCase = true) == true -> "FLAC"
            ext == "WAV" -> "WAV"
            ext == "MP3" -> "MP3"
            ext == "M4A" || ext == "AAC" -> "AAC"
            ext == "OGG" || ext == "OPUS" -> "OGG"
            else -> "HQ"
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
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
        DynamicMeshBackground(
            palette = palette,
            isPlaying = playbackState.isPlaying,
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = nowPlayingHazeState)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar: chevron-down, "NOW PLAYING / Lume Player", more options & queue
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Minimizar player",
                        tint = LumePalette.TextPrimary,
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
                        color = LumePalette.TextSecondary
                    )
                    Text(
                        text = "Lume Player",
                        style = MaterialTheme.typography.labelMedium,
                        color = LumePalette.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(onClick = { onTrackOptions(track) }) {
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = "Opções da faixa",
                        tint = LumePalette.TextPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.weight(0.55f))

            // Hero Album Artwork with soft amber radial halo behind it
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.96f)
                        .aspectRatio(1f)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    palette.accent.copy(alpha = 0.28f),
                                    palette.ambientPrimary.copy(alpha = 0.14f),
                                    Color.Transparent
                                )
                            )
                        )
                )

                with(sharedTransitionScope) {
                    ArtworkThumbnail(
                        model = track.effectiveArtworkModel,
                        contentDescription = "Capa de ${track.displayTitle}",
                        shape = RoundedCornerShape(26.dp),
                        iconSize = 72.dp,
                        modifier = Modifier
                            .fillMaxWidth(0.86f)
                            .aspectRatio(1f)
                            .graphicsLayer {
                                scaleX = coverScale
                                scaleY = coverScale
                            }
                            .shadow(
                                elevation = 26.dp,
                                shape = RoundedCornerShape(26.dp),
                                ambientColor = palette.accent.copy(alpha = 0.45f),
                                spotColor = Color.Black
                            )
                            .sharedElement(
                                sharedContentState = rememberSharedContentState(key = "artwork_${track.id}"),
                                animatedVisibilityScope = animatedVisibilityScope
                            )
                    )
                }
            }

            Spacer(modifier = Modifier.weight(0.65f))

            // Track title, "Artist • Album" + format badge, and amber favorite heart
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.displayTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = LumePalette.TextPrimary,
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
                            color = LumePalette.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Text(
                            text = formatBadge,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.6.sp,
                            color = palette.accent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(palette.accent.copy(alpha = 0.14f))
                                .border(1.dp, palette.accent.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                FavoriteBurstButton(
                    isFavorite = track.isFavorite,
                    onToggle = { onToggleFavorite(track) },
                    accentColor = palette.accent
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Interactive amber scrubber (isolated 250ms recomposition scope)
            LiveNowPlayingScrubber(
                positionMsFlow = positionMsFlow,
                durationMs = playbackState.durationMs,
                accentColor = palette.accent,
                onSeek = onSeek
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Floating Liquid Glass Transport Control Pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(
                        hazeState = nowPlayingHazeState,
                        shape = RoundedCornerShape(999.dp),
                        cornerRadius = 999.dp,
                        accentTint = palette.accent,
                        blurRadius = 26.dp,
                        scrimAlpha = 0.52f
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleShuffle()
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = "Embaralhar",
                        tint = if (playbackState.shuffleEnabled) palette.accent else LumePalette.TextSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }

                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSkipPrevious()
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Faixa anterior",
                        tint = LumePalette.TextPrimary,
                        modifier = Modifier.size(32.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .shadow(
                            elevation = 18.dp,
                            shape = CircleShape,
                            ambientColor = palette.accent,
                            spotColor = palette.accent
                        )
                ) {
                    PlayPauseMorphButton(
                        isPlaying = playbackState.isPlaying,
                        onClick = onTogglePlayPause,
                        containerColor = palette.accent,
                        contentColor = palette.onAccent,
                        size = 66.dp,
                        iconSize = 34.dp
                    )
                }

                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSkipNext()
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Próxima faixa",
                        tint = LumePalette.TextPrimary,
                        modifier = Modifier.size(32.dp)
                    )
                }

                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onCycleRepeat()
                    }
                ) {
                    Icon(
                        imageVector = if (playbackState.repeatMode == RepeatMode.ONE) {
                            Icons.Rounded.RepeatOne
                        } else {
                            Icons.Rounded.Repeat
                        },
                        contentDescription = "Repetir",
                        tint = if (playbackState.repeatMode != RepeatMode.OFF) palette.accent else LumePalette.TextSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Bottom utility row: Real active audio engine + Speed + Queue
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SpeakerGroup,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Áudio local • Media3",
                        style = MaterialTheme.typography.labelMedium,
                        color = LumePalette.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val speedLabel = if (playbackState.playbackSpeed == 1.0f) "1x" else "${playbackState.playbackSpeed}x"
                    Row(
                        modifier = Modifier
                            .liquidGlass(
                                hazeState = nowPlayingHazeState,
                                shape = RoundedCornerShape(999.dp),
                                cornerRadius = 999.dp,
                                accentTint = palette.accent,
                                blurRadius = 20.dp,
                                scrimAlpha = 0.48f,
                                rimIntensity = 0.8f
                            )
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val idx = PlaybackSpeedSteps.indexOfFirst { it == playbackState.playbackSpeed }
                                val next = PlaybackSpeedSteps[(idx + 1) % PlaybackSpeedSteps.size]
                                onSetPlaybackSpeed(next)
                            }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = "Velocidade de reprodução",
                            tint = if (playbackState.playbackSpeed != 1.0f) palette.accent else LumePalette.TextSecondary,
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            text = speedLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = LumePalette.TextPrimary
                        )
                    }

                    Row(
                        modifier = Modifier
                            .liquidGlass(
                                hazeState = nowPlayingHazeState,
                                shape = RoundedCornerShape(999.dp),
                                cornerRadius = 999.dp,
                                accentTint = palette.accent,
                                blurRadius = 20.dp,
                                scrimAlpha = 0.48f,
                                rimIntensity = 0.8f
                            )
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showQueueSheet = true
                            }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = "Abrir fila",
                            tint = LumePalette.TextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Fila (${playbackState.queue.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = LumePalette.TextPrimary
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
    val palette = LocalDynamicPalette.current
    val haptics = LocalHapticFeedback.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = LumePalette.SurfaceLow,
        contentColor = LumePalette.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            Text(
                text = "Fila de reprodução",
                style = MaterialTheme.typography.titleLarge,
                color = LumePalette.TextPrimary,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
            Text(
                text = "Deslize para a esquerda para remover ou use as setas para reordenar.",
                style = MaterialTheme.typography.bodySmall,
                color = LumePalette.TextSecondary,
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
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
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
                                    .background(LumePalette.Danger.copy(alpha = 0.22f))
                                    .padding(horizontal = 24.dp),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Remover da fila",
                                    tint = LumePalette.Danger
                                )
                            }
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(LumePalette.SurfaceLow)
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
                                    color = if (isCurrent) palette.accent else LumePalette.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = item.displayArtist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LumePalette.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (index > 0) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onMoveItem(index, index - 1)
                                    }
                                },
                                enabled = index > 0,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowUp,
                                    contentDescription = "Subir na fila",
                                    tint = if (index > 0) LumePalette.TextSecondary else LumePalette.TextTertiary.copy(alpha = 0.3f)
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (index < playbackState.queue.lastIndex) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onMoveItem(index, index + 1)
                                    }
                                },
                                enabled = index < playbackState.queue.lastIndex,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Descer na fila",
                                    tint = if (index < playbackState.queue.lastIndex) LumePalette.TextSecondary else LumePalette.TextTertiary.copy(alpha = 0.3f)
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
