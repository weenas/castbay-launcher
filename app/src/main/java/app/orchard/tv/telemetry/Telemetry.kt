package app.orchard.tv.telemetry

import android.content.Context
import android.os.Build
import app.orchard.tv.BuildConfig
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.io.File
import java.time.LocalDate
import java.util.Locale
import java.util.UUID

/** Minimal anonymous environment telemetry. No account, serial number, IP, or network identifiers. */
object Telemetry {
    private const val PREFS = "tv_telemetry"
    private const val KEY_INSTALL_ID = "installation_id"
    private const val KEY_VERSION = "last_reported_version_code"
    private const val KEY_DAY = "last_reported_local_day"
    private const val KEY_ENABLED = "collection_enabled"
    private const val ENDPOINT = "https://cast.weenas.com/api/launcher/telemetry"
    private const val CRASH_ENDPOINT = "https://cast.weenas.com/api/launcher/logs"

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        val app = context.applicationContext
        prefs(app).edit().putBoolean(KEY_ENABLED, enabled).apply()
        if (!enabled) {
            prefs(app).edit().remove(KEY_INSTALL_ID).remove(KEY_VERSION).remove(KEY_DAY).apply()
            crashFile(app).delete()
        }
    }

    /** A new opt-in must send immediately even when the retained daily marker predates this service. */
    fun reportAfterConsent(context: Context) {
        val app = context.applicationContext
        if (!isEnabled(app)) return
        prefs(app).edit().remove(KEY_VERSION).remove(KEY_DAY).commit()
        reportOnHome(app)
    }

    private enum class Reason(val wireValue: String) {
        FIRST_RUN("first_run"), VERSION_CHANGE("version_change"), DAILY("daily")
    }

    /** Called when Home returns to the foreground. Network I/O and retryable state are caller-owned. */
    @Synchronized
    fun reportOnHome(context: Context) {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!isEnabled(app)) return
        val installationId = prefs.getString(KEY_INSTALL_ID, null) ?: UUID.randomUUID().toString().also {
            prefs.edit().putString(KEY_INSTALL_ID, it).commit()
        }
        val today = LocalDate.now().toString()
        val previousVersion = if (prefs.contains(KEY_VERSION)) prefs.getInt(KEY_VERSION, -1) else null
        val reason = when {
            previousVersion == null -> Reason.FIRST_RUN
            previousVersion != BuildConfig.VERSION_CODE -> Reason.VERSION_CHANGE
            prefs.getString(KEY_DAY, null) != today -> Reason.DAILY
            else -> return
        }

        val locale = Locale.getDefault()
        val metrics = app.resources.displayMetrics
        val longSide = maxOf(metrics.widthPixels, metrics.heightPixels)
        val shortSide = minOf(metrics.widthPixels, metrics.heightPixels)
        val payload = JSONObject()
            .put("installation_id", installationId)
            .put("reason", reason.wireValue)
            .put("app_version", BuildConfig.VERSION_NAME.take(64))
            .put("version_code", BuildConfig.VERSION_CODE)
            .put("android_version", Build.VERSION.RELEASE.orEmpty().ifBlank { "unknown" }.take(32))
            .put("api_level", Build.VERSION.SDK_INT)
            .put("manufacturer", Build.MANUFACTURER.orEmpty().ifBlank { "unknown" }.take(64))
            .put("model", Build.MODEL.orEmpty().ifBlank { "unknown" }.take(96))
            .put("screen_class", screenClass(longSide, shortSide))
            .put("language", locale.language.take(16))
            .put("region", locale.country.take(2).uppercase(Locale.ROOT))
            .put("local_day", today)

        // A failed request leaves these markers unchanged so the same event is retried at next Home.
        val accepted = runCatching { post(payload) }.getOrDefault(false)
        if (accepted) {
            prefs.edit()
                .putInt(KEY_VERSION, BuildConfig.VERSION_CODE)
                .putString(KEY_DAY, today)
                .apply()
        }
    }

    /** Keep one message-free crash stack locally until an opted-in upload succeeds. */
    fun captureCrash(context: Context, error: Throwable) {
        val app = context.applicationContext
        val frames = buildString {
            append("CastBay Launcher crash report\n")
            append("Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n")
            append("Android API: ${Build.VERSION.SDK_INT}\n")
            var current: Throwable? = error
            var causes = 0
            while (current != null && causes++ < 4 && length < 48_000) {
                append("\nException: ${current.javaClass.name}\n")
                current.stackTrace.take(80).forEach { frame ->
                    append("  at ${frame.className}.${frame.methodName}(${frame.fileName ?: "Unknown"}:${frame.lineNumber})\n")
                    if (length >= 48_000) return@forEach
                }
                current = current.cause
            }
        }.take(48_000)
        runCatching { crashFile(app).writeText(frames, Charsets.UTF_8) }
    }

    /** Uploads the one pending crash on a later launch; never blocks app startup. */
    fun uploadPendingCrash(context: Context) {
        val app = context.applicationContext
        if (!isEnabled(app)) return
        val file = crashFile(app)
        if (!file.isFile || file.length() !in 1..48_000) return
        runCatching {
            val connection = URL(CRASH_ENDPOINT).openConnection() as HttpURLConnection
            try {
                val reportId = "TV-${UUID.randomUUID()}"
                val bytes = file.readBytes()
                connection.requestMethod = "POST"
                connection.connectTimeout = 5_000
                connection.readTimeout = 8_000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "text/plain; charset=utf-8")
                connection.setRequestProperty("X-Report-ID", reportId)
                connection.setFixedLengthStreamingMode(bytes.size)
                connection.outputStream.use { it.write(bytes) }
                if (connection.responseCode in 200..201) file.delete()
            } finally { connection.disconnect() }
        }
    }

    private fun crashFile(context: Context) = File(context.filesDir, "pending-crash.txt")
    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun screenClass(longSide: Int, shortSide: Int): String = when {
        longSide >= 3000 && shortSide >= 1600 -> "4k_class"
        longSide >= 1800 && shortSide >= 900 -> "1080p_class"
        longSide >= 1200 && shortSide >= 600 -> "720p_class"
        else -> "other"
    }

    private fun post(payload: JSONObject): Boolean {
        val connection = URL(ENDPOINT).openConnection() as HttpURLConnection
        return try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 5_000
            connection.readTimeout = 5_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("Accept", "application/json")
            connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            connection.responseCode in 200..299
        } finally {
            connection.disconnect()
        }
    }
}
