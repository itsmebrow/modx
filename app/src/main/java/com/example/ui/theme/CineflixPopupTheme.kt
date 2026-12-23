package com.example.ui.theme

import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties

val CineflixPopupSurface = Color(0xFF202024)
val CineflixPopupBorder = Color.White.copy(alpha = 0.14f)

/**
 * Shared CineFlix confirmation popup styling. The caller owns dismissal rules,
 * controls, validation, and all actions (including forced update notices).
 */
@Composable
fun CineflixAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    shape: Shape = RoundedCornerShape(18.dp),
    containerColor: Color = CineflixPopupSurface,
    iconContentColor: Color = Color.White,
    titleContentColor: Color = Color.White,
    textContentColor: Color = Color(0xFFD0D0D5),
    tonalElevation: Dp = 0.dp,
    properties: DialogProperties = DialogProperties()
) {
    MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(
        primary = Color.White,
        onPrimary = Color.Black,
        surface = CineflixPopupSurface,
        onSurface = Color.White
    )) {
        AlertDialog(
            onDismissRequest = onDismissRequest,
            confirmButton = confirmButton,
            dismissButton = dismissButton,
            icon = icon,
            title = title,
            text = text,
            modifier = modifier.border(0.75.dp, CineflixPopupBorder, shape),
            shape = shape,
            containerColor = containerColor,
            iconContentColor = iconContentColor,
            titleContentColor = titleContentColor,
            textContentColor = textContentColor,
            tonalElevation = tonalElevation,
            properties = properties
        )
    }
}
