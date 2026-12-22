package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ui.theme.*
import com.example.util.AdultPinStore
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers

@Composable
fun AdultPinDialog(manage: Boolean, onDismiss: () -> Unit, onSuccess: () -> Unit) {
    val context = LocalContext.current
    val account = rememberCineflixUser()
    if (account == null) {
        com.example.ui.theme.CineflixAlertDialog(onDismissRequest = onDismiss, containerColor = com.example.ui.theme.CineflixPopupSurface,
            title = { Text("Sign in required", color = Color.White) },
            text = { Text("Sign in with a verified CineFlix account before creating a PIN or unlocking 18+ content. Adults only.", color = TextSecondary) },
            confirmButton = { TextButton(onClick = onDismiss) { Text("Got it", color = Color.White) } })
        return
    }
    val accountUid = account.uid
    val store = remember(context) { AdultPinStore(context) }
    val exists = store.hasPin
    var current by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    @Composable
    fun Field(value: String, label: String, change: (String) -> Unit) {
        OutlinedTextField(
            value = value,
            onValueChange = { change(it.filter { ch -> ch in '0'..'9' }.take(4)) },
            label = { Text(label) },
            singleLine = true,
            enabled = !busy,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth()
        )
    }

    com.example.ui.theme.CineflixAlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = com.example.ui.theme.CineflixPopupSurface,
        title = { Text(if (manage) { if (exists) "Change 18+ PIN" else "Create 18+ PIN" } else "Unlock 18+", color = Color.White) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!manage && !exists) {
                    Text("Create your 4-digit PIN in My Profile first. Mature content is for adults only.", color = TextSecondary)
                } else {
                    Text(if (manage) "Your PIN protects the 18+ category on this device. Keep it private." else "Enter your 4-digit PIN. For adults only.", color = TextSecondary)
                    if (exists) Field(current, if (manage) "Current PIN" else "PIN") { current = it }
                    if (manage) {
                        Field(pin, "New PIN") { pin = it }
                        Field(confirm, "Confirm PIN") { confirm = it }
                    }
                }
                if (error.isNotEmpty()) Text(error, color = Color(0xFFFF8585))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel", color = Color.White) } },
        confirmButton = {
            if (manage || exists) Button(
                enabled = !busy && (if (manage) pin.length == 4 && confirm.length == 4 && (!exists || current.length == 4) else current.length == 4),
                onClick = {
                    if (manage && pin != confirm) { error = "PINs do not match."; return@Button }
                    busy = true
                    scope.launch {
                        val ok = withContext(Dispatchers.Default) {
                            if (manage) store.save(pin, if (exists) current else null) else store.verify(current)
                        }
                        busy = false
                        if (ok && CineflixEntryAccount.authOrNull()?.currentUser?.let { it.uid == accountUid && CineflixEntryAccount.isVerified(it) } == true) onSuccess()
                        else if (ok) error = "Sign in again to continue."
                        else error = if (store.isTemporarilyLocked()) "Too many attempts. Try again in 30 seconds." else "Incorrect PIN or unable to save."
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
            ) { Text(if (busy) "Checking…" else if (manage) "Save PIN" else "Unlock") }
        }
    )
}
