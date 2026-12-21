package com.example.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.SystemClock
import android.util.Log
import com.example.data.preferences.PreferencesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import java.io.File
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

enum class DohProviderOption(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val url: String,
    val bootstrapIps: List<String>
) {
    AUTO(
        id = PreferencesManager.DOH_AUTO,
        displayName = "Automatic (Recommended)",
        subtitle = "Choose a fast, reliable encrypted DNS automatically",
        url = "",
        bootstrapIps = emptyList()
    ),
    OFF(
        id = PreferencesManager.DOH_OFF,
        displayName = "Off (System DNS)",
        subtitle = "Use device/ISP default DNS",
        url = "",
        bootstrapIps = emptyList()
    ),
    CLOUDFLARE(
        id = PreferencesManager.DOH_CLOUDFLARE,
        displayName = "Cloudflare (1.1.1.1)",
        subtitle = "Fast & privacy-focused",
        url = "https://1.1.1.1/dns-query",
        bootstrapIps = listOf("1.1.1.1", "1.0.0.1")
    ),
    GOOGLE(
        id = PreferencesManager.DOH_GOOGLE,
        displayName = "Google (8.8.8.8)",
        subtitle = "Reliable global public DNS",
        url = "https://dns.google/dns-query",
        bootstrapIps = listOf("8.8.8.8", "8.8.4.4")
    ),
    ADGUARD(
        id = PreferencesManager.DOH_ADGUARD,
        displayName = "AdGuard DNS",
        subtitle = "Encrypted DNS with ad blocking",
        url = "https://dns.adguard-dns.com/dns-query",
        bootstrapIps = listOf("94.140.14.14", "94.140.15.15")
    ),
    QUAD9(
        id = PreferencesManager.DOH_QUAD9,
        displayName = "Quad9 (9.9.9.9)",
        subtitle = "Security & malware blocking",
        url = "https://dns.quad9.net/dns-query",
        bootstrapIps = listOf("9.9.9.9", "149.112.112.112")
    ),
    CUSTOM(
        id = PreferencesManager.DOH_CUSTOM,
        displayName = "Custom DoH",
        subtitle = "Enter your own DNS-over-HTTPS URL",
        url = "",
        bootstrapIps = emptyList()
    );

    companion object {
        fun fromId(id: String?): DohProviderOption {
            return entries.firstOrNull { it.id == id } ?: OFF
        }
    }
}

/**
 * Shared OkHttp Dns implementation supporting DNS-over-HTTPS (DoH) with
 * bootstrap IPs, disk cache, connection-pool eviction on switch, and
 * automatic System DNS fallback for local/private hosts or transient errors.
 */
object AppDohDns : Dns {
    private const val TAG = "AppDohDns"

    private const val AUTO_INTERVAL_MS = 6 * 60 * 60 * 1000L
    private const val RETRY_INTERVAL_MS = 5 * 60 * 1000L
    private val autoCandidates = listOf(DohProviderOption.CLOUDFLARE, DohProviderOption.GOOGLE)
    private val testHosts = listOf("api6.aoneroom.com", "image.tmdb.org")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val registeredPools = CopyOnWriteArrayList<ConnectionPool>()
    private val _effectiveProvider = MutableStateFlow(DohProviderOption.CLOUDFLARE)
    val effectiveProvider = _effectiveProvider.asStateFlow()

    @Volatile private var appContext: Context? = null
    @Volatile private var configuredProvider = DohProviderOption.AUTO
    @Volatile private var activeProvider = DohProviderOption.CLOUDFLARE
    @Volatile private var customUrl = ""
    private val resolvers = mutableMapOf<String, DnsOverHttps>()
    private var sharedCache: Cache? = null
    private var autoJob: Job? = null
    private var generation = 0
    private var foreground = false
    private var callback: ConnectivityManager.NetworkCallback? = null
    private var lastNetworkKey = ""
    private var lastAttemptElapsed = 0L
    @Volatile private var systemFallbackUntil = 0L

    private fun autoPrefs() = appContext?.getSharedPreferences("cineflix_auto_dns", Context.MODE_PRIVATE)

    @Synchronized
    fun init(context: Context) {
        if (appContext == null) appContext = context.applicationContext
        reload(PreferencesManager(context.applicationContext))
    }

