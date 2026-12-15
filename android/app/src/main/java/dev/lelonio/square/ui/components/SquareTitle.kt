package dev.lelonio.square.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import dev.lelonio.square.ui.theme.Ink
import dev.lelonio.square.ui.theme.Inter

@Composable
fun SquareTitle(text: String, height: Dp, modifier: Modifier = Modifier, color: Color = Ink) {
    Text(text, modifier, color = color, fontFamily = Inter, fontWeight = FontWeight.Bold,
        fontSize = with(LocalDensity.current) { (height * 1.25f).toSp() },
        letterSpacing = (-.035).em, maxLines = 1, overflow = TextOverflow.Ellipsis)
}
