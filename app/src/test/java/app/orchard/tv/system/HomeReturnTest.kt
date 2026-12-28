package app.orchard.tv.system

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeReturnTest {
    private val never = Long.MIN_VALUE / 2
    private val systemUi = "com.android.systemui"

    @Test fun returningFromRecentsKeepsHomeState() =
        assertTrue(returnsFromRecents(systemUi, now = 10_000, awayFrom = 8_000, screenOffAt = 4_000))

    @Test fun onlySystemUiCanReturnFromRecents() {
        assertFalse(returnsFromRecents("android", now = 10_000, awayFrom = 8_000, screenOffAt = never))
        assertFalse(returnsFromRecents(null, now = 10_000, awayFrom = 8_000, screenOffAt = never))
    }

    @Test fun aQuickHomeRestartIsNotRecents() =
        assertFalse(returnsFromRecents(systemUi, now = 10_000, awayFrom = 9_990, screenOffAt = never))

    @Test fun standbyStartsHomeAfresh() =
        assertFalse(returnsFromRecents(systemUi, now = 10_000, awayFrom = 8_000, screenOffAt = 8_100))

    @Test
    fun anotherAppsRecentsCountOnlyWhereTheFirmwareNamesIt() {
        val launcher = "com.android.launcher3"
        assertTrue(returnsFromRecents(launcher, now = 10_000, awayFrom = 8_000, screenOffAt = 4_000, recents = launcher))
        assertFalse(returnsFromRecents(launcher, now = 10_000, awayFrom = 8_000, screenOffAt = 4_000, recents = null))
        assertFalse(returnsFromRecents(null, now = 10_000, awayFrom = 8_000, screenOffAt = 4_000, recents = null))
    }
}
