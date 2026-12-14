package com.joao.lume.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.joao.lume.ui.theme.LocalDynamicPalette
import com.joao.lume.ui.theme.LumePalette

/**
 * Guided, friction-free permission onboarding screen for READ_MEDIA_AUDIO (or READ_EXTERNAL_STORAGE).
 * Follows jorgedaweb-conversao: plain language, zero clutter, primary CTA placed at thumb reach.
 */
@Composable
fun AudioPermissionScreen(
    isPermanentlyDenied: Boolean,
    showRationale: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalDynamicPalette.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(LumePalette.PureBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(palette.accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.LibraryMusic,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(30.dp)
                )
            }

            Text(
                text = "Ouça as músicas guardadas no seu aparelho",
                style = MaterialTheme.typography.displaySmall,
                color = LumePalette.TextPrimary
            )

            Text(
                text = when {
                    isPermanentlyDenied ->
                        "O acesso aos arquivos de áudio foi bloqueado nas configurações do Android. Ative a permissão de Música e áudio para o Lume listar suas faixas locais."
                    showRationale ->
                        "Sem essa permissão, o Lume não consegue encontrar os arquivos MP3, FLAC ou M4A salvos na memória do seu celular. O Lume lê apenas áudio e não envia nada para servidores."
                    else ->
                        "O Lume lê diretamente a biblioteca de áudio do seu celular para organizar músicas, álbuns, artistas e capas sem precisar de internet."
                },
                style = MaterialTheme.typography.bodyLarge,
                color = LumePalette.TextSecondary
            )

            Text(
                text = "Privacidade local: suas músicas ficam apenas no seu aparelho.",
                style = MaterialTheme.typography.bodySmall,
                color = LumePalette.TextTertiary
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = if (isPermanentlyDenied) onOpenSettings else onRequestPermission,
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.onAccent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
            ) {
                Icon(
                    imageVector = if (isPermanentlyDenied) Icons.Rounded.Settings else Icons.Rounded.LockOpen,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.size(10.dp))
                Text(
                    text = if (isPermanentlyDenied) {
                        "Abrir configurações do aparelho"
                    } else {
                        "Permitir acesso às músicas"
                    },
                    style = MaterialTheme.typography.titleSmall
                )
            }
        }
    }
}
