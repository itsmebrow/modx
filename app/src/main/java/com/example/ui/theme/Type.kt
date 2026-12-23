package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp

// Compact Material defaults. Keep Android's user-selected font scaling intact.
private val baseTypography = Typography()
private fun TextStyle.compact(size: Int, line: Int) = copy(
    fontSize = size.sp, lineHeight = line.sp, letterSpacing = 0.sp
)

val Typography = baseTypography.copy(
    headlineLarge = baseTypography.headlineLarge.compact(26, 32),
    headlineMedium = baseTypography.headlineMedium.compact(23, 29),
    headlineSmall = baseTypography.headlineSmall.compact(20, 26),
    titleLarge = baseTypography.titleLarge.compact(18, 23),
    titleMedium = baseTypography.titleMedium.compact(15, 20),
    titleSmall = baseTypography.titleSmall.compact(13, 18),
    bodyLarge = baseTypography.bodyLarge.compact(14, 20),
    bodyMedium = baseTypography.bodyMedium.compact(13, 18),
    bodySmall = baseTypography.bodySmall.compact(12, 16),
    labelLarge = baseTypography.labelLarge.compact(13, 18),
    labelMedium = baseTypography.labelMedium.compact(12, 16),
    labelSmall = baseTypography.labelSmall.compact(11, 14)
)
