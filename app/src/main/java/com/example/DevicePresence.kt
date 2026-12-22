package com.example

import android.app.Application
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener

/** Foreground presence and installation statistics. Each anonymous installation writes only its own timestamp. */
internal object DevicePresence : DefaultLifecycleObserver {
    private const val URL = "https://cineflix-c8515-default-rtdb.asia-southeast1.firebasedatabase.app"
    private const val INTERVAL = 25_000L
    private const val STATS_INTERVAL = 300_000L
    private const val RETRY = 60_000L
    private lateinit var app: Application
    private val handler = Handler(Looper.getMainLooper())
    private var foreground = false
    private var running = false
    private var signingIn = false
    private var generation = 0
    private var connectionGeneration = 0
    private var connected = false
    private var armed = false
    private var pendingWrite = false
    private var statsReady = false
    private var statsPending = false
    private var lastStatsAt: Long? = null
    private var stats: DatabaseReference? = null
    private var database: FirebaseDatabase? = null
    private var connection: DatabaseReference? = null
    private var listener: ValueEventListener? = null
    private var record: DatabaseReference? = null
    private val retry = Runnable { if (running && record == null) authenticate() }
    private val heartbeat = object : Runnable {
        override fun run() {
            if (!running || !connected) return
            if (armed) send() else arm()
            handler.postDelayed(this, INTERVAL)
        }
    }

    private fun prefs(context: Context) = context.applicationContext
        .getSharedPreferences("cineflix_presence_privacy", Context.MODE_PRIVATE)
    fun hasChoice(context: Context): Boolean = true
    fun enabled(context: Context): Boolean = true
    fun historyEnabled(context: Context): Boolean = true

    fun setHistoryEnabled(context: Context, allowed: Boolean) {
        prefs(context).edit().putBoolean("history_disclosed", true).apply()
        if (::app.isInitialized && running && connected) updateStats()
    }

    fun install(application: Application) {
        app = application
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit()
            .putBoolean("enabled", true)
            .putBoolean("history_disclosed", true)
            .apply()
        if (::app.isInitialized) reconcile()
    }

    override fun onStart(owner: LifecycleOwner) {
        foreground = true
        reconcile()
    }

    override fun onStop(owner: LifecycleOwner) {
        foreground = false
        reconcile()
    }

    private fun reconcile() {
        val shouldRun = foreground && enabled(app)
        if (shouldRun && !running) {
            running = true
            generation++
            authenticate()
        } else if (!shouldRun && running) stop()
    }

    private fun authenticate() {
        if (!running || signingIn || record != null) return
        handler.removeCallbacks(retry)
        try {
            val auth = FirebaseAuth.getInstance()
            val existing = auth.currentUser
            if (existing != null && existing.isAnonymous) {
                connect(existing.uid)
                return
            }
            if (existing != null) { handler.postDelayed(retry, RETRY); return }
            signingIn = true
            auth.signInAnonymously().addOnCompleteListener { task ->
                signingIn = false
                if (!running) return@addOnCompleteListener
                val user = task.resultIfSuccessful()
                if (user != null && user.isAnonymous) connect(user.uid)
                else handler.postDelayed(retry, RETRY)
            }
        } catch (_: Exception) {
            signingIn = false
            if (running) handler.postDelayed(retry, RETRY)
        }
    }

    private fun com.google.android.gms.tasks.Task<com.google.firebase.auth.AuthResult>.resultIfSuccessful() =
        if (isSuccessful) result?.user else null

    private fun connect(uid: String) {
        if (!running || record != null) return
        val epoch = generation
        try {
            val db = FirebaseDatabase.getInstance(URL)
            database = db
            record = db.reference.child("presence").child(uid)
            stats = db.reference.child("installations").child(uid)
            val ref = db.getReference(".info/connected")
            connection = ref
            val observer = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    if (!running || epoch != generation) return
                    connected = snapshot.getValue(Boolean::class.java) == true
                    connectionGeneration++
                    armed = false
                    pendingWrite = false
                    statsReady = false
                    statsPending = false
                    lastStatsAt = null
                    handler.removeCallbacks(heartbeat)
                    if (connected) {
                        arm()
                        handler.postDelayed(heartbeat, INTERVAL)
                    }
                }
                override fun onCancelled(error: DatabaseError) {
                    if (!running || epoch != generation) return
                    disconnect()
                    handler.postDelayed(retry, RETRY)
                }
            }
            listener = observer
            ref.addValueEventListener(observer)
        } catch (_: Exception) {
            disconnect()
            if (running) handler.postDelayed(retry, RETRY)
        }
    }

    private fun arm() {
        val ref = record ?: return
        if (!running || !connected) return
        val epoch = generation
        val link = connectionGeneration
        ref.onDisconnect().removeValue().addOnCompleteListener { result ->
            if (!running || !connected || generation != epoch || connectionGeneration != link) return@addOnCompleteListener
            armed = result.isSuccessful
            if (armed) send()
        }
    }

    private fun send() {
        val ref = record ?: return
        if (!running || !connected || !armed || pendingWrite) return
        pendingWrite = true
        val epoch = generation
        val link = connectionGeneration
        ref.setValue(ServerValue.TIMESTAMP).addOnCompleteListener {
            if (epoch == generation && link == connectionGeneration) pendingWrite = false
        }
        if (historyEnabled(app)) updateStats()
    }

    private fun updateStats() {
        val ref = stats ?: return
        if (!running || !connected || statsPending || !historyEnabled(app)) return
        val elapsed = SystemClock.elapsedRealtime()
        if (lastStatsAt?.let { elapsed - it < STATS_INTERVAL } == true) return
        val epoch = generation
        val link = connectionGeneration
        fun valid() = running && connected && epoch == generation && link == connectionGeneration
        statsPending = true
        if (statsReady) {
            ref.child("lastSeen").setValue(ServerValue.TIMESTAMP).addOnCompleteListener { result ->
                if (valid()) {
                    statsPending = false
                    if (result.isSuccessful) lastStatsAt = SystemClock.elapsedRealtime()
                    else statsReady = false
                }
            }
        } else {
            ref.get().addOnCompleteListener { result ->
                if (!valid()) return@addOnCompleteListener
                if (!result.isSuccessful || !historyEnabled(app)) {
                    statsPending = false
                    return@addOnCompleteListener
                }
                val fields = mutableMapOf<String, Any>("lastSeen" to ServerValue.TIMESTAMP)
                if (result.result?.child("firstSeen")?.exists() != true) fields["firstSeen"] = ServerValue.TIMESTAMP
                ref.updateChildren(fields).addOnCompleteListener { write ->
                    if (valid()) {
                        statsPending = false
                        statsReady = write.isSuccessful
                        if (write.isSuccessful) lastStatsAt = SystemClock.elapsedRealtime()
                    }
                }
            }
        }
    }

    private fun disconnect() {
        handler.removeCallbacks(heartbeat)
        val observer = listener
        if (observer != null) connection?.removeEventListener(observer)
        listener = null
        connection = null
        // Remove only this installation's presence. Never disconnect the shared RTDB
        // client or purge unrelated pending writes (e.g. announcements).
        val ownPresence = record
        record = null
        if (ownPresence != null) runCatching { ownPresence.removeValue() }
        stats = null
        statsReady = false
        statsPending = false
        lastStatsAt = null
        connected = false
        armed = false
        pendingWrite = false
        connectionGeneration++
        database = null
    }

    private fun stop() {
        running = false
        generation++
        handler.removeCallbacks(retry)
        disconnect()
    }
}