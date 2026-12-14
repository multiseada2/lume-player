package com.joao.lume.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.joao.lume.data.metadata.AudioFormatSupport
import com.joao.lume.domain.model.MetadataEditOrigin
import com.joao.lume.domain.model.Track
import com.joao.lume.ui.components.ArtworkThumbnail
import com.joao.lume.ui.theme.LocalDynamicPalette
import com.joao.lume.ui.theme.LumePalette
import java.io.File

data class MetadataEditSubmission(
    val tracks: List<Track>,
    val title: String?,
    val artist: String?,
    val album: String?,
    val albumArtist: String?,
    val genre: String?,
    val year: Int?,
    val trackNumber: Int?,
    val discNumber: Int?,
    val composer: String?,
    val newCoverPath: String?,
    val removeCustomCover: Boolean,
    val newArtistImagePath: String?,
    val writeToAudioFile: Boolean
)

@Composable
fun MetadataEditorScreen(
    tracks: List<Track>,
    detectedFormat: AudioFormatSupport,
    pendingCoverPath: String?,
    pendingArtistImagePath: String?,
    isSaving: Boolean,
    onClose: () -> Unit,
    onOpenArtworkSearch: (initialQuery: String, forArtist: Boolean) -> Unit,
    onPickCoverFromGallery: (forArtist: Boolean) -> Unit,
    onSave: (MetadataEditSubmission) -> Unit,
    onRestoreOriginal: (List<Track>) -> Unit
) {
    BackHandler(onBack = onClose)

    val isBatch = tracks.size > 1
    val primary = tracks.firstOrNull() ?: return
    val accent = LocalDynamicPalette.current.accent

    var title by remember(primary.id, isBatch) { mutableStateOf(if (isBatch) "" else primary.displayTitle) }
    var artist by remember(primary.id, isBatch) { mutableStateOf(if (isBatch) "" else primary.displayArtist) }
    var album by remember(primary.id, isBatch) { mutableStateOf(if (isBatch) "" else primary.displayAlbum) }
    var albumArtist by remember(primary.id, isBatch) { mutableStateOf(if (isBatch) "" else primary.displayAlbumArtist) }
    var genre by remember(primary.id, isBatch) { mutableStateOf(if (isBatch) "" else primary.displayGenre) }
    var yearText by remember(primary.id, isBatch) {
        mutableStateOf(if (isBatch) "" else primary.displayYear.takeIf { it > 0 }?.toString().orEmpty())
    }
    var trackNumText by remember(primary.id, isBatch) {
        mutableStateOf(if (isBatch) "" else primary.displayTrackNumber.takeIf { it > 0 }?.toString().orEmpty())
    }
    var discNumText by remember(primary.id, isBatch) {
        mutableStateOf(if (isBatch) "" else primary.displayDiscNumber.takeIf { it > 0 }?.toString().orEmpty())
    }
    var composer by remember(primary.id, isBatch) { mutableStateOf(if (isBatch) "" else primary.displayComposer) }
    var removeCustomCover by remember(primary.id) { mutableStateOf(false) }
    var writeToFile by remember(primary.id) { mutableStateOf(false) }

    val previewArtworkModel: Any? = when {
        removeCustomCover -> if (primary.hasValidArt) primary.albumArtUri else null
        !pendingCoverPath.isNullOrBlank() -> File(pendingCoverPath)
        else -> primary.effectiveArtworkModel
    }

    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(top = topInset)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = "Fechar editor")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isBatch) "Editar ${tracks.size} músicas" else "Editor de metadados",
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isBatch) {
                        "Campos em branco mantêm o valor individual de cada faixa"
                    } else {
                        "${primary.metadataOrigin.label} • ${detectedFormat.label}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isSaving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.5.dp,
                    color = accent
                )
            } else {
                IconButton(
                    onClick = {
                        onSave(
                            MetadataEditSubmission(
                                tracks = tracks,
                                title = title.trim().takeIf { it.isNotEmpty() },
                                artist = artist.trim().takeIf { it.isNotEmpty() },
                                album = album.trim().takeIf { it.isNotEmpty() },
                                albumArtist = albumArtist.trim().takeIf { it.isNotEmpty() },
                                genre = genre.trim().takeIf { it.isNotEmpty() },
                                year = yearText.trim().toIntOrNull(),
                                trackNumber = trackNumText.trim().toIntOrNull(),
                                discNumber = discNumText.trim().toIntOrNull(),
                                composer = composer.trim().takeIf { it.isNotEmpty() },
                                newCoverPath = pendingCoverPath,
                                removeCustomCover = removeCustomCover,
                                newArtistImagePath = pendingArtistImagePath,
                                writeToAudioFile = writeToFile
                            )
                        )
                    }
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = "Salvar alterações", tint = accent)
                }
            }
        }

        HorizontalDivider(color = LumePalette.Hairline)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 18.dp,
                bottom = bottomInset + 32.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Cover artwork & Artist image card
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(1.dp, LumePalette.Hairline, RoundedCornerShape(20.dp))
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ArtworkThumbnail(
                        model = previewArtworkModel,
                        contentDescription = "Capa do álbum",
                        shape = RoundedCornerShape(14.dp),
                        decodeSizePx = 384,
                        modifier = Modifier.size(92.dp)
                    )
                    Spacer(Modifier.width(16.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (isBatch) "Capa para ${tracks.size} faixas" else "Capa do álbum",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    removeCustomCover = false
                                    val q = listOf(artist.ifBlank { primary.displayArtist }, album.ifBlank { primary.displayAlbum })
                                        .filter { !Track.isUnknownMetadata(it) }
                                        .joinToString(" ")
                                        .ifBlank { primary.displayTitle }
                                    onOpenArtworkSearch(q, false)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accent,
                                    contentColor = LumePalette.DefaultOnAccent
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Buscar capa", style = MaterialTheme.typography.labelMedium)
                            }
                            OutlinedButton(
                                onClick = {
                                    removeCustomCover = false
                                    onPickCoverFromGallery(false)
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Galeria", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        if (primary.hasValidEnrichedCover || !pendingCoverPath.isNullOrBlank()) {
                            Text(
                                text = "Voltar à capa original",
                                style = MaterialTheme.typography.labelMedium,
                                color = LumePalette.Warning,
                                modifier = Modifier.clickable { removeCustomCover = true }
                            )
                        }
                    }
                }
            }

            // Artist photo selector
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(1.dp, LumePalette.Hairline, RoundedCornerShape(16.dp))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!pendingArtistImagePath.isNullOrBlank()) {
                        ArtworkThumbnail(
                            model = File(pendingArtistImagePath),
                            contentDescription = "Imagem do artista",
                            shape = CircleShape,
                            decodeSizePx = 192,
                            modifier = Modifier.size(44.dp)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(LumePalette.SurfaceHigh),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Person, contentDescription = null, tint = accent)
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Imagem do artista", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (!pendingArtistImagePath.isNullOrBlank()) "Nova imagem selecionada" else "Personalizar foto de ${artist.ifBlank { primary.displayArtist }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = { onOpenArtworkSearch(artist.ifBlank { primary.displayArtist }, true) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("Buscar", style = MaterialTheme.typography.labelMedium)
                    }
                    Spacer(Modifier.width(6.dp))
                    IconButton(onClick = { onPickCoverFromGallery(true) }) {
                        Icon(Icons.Rounded.Image, contentDescription = "Galeria do artista")
                    }
                }
            }

            // Storage mode differentiation card (App DB vs Audio File)
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(1.dp, LumePalette.Hairline, RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Gravar também no arquivo de áudio",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (writeToFile && detectedFormat.supportsDirectWrite) {
                                    "Grava tags ${detectedFormat.label} diretamente no arquivo com backup de segurança automático."
                                } else if (!detectedFormat.supportsDirectWrite) {
                                    "${detectedFormat.label}. As alterações serão mantidas com segurança apenas no banco do Lume."
                                } else {
                                    "Desativado: altera apenas o banco de dados do Lume sem modificar o arquivo original."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = writeToFile && detectedFormat.supportsDirectWrite,
                            onCheckedChange = { if (detectedFormat.supportsDirectWrite) writeToFile = it },
                            enabled = detectedFormat.supportsDirectWrite,
                            colors = SwitchDefaults.colors(checkedTrackColor = accent)
                        )
                    }
                }
            }

            // Text fields
            if (!isBatch) {
                item {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Nome da música") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            item {
                OutlinedTextField(
                    value = artist,
                    onValueChange = { artist = it },
                    label = { Text("Artista") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                OutlinedTextField(
                    value = album,
                    onValueChange = { album = it },
                    label = { Text("Álbum") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                OutlinedTextField(
                    value = albumArtist,
                    onValueChange = { albumArtist = it },
                    label = { Text("Artista do álbum") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = genre,
                        onValueChange = { genre = it },
                        label = { Text("Gênero") },
                        singleLine = true,
                        modifier = Modifier.weight(1.4f)
                    )
                    OutlinedTextField(
                        value = yearText,
                        onValueChange = { yearText = it.filter(Char::isDigit).take(4) },
                        label = { Text("Ano") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = trackNumText,
                        onValueChange = { trackNumText = it.filter(Char::isDigit).take(4) },
                        label = { Text("Nº da faixa") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = discNumText,
                        onValueChange = { discNumText = it.filter(Char::isDigit).take(3) },
                        label = { Text("Nº do disco") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                OutlinedTextField(
                    value = composer,
                    onValueChange = { composer = it },
                    label = { Text("Compositor") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Action buttons
            item {
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = {
                        onSave(
                            MetadataEditSubmission(
                                tracks = tracks,
                                title = title.trim().takeIf { it.isNotEmpty() },
                                artist = artist.trim().takeIf { it.isNotEmpty() },
                                album = album.trim().takeIf { it.isNotEmpty() },
                                albumArtist = albumArtist.trim().takeIf { it.isNotEmpty() },
                                genre = genre.trim().takeIf { it.isNotEmpty() },
                                year = yearText.trim().toIntOrNull(),
                                trackNumber = trackNumText.trim().toIntOrNull(),
                                discNumber = discNumText.trim().toIntOrNull(),
                                composer = composer.trim().takeIf { it.isNotEmpty() },
                                newCoverPath = pendingCoverPath,
                                removeCustomCover = removeCustomCover,
                                newArtistImagePath = pendingArtistImagePath,
                                writeToAudioFile = writeToFile
                            )
                        )
                    },
                    enabled = !isSaving,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = LumePalette.DefaultOnAccent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (writeToFile && detectedFormat.supportsDirectWrite) {
                            "Salvar no app e no arquivo"
                        } else {
                            "Salvar alterações no Lume"
                        },
                        style = MaterialTheme.typography.titleSmall
                    )
                }
            }

            item {
                OutlinedButton(
                    onClick = { onRestoreOriginal(tracks) },
                    enabled = !isSaving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Rounded.Restore, contentDescription = null, tint = LumePalette.Warning)
                    Spacer(Modifier.width(8.dp))
                    Text("Restaurar informações originais", color = LumePalette.Warning)
                }
            }
        }
    }
}
