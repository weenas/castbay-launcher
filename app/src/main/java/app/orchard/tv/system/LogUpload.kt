package app.orchard.tv.system

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/** Diagnostics leave the device only after the owner explicitly confirms the upload. */
object LogUpload {
    suspend fun send(context: Context): String = withContext(Dispatchers.IO) {
        val report = Diagnostics.report(context).toByteArray(Charsets.UTF_8)
        require(report.size <= 2 * 1024 * 1024) { "Report too large" }
        val id = "TV-${UUID.randomUUID()}"
        var failure: Exception? = null
        for (base in listOf("https://cast.weenas.com")) {
            val connection = URL("$base/api/launcher/logs").openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 10_000
                connection.readTimeout = 30_000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "text/plain; charset=utf-8")
                connection.setRequestProperty("X-Report-ID", id)
                connection.setFixedLengthStreamingMode(report.size)
                connection.outputStream.use { it.write(report) }
                check(connection.responseCode in 200..201) { "HTTP ${connection.responseCode}" }
                val response = connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
                check(response.getString("id") == id) { "Unexpected report ID" }
                return@withContext id
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                failure = e
            } finally { connection.disconnect() }
        }
        throw failure ?: IllegalStateException("Upload unavailable")
    }
}
