package app.orchard.tv.ui.home

import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.view.PixelCopy
import android.view.SurfaceView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.core.graphics.createBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.exoplayer.ExoPlayer
import app.orchard.tv.settings.AerialSettings
import app.orchard.tv.system.DiagLog
import app.orchard.tv.wallpaper.Wallpapers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/** How long Home sits still before the owner's videos start moving, unless set to keep moving. */
internal const val START_AFTER_MS = 10_000L

/** A stopped film keeps its player this long, so it moves on again without loading. */
internal const val KEEP_STOPPED_MS = 2 * 60 * 1000L

/**
 * Runs [letGo] the moment Aerial stops (an app, a dream or standby in front) and returns how many
 * times it let something go, a key for the film's LaunchedEffect so it starts again on Home.
 */
@Composable
internal fun rememberStops(letGo: () -> Boolean): Int {
    var stops by remember { mutableIntStateOf(0) }
    val letGoNow by rememberUpdatedState(letGo)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && letGoNow()) stops++
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    return stops
}

private suspend fun capture(view: SurfaceView): Bitmap? =
    captureOnce(view).also { pixelCopy = it != null && !copySlow }

/** A moving wallpaper's current frame where this TV lets PixelCopy read its video plane; else null. */
internal suspend fun copyFrame(view: SurfaceView): Bitmap? = if (pixelCopy == false) null else capture(view)

/**
 * A small copy of the moving film for the plate's glass, where PixelCopy reads it; else null. Three
 * unreadable copies in a row settle that it does not, not one: a night film can read as black.
 */
internal suspend fun copyGlass(view: SurfaceView): Bitmap? {
    if (pixelCopy == false) return null
    val frame = captureOnce(view, 320, 180)
    if (frame != null) pixelCopy = !copySlow
    else if (++glassMisses >= 3 && pixelCopy == null) pixelCopy = false
    if (frame != null) glassMisses = 0
    return frame
}

private var glassMisses = 0

/** Whether [copyGlass] may still read the film here: not where PixelCopy has been found not to. */
internal val copyGlassPossible: Boolean get() = pixelCopy != false

/**
 * Waits until no key has come for [KEEP_STOPPED_MS] ([lastInputAt], uptimeMillis), true, or until
 * [showing] turns false first (an app or a frosting panel over Home), false.
 */
internal suspend fun untilQuietOrLeft(showing: () -> Boolean, lastInputAt: () -> Long): Boolean = kotlinx.coroutines.coroutineScope {
    val left = async { snapshotFlow { showing() }.first { !it }; false }
    val quiet = async {
        while (true) {
            val since = android.os.SystemClock.uptimeMillis() - lastInputAt()
            if (since >= KEEP_STOPPED_MS) break
            delay(KEEP_STOPPED_MS - since)
        }
        true
    }
    kotlinx.coroutines.selects.select<Boolean> {
        left.onAwait { it }
        quiet.onAwait { it }
    }.also {
        left.cancel()
        quiet.cancel()
    }
}

private val copyCallbacks: Handler by lazy { Handler(android.os.HandlerThread("film-copy").apply { start() }.looper) }

private var copySlow = false
private const val COPY_SLOW_MS = 150L
private var pixelCopy: Boolean? = null

internal fun fileFramesJam(context: android.content.Context): Boolean {
    FilmFrames.load(context)
    return FilmFrames.inAppOnly || FilmFrames.tclExtractor(context)
}

internal fun filmGlassReport(context: android.content.Context): String {
    FilmFrames.load(context)
    return "copy=${pixelCopy ?: "untried"} copy_slow=$copySlow copy_crashed=${FilmFrames.copyCrashed} tcl_extractor=${FilmFrames.tclExtractor(context)} " +
        "file_stuck=${FileFramesStuck.now(context)} in_app_only=${FilmFrames.inAppOnly} glassless=${Wallpapers.filmGlassless}"
}

internal const val GLASS_EVERY_MS = 4_000L
internal const val LEAVE_HELD_MS = 700L
internal val glassFrames: Boolean get() = !glassCostly && !AerialSettings.lite
private var glassCostly = false

internal suspend fun sampleGlass(
    player: () -> ExoPlayer?,
    canTake: () -> Boolean = { true },
    every: () -> Long = { GLASS_EVERY_MS },
    take: suspend (atMs: Long) -> Bitmap?,
) {
    var wait = 800L
    var costly = 0
    while (glassFrames && canTake()) {
        var waited = 0L
        while (waited < minOf(wait, every())) {
            delay(250)
            waited += 250
        }
        wait = Long.MAX_VALUE
        val p = player() ?: return
        val before = droppedFrames(p)
        val frame = take(p.currentPosition)
        delay(GLASS_SETTLE_MS)
        val cost = droppedFrames(p) - before
        costly = if (cost >= GLASS_COST_FRAMES) costly + 1 else 0
        if (costly >= 2) {
            DiagLog.i("wallpaper glass: the film dropped $cost frames while one was taken, twice running; a still glass from now on")
            glassCostly = true
            break
        }
        frame?.let { Wallpapers.useFilmFrost(it) }
    }
    if (wait == 800L) delay(wait)
    Wallpapers.useStillFilmFrost()
}

