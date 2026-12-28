package com.rdnvo.pintiktok.shared

import java.net.HttpURLConnection
import java.net.URL

/**
 * Minimal Supabase REST client foundation.
 * Supply the project URL, anon key and a user access token at runtime.
 * Never embed a service_role key in an Android or desktop client.
 */
class SupabaseConfigClient(
    private val projectUrl: String,
    private val anonKey: String,
    private val accessToken: String
) {
    fun fetchConfig(profileId: String): String = request(
        "GET",
        "/rest/v1/config_profiles?id=eq.$profileId&select=config,revision",
        null
    )

    fun upsertConfig(profileId: String, configJson: String): String = request(
        "POST",
        "/rest/v1/config_profiles",
        """{"id":"$profileId","config":$configJson}""",
        "resolution=merge-duplicates,return=representation"
    )

    private fun request(method: String, path: String, body: String?, prefer: String? = null): String {
        require(projectUrl.startsWith("https://")) { "Supabase URL must use HTTPS" }
        val conn = (URL(projectUrl.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 12000
            readTimeout = 12000
            setRequestProperty("apikey", anonKey)
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Accept", "application/json")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            if (prefer != null) setRequestProperty("Prefer", prefer)
        }
        try {
            if (body != null) conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("Supabase HTTP $code: $response")
            return response
        } finally {
            conn.disconnect()
        }
    }
}
