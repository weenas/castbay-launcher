package app.orchard.tv.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class GuardUpdateAssetTest {
    @Test
    fun guardBuildsRequestGuardApkAssetsOnly() {
        val names = Updates.downloadAssetNames(isGuard = true)

        assertEquals(listOf("castbay-launcher-guard.apk", "castbay-tv-guard.apk"), names)
        assertFalse(names.contains("castbay-launcher.apk"))
    }

    @Test
    fun standardBuildsRequestStandardApkAssets() {
        assertEquals(
            listOf("castbay-launcher.apk", "castbay-tv.apk"),
            Updates.downloadAssetNames(isGuard = false),
        )
    }
}
