package com.example.ui.screens

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Dedicated HTTPS client; never use the catalog client or log account credentials. */
internal object TvPairingHttp {
    private const val BASE = "https://cineflix-auth-test.shafiul1215.workers.dev"
    private val client = OkHttpClient.Builder()
        .followRedirects(false).followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .callTimeout(15, TimeUnit.SECONDS).build()
    data class Result(val status: Int, val data: JSONObject)
    suspend fun post(path: String, data: JSONObject = JSONObject(), token: String? = null): Result =
        withContext(Dispatchers.IO) {
            val request = Request.Builder().url(BASE + path)
                .header("Cache-Control","no-store")
                .post(data.toString().toRequestBody("application/json".toMediaType()))
            if (token != null) request.header("Authorization","Bearer " + token)
            client.newCall(request.build()).execute().use { response ->
                val body = response.body ?: error("Empty response")
                val source = body.source()
                if (source.request(8193L)) error("Response too large")
                val raw = source.readUtf8()
                Result(response.code, if (response.isSuccessful) JSONObject(raw) else JSONObject())
            }
        }
    fun message(status: Int): String = when(status) {
        400 -> "Request not accepted (400)."
        401 -> "Sign in again or renew the TV session (401)."
        403 -> "Account or session not eligible (403)."
        404,409 -> "Code expired or already used ($status). Generate a new code."
        429 -> "Too many requests (429). Try again later."
        503 -> "Login service unavailable (503)."
        else -> "Connection unavailable ($status). Please retry."
    }
    fun validId(value: String) = value.matches(Regex("[a-f0-9]{64}"))
}
