package com.example.debug

import android.os.SystemClock
import android.util.Log
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import com.example.BuildConfig
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.Response
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.ArrayDeque
import java.util.IdentityHashMap

/** Passive debug timing only. Does not record URLs, headers, credentials or request bodies. */
object PlaybackDiagnostics {
    private val events = ArrayDeque<String>()
    private val startedAt = SystemClock.elapsedRealtime()

    @Synchronized
    fun record(message: String) {
        if (!BuildConfig.DEBUG) return
        while (events.size >= 160) events.removeFirst()
        val line = "${SystemClock.elapsedRealtime() - startedAt} ms | $message"
        events.addLast(line)
        Log.d("PlaybackDiagnostics", line)
    }

    @Synchronized
    fun report(): String = buildString {
        appendLine("CineFlix playback performance test")
        appendLine("Passive recent timings, not an active server benchmark")
        events.forEach { appendLine(it) }
    }

    fun networkEvents(): EventListener.Factory = EventListener.Factory {
        object : EventListener() {
            private var start = 0L
            private var dns = 0L
            private var connect = 0L
            private var dnsMs = 0L
            private var connectMs = 0L
            private var headersMs = -1L
            private var status = 0
            override fun callStart(call: Call) { start = SystemClock.elapsedRealtime() }
            override fun dnsStart(call: Call, domainName: String) { dns = SystemClock.elapsedRealtime() }
            override fun dnsEnd(call: Call, domainName: String, inetAddressList: List<InetAddress>) {
                dnsMs += SystemClock.elapsedRealtime() - dns
            }
            override fun connectStart(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy) {
                connect = SystemClock.elapsedRealtime()
            }
            override fun connectEnd(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy, protocol: okhttp3.Protocol?) {
                connectMs += SystemClock.elapsedRealtime() - connect
            }
            override fun responseHeadersEnd(call: Call, response: Response) {
                headersMs = SystemClock.elapsedRealtime() - start
                status = response.code
            }
            override fun callEnd(call: Call) {
                record("API ${call.request().url.host}: HTTP $status total=${SystemClock.elapsedRealtime() - start}ms dns=${dnsMs}ms connect=${connectMs}ms headers=${headersMs}ms")
            }
            override fun callFailed(call: Call, ioe: IOException) {
                record("API ${call.request().url.host}: ${ioe.javaClass.simpleName} after ${SystemClock.elapsedRealtime() - start}ms")
            }
        }
    }

    private data class Transfer(val start: Long, val host: String, var first: Long = -1L, var bytes: Long = 0L)

    @androidx.media3.common.util.UnstableApi
    fun mediaTransferListener(): TransferListener = object : TransferListener {
        private val active = IdentityHashMap<DataSource, Transfer>()
        @Synchronized
        override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {
            if (isNetwork) active[source] = Transfer(SystemClock.elapsedRealtime(), dataSpec.uri.host ?: "unknown")
        }
        @Synchronized
        override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {
            if (!isNetwork) return
            val t = active[source] ?: return
            record("Media open ${t.host}: ${SystemClock.elapsedRealtime() - t.start}ms")
        }
        @Synchronized
        override fun onBytesTransferred(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean, bytesTransferred: Int) {
            if (!isNetwork) return
            val t = active[source] ?: return
            if (t.first < 0L) {
                t.first = SystemClock.elapsedRealtime()
                record("Media first byte ${t.host}: ${t.first - t.start}ms")
            }
            t.bytes += bytesTransferred
        }
        @Synchronized
        override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {
            if (!isNetwork) return
            val t = active.remove(source) ?: return
            val duration = (SystemClock.elapsedRealtime() - t.start).coerceAtLeast(1L)
            val mbps = t.bytes * 8.0 / duration / 1000.0
            record("Media transfer ${t.host}: ${t.bytes} bytes, ${duration}ms, avg ${String.format(java.util.Locale.US, "%.2f", mbps)} Mbps")
        }
    }
}
