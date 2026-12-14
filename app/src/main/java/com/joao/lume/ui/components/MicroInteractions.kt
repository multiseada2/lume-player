package com.joao.lume.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import com.joao.lume.ui.glass.liquidGlass
import com.joao.lume.ui.theme.LocalReducedMotion
import com.joao.lume.ui.theme.LumePalette
import dev.chrisbanes.haze.HazeState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Play/Pause button with spring press squash, haptic response, and smooth icon morph.
 */
@Composable
fun PlayPauseMorphButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    containerColor: Color,
    contentColor: Color,
    size: Dp = 68.dp,
    iconSize: Dp = 34.dp,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = if (reducedMotion) snap() else spring(
            dampingRatio = 0.55f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "playButtonScale"
    )

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(containerColor)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClickLabel = if (isPlaying) "Pausar" else "Tocar",
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = isPlaying,
            transitionSpec = {
                if (reducedMotion) {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                } else {
                    (fadeIn(tween(150)) + scaleIn(initialScale = 0.72f, animationSpec = spring(0.65f, Spring.StiffnessMedium)))
                        .togetherWith(fadeOut(tween(110)) + scaleOut(targetScale = 0.72f))
                }
            },
            label = "playPauseMorph"
        ) { playing ->
            Icon(
                imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (playing) "Pausar" else "Tocar",
                tint = contentColor,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

/**
 * Favorite heart button with spring overshoot and radial particle burst on favorite activation.
 */
@Composable
fun FavoriteBurstButton(
    isFavorite: Boolean,
    onToggle: () -> Unit,
    accentColor: Color,
    inactiveColor: Color = LumePalette.TextSecondary,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val haptics = LocalHapticFeedback.current
    val burstProgress = remember { Animatable(0f) }
    val iconScale = remember { Animatable(1f) }
    var previousFavorite by remember { mutableStateOf(isFavorite) }

    LaunchedEffect(isFavorite) {
        if (isFavorite && !previousFavorite) {
            if (!reducedMotion) {
                burstProgress.snapTo(0f)
                iconScale.snapTo(0.76f)
                iconScale.animateTo(
                    targetValue = 1.24f,
                    animationSpec = spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMedium)
                )
                iconScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow)
                )
            }
        }
        previousFavorite = isFavorite
    }

    LaunchedEffect(isFavorite) {
        if (isFavorite && !reducedMotion) {
            burstProgress.snapTo(0f)
            burstProgress.animateTo(1f, animationSpec = tween(420, easing = LinearOutSlowInEasing))
        } else {
            burstProgress.snapTo(0f)
        }
    }

    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                onClickLabel = if (isFavorite) "Remover dos favoritos" else "Favoritar faixa",
                onClick = {
                    haptics.performHapticFeedback(
                        if (!isFavorite) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove
                    )
                    onToggle()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        if (!reducedMotion && burstProgress.value > 0.01f && burstProgress.value < 0.99f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val p = burstProgress.value
                val radius = size.minDimension * 0.46f * p
                val particleAlpha = (1f - p).coerceIn(0f, 1f)
                val particleRadius = (3.4.dp.toPx() * (1f - p * 0.65f)).coerceAtLeast(1f)
                for (i in 0 until 8) {
                    val angle = (i * 45.0) * (PI / 180.0)
                    val cx = center.x + (cos(angle) * radius).toFloat()
                    val cy = center.y + (sin(angle) * radius).toFloat()
                    drawCircle(
                        color = accentColor.copy(alpha = particleAlpha),
                        radius = particleRadius,
                        center = Offset(cx, cy)
                    )
                }
            }
        }

        Icon(
            imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = if (isFavorite) "Nos favoritos" else "Favoritar",
            tint = if (isFavorite) accentColor else inactiveColor,
            modifier = Modifier
                .size(24.dp)
                .graphicsLayer {
                    scaleX = iconScale.value
                    scaleY = iconScale.value
                }
        )
    }
}

