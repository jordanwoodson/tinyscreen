package io.github.jordanwoodson.tinyscreen.chat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Renders a 6×22 Vestaboard split-flap matrix inside Vestaboard chat announcements. */
@Composable
fun VestaboardGrid(board: List<List<Int>>, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .background(Color(0xFF0A0A0B), RoundedCornerShape(6.dp))
            .border(1.dp, Color(0xFF2B2C30), RoundedCornerShape(6.dp))
            .padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        board.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                row.forEach { code ->
                    val tileColor = vestaboardColor(code)
                    val char = vestaboardChar(code)
                    Box(
                        Modifier
                            .weight(1f)
                            .aspectRatio(0.75f)
                            .background(tileColor ?: Color(0xFF1A1B1E), RoundedCornerShape(2.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (char != null) {
                            Text(
                                char,
                                color = Color(0xFFF0F0F2),
                                fontSize = 8.sp,
                                lineHeight = 8.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun vestaboardColor(code: Int): Color? = when (code) {
    63 -> Color(0xFFDA291C) // Red
    64 -> Color(0xFFFF7500) // Orange
    65 -> Color(0xFFFFB81C) // Yellow
    66 -> Color(0xFF009A44) // Green
    67 -> Color(0xFF0084D5) // Blue
    68 -> Color(0xFF712F8F) // Violet
    69 -> Color(0xFFF2F2F2) // White
    70 -> Color(0xFF111111) // Black
    else -> null
}

private fun vestaboardChar(code: Int): String? = when (code) {
    in 1..26 -> ('A' + (code - 1)).toString()
    in 27..35 -> ('1' + (code - 27)).toString()
    36 -> "0"
    37 -> "!"
    38 -> "@"
    39 -> "#"
    40 -> "$"
    41 -> "("
    42 -> ")"
    44 -> "-"
    46 -> "+"
    47 -> "&"
    48 -> "="
    49 -> ";"
    50 -> ":"
    52 -> "'"
    53 -> "\""
    54 -> "%"
    55 -> ","
    56 -> "."
    59 -> "/"
    60 -> "?"
    62 -> "°"
    else -> null
}
