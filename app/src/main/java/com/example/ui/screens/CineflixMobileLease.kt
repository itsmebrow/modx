package com.example.ui.screens

import android.content.Context
import android.os.Build
import android.util.AtomicFile
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.BuildConfig
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

/** Optional staging integration. Server owns the account lease count; guest use is separate. */
internal object CineflixMobileLease {
    private val serial = Mutex()
    val enabled: Boolean get() = BuildConfig.CINEFLIX_DEVICE_LIMITS
    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it.toInt() and 255) }
    private fun hash(s: String) = hex(MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8)))
    private fun file(context: Context, uid: String) = AtomicFile(File(context.noBackupFilesDir, "cineflix-mobile-" + hash(uid)))
    private fun secret(context: Context, uid: String): String {
        val target = file(context, uid)
        val saved = runCatching { target.readFully().toString(Charsets.UTF_8) }.getOrNull()
        if (saved != null && TvPairingHttp.validId(saved)) return saved
        val generated = hex(ByteArray(32).also { SecureRandom().nextBytes(it) })
        val stream = target.startWrite()
        try { stream.write(generated.toByteArray(Charsets.UTF_8)); target.finishWrite(stream) }
        catch (e: Exception) { target.failWrite(stream); throw e }
        return generated
    }
    suspend fun claim(context: Context, uid: String): TvPairingHttp.Result = serial.withLock {
        val key = withContext(Dispatchers.IO) { secret(context.applicationContext, uid) }
        val name = listOf(Build.BRAND, Build.MODEL).joinToString(" ").trim().take(80)
        TvPairingHttp.post("/v1/mobile/session/claim", JSONObject()
            .put("installationSecret", key).put("deviceName", name), cineflixVerifiedToken(uid))
    }
    suspend fun currentId(context: Context, uid: String): String = serial.withLock {
        withContext(Dispatchers.IO) { hash(secret(context.applicationContext, uid)) }
    }
    suspend fun list(uid: String): TvPairingHttp.Result =
        TvPairingHttp.post("/v1/mobile/session/list", token = cineflixVerifiedToken(uid))
    suspend fun revoke(uid: String, id: String): TvPairingHttp.Result =
        TvPairingHttp.post("/v1/mobile/session/revoke", JSONObject().put("deviceId", id).put("confirm", true), cineflixVerifiedToken(uid))
    suspend fun signOut(context: Context, uid: String) {
        if (enabled) serial.withLock {
            try {
                val key = withContext(Dispatchers.IO) { secret(context.applicationContext, uid) }
                val response = TvPairingHttp.post("/v1/mobile/session/release",
                    JSONObject().put("installationSecret", key), cineflixVerifiedToken(uid))
                if (response.status == 200) withContext(Dispatchers.IO) { file(context, uid).delete() }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { /* A server lease expires if offline release fails. */ }
        }
        val auth = CineflixEntryAccount.authOrNull()
        if (auth?.currentUser?.uid == uid) auth.signOut()
    }
}

private data class LinkedMobile(val id: String, val name: String)

@Composable
internal fun CineflixMobileSessionGate(onAccessLost: () -> Unit, content: @Composable () -> Unit) {
    if (!CineflixMobileLease.enabled) { content(); return }
    val account = rememberCineflixUser()
    if (account == null) { content(); return }
    key(account.uid) {
        CineflixMobileSessionContent(account.uid, onAccessLost, content)
    }
}

@Composable
private fun CineflixMobileSessionContent(uid: String, onAccessLost: () -> Unit, content: @Composable () -> Unit) {
        val context = LocalContext.current
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        val scope = rememberCoroutineScope()
        var approved by remember { mutableStateOf(false) }
        var status by remember { mutableStateOf(0) }
        var revision by remember { mutableIntStateOf(0) }
        var busy by remember { mutableStateOf(false) }
        var devices by remember { mutableStateOf<List<LinkedMobile>>(emptyList()) }
        var remove by remember { mutableStateOf<LinkedMobile?>(null) }
        var message by remember { mutableStateOf("") }

        LaunchedEffect(uid, lifecycle, revision) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    try {
                        val result = CineflixMobileLease.claim(context, uid)
                        if (CineflixEntryAccount.authOrNull()?.currentUser?.uid != uid) break
                        approved = result.status == 200 && result.data.optBoolean("accepted", false)
                        status = result.status
                        if (!approved) {
                            onAccessLost()
                            val mine = CineflixMobileLease.currentId(context, uid)
                            val listed = CineflixMobileLease.list(uid)
                            if (CineflixEntryAccount.authOrNull()?.currentUser?.uid != uid) break
                            val array = listed.data.optJSONArray("devices")
                            devices = if (listed.status != 200 || array == null) emptyList() else buildList {
                                for (i in 0 until array.length()) {
                                    val entry = array.optJSONObject(i) ?: continue
                                    val id = entry.optString("deviceId")
                                    if (TvPairingHttp.validId(id) && id != mine)
                                        add(LinkedMobile(id, entry.optString("deviceName").ifBlank { "Android phone" }))
                                }
                            }
                        } else devices = emptyList()
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) {
                        approved = false
                        status = 503
                        devices = emptyList()
                        onAccessLost()
                    }
                    delay(if (approved) 15 * 60 * 1000L else 60_000L)
                }
            }
        }
        if (approved) {
            content()
        } else {
        BackHandler { }
        Column(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding()
            .verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Connected mobiles", color = Color.White, style = MaterialTheme.typography.headlineSmall)
            Text(when(status) {
                0 -> "Checking your CineFlix account…"
                409 -> "Two phones may use this account. Remove a device to continue, or sign out."
                else -> "Could not verify your device session. Retry or continue as a guest."
            }, color = Color(0xFFCCCCCC))
            if (status == 0) CircularProgressIndicator(color = Color.White)
            devices.forEach { device ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(device.name, color = Color.White, modifier = Modifier.weight(1f))
                    TextButton(enabled = !busy, onClick = { remove = device }) { Text("Remove") }
                }
            }
            Button(enabled = !busy, onClick = { message = ""; status = 0; revision++ }, modifier = Modifier.fillMaxWidth()) { Text("Retry") }
            OutlinedButton(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    try { CineflixMobileLease.signOut(context, uid) }
                    finally { busy = false }
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("Sign out / use guest") }
            if (message.isNotBlank()) Text(message, color = Color.White)
        }
        remove?.let { device ->
            AlertDialog(onDismissRequest = { if (!busy) remove = null },
                title = { Text("Remove this mobile?") },
                text = { Text(device.name + " will need a new valid account session.") },
                confirmButton = { TextButton(enabled = !busy, onClick = {
                    remove = null
                    busy = true
                    scope.launch {
                        try {
                            val result = CineflixMobileLease.revoke(uid, device.id)
                            message = if (result.status == 200 && result.data.optBoolean("revoked", false)) "Device removed." else "Unable to remove device."
                            revision++
                        } catch (e: CancellationException) { throw e }
                        catch (_: Exception) { message = "Connection unavailable." }
                        finally { busy = false }
                    }
                }) { Text("Remove") } },
                dismissButton = { TextButton(onClick = { remove = null }) { Text("Cancel") } })
        }
        }
}