    @Synchronized
    fun reload(prefs: PreferencesManager) {
        val selected = DohProviderOption.fromId(prefs.dohProvider)
        val nextCustom = prefs.dohCustomUrl.trim()
        val changed = selected != configuredProvider || nextCustom != customUrl
        configuredProvider = selected
        customUrl = nextCustom
        if (changed) {
            generation++
            autoJob?.cancel()
            autoJob = null
            lastAttemptElapsed = 0L
            systemFallbackUntil = 0L
            resolvers.clear()
        }
        val cached = DohProviderOption.fromId(autoPrefs()?.getString("provider", null))
        val next = if (selected == DohProviderOption.AUTO) cached.takeIf { it in autoCandidates } ?: DohProviderOption.CLOUDFLARE else selected
        applyEffective(next, evictIdle = changed)
        if (foreground && selected == DohProviderOption.AUTO) scheduleAutoCheck()
    }

    @Synchronized
    private fun applyEffective(provider: DohProviderOption, evictIdle: Boolean = false) {
        activeProvider = provider
        _effectiveProvider.value = provider
        if (evictIdle) registeredPools.forEach { pool -> runCatching { pool.evictAll() } }
    }

    private fun manager(): ConnectivityManager? =
        appContext?.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private fun networkKey(): String? {
        return try {
            val cm = manager() ?: return null
            cm.activeNetwork?.toString()
        } catch (_: Exception) { null }
    }

