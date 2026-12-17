package dev.lelonio.square.ui.player

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal object LumePlayerStyle {
    val actionInk = Color(0xFF191611)
    private val pearl = Color(0xFFFFF4DF)
    fun actionFill(accent: Color) = lerp(pearl, accent, .18f)
    val disc = 60.dp
    val smallDisc = 33.dp
    val titleSize = 22.sp
    val titleTracking = (-.65).sp
    val titleCorner = 21.dp
    val headerFilm = Color(0x990D0D12)
    val headerInset = 14.dp
    val headerPadding = 7.dp
}
