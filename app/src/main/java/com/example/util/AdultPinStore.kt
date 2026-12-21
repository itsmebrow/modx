package com.example.util

import android.content.Context
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Device-local category PIN. This is an app-level lock, not account recovery or age verification. */
class AdultPinStore(context: Context) {
    private val prefs = context.getSharedPreferences("cineflix_adult_pin", Context.MODE_PRIVATE)
    val hasPin: Boolean get() = prefs.contains("digest") && prefs.contains("salt")

    fun isValid(pin: String): Boolean = pin.length == 4 && pin.all { it in '0'..'9' }

    private fun digest(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 120000, 256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).encoded }
        finally { spec.clearPassword() }
    }

    fun verify(pin: String): Boolean {
        if (!hasPin || !isValid(pin)) return false
        if (System.currentTimeMillis() < prefs.getLong("lockedUntil", 0L)) return false
        val matches = runCatching {
            val salt = Base64.decode(prefs.getString("salt", "") ?: "", Base64.NO_WRAP)
            val expected = Base64.decode(prefs.getString("digest", "") ?: "", Base64.NO_WRAP)
            MessageDigest.isEqual(expected, digest(pin, salt))
        }.getOrDefault(false)
        if (matches) prefs.edit().remove("attempts").remove("lockedUntil").apply()
        else {
            val failures = prefs.getInt("attempts", 0) + 1
            val edit = prefs.edit()
            if (failures >= 5) edit.putInt("attempts", 0).putLong("lockedUntil", System.currentTimeMillis() + 30000L)
            else edit.putInt("attempts", failures)
            edit.apply()
        }
        return matches
    }

    fun isTemporarilyLocked(): Boolean = System.currentTimeMillis() < prefs.getLong("lockedUntil", 0L)

    fun save(pin: String, current: String? = null): Boolean {
        if (!isValid(pin) || (hasPin && !verify(current.orEmpty()))) return false
        return runCatching {
            val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
            prefs.edit().putString("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
                .putString("digest", Base64.encodeToString(digest(pin, salt), Base64.NO_WRAP))
                .remove("attempts").remove("lockedUntil").commit()
        }.getOrDefault(false)
    }
}
