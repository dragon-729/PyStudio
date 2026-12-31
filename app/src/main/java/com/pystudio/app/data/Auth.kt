package com.pystudio.app.data

import com.pystudio.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Email OTP calls, made directly to the OTP service. */
object Auth {
    private const val BASE = "https://otp-service.netlify.app/api/v1/otp"

    suspend fun call(action: String, body: JSONObject): JSONObject = withContext(Dispatchers.IO) {
        if (BuildConfig.OTP_API_KEY.isEmpty()) throw IOException("OTP_API_KEY secret was not set when this APK was built")
        val c = URL("$BASE/$action").openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 15000
            c.readTimeout = 20000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("Authorization", "Bearer ${BuildConfig.OTP_API_KEY}")
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = c.responseCode
            val text = (if (code < 400) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONObject(text) }.getOrNull()
            if (code >= 400 || json?.optBoolean("success") != true) {
                val e = json?.opt("error")
                val msg = when (e) { is JSONObject -> e.optString("message"); is String -> e; else -> "" }
                throw IOException(msg.ifBlank {
                    when (code) {
                        400 -> "Wrong or expired code. Check it and try again."
                        429 -> "Too many tries. Wait a little, then try again."
                        502 -> "The email could not be delivered. Try again."
                        else -> "OTP service error ($code)"
                    }
                })
            }
            json.optJSONObject("data") ?: JSONObject()
        } finally {
            c.disconnect()
        }
    }
}
