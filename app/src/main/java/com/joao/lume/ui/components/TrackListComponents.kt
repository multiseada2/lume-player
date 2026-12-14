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
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VisibilityOff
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
    onPlayNow: () -> Unit = {},
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: (LocalPlaylist) -> Unit,
    onCreatePlaylistWithTrack: (String) -> Unit,
    onEditMetadata: () -> Unit = {},
    onChangeCoverGallery: () -> Unit = {},
    onSearchCoverGoogle: () -> Unit = {},
    onOpenFolder: () -> Unit = {},
    onShareTrack: () -> Unit = {},
    onOpenOrLinkYouTubeMusic: () -> Unit = {},
    onExcludeFromLibrary: () -> Unit = {},
    onDeleteOriginalFile: () -> Unit = {}
) {
    var showPlaylistPicker by remember { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }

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
                    Text(
                        text = "${track.source.label} • ${track.metadataOrigin.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LumePalette.TextTertiary,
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
                if (track.source == com.joao.lume.domain.model.TrackSource.LOCAL) {
                    SheetActionRow(
                        icon = Icons.Rounded.PlayArrow,
                        label = "Reproduzir",
                        onClick = { onPlayNow(); onDismiss() }
                    )
                    SheetActionRow(
                        icon = Icons.Rounded.QueuePlayNext,
                        label = "Tocar a seguir",
                        onClick = { onPlayNext(); onDismiss() }
                    )
                    SheetActionRow(
                        icon = androidx.compose.material.icons.Icons.AutoMirrored.Rounded.QueueMusic,
                        label = "Adicionar à fila",
                        onClick = { onAddToQueue(); onDismiss() }
                    )
                    SheetActionRow(
                        icon = if (track.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        label = if (track.isFavorite) "Remover dos favoritos" else "Adicionar aos favoritos",
                        onClick = { onToggleFavorite(); onDismiss() }
                    )
                    SheetActionRow(
                        icon = androidx.compose.material.icons.Icons.AutoMirrored.Rounded.PlaylistAdd,
                        label = "Adicionar a uma playlist",
                        onClick = { showPlaylistPicker = true }
                    )
                    HorizontalDivider(color = LumePalette.Hairline, modifier = Modifier.padding(vertical = 4.dp))
                    SheetActionRow(
                        icon = Icons.Rounded.Edit,
                        label = "Editar informações",
                        onClick = { onEditMetadata(); onDismiss() }
                    )
                    SheetActionRow(
                        icon = Icons.Rounded.Image,
                        label = "Alterar capa (galeria)",
                        onClick = { onChangeCoverGallery(); onDismiss() }
                    )
                    SheetActionRow(
                        icon = Icons.Rounded.Search,
                        label = "Buscar capa no Google",
                        onClick = { onSearchCoverGoogle(); onDismiss() }
                    )
                    SheetActionRow(
                        icon = Icons.Rounded.PlayCircle,
                        label = if (!track.youtubeMusicUrl.isNullOrBlank()) "Abrir no YouTube Music" else "Associar ao YouTube Music",
                        onClick = { onOpenOrLinkYouTubeMusic(); onDismiss() }
                    )
                    SheetActionRow(
                        icon = Icons.Rounded.FolderOpen,
                        label = "Pasta de origem (${track.folderPath})",
                        onClick = { onOpenFolder(); onDismiss() }
                    )
                    SheetActionRow(
                        icon = Icons.Rounded.Share,
                        label = "Compartilhar",
                        onClick = { onShareTrack(); onDismiss() }
                    )
                    HorizontalDivider(color = LumePalette.Hairline, modifier = Modifier.padding(vertical = 4.dp))
                    SheetActionRow(
                        icon = Icons.Rounded.VisibilityOff,
                        label = "Excluir da biblioteca",
                        tint = LumePalette.Warning,
                        onClick = { onExcludeFromLibrary(); onDismiss() }
                    )
                    SheetActionRow(
                        icon = Icons.Rounded.DeleteForever,
                        label = "Excluir arquivo original",
                        tint = LumePalette.Danger,
                        onClick = { showDeleteConfirmDialog = true }
                    )
                }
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
                        icon = androidx.compose.material.icons.Icons.AutoMirrored.Rounded.QueueMusic,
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

    if (showDeleteConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            containerColor = LumePalette.SurfaceMedium,
            titleContentColor = LumePalette.TextPrimary,
            textContentColor = LumePalette.TextSecondary,
            title = { Text("Excluir arquivo original?") },
            text = {
                Text("Esta ação apaga permanentemente \"${track.displayTitle}\" do armazenamento do aparelho. O Android solicitará confirmação.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirmDialog = false
                        onDeleteOriginalFile()
                        onDismiss()
                    }
                ) { Text("Excluir arquivo", color = LumePalette.Danger) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmDialog = false }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
fun ExternalItemOptionsBottomSheet(
    item: com.joao.lume.domain.model.ExternalMusicItem,
    onDismiss: () -> Unit,
    onOpenInService: () -> Unit,
    onShareLink: () -> Unit
) {
    var showInfoDialog by remember { mutableStateOf(false) }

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
                    model = item.artworkUrl,
                    contentDescription = null,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.size(50.dp)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${item.artist} • ${item.source.label}", style = MaterialTheme.typography.bodySmall, color = LumePalette.TextSecondary)
                }
            }
            HorizontalDivider(color = LumePalette.Hairline, modifier = Modifier.padding(vertical = 8.dp))
            SheetActionRow(
                icon = Icons.AutoMirrored.Rounded.OpenInNew,
                label = "Abrir no ${item.source.label}",
                onClick = { onOpenInService(); onDismiss() }
            )
            SheetActionRow(
                icon = Icons.Rounded.Share,
                label = "Compartilhar link",
                onClick = { onShareLink(); onDismiss() }
            )
            SheetActionRow(
                icon = Icons.Rounded.Info,
                label = "Consultar informações disponíveis",
                onClick = { showInfoDialog = true }
            )
        }
    }

    if (showInfoDialog) {
        AlertDialog(
            onDismissRequest = { showInfoDialog = false },
            containerColor = LumePalette.SurfaceMedium,
            title = { Text(item.title) },
            text = {
                Text("Artista: ${item.artist}\nOrigem: ${item.source.label}\nTipo: ${if (item.isPlaylist) "Playlist" else "Faixa"}\nLink: ${item.externalUrl}")
            },
            confirmButton = {
                TextButton(onClick = { showInfoDialog = false }) { Text("Fechar") }
            }
        )
    }
}

@Composable
private fun SheetActionRow(
    icon: ImageVector,
    label: String,
    tint: androidx.compose.ui.graphics.Color = LumePalette.TextPrimary,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(21.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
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
