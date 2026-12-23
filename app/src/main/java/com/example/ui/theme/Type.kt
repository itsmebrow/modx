package com.example.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp

private fun compactText(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = FontFamily.Default, fontWeight = weight,
        fontSize = size.sp, lineHeight = line.sp, letterSpacing = 0.sp)

val Typography = Typography(
    titleLarge = compactText(20, 26, FontWeight.SemiBold),
    titleMedium = compactText(15, 20, FontWeight.Medium),
    titleSmall = compactText(13, 18, FontWeight.Medium),
    bodyLarge = compactText(14, 20),
    bodyMedium = compactText(13, 18),
    bodySmall = compactText(12, 16),
    labelLarge = compactText(13, 18, FontWeight.Medium),
    labelMedium = compactText(12, 16, FontWeight.Medium),
    labelSmall = compactText(11, 15, FontWeight.Medium)
)

// The indicator follows the text rather than the accessible touch target.
@Composable
fun CineflixCompactTab(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .selectable(selected = selected, onClick = onClick, role = Role.Tab)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(Modifier.width(IntrinsicSize.Max), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, color = if (selected) Color.White else TextSecondary,
                fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1)
            Spacer(Modifier.height(4.dp))
            Box(Modifier.fillMaxWidth().height(2.dp)
                .background(if (selected) Color.White else Color.Transparent))
        }
    }
}