internal fun afterSleep(p: ExoPlayer, what: String) {
    val duration = p.duration
    val at = p.currentPosition
    if (duration <= 0 || at <= duration + 1_000L) return
    DiagLog.i("$what was at $at ms of $duration ms (slept while playing); back to ${at % duration} ms")
    p.seekTo(p.currentMediaItemIndex, at % duration)
}

private fun droppedFrames(p: ExoPlayer): Int = p.videoDecoderCounters?.let { it.ensureUpdated(); it.droppedBufferCount } ?: 0

private const val GLASS_SETTLE_MS = 600L
private const val GLASS_COST_FRAMES = 5

private suspend fun captureOnce(view: SurfaceView, w: Int = view.width, h: Int = view.height): Bitmap? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N || view.width <= 0 || !view.holder.surface.isValid) return null
    val surface = view.holder.surface
    val bitmap = createBitmap(w, h)
    val started = android.os.SystemClock.elapsedRealtime()
    val result: Int = withContext(Dispatchers.IO) {
        FilmFrames.load(view.context)
        if (FilmFrames.copyCrashed || FilmFrames.inAppOnly) return@withContext null
        FilmFrames.copyStarting()
        try {
            suspendCancellableCoroutine<Int> { done ->
                runCatching {
                    PixelCopy.request(surface, bitmap, { done.resume(it) }, copyCallbacks)
                }.onFailure { done.resume(-1) }
            }
        } finally {
            FilmFrames.copyEnded()
        }
    } ?: run {
        pixelCopy = false
        return null
    }
    val took = android.os.SystemClock.elapsedRealtime() - started
    val unread = if (result == PixelCopy.SUCCESS) unreadable(bitmap) else null
    if (result == PixelCopy.SUCCESS && unread == null && took > COPY_SLOW_MS) {
        DiagLog.i("wallpaper frame copy took $took ms; not copied again")
        FilmFrames.copyWasSlow()
    }
    if (result != PixelCopy.SUCCESS || unread != null) DiagLog.i("wallpaper frame copy: result $result, $unread, $took ms")
    return bitmap.takeIf { result == PixelCopy.SUCCESS && unread == null }
}

private object FilmFrames {
    @Volatile private var app: android.content.Context? = null

