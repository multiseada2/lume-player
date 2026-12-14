package com.joao.lume.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.joao.lume.data.enrichment.EnrichmentProposal
import com.joao.lume.data.enrichment.EnrichmentStepState
import com.joao.lume.ui.components.ArtworkThumbnail
import com.joao.lume.ui.theme.LocalDynamicPalette
import com.joao.lume.ui.theme.LumePalette
import java.io.File

/**
 * Guided "Completar minha biblioteca" wizard:
 * 1. Overview (clear diagnostic of missing covers, low-res art, missing artist/album)
 * 2. Searching (step progress across MusicBrainz + Cover Art Archive -> iTunes -> Deezer)
 * 3. Preview (user inspects every match & selects what to apply before anything changes)
 * 4. Applying (downloads covers into local file cache & persists Room overrides)
 * 5. Completed (Peak-End rule celebration summary with fetched cover mosaic!)
 */
@Composable
fun EnrichmentScreen(
    state: EnrichmentStepState,
    onClose: () -> Unit,
    onStartSearch: () -> Unit,
    onToggleProposal: (String) -> Unit,
    onSetAllSelected: (Boolean) -> Unit,
    onApplySelected: () -> Unit,
    onCancelWork: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalDynamicPalette.current
    BackHandler(onBack = onClose)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(LumePalette.PureBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top navigation bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Voltar",
                    tint = LumePalette.TextPrimary
                )
            }
            Text(
                text = "Completar minha biblioteca",
                style = MaterialTheme.typography.titleLarge,
                color = LumePalette.TextPrimary
            )
        }

        when (state) {
            is EnrichmentStepState.Overview -> {
                val audit = state.audit
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(palette.accent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoFixHigh,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        if (audit.affectedTrackCount == 0) {
                            Text(
                                text = "Sua biblioteca já está completa",
                                style = MaterialTheme.typography.headlineMedium,
                                color = LumePalette.TextPrimary
                            )
                            Text(
                                text = "Todas as ${audit.totalTracks} músicas encontradas já têm capa em boa resolução, artista e álbum preenchidos.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = LumePalette.TextSecondary
                            )
                        } else {
                            Text(
                                text = "Encontramos ${audit.affectedTrackCount} faixas para melhorar",
                                style = MaterialTheme.typography.headlineMedium,
                                color = LumePalette.TextPrimary
                            )
                            Text(
                                text = "Vamos buscar capas em alta resolução e dados faltantes no MusicBrainz, Cover Art Archive e iTunes (1000x1000). Você verá uma prévia para aprovar antes de salvar.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LumePalette.TextSecondary
                            )

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(LumePalette.SurfaceLow)
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                DiagnosticLine("Sem capa", audit.missingArtworkCount)
                                DiagnosticLine("Capa em baixa resolução", audit.lowResArtworkCount)
                                DiagnosticLine("Sem nome de artista", audit.missingArtistCount)
                                DiagnosticLine("Sem nome de álbum", audit.missingAlbumCount)
                            }
                        }
                    }

                    if (audit.affectedTrackCount > 0) {
                        Button(
                            onClick = onStartSearch,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = palette.onAccent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                        ) {
                            Text("Buscar capas e informações", style = MaterialTheme.typography.titleSmall)
                        }
                    } else {
                        OutlinedButton(
                            onClick = onClose,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Text("Voltar para a biblioteca")
                        }
                    }
                }
            }

            is EnrichmentStepState.Searching -> {
                val progress = if (state.total > 0) {
                    state.currentIndex.toFloat() / state.total.toFloat()
                } else {
                    0f
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(
                            text = "Etapa 1 de 2 — Buscando capas e dados",
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.accent
                        )
                        Text(
                            text = "Analisando ${state.currentIndex} de ${state.total}",
                            style = MaterialTheme.typography.headlineMedium,
                            color = LumePalette.TextPrimary
                        )
                        LinearProgressIndicator(
                            progress = { progress },
                            color = palette.accent,
                            trackColor = LumePalette.SurfaceHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                        )
                        Text(
                            text = state.currentTrackTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = LumePalette.TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Consultando ${state.currentSource}  •  ${state.foundSoFar} sugestões encontradas",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LumePalette.TextSecondary
                        )
                    }

                    OutlinedButton(
                        onClick = onCancelWork,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Text("Cancelar busca")
                    }
                }
            }

            is EnrichmentStepState.Preview -> {
                val selectedCount = state.proposals.count { it.selected }
                val allSelected = selectedCount == state.proposals.size && state.proposals.isNotEmpty()

                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Prévia das alterações",
                                style = MaterialTheme.typography.headlineSmall,
                                color = LumePalette.TextPrimary
                            )
                            Text(
                                text = "${state.proposals.size} sugestões encontradas — confirme o que deseja salvar no cache local.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LumePalette.TextSecondary
                            )
                        }
                        TextButton(onClick = { onSetAllSelected(!allSelected) }) {
                            Text(if (allSelected) "Desmarcar" else "Marcar todas")
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(
                            items = state.proposals,
                            key = { it.track.id },
                            contentType = { "proposal_row" }
                        ) { proposal ->
                            ProposalPreviewRow(
                                proposal = proposal,
                                onToggle = { onToggleProposal(proposal.track.id) }
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onApplySelected,
                            enabled = selectedCount > 0,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = palette.onAccent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                        ) {
                            Icon(Icons.Rounded.DoneAll, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Aplicar $selectedCount alterações",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                    }
                }
            }

            is EnrichmentStepState.Applying -> {
                val progress = if (state.total > 0) {
                    state.currentIndex.toFloat() / state.total.toFloat()
                } else {
                    0f
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "Etapa 2 de 2 — Salvando capas no aparelho",
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.accent
                    )
                    Text(
                        text = "Aplicando ${state.currentIndex} de ${state.total}",
                        style = MaterialTheme.typography.headlineMedium,
                        color = LumePalette.TextPrimary
                    )
                    LinearProgressIndicator(
                        progress = { progress },
                        color = palette.accent,
                        trackColor = LumePalette.SurfaceHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape)
                    )
                    Text(
                        text = state.currentTrackTitle,
                        style = MaterialTheme.typography.bodyLarge,
                        color = LumePalette.TextSecondary
                    )
                }
            }

            // Peak-End Rule Completion Screen!
            is EnrichmentStepState.Completed -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(LumePalette.Positive.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = LumePalette.Positive,
                                modifier = Modifier.size(34.dp)
                            )
                        }

                        Text(
                            text = "Biblioteca completada",
                            style = MaterialTheme.typography.displaySmall,
                            color = LumePalette.TextPrimary
                        )

                        Text(
                            text = buildString {
                                append("${state.tracksUpdated} faixas atualizadas no cache local")
                                val parts = buildList {
                                    if (state.coversAdded > 0) add("${state.coversAdded} capas novas")
                                    if (state.artistsFixed > 0) add("${state.artistsFixed} artistas corrigidos")
                                    if (state.albumsFixed > 0) add("${state.albumsFixed} álbuns preenchidos")
                                }
                                if (parts.isNotEmpty()) {
                                    append(": ")
                                    append(parts.joinToString(", "))
                                }
                                append(".")
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            color = LumePalette.TextSecondary
                        )

                        // Visual mosaic of newly cached covers
                        val previewCovers = state.savedCoverPaths.take(4)
                        if (previewCovers.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                previewCovers.forEach { path ->
                                    ArtworkThumbnail(
                                        model = File(path),
                                        contentDescription = null,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                    )
                                }
                            }
                        }
                    }

                    Button(
                        onClick = onClose,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = palette.onAccent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                    ) {
                        Text("Ver minha biblioteca", style = MaterialTheme.typography.titleSmall)
                    }
                }
            }

            is EnrichmentStepState.Offline -> {
                EnrichmentTerminalMessage(
                    icon = Icons.Rounded.CloudOff,
                    title = "Sem conexão com a internet",
                    body = "Para buscar capas no MusicBrainz e no iTunes, conecte-se ao Wi-Fi ou dados móveis e tente novamente. Suas músicas locais continuam tocando normalmente offline.",
                    primaryLabel = "Tentar novamente",
                    onPrimary = onStartSearch,
                    onClose = onClose
                )
            }

            is EnrichmentStepState.NothingFound -> {
                EnrichmentTerminalMessage(
                    icon = Icons.Rounded.AutoFixHigh,
                    title = "Nenhuma correspondência segura encontrada",
                    body = "Analisamos ${state.checkedCount} faixas nos catálogos públicos, mas não encontramos capas ou tags com confiança suficiente para sugerir sem risco de erro.",
                    primaryLabel = "Voltar para a biblioteca",
                    onPrimary = onClose,
                    onClose = onClose
                )
            }

            is EnrichmentStepState.Error -> {
                EnrichmentTerminalMessage(
                    icon = Icons.Rounded.ErrorOutline,
                    title = "Não foi possível concluir a busca",
                    body = state.message,
                    primaryLabel = "Tentar novamente",
                    onPrimary = onStartSearch,
                    onClose = onClose
                )
            }
        }
    }
}