/**
 * Interactive scrubber bar that thickens smoothly on touch/drag and triggers light segment haptics.
 */
@Composable
fun InteractiveScrubberBar(
    positionMs: Long,
    durationMs: Long,
    accentColor: Color,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val haptics = LocalHapticFeedback.current
    val safeDuration = durationMs.coerceAtLeast(1L)
    val liveProgress = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    var isDragging by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableFloatStateOf(liveProgress) }
    var lastHapticBucket by remember { mutableIntStateOf(-1) }
    val latestOnSeek by rememberUpdatedState(onSeek)
    val latestSafeDuration by rememberUpdatedState(safeDuration)

    val displayedProgress = if (isDragging) dragProgress else liveProgress
    val trackHeight by animateDpAsState(
        targetValue = if (isDragging) 10.dp else 4.5.dp,
        animationSpec = if (reducedMotion) snap() else spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium),
        label = "scrubberHeight"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .pointerInput(safeDuration) {
                    detectTapGestures { offset ->
                        val fraction = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        latestOnSeek((fraction * latestSafeDuration).toLong())
                    }
                }
                .pointerInput(safeDuration) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            dragProgress = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            lastHapticBucket = (dragProgress * 20).toInt()
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val fraction = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            dragProgress = fraction
                            val bucket = (fraction * 20).toInt()
                            if (bucket != lastHapticBucket) {
                                lastHapticBucket = bucket
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onDragEnd = {
                            val targetMs = (dragProgress * latestSafeDuration).toLong()
                            isDragging = false
                            latestOnSeek(targetMs)
                        },
                        onDragCancel = {
                            isDragging = false
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
            ) {
                val barHeight = trackHeight.toPx()
                val top = (size.height - barHeight) / 2f
                val corner = CornerRadius(barHeight / 2f, barHeight / 2f)

                drawRoundRect(
                    color = Color.White.copy(alpha = 0.18f),
                    topLeft = Offset(0f, top),
                    size = Size(size.width, barHeight),
                    cornerRadius = corner
                )

                val activeWidth = (size.width * displayedProgress).coerceIn(0f, size.width)
                if (activeWidth > 0f) {
                    drawRoundRect(
                        color = accentColor,
                        topLeft = Offset(0f, top),
                        size = Size(activeWidth, barHeight),
                        cornerRadius = corner
                    )
                }

                if (isDragging) {
                    drawCircle(
                        color = Color.White,
                        radius = barHeight * 0.72f,
                        center = Offset(activeWidth.coerceIn(barHeight, size.width - barHeight), size.height / 2f)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val shownCurrent = if (isDragging) (dragProgress * safeDuration).toLong() else positionMs
            RollingTimeText(
                formattedTime = formatDurationMs(shownCurrent),
                style = MaterialTheme.typography.labelMedium,
                color = LumePalette.TextSecondary
            )
            RollingTimeText(
                formattedTime = formatDurationMs(durationMs),
                style = MaterialTheme.typography.labelMedium,
                color = LumePalette.TextSecondary
            )
        }
    }
}

/**
 * Tabular-numeral timer where changing digits roll smoothly vertically without width jitter.
 */
@Composable
fun RollingTimeText(
    formattedTime: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val tabularStyle = remember(style) { style.copy(fontFeatureSettings = "tnum") }

    if (reducedMotion) {
        Text(
            text = formattedTime,
            style = tabularStyle,
            color = color,
            modifier = modifier
        )
        return
    }

    Row(modifier = modifier) {
        formattedTime.forEachIndexed { index, ch ->
            AnimatedContent(
                targetState = ch,
                transitionSpec = {
                    (slideInVertically(tween(180)) { height -> height / 2 } + fadeIn(tween(150)))
                        .togetherWith(slideOutVertically(tween(150)) { height -> -height / 2 } + fadeOut(tween(120)))
                },
                label = "digit_$index"
            ) { targetChar ->
                Text(
                    text = targetChar.toString(),
                    style = tabularStyle,
                    color = color
                )
            }
        }
    }
}

fun formatDurationMs(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

/**
 * Optimized V2 album cover loader via Coil 3 AsyncImage (no SubcomposeAsyncImage overhead)
 * with explicit decode size cap to avoid loading oversized covers into RAM, and respects
 * the user's "Exibição de capas" setting.
 */
@Composable
fun ArtworkThumbnail(
    model: Any?,
    contentDescription: String?,
    shape: Shape = RoundedCornerShape(12.dp),
    iconSize: Dp = 24.dp,
    decodeSizePx: Int = 256,
    modifier: Modifier = Modifier
) {
    val showArtwork = com.joao.lume.ui.theme.LocalShowArtwork.current
    val context = androidx.compose.ui.platform.LocalContext.current

    Box(
        modifier = modifier.clip(shape),
        contentAlignment = Alignment.Center
    ) {
        LumeArtworkPlaceholder(
            shape = shape,
            iconSize = iconSize,
            modifier = Modifier.fillMaxSize()
        )
        if (showArtwork && model != null) {
            val request = remember(model, decodeSizePx) {
                coil3.request.ImageRequest.Builder(context)
                    .data(model)
                    .size(decodeSizePx, decodeSizePx)
                    .build()
            }
            coil3.compose.AsyncImage(
                model = request,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/**
 * Geometry-matched loading skeleton for track rows (prevents layout jump during MediaStore scan).
 */
@Composable
fun TrackRowSkeleton(modifier: Modifier = Modifier) {
    val reducedMotion = LocalReducedMotion.current
    val colors = com.joao.lume.ui.theme.LocalLumeColors.current
    val alpha = if (reducedMotion) {
        0.55f
    } else {
        val transition = rememberInfiniteTransition(label = "skeletonPulse")
        val anim by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 0.75f,
            animationSpec = infiniteRepeatable(
                animation = tween(900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "skeletonAlpha"
        )
        anim
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceRaised.copy(alpha = alpha))
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.62f)
                    .height(15.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.surfaceRaised.copy(alpha = alpha))
            )
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.38f)
                    .height(12.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(LumePalette.SurfaceMedium.copy(alpha = alpha))
            )
        }
    }
}

/**
 * Floating confirmation toast rendered in liquid glass over main tabs or high-contrast
 * elevated pill over full-screen overlays (Settings, Editor, Now Playing).
 */
@Composable
fun LumeGlassToast(
    message: String?,
    hazeState: HazeState?,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val colors = com.joao.lume.ui.theme.LocalLumeColors.current
    val shape = RoundedCornerShape(999.dp)
    AnimatedVisibility(
        visible = message != null,
        enter = if (reducedMotion) fadeIn(snap()) else fadeIn(tween(180)) + slideInVertically(
            spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium)
        ) { it / 2 },
        exit = if (reducedMotion) fadeOut(snap()) else fadeOut(tween(180)) + slideOutVertically(tween(180)) { it / 2 },
        modifier = modifier
    ) {
        val pillModifier = if (hazeState != null) {
            Modifier.liquidGlass(
                hazeState = hazeState,
                shape = shape,
                cornerRadius = 999.dp,
                accentTint = accentColor,
                blurRadius = 22.dp,
                scrimAlpha = 0.68f
            )
        } else {
            Modifier
                .clip(shape)
                .background(colors.surfaceRaised.copy(alpha = 0.96f))
                .border(1.dp, accentColor.copy(alpha = 0.45f), shape)
        }
        Box(
            modifier = pillModifier.padding(horizontal = 18.dp, vertical = 11.dp)
        ) {
            Text(
                text = message.orEmpty(),
                style = MaterialTheme.typography.labelLarge,
                color = colors.textPrimary
            )
        }
    }
}
