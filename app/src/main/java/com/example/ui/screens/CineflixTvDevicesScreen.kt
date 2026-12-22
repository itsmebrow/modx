package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import org.json.JSONObject

internal suspend fun cineflixVerifiedToken(uid: String): String = suspendCancellableCoroutine { continuation ->
    val user = CineflixEntryAccount.authOrNull()?.currentUser
    if (!CineflixEntryAccount.isVerified(user) || user?.uid != uid) {
        continuation.resumeWithException(IllegalStateException("Sign in first"))
    } else {
        user.getIdToken(true).addOnCompleteListener { task ->
            if (!continuation.isActive) return@addOnCompleteListener
            val token = if (task.isSuccessful) task.result?.token else null
            if (token.isNullOrBlank() || CineflixEntryAccount.authOrNull()?.currentUser?.uid != uid)
                continuation.resumeWithException(IllegalStateException("Account verification unavailable"))
            else continuation.resume(token)
        }
    }
}

private data class CineflixLinkedTv(val id: String, val name: String, val linkedAt: Long)
private data class CineflixTvApproval(val id: String, val name: String, val uid: String, val selection: String)
@Composable
fun CineflixTvDevicesScreen(onBack: () -> Unit, onSignIn: () -> Unit) {
    val user = rememberCineflixUser()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var devices by remember { mutableStateOf<List<CineflixLinkedTv>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var approval by remember(user?.uid) { mutableStateOf<CineflixTvApproval?>(null) }
    var scanning by remember(user?.uid) { mutableStateOf(false) }
    var screenActive by remember { mutableStateOf(true) }
    DisposableEffect(Unit) { onDispose { screenActive = false } }
    var revoke by remember { mutableStateOf<CineflixLinkedTv?>(null) }
    suspend fun refresh(uid: String) {
        val response = TvPairingHttp.post("/v1/mobile/devices", token = cineflixVerifiedToken(uid))
        if (response.status != 200) { loaded = false; message = TvPairingHttp.message(response.status); return }
        val array = response.data.optJSONArray("devices")
        devices = buildList {
            if (array != null) for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val id = item.optString("deviceId")
                if (!TvPairingHttp.validId(id)) continue
                add(CineflixLinkedTv(id, item.optString("deviceName").ifBlank { "Android TV" }, item.optLong("linkedAt")))
            }
        }
        loaded = true
    }
    fun perform(action: suspend (String) -> Unit) {
        val uid = user?.uid ?: return
        if (busy) return
        busy = true
        scope.launch {
            try { action(uid) } catch (e: CancellationException) { throw e }
            catch (_: Exception) { message = "Connection unavailable. Try again." }
            finally { busy = false }
        }
    }
    fun resolve(selection: JSONObject) {
        if (!loaded || devices.isNotEmpty()) return
        perform { uid ->
            val response = TvPairingHttp.post("/v1/pair/resolve", selection, cineflixVerifiedToken(uid))
            val id = response.data.optString("sessionId")
            if (CineflixEntryAccount.authOrNull()?.currentUser?.uid != uid) return@perform
            if (response.status == 200 && TvPairingHttp.validId(id)) {
                approval = CineflixTvApproval(id, response.data.optString("deviceName").ifBlank { "Android TV" }, uid, selection.toString())
            } else message = TvPairingHttp.message(response.status)
        }
    }
    fun scanQr() {
        val uid = user?.uid ?: return
        if (busy || scanning || !loaded || devices.isNotEmpty()) return
        scanning = true
        message = ""
        try {
            val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
            GmsBarcodeScanning.getClient(context, options).startScan()
                .addOnSuccessListener { barcode ->
                    if (!screenActive || CineflixEntryAccount.authOrNull()?.currentUser?.uid != uid) return@addOnSuccessListener
                    scanning = false
                    val raw = barcode.rawValue.orEmpty()
                    val prefix = "cineflix-tv-pair:"
                    val id = raw.removePrefix(prefix)
                    if (raw.startsWith(prefix) && TvPairingHttp.validId(id)) resolve(JSONObject().put("method", "qr").put("sessionId", id))
                    else message = "Not a CineFlix TV sign-in QR. Scan the TV screen or enter its six-digit code."
                }
                .addOnCanceledListener { if (screenActive) { scanning = false; message = "Scan cancelled." } }
                .addOnFailureListener { if (screenActive) { scanning = false; message = "QR scanner unavailable. Enter the code instead." } }
        } catch (_: Exception) { scanning = false; message = "QR scanner unavailable. Enter the code instead." }
    }
    LaunchedEffect(user?.uid) {
        devices = emptyList(); loaded = false
        if (user != null) perform { refresh(it) }
    }
    BackHandler { onBack() }
    if (user == null) {
        Column(Modifier.fillMaxSize().background(Color.Black).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text("Sign in to link a TV", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Button(onClick = onSignIn) { Text("Sign in") }
        }
        return
    }
    approval?.let { pending ->
        val id = pending.id
        val tvName = pending.name
        com.example.ui.theme.CineflixAlertDialog(onDismissRequest = { approval = null }, title = { Text("Approve TV connection") },
            text = { Text("Device: $tvName\nTV reference: ${id.takeLast(8).uppercase()}\n\nCompare the reference on your TV before approving.") },
            confirmButton = { TextButton(onClick = {
                approval = null
                perform { uid ->
                    if (uid != pending.uid) return@perform
                    val response = TvPairingHttp.post("/v1/pair/approve", JSONObject(pending.selection).put("confirmedSessionId", id).put("confirm", true), cineflixVerifiedToken(uid))
                    message = if (response.status == 200 && response.data.optBoolean("approved")) "Approved. Finish sign-in on your TV, then refresh." else TvPairingHttp.message(response.status)
                    code = ""
                    refresh(uid)
                }
            }) { Text("Approve") } }, dismissButton = { TextButton(onClick = { approval = null }) { Text("Cancel") } })
    }
    revoke?.let { device ->
        com.example.ui.theme.CineflixAlertDialog(onDismissRequest = { revoke = null }, title = { Text("Remove TV?") }, text = { Text("${device.name} will need to sign in again.") },
            confirmButton = { TextButton(onClick = {
                revoke = null
                perform { uid ->
                    val response = TvPairingHttp.post("/v1/mobile/unlink", JSONObject().put("deviceId", device.id).put("confirm", true), cineflixVerifiedToken(uid))
                    message = if (response.status == 200 && response.data.optBoolean("revoked")) "TV removed." else TvPairingHttp.message(response.status)
                    refresh(uid)
                }
            }) { Text("Remove") } }, dismissButton = { TextButton(onClick = { revoke = null }) { Text("Cancel") } })
    }
    Column(Modifier.fillMaxSize().background(Color.Black).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Back", tint = Color.White) }
            Text("Connected devices", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = { perform { refresh(it) } }, enabled = !busy) { Icon(Icons.Filled.Refresh, "Refresh", tint = Color.White) }
        }
        Column(Modifier.fillMaxWidth().background(Color(0xFF161616), RoundedCornerShape(20.dp)).border(1.dp, Color(0xFF333333), RoundedCornerShape(20.dp)).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Filled.Tv, null, tint = Color.White, modifier = Modifier.size(52.dp))
            Text("Link your Android TV", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text("Open CineFlix on your TV. Scan its QR code or enter the 6-digit one-time sign-in code.", color = Color(0xFFAAAAAA), textAlign = TextAlign.Center, fontSize = 13.sp)
            Button(onClick = { scanQr() }, enabled = !busy && !scanning && loaded && devices.isEmpty(), modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)) {
                Icon(Icons.Filled.QrCodeScanner, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(if (scanning) "Opening scanner…" else "Scan QR code", fontWeight = FontWeight.Bold)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HorizontalDivider(Modifier.weight(1f), color = Color(0xFF383838))
                Text("OR", color = Color(0xFFAAAAAA), fontSize = 11.sp)
                HorizontalDivider(Modifier.weight(1f), color = Color(0xFF383838))
            }
            OutlinedTextField(value = code, onValueChange = { code = it.filter { ch -> ch in '0'..'9' }.take(6) }, label = { Text("TV pairing code") }, enabled = !busy, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
            OutlinedButton(onClick = { resolve(JSONObject().put("method", "code").put("code", code)) },
                enabled = !busy && !scanning && loaded && devices.isEmpty() && code.length == 6,
                modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) {
                Text("Link with code", fontWeight = FontWeight.Bold)
            }
            if (devices.isNotEmpty()) Text("Remove your linked TV before adding another.", color = Color(0xFFBBBBBB), fontSize = 12.sp)
        }
        Text(if (loaded) "Linked TVs · ${devices.size} / 1" else "Linked TVs", color = Color.White, fontWeight = FontWeight.Bold)
        if (loaded && devices.isEmpty()) Text("No TV connected", color = Color(0xFFAAAAAA))
        devices.forEach { device ->
            Row(Modifier.fillMaxWidth().background(Color(0xFF191919), RoundedCornerShape(14.dp)).padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Filled.Tv, null, tint = Color.White)
                Column(Modifier.weight(1f)) {
                    Text(device.name, color = Color.White, fontWeight = FontWeight.Bold)
                    Text("TV · ${device.id.takeLast(8).uppercase()}", color = Color(0xFFAAAAAA), fontSize = 12.sp)
                }
                TextButton(onClick = { revoke = device }, enabled = !busy) { Text("Remove", color = Color.White) }
            }
        }
        if (busy) CircularProgressIndicator(Modifier.size(24.dp), color = Color.White)
        if (message.isNotBlank()) Text(message, color = Color(0xFFBBBBBB), fontSize = 13.sp)
    }
}
