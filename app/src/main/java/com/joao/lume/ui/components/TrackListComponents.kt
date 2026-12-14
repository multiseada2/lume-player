package com.joao.lume.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.joao.lume.domain.model.LocalPlaylist
import com.joao.lume.domain.model.Track
import com.joao.lume.ui.theme.LocalDynamicPalette
import com.joao.lume.ui.theme.LumePalette

/**
 * Clean, flat AMOLED track row (no nested cards, no glass on scrolling content).
 */
@Composable
fun TrackListRow(
    track: Track,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalDynamicPalette.current
    val durationStyle = remember {
        androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 20.dp, end = 8.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(54.dp)) {
            ArtworkThumbnail(
                model = track.effectiveArtworkModel,
                contentDescription = "Capa de ${track.displayTitle}",
                shape = RoundedCornerShape(12.dp),
                iconSize = 22.dp,
                modifier = Modifier.matchParentSize()
            )
            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black.copy(alpha = 0.48f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = if (isPlaying) "Tocando agora" else "Pausada",
                        tint = palette.accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.displayTitle,
                style = MaterialTheme.typography.titleMedium,
                color = if (isCurrent) palette.accent else LumePalette.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${track.displayArtist}  •  ${track.displayAlbum}",
                style = MaterialTheme.typography.bodySmall,
                color = LumePalette.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        Text(
            text = formatDurationMs(track.durationMs),
            style = MaterialTheme.typography.labelMedium.merge(durationStyle),
            color = LumePalette.TextTertiary
        )

        IconButton(
            onClick = onMoreClick,
            modifier = Modifier.size(44.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "Opções de ${track.displayTitle}",
                tint = LumePalette.TextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun TrackOptionsBottomSheet(
    track: Track,
    playlists: List<LocalPlaylist>,
    onDismiss: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: (LocalPlaylist) -> Unit,
    onCreatePlaylistWithTrack: (String) -> Unit
) {
    var showPlaylistPicker by remember { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = LumePalette.SurfaceLow,
        contentColor = LumePalette.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ArtworkThumbnail(
                    model = track.effectiveArtworkModel,
                    contentDescription = null,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.size(52.dp)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.displayTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = LumePalette.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${track.displayArtist}  •  ${track.displayAlbum}",
                        style = MaterialTheme.typography.bodySmall,
                        color = LumePalette.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            HorizontalDivider(
                color = LumePalette.Hairline,
                modifier = Modifier.padding(vertical = 8.dp)
            )

            if (!showPlaylistPicker) {
                SheetActionRow(
                    icon = Icons.Rounded.QueuePlayNext,
                    label = "Tocar a seguir",
                    onClick = {
                        onPlayNext()
                        onDismiss()
                    }
                )
                SheetActionRow(
                    icon = Icons.Rounded.QueueMusic,
                    label = "Adicionar ao fim da fila",
                    onClick = {
                        onAddToQueue()
                        onDismiss()
                    }
                )
                SheetActionRow(
                    icon = if (track.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    label = if (track.isFavorite) "Remover dos favoritos" else "Salvar nos favoritos",
                    onClick = {
                        onToggleFavorite()
                        onDismiss()
                    }
                )
                SheetActionRow(
                    icon = Icons.Rounded.PlaylistAdd,
                    label = "Adicionar a uma playlist",
                    onClick = { showPlaylistPicker = true }
                )
            } else {
                Text(
                    text = "Escolher playlist",
                    style = MaterialTheme.typography.titleSmall,
                    color = LumePalette.TextSecondary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
                SheetActionRow(
                    icon = Icons.Rounded.Add,
                    label = "Criar nova playlist",
                    onClick = { showCreatePlaylistDialog = true }
                )
                playlists.forEach { playlist ->
                    SheetActionRow(
                        icon = Icons.Rounded.QueueMusic,
                        label = "${playlist.name} (${playlist.tracks.size})",
                        onClick = {
                            onAddToPlaylist(playlist)
                            onDismiss()
                        }
                    )
                }
            }
        }
    }

    if (showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreatePlaylistDialog = false },
            onConfirm = { name ->
                onCreatePlaylistWithTrack(name)
                showCreatePlaylistDialog = false
                onDismiss()
            }
        )
    }
}

@Composable
private fun SheetActionRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = LumePalette.TextPrimary,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = LumePalette.TextPrimary
        )
    }
}

@Composable
fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LumePalette.SurfaceMedium,
        titleContentColor = LumePalette.TextPrimary,
        textContentColor = LumePalette.TextSecondary,
        title = {
            Text(text = "Nova playlist local", style = MaterialTheme.typography.titleLarge)
        },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                placeholder = { Text("Nome da playlist") },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val clean = name.trim()
                    if (clean.isNotEmpty()) onConfirm(clean)
                },
                enabled = name.trim().isNotEmpty()
            ) {
                Text("Criar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}