    fun load(context: android.content.Context) {
        if (app != null) return
        val c = context.applicationContext
        app = c
        val prefs = prefs(c)
        if (prefs.getString(SLOW_KEY, null) == Build.FINGERPRINT) {
            copySlow = true
            pixelCopy = false
        }
        if (prefs.getString(COPYING_KEY, null) == Build.FINGERPRINT) {
            prefs.edit().remove(COPYING_KEY).putString(CRASHED_KEY, Build.FINGERPRINT).commit()
            DiagLog.i("wallpaper frame copy: the last process ended inside a copy; not copied again on this firmware")
        }
        if (prefs.getString(CRASHED_KEY, null) == Build.FINGERPRINT) {
            copyCrashed = true
            pixelCopy = false
        }
        val forced = DiagLog.filmInApp(c)
        inAppOnly = forced ?: amlogicDecoder(c)
        if (inAppOnly) {
            pixelCopy = false
            DiagLog.i("wallpaper film: frames decoded in the app only, no copies and no retriever (${if (forced != null) "film_in_app set" else "Amlogic's video decoder"})")
        }
        update()
    }

    @Volatile var inAppOnly = false
        private set

    private fun amlogicDecoder(context: android.content.Context): Boolean {
        val prefs = prefs(context)
        val known = prefs.getString(AMLOGIC_KEY, null)
        if (known?.substringBeforeLast('|') == Build.FINGERPRINT) return known.endsWith("|true")
        val dirs = listOf("/vendor/etc", "/odm/etc", "/system/etc", "/system/vendor/etc")
        val lists = dirs.flatMap { dir ->
            runCatching { java.io.File(dir).listFiles { f -> f.name.startsWith("media_codecs") && f.name.endsWith(".xml") }?.toList() }.getOrNull().orEmpty()
        }
        val found = lists.any { list -> runCatching { containsAscii(list, "OMX.amlogic.") || containsAscii(list, "c2.amlogic.") }.getOrDefault(false) }
        prefs.edit().putString(AMLOGIC_KEY, "${Build.FINGERPRINT}|$found").apply()
        DiagLog.i("wallpaper film: ${lists.size} codec lists read, Amlogic's decoder $found")
        return found
    }

    @Volatile var copyCrashed = false
        private set

    @Volatile var retrieverRefused = false
        private set

    fun copyStarting() {
        app?.let { prefs(it).edit().putString(COPYING_KEY, Build.FINGERPRINT).commit() }
    }

    fun copyEnded() {
        app?.let { prefs(it).edit().remove(COPYING_KEY).apply() }
    }

    fun copyWasSlow() {
        copySlow = true
        app?.let { prefs(it).edit().putString(SLOW_KEY, Build.FINGERPRINT).apply() }
        update()
    }

    fun update() {
        val c = app ?: return
        Wallpapers.filmGlassless = fileFramesShut(c)
    }

    fun tclExtractor(context: android.content.Context): Boolean {
        tcl?.let { return it }
        val prefs = prefs(context)
        val known = prefs.getString(TCL_KEY, null)
        val found = if (known?.substringBeforeLast('|') == Build.FINGERPRINT) known.endsWith("|true") else {
            val dirs = listOf("/apex/com.android.media/lib64", "/apex/com.android.media/lib", "/system/lib64", "/system/lib")
            val name = if (Build.VERSION.SDK_INT >= 28) "extractors/libmp4extractor.so" else "libstagefright.so"
            val libs = dirs.map { java.io.File("$it/$name") }.filter { it.exists() }
            val tclFound = libs.isEmpty() || libs.any { lib -> runCatching { containsAscii(lib, "TclMPEG4Extractor") }.getOrDefault(true) }
            prefs.edit().putString(TCL_KEY, "${Build.FINGERPRINT}|$tclFound").apply()
            DiagLog.i("wallpaper film file: ${libs.joinToString { it.path }.ifEmpty { "no MP4 extractor found" }}, TCL's extractor $tclFound")
            tclFound
        }
        tcl = found
        return found
    }

    @Volatile private var tcl: Boolean? = null

    private fun prefs(context: android.content.Context) = context.getSharedPreferences("wallpaper_frames", android.content.Context.MODE_PRIVATE)
    private const val SLOW_KEY = "copy_slow_read"
    private const val COPYING_KEY = "copy_under_way"
    private const val CRASHED_KEY = "copy_crashed"
    private const val TCL_KEY = "tcl_extractor_lib"
    private const val AMLOGIC_KEY = "amlogic_decoder"
}

private fun fileFramesShut(context: android.content.Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return true
    FilmFrames.load(context)
    return FilmFrames.inAppOnly || (copySlow && FilmFrames.tclExtractor(context)) || FileFramesStuck.now(context) || FilmFrames.retrieverRefused
}

private fun containsAscii(file: java.io.File, text: String): Boolean {
    val needle = text.toByteArray(Charsets.US_ASCII)
    val buffer = ByteArray(64 * 1024 + needle.size)
    file.inputStream().use { input ->
        var kept = 0
        while (true) {
            val read = input.read(buffer, kept, buffer.size - kept)
            if (read <= 0) return false
            val end = kept + read
            outer@ for (i in 0..end - needle.size) {
                for (j in needle.indices) if (buffer[i + j] != needle[j]) continue@outer
                return true
            }
            kept = minOf(needle.size - 1, end)
            System.arraycopy(buffer, end - kept, buffer, 0, kept)
        }
    }
}

private object FileFramesStuck {
    @Volatile private var stuck: Boolean? = null

    fun now(context: android.content.Context): Boolean = stuck ?: run {
        val prefs = prefs(context)
        val marked = prefs.getLong(KEY, Long.MIN_VALUE) == bootId(context) &&
            prefs.getInt(KEY_VERSION, 0) >= MARKS_CLEARED_SINCE
        if (marked && !FilmFrames.tclExtractor(context)) {
            prefs.edit().remove(KEY).apply()
            DiagLog.i("wallpaper film file: a stuck mark from an earlier process dropped; read again")
            false
        } else marked
    }.also { stuck = it }

    private fun bootId(context: android.content.Context): Long {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val count = android.provider.Settings.Global.getInt(context.contentResolver, android.provider.Settings.Global.BOOT_COUNT, -1)
            if (count >= 0) return count.toLong()
        }
        return -(System.currentTimeMillis() - android.os.SystemClock.elapsedRealtime()) / 60_000L
    }

    private fun prefs(context: android.content.Context) = context.getSharedPreferences("wallpaper_frames", android.content.Context.MODE_PRIVATE)
    private const val KEY = "stuck_boot"
    private const val KEY_VERSION = "stuck_version"
    private const val MARKS_CLEARED_SINCE = 99
}

internal fun unreadable(b: Bitmap): String? {
    var lit = 0
    var green = 0
    var lo = 255
    var hi = 0
    for (y in 1..8) for (x in 1..8) {
        val c = b.getPixel(b.width * x / 9, b.height * y / 9)
        val r = c shr 16 and 0xFF
        val g = c shr 8 and 0xFF
        val bl = c and 0xFF
        if (r + g + bl > 24) lit++
        if (r < 48 && bl < 24 && g > r + 60 && g > bl + 60) green++
        val luma = (r * 3 + g * 6 + bl) / 10
        lo = minOf(lo, luma)
        hi = maxOf(hi, luma)
    }
    return when {
        lit < 3 -> "black"
        green > 32 -> "green"
        hi - lo < 6 -> "flat"
        else -> null
    }
}