@Composable
private fun DiagnosticLine(label: String, count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = LumePalette.TextSecondary
        )
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.titleMedium,
            color = if (count > 0) LumePalette.TextPrimary else LumePalette.TextTertiary
        )
    }
}

@Composable
private fun ProposalPreviewRow(
    proposal: EnrichmentProposal,
    onToggle: () -> Unit
) {
    val palette = LocalDynamicPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(LumePalette.SurfaceLow)
            .clickable(onClick = onToggle)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtworkThumbnail(
            model = proposal.proposedCoverUrl ?: proposal.track.effectiveArtworkModel,
            contentDescription = proposal.track.displayTitle,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.size(62.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = proposal.track.displayTitle,
                style = MaterialTheme.typography.titleSmall,
                color = LumePalette.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val changesSummary = buildList {
                if (proposal.proposedCoverUrl != null) add("Nova capa")
                if (proposal.proposedArtist != null) add("Artista: ${proposal.proposedArtist}")
                if (proposal.proposedAlbum != null) add("Álbum: ${proposal.proposedAlbum}")
            }.joinToString("  •  ")
            Text(
                text = changesSummary,
                style = MaterialTheme.typography.bodySmall,
                color = palette.accent,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Fonte: ${proposal.source.displayName}",
                style = MaterialTheme.typography.labelSmall,
                color = LumePalette.TextTertiary
            )
        }
        Checkbox(
            checked = proposal.selected,
            onCheckedChange = { onToggle() },
            colors = CheckboxDefaults.colors(
                checkedColor = palette.accent,
                checkmarkColor = palette.onAccent
            )
        )
    }
}

@Composable
private fun EnrichmentTerminalMessage(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    body: String,
    primaryLabel: String,
    onPrimary: () -> Unit,
    onClose: () -> Unit
) {
    val palette = LocalDynamicPalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(40.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = LumePalette.TextPrimary
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyLarge,
                color = LumePalette.TextSecondary
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onPrimary,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.onAccent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                Text(primaryLabel, style = MaterialTheme.typography.titleSmall)
            }
            if (primaryLabel != "Voltar para a biblioteca") {
                OutlinedButton(
                    onClick = onClose,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("Fechar")
                }
            }
        }
    }
}
