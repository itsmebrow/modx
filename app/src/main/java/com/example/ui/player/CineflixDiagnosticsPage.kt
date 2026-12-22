package com.example.ui.player

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONObject
import java.net.InetAddress
import java.util.Locale
import java.util.concurrent.TimeUnit

private data class DnsSample(val name: String, val ms: Long?, val result: String)
private val dnsHttp by lazy {
    OkHttpClient.Builder().connectTimeout(5, TimeUnit.SECONDS).readTimeout(5, TimeUnit.SECONDS)
        .callTimeout(8, TimeUnit.SECONDS).followRedirects(false).followSslRedirects(false).build()
}
private suspend fun compareDns(host: String): List<DnsSample> = withContext(Dispatchers.IO) {
    // No custom resolver is installed. Only this explicitly requested probe uses
    // the public resolvers, and only sends a hostname, never a media URL.
    if (!host.matches(Regex("(?i)[a-z0-9][a-z0-9.-]{0,252}")) || !host.contains('.') ||
        host.endsWith(".local", true) || host.endsWith(".localhost", true) ||
        host.endsWith(".internal", true) || host.matches(Regex("[0-9.]+"))) return@withContext emptyList()
    val out = mutableListOf<DnsSample>()
    val systemStart = SystemClock.elapsedRealtime()
    try {
        val ok = InetAddress.getAllByName(host).isNotEmpty()
        out += DnsSample("System DNS", SystemClock.elapsedRealtime() - systemStart, if (ok) "Resolved" else "No answer")
    } catch (_: Exception) {
        out += DnsSample("System DNS", SystemClock.elapsedRealtime() - systemStart, "Lookup failed")
    }
    for ((name, endpoint) in listOf("Google DoH" to "https://dns.google/resolve", "Cloudflare DoH" to "https://cloudflare-dns.com/dns-query")) {
        val start = SystemClock.elapsedRealtime()
        try {
            val url = endpoint.toHttpUrl().newBuilder().addQueryParameter("name", host).addQueryParameter("type", "A").build()
            val request = Request.Builder().url(url).header("Accept", "application/dns-json").build()
            val status = dnsHttp.newCall(request).execute().use { response ->
                if (!response.isSuccessful) "HTTP ${response.code}"
                else {
                    val src = response.body?.source()
                    if (src == null || src.request(65537L)) "Invalid response"
                    else {
                        val json = JSONObject(src.readUtf8())
                        val answers = json.optJSONArray("Answer")
                        val hasAddress = answers != null && (0 until answers.length()).any { answers.optJSONObject(it)?.optInt("type") == 1 }
                        if (json.optInt("Status", -1) == 0 && hasAddress) "Resolved (A)" else "No IPv4 answer / DNS error"
                    }
                }
            }
            out += DnsSample(name, SystemClock.elapsedRealtime() - start, status)
        } catch (_: Exception) {
            out += DnsSample(name, SystemClock.elapsedRealtime() - start, "Request failed")
        }
    }
    out
}
private fun ms(value: Long?) = value?.let { "$it ms" } ?: "Not measured"
private fun mbps(value: Long?) = value?.let { String.format(Locale.US, "%.2f Mbps", it / 1_000_000.0) } ?: "Not measured"

