package app.orchard.tv.system

/** Set by Android on the Home it starts for the Home key. */
const val EXTRA_FROM_HOME_KEY = "android.intent.extra.FROM_HOME_KEY"

/** Android can pause Home just before delivering its onNewIntent. */
private const val AWAY_MS = 500L

/**
 * Whether SystemUI is returning to Home from the recent apps rather than delivering a new Home
 * press. A screen-off event after Home paused means the next start is a fresh return from standby.
 */
fun returnsFromRecents(caller: String?, now: Long, awayFrom: Long, screenOffAt: Long, recents: String? = null): Boolean =
    caller != null && (caller == "com.android.systemui" || caller == recents) && now - awayFrom >= AWAY_MS && screenOffAt < awayFrom

/** The package whose recent apps screen this firmware shows, or null where it does not say (before Android 9). */
fun recentsPackage(): String? = runCatching {
    val res = android.content.res.Resources.getSystem()
    val id = res.getIdentifier("config_recentsComponentName", "string", "android")
    if (id == 0) null else res.getString(id).substringBefore('/').ifBlank { null }
}.getOrNull()
