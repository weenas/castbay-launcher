package app.orchard.tv.wallpaper

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class LegacyAerialMigrationTest {
    @Test
    fun removesLegacyAerialCacheAndMigratesSavedModes() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val aerialCache = File(context.cacheDir, "aerials").apply { mkdirs() }
        File(aerialCache, "sample.mov").writeBytes(ByteArray(128))
        val liveFrame = File(context.filesDir, "live-frame.jpg").apply { writeBytes(ByteArray(32)) }
        val clipGlass = File(context.filesDir, "clip-glass").apply { mkdirs() }
        File(clipGlass, "clip.png").writeBytes(ByteArray(16))

        context.getSharedPreferences("wallpaper", Context.MODE_PRIVATE).edit()
            .putString("selected", "aerial:live")
            .putString("screensaver", "aerial")
            .commit()

        Wallpapers.clearLegacyAerialCache(context)
        assertFalse(aerialCache.exists())
        assertFalse(liveFrame.exists())
        assertFalse(clipGlass.exists())

        assertEquals(ScreensaverMode.Clock, ScreensaverMode.of("unknown"))
        assertEquals(ScreensaverMode.Clock, ScreensaverMode.of("aerial"))
    }
}