@Composable
internal fun CineflixDiagnosticsPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val report by CineflixPlaybackDiagnostics.report.collectAsState()
    val scope = rememberCoroutineScope()
    var dns by remember(report.host) { mutableStateOf<List<DnsSample>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    BackHandler { onBack() }
    val average = if (report.transferMs > 0) (report.transferredBytes.toDouble() * 8000.0 / report.transferMs).toLong() else null
    val rows = listOf(
        "Playback engine" to (report.engine ?: "Not measured"),
        "Selected source" to (report.sourceNumber?.let { "Source $it" } ?: "Automatic / quality selection"),
        "Media hostname" to (report.host ?: "Not measured"),
        "Quality" to (report.quality ?: "Not measured"),
        "Actual video height" to (report.actualHeight?.let { "${it}p" } ?: "Not measured"),
        "Media restarts" to report.mediaRestarts.toString(),
        "HTTP opens" to report.httpOpenCount.toString(),
        "HTTP open average" to ms(if (report.httpOpenCount > 0) report.httpOpenTotalMs / report.httpOpenCount else null),
        "HTTP open longest" to ms(report.httpOpenMaxMs.takeIf { report.httpOpenCount > 0 }),
        "HTTP open failures" to report.httpOpenFailures.toString(),
        "Media loads completed" to report.mediaLoadCount.toString(),
        "Longest media load" to ms(report.mediaLoadMaxMs.takeIf { report.mediaLoadCount > 0 }),
        "Media load errors" to report.mediaLoadErrors.toString(),
        "Last load error type" to (report.lastLoadErrorType ?: "None recorded"),
        "Source resolution" to ms(report.sourceMs),
        "Source available" to (report.sourceAvailable?.let { if (it) "Yes" else "No" } ?: "Not measured"),
        "Player first frame" to ms(report.firstFrameMs),
        "Media transfer rate" to mbps(average),
        "Bandwidth estimate" to mbps(report.bitrateBps),
        "Rebuffer events" to (if (report.firstFrameMs == null) "Not measured" else report.rebufferCount.toString()),
        "Rebuffer time" to (if (report.firstFrameMs == null) "Not measured" else ms(report.rebufferMs)),
        "Dropped video frames" to (if (report.firstFrameMs == null) "Not measured" else report.droppedFrames.toString()),
        "Last playback error" to (report.error ?: "None recorded")
    )
    val dnsRows = dns.map { it.name to "${ms(it.ms)} · ${it.result}" }
    Column(Modifier.fillMaxSize().background(Color(0xFF080808)).systemBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Back", tint = Color.White) }
            Text("Playback Diagnostics", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 22.sp)
        }
        Text("Play a video, then return here to inspect the latest playback attempt. No background speed test or remote report upload.", color = Color(0xFFAAAAAA), fontSize = 13.sp)
        Column(Modifier.fillMaxWidth().background(Color(0xFF171717), RoundedCornerShape(16.dp)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)) {
            rows.forEach { (name, value) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(name, color = Color(0xFFBBBBBB), modifier = Modifier.weight(1f), fontSize = 13.sp)
                    Text(value, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        Text("DNS comparison", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text("Run after playing a video. The comparison sends only its server hostname to Google and Cloudflare. HTTPS test times include connection overhead; system DNS may be cached. DNS settings are not changed.", color = Color(0xFFAAAAAA), fontSize = 13.sp)
        Button(enabled = !busy && !report.host.isNullOrBlank(), onClick = {
            val host = report.host
            if (host != null) {
                busy = true
                notice = ""
                scope.launch {
                    try {
                        dns = compareDns(host)
                        if (dns.isEmpty()) notice = "No eligible DNS hostname to compare."
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { notice = "DNS test failed." }
                    finally { busy = false }
                }
            }
        }, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black), modifier = Modifier.fillMaxWidth()) {
            Text(if (busy) "Testing…" else "Compare DNS", fontWeight = FontWeight.Bold)
        }
        dnsRows.forEach { (name, value) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(name, color = Color(0xFFBBBBBB), modifier = Modifier.weight(1f), fontSize = 13.sp)
                Text(value, color = Color.White, fontSize = 13.sp)
            }
        }
        if (notice.isNotBlank()) Text(notice, color = Color(0xFFBBBBBB), fontSize = 13.sp)
        OutlinedButton(onClick = {
            val text = (rows + dnsRows).joinToString("\n") { "${it.first}: ${it.second}" }
            (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                ?.setPrimaryClip(ClipData.newPlainText("Playback diagnostics", text))
            notice = "Report copied."
        }, modifier = Modifier.fillMaxWidth()) { Text("Copy report", color = Color.White) }
        Text("Latest playback request • HTTP open includes connection and response headers, not separate DNS/TLS timing • media loads can include cache • preview HTTP opens may be included • seek buffering excluded where detected", color = Color(0xFF888888), fontSize = 12.sp)
    }
}
