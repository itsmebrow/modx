package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.google.firebase.database.*
import java.net.URI

private data class CineflixNotice(val id: String, val title: String, val message: String, val url: String, val force: Boolean)

private fun parseNotice(snapshot: DataSnapshot): CineflixNotice? = runCatching {
    if (snapshot.child("enabled").getValue(Boolean::class.java) != true) return null
    val id = snapshot.child("id").getValue(String::class.java).orEmpty()
    val title = snapshot.child("title").getValue(String::class.java).orEmpty().trim()
    val message = snapshot.child("message").getValue(String::class.java).orEmpty().trim()
    val url = snapshot.child("url").getValue(String::class.java).orEmpty()
    val parsed = URI(url)
    require(id.matches(Regex("[A-Za-z0-9_-]{1,64}")) && title.isNotBlank() && title.length <= 80 &&
        message.length <= 600 && url.length <= 1500 && parsed.scheme == "https" &&
        !parsed.host.isNullOrBlank() && parsed.rawUserInfo == null && (parsed.port == -1 || parsed.port == 443))
    CineflixNotice(id,title,message,url,snapshot.child("force").getValue(Boolean::class.java) == true)
}.getOrNull()

@Composable
internal fun CineflixAnnouncement(canShow: Boolean): Boolean {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("cineflix_home_announcement", 0) }
    var latest by remember { mutableStateOf<CineflixNotice?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    var received by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(8000L)
        received = true // A slow network must not suppress other Home UI indefinitely.
    }
    DisposableEffect(Unit) {
        val ref = runCatching { FirebaseDatabase.getInstance("https://cineflix-c8515-default-rtdb.asia-southeast1.firebasedatabase.app").getReference("appAnnouncement") }.getOrNull()
        val observer = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) { latest = parseNotice(snapshot); received = true }
            override fun onCancelled(error: DatabaseError) { latest = null; received = true }
        }
        if (ref == null) received = true else ref.addValueEventListener(observer)
        onDispose { ref?.removeEventListener(observer) }
    }
    val notice = latest
    val show = remember(notice,canShow,revision) {
        canShow && notice != null && if (notice.force) prefs.getString("forced_opened_id", null) != notice.id
        else prefs.getString("last_id", null) != notice.id || System.currentTimeMillis() >= prefs.getLong("next_at",0L)
    }
    if (show && notice != null) {
        fun acknowledge(opened: Boolean) {
            if (notice.force && !opened) return
            val edit = prefs.edit()
            if (notice.force) edit.putString("forced_opened_id", notice.id)
            edit.putString("last_id", notice.id).putLong("next_at", if (opened) Long.MAX_VALUE else System.currentTimeMillis()+86400000L).apply()
            revision++
        }
        com.example.ui.theme.CineflixAlertDialog(
            onDismissRequest = { if (!notice.force) acknowledge(false) },
            properties = DialogProperties(dismissOnBackPress = !notice.force, dismissOnClickOutside = false),
            containerColor = com.example.ui.theme.CineflixPopupSurface, shape = RoundedCornerShape(26.dp),
            title = { Column { Text(if (notice.force) "IMPORTANT ANNOUNCEMENT" else "CINEFLIX ANNOUNCEMENT", color = Color(0xFFAAAAAA), fontSize = 11.sp, fontWeight = FontWeight.Bold); Spacer(Modifier.height(8.dp)); Text(notice.title, color = Color.White, fontWeight = FontWeight.Bold) } },
            text = { Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(notice.message, color = Color(0xFFDDDDDD))
                Text("Opens outside CineFlix", color = Color(0xFFAAAAAA), fontSize = 11.sp)
                Text(notice.url, color = Color(0xFFCCCCCC), fontSize = 12.sp)
                if (message.isNotBlank()) Text(message, color = Color.White)
            } },
            confirmButton = { Button(onClick = {
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(notice.url)).addCategory(Intent.CATEGORY_BROWSABLE))
                    acknowledge(true)
                } catch (_: Exception) { message = "Unable to open link" }
            }, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)) { Text("Open Link") } },
            dismissButton = { TextButton(onClick = {
                if (notice.force) (context as? Activity)?.finishAffinity() else acknowledge(false)
            }) { Text(if (notice.force) "Exit" else "Later", color = Color.White) } }
        )
    }
    return show || (canShow && !received)
}
