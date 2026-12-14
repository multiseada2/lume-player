package com.joao.lume.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.joao.lume.data.artwork.ArtworkCandidate
import com.joao.lume.data.artwork.ArtworkSearchClient
import com.joao.lume.ui.theme.LocalDynamicPalette
import com.joao.lume.ui.theme.LumePalette
import kotlinx.coroutines.launch
import java.net.URLEncoder

@Composable
fun ArtworkSearchScreen(
    initialQuery: String,
    suggestions: List<String>,
    forArtist: Boolean,
    searchClient: ArtworkSearchClient,
    filePrefix: String,
    onClose: () -> Unit,
    onPickFromGallery: () -> Unit,
    onArtworkConfirmed: (savedFilePath: String) -> Unit
) {
    BackHandler(onBack = onClose)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accent = LocalDynamicPalette.current.accent

    var query by remember(initialQuery) { mutableStateOf(initialQuery) }
    var urlInput by remember { mutableStateOf("") }
    var showUrlInput by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var candidates by remember { mutableStateOf<List<ArtworkCandidate>>(emptyList()) }
    var googleConfigured by remember { mutableStateOf(searchClient.isGoogleCseConfigured()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Preview & crop state
    var selectedCandidate by remember { mutableStateOf<ArtworkCandidate?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isLoadingBitmap by remember { mutableStateOf(false) }
    var isSavingCrop by remember { mutableStateOf(false) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }

    fun runSearch(q: String) {
        if (q.isBlank()) return
        scope.launch {
            isLoading = true
            errorMessage = null
            val res = searchClient.searchImages(q, forArtist = forArtist)
            candidates = res.candidates
            googleConfigured = res.googleCseConfigured
            errorMessage = res.errorMessage
            isLoading = false
        }
    }

    LaunchedEffect(initialQuery) {
        if (initialQuery.isNotBlank()) {
            runSearch(initialQuery)
        }
    }

    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    // Full-size preview & interactive square crop modal
    if (selectedCandidate != null) {
        BackHandler {
            selectedCandidate = null
            previewBitmap = null
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(top = topInset, bottom = bottomInset)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    selectedCandidate = null
                    previewBitmap = null
                }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Voltar")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Ajustar corte e enquadramento", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "${selectedCandidate!!.source.label} • ${selectedCandidate!!.resolutionLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(LumePalette.SurfaceMedium)
                    .border(2.dp, accent, RoundedCornerShape(22.dp))
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            panX = (panX + dragAmount.x / 220f).coerceIn(-1f, 1f)
                            panY = (panY + dragAmount.y / 220f).coerceIn(-1f, 1f)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                val bmp = previewBitmap
                if (isLoadingBitmap) {
                    CircularProgressIndicator(color = accent)
                } else if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Prévia da capa",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = zoom
                                scaleY = zoom
                                translationX = panX * 140f * (zoom - 0.5f)
                                translationY = panY * 140f * (zoom - 0.5f)
                            }
                    )
                } else {
                    Text(
                        text = "Não foi possível carregar a imagem em alta resolução.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LumePalette.Danger,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Crop, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Zoom (${String.format(java.util.Locale.US, "%.1fx", zoom)})", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.width(12.dp))
                Slider(
                    value = zoom,
                    onValueChange = { zoom = it },
                    valueRange = 1f..3f,
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                text = "Arraste a imagem para enquadrar o corte quadrado 1:1.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.weight(1f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        selectedCandidate = null
                        previewBitmap = null
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Cancelar")
                }
                Button(
                    onClick = {
                        val bmp = previewBitmap ?: return@Button
                        scope.launch {
                            isSavingCrop = true
                            val saved = searchClient.cropAndCacheBitmap(
                                source = bmp,
                                zoom = zoom,
                                panXFraction = panX,
                                panYFraction = panY,
                                filePrefix = filePrefix,
                                isArtistImage = forArtist
                            )
                            isSavingCrop = false
                            if (saved != null) {
                                onArtworkConfirmed(saved.absolutePath)
                            }
                        }
                    },
                    enabled = previewBitmap != null && !isSavingCrop,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = LumePalette.DefaultOnAccent
                    ),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (isSavingCrop) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Check, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Aplicar imagem")
                    }
                }
            }
        }
        return
    }

    // Main search screen
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(top = topInset, bottom = bottomInset)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = "Fechar busca")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (forArtist) "Buscar imagem do artista" else "Buscar capa",
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = if (googleConfigured) {
                        "Google Programmable Search + iTunes + Deezer"
                    } else {
                        "iTunes + Deezer (configure Google CSE nas Configurações para Google Imagens)"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        HorizontalDivider(color = LumePalette.Hairline)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Música, artista ou álbum...") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { runSearch(query) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = LumePalette.DefaultOnAccent
                    ),
                    modifier = Modifier.height(54.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = "Pesquisar")
                }
            }

            if (suggestions.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(suggestions) { suggestion ->
                        AssistChip(
                            onClick = {
                                query = suggestion
                                runSearch(suggestion)
                            },
                            label = { Text(suggestion, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onPickFromGallery,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Galeria", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = { showUrlInput = !showUrlInput },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Por URL", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = {
                        val encoded = URLEncoder.encode(query.ifBlank { initialQuery }, "UTF-8")
                        val intent = Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse("https://www.google.com/search?tbm=isch&q=$encoded")
                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        runCatching { context.startActivity(intent) }
                    },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Google", style = MaterialTheme.typography.labelMedium)
                }
            }

            if (showUrlInput) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        placeholder = { Text("https://.../capa.jpg") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val trimmed = urlInput.trim()
                            if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                                val direct = ArtworkCandidate(
                                    id = "url:$trimmed",
                                    title = "Imagem por URL",
                                    subtitle = trimmed,
                                    thumbnailUrl = trimmed,
                                    fullUrl = trimmed,
                                    source = com.joao.lume.data.artwork.ArtworkSearchSource.DIRECT_URL
                                )
                                selectedCandidate = direct
                                zoom = 1f
                                panX = 0f
                                panY = 0f
                                scope.launch {
                                    isLoadingBitmap = true
                                    previewBitmap = searchClient.downloadBitmap(trimmed)
                                    isLoadingBitmap = false
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accent,
                            contentColor = LumePalette.DefaultOnAccent
                        )
                    ) {
                        Text("Abrir")
                    }
                }
            }
        }

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = accent)
            }
        } else if (candidates.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = errorMessage ?: "Nenhuma imagem encontrada. Tente outro termo, importe da galeria ou cole uma URL.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(candidates, key = { it.id }) { item ->
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(1.dp, LumePalette.Hairline, RoundedCornerShape(16.dp))
                            .clickable {
                                selectedCandidate = item
                                zoom = 1f
                                panX = 0f
                                panY = 0f
                                previewBitmap = null
                                scope.launch {
                                    isLoadingBitmap = true
                                    previewBitmap = searchClient.downloadBitmap(item.fullUrl)
                                    isLoadingBitmap = false
                                }
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .background(LumePalette.SurfaceMedium)
                        ) {
                            AsyncImage(
                                model = item.thumbnailUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Text(
                                text = item.resolutionLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(6.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.Black.copy(alpha = 0.72f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${item.source.label} • ${item.subtitle}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