    @Synchronized
    fun startAutoMonitoring() {
        foreground = true
        if (callback == null) {
            val listener = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) { scheduleAutoCheck() }
                override fun onLost(network: Network) { scheduleAutoCheck() }
            }
            try {
                manager()?.registerDefaultNetworkCallback(listener)
                callback = listener
            } catch (_: Exception) { }
        }
        scheduleAutoCheck()
    }

    @Synchronized
    fun stopAutoMonitoring() {
        foreground = false
        generation++
        autoJob?.cancel()
        autoJob = null
        callback?.let { listener -> runCatching { manager()?.unregisterNetworkCallback(listener) } }
        callback = null
    }

    @Synchronized
    private fun scheduleAutoCheck() {
        if (!foreground || configuredProvider != DohProviderOption.AUTO) return
        val key = networkKey() ?: return
        val saved = autoPrefs()
        val now = System.currentTimeMillis()
        val checkedAt = saved?.getLong("checked_at", 0L) ?: 0L
        if (saved?.getString("network", "") == key && now - checkedAt in 0 until AUTO_INTERVAL_MS) return
        val elapsed = SystemClock.elapsedRealtime()
        if (key == lastNetworkKey && lastAttemptElapsed != 0L && elapsed - lastAttemptElapsed < RETRY_INTERVAL_MS) return
        if (autoJob?.isActive == true && key == lastNetworkKey) return
        autoJob?.cancel()
        if (lastNetworkKey != key) systemFallbackUntil = 0L
        lastNetworkKey = key
        val ticket = ++generation
        autoJob = scope.launch {
            delay(1200)
            synchronized(this@AppDohDns) {
                if (ticket != generation || !foreground || configuredProvider != DohProviderOption.AUTO) return@launch
                lastAttemptElapsed = SystemClock.elapsedRealtime()
            }
            val results = autoCandidates.map { provider ->
                async { provider to benchmarkSingleDoh(provider.url, provider.bootstrapIps, testHosts) }
            }.awaitAll().toMap()
            synchronized(this@AppDohDns) {
                if (ticket != generation || !foreground || configuredProvider != DohProviderOption.AUTO || networkKey() != key) return@launch
                val best = results.filterValues { it != null }.minByOrNull { it.value!! }?.key ?: return@launch
                val currentMs = results[activeProvider]
                val bestMs = results[best]!!
                // Avoid unnecessary changes for small latency differences.
                val winner = if (currentMs != null && currentMs <= bestMs + 20) activeProvider else best
                systemFallbackUntil = 0L
                applyEffective(winner)
                saved?.edit()?.putString("provider", winner.id)?.putString("network", key)?.putLong("checked_at", System.currentTimeMillis())?.apply()
            }
        }
    }

    fun registerConnectionPool(pool: ConnectionPool): ConnectionPool {
        registeredPools.addIfAbsent(pool)
        return pool
    }

    @Synchronized
    private fun resolver(provider: DohProviderOption): DnsOverHttps? {
        if (provider == DohProviderOption.OFF || provider == DohProviderOption.AUTO) return null
        val url = if (provider == DohProviderOption.CUSTOM) customUrl else provider.url
        if (!url.startsWith("https://", true)) return null
        val key = "${provider.id}_$url"
        resolvers[key]?.let { return it }
        return try {
            val context = appContext ?: return null
            val cache = sharedCache ?: Cache(File(context.cacheDir, "dns_cache"), 5L * 1024 * 1024).also { sharedCache = it }
            val client = OkHttpClient.Builder()
                .cache(cache)
                .connectTimeout(3, TimeUnit.SECONDS)
                .readTimeout(3, TimeUnit.SECONDS)
                .callTimeout(4, TimeUnit.SECONDS)
                .build()
            val builder = DnsOverHttps.Builder().client(client).url(url.toHttpUrl())
            if (provider.bootstrapIps.isNotEmpty()) builder.bootstrapDnsHosts(provider.bootstrapIps.map { InetAddress.getByName(it) })
            builder.build().also { resolvers[key] = it }
        } catch (e: Exception) {
            Log.w(TAG, "DNS initialization failed: ${provider.displayName}")
            null
        }
    }

    override fun lookup(hostname: String): List<InetAddress> {
        if (isIpOrLocalHost(hostname.trim())) return Dns.SYSTEM.lookup(hostname)
        if (configuredProvider == DohProviderOption.AUTO && SystemClock.elapsedRealtime() < systemFallbackUntil) return Dns.SYSTEM.lookup(hostname)
        val primary = activeProvider
        val doh = resolver(primary) ?: return Dns.SYSTEM.lookup(hostname)
        try {
            val result = doh.lookup(hostname)
            if (activeProvider == primary) _effectiveProvider.value = primary
            return result
        } catch (e: Exception) {
            // An explicit negative DNS answer is not a network outage.
            if (e is UnknownHostException && e.message?.contains("NXDOMAIN", ignoreCase = true) == true) throw e
            if (configuredProvider == DohProviderOption.AUTO) {
                val alternate = autoCandidates.firstOrNull { it != primary }
                val backup = alternate?.let { resolver(it) }
                if (alternate != null && backup != null) {
                    try {
                        val answer = backup.lookup(hostname)
                        synchronized(this) {
                            if (configuredProvider == DohProviderOption.AUTO && activeProvider == primary) {
                                systemFallbackUntil = 0L
                                generation++
                                autoJob?.cancel()
                                autoJob = null
                                applyEffective(alternate)
                                autoPrefs()?.edit()?.putString("provider", alternate.id)?.remove("checked_at")?.apply()
                            }
                        }
                        return answer
                    } catch (failure: Exception) {
                        if (failure is UnknownHostException && failure.message?.contains("NXDOMAIN", true) == true) throw failure
                    }
                }
            }
            if (configuredProvider == DohProviderOption.AUTO) {
                systemFallbackUntil = SystemClock.elapsedRealtime() + 60_000L
                _effectiveProvider.value = DohProviderOption.OFF
            }
            return Dns.SYSTEM.lookup(hostname)
        }
    }

    private fun isIpOrLocalHost(host: String): Boolean {
        if (host.isEmpty()) return true
        val lower = host.lowercase()
        if (lower == "localhost" || lower.endsWith(".local") || !lower.contains('.')) return true
        if (lower.contains(':') || lower.all { it.isDigit() || it == '.' }) return true
        return false
    }

    /**
     * Benchmarks System DNS and all DoH providers concurrently from the user's network.
     * Returns a map of providerId -> latency in ms (null if unreachable/failed).
     */
    suspend fun benchmarkProviders(customUrlInput: String = ""): Map<String, Long?> = withContext(Dispatchers.IO) {
        DohProviderOption.entries.filter { it != DohProviderOption.AUTO }.map { option ->
            async {
                val latency = try {
                    when (option) {
                        DohProviderOption.OFF -> {
                            val start = System.nanoTime()
                            val resolved = testHosts.all { Dns.SYSTEM.lookup(it).isNotEmpty() }
                            if (resolved) ((System.nanoTime() - start) / 1_000_000L / testHosts.size).coerceAtLeast(1L) else null
                        }
                        DohProviderOption.CUSTOM -> if (customUrlInput.startsWith("https://", true)) benchmarkSingleDoh(customUrlInput.trim(), emptyList(), testHosts) else null
                        DohProviderOption.AUTO -> null
                        else -> benchmarkSingleDoh(option.url, option.bootstrapIps, testHosts)
                    }
                } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
                option.id to latency
            }
        }.awaitAll().toMap()
    }

    private fun benchmarkSingleDoh(url: String, bootstrapIps: List<String>, hosts: List<String>): Long? {
        val client = OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .callTimeout(4, TimeUnit.SECONDS)
            .build()
        return try {
            val builder = DnsOverHttps.Builder().client(client).url(url.toHttpUrl())
            if (bootstrapIps.isNotEmpty()) builder.bootstrapDnsHosts(bootstrapIps.map { InetAddress.getByName(it) })
            val doh = builder.build()
            val times = hosts.map { host ->
                val start = System.nanoTime()
                if (doh.lookup(host).isEmpty()) return null
                ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
            }
            times.average().toLong().coerceAtLeast(1L)
        } catch (_: Exception) {
            null
        } finally {
            client.connectionPool.evictAll()
            client.dispatcher.executorService.shutdown()
        }
    }
}
