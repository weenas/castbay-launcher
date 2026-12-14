package app.orchard.tv.appleremote

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID
import java.security.SecureRandom

/** State and commands shared by the isolated Apple Remote service and its settings page. */
object AppleRemoteController {
    private const val PREFS = "apple_remote"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_PAIRED = "paired"
    private const val KEY_SERVER_ID = "server_id"
    private const val KEY_DEVICE_ID = "device_id"

    private const val KEY_SIGNING_SEED = "signing_seed"

    enum class Phase { Off, Connecting, Ready, Error }
    data class State(val phase: Phase = Phase.Off, val pin: String? = null, val paired: Boolean = false)

    private val mutableState = MutableStateFlow(State())
    val state: StateFlow<State> = mutableState

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, false)

    fun isPaired(context: Context): Boolean = prefs(context).getBoolean(KEY_PAIRED, false)

    fun start(context: Context) {
        prefs(context).edit().putBoolean(KEY_ENABLED, true).apply()
        mutableState.value = State(phase = Phase.Connecting)
        val intent = Intent(context, AppleRemoteService::class.java).setAction(AppleRemoteService.ACTION_START)
        runCatching { ContextCompat.startForegroundService(context, intent) }
            .onFailure { mutableState.value = State(phase = Phase.Error) }
    }

    fun stop(context: Context) {
        prefs(context).edit().putBoolean(KEY_ENABLED, false).apply()
        context.startService(Intent(context, AppleRemoteService::class.java).setAction(AppleRemoteService.ACTION_DISABLE))
        mutableState.value = State(paired = isPaired(context))
    }

    /** Forget the phone pairing without changing whether the remote service is enabled. */
    fun forgetPairing(context: Context) {
        val prefs = prefs(context)
        val wasPaired = prefs.getBoolean(KEY_PAIRED, false)
        prefs.edit()
            .putBoolean(KEY_PAIRED, false)
            .remove(KEY_SIGNING_SEED)
            // Rotating the accessory identity invalidates the old phone-side trust record.
            .putString(KEY_SERVER_ID, UUID.randomUUID().toString().uppercase())
            .putString(KEY_DEVICE_ID, newDeviceIdentifier())
            .apply()

        if (isEnabled(context) || wasPaired) {
            mutableState.value = State(phase = Phase.Connecting)
            context.startService(Intent(context, AppleRemoteService::class.java).setAction(AppleRemoteService.ACTION_RESTART))
        } else {
            mutableState.value = State(paired = false)
        }
    }

    fun ensureStartedFromHome(context: Context) {
        if (!isEnabled(context)) return
        val phase = mutableState.value.phase
        if (phase == Phase.Off || phase == Phase.Error) {
            android.util.Log.i("AppleRemoteIdentity", "Starting from unlocked home")
            startAfterBoot(context)
        }
    }

    fun startAfterBoot(context: Context) {
        if (mutableState.value.phase == Phase.Connecting ||
            mutableState.value.phase == Phase.Ready) return
        // Keep an existing phone pairing discoverable while remote input is disabled.
        val enabled = isEnabled(context)
        val paired = isPaired(context)
        android.util.Log.i("AppleRemoteIdentity", "Startup settings; enabled=$enabled paired=$paired")
        if (!enabled && !paired) return
        mutableState.value = State(phase = Phase.Connecting)
        val intent = Intent(context, AppleRemoteService::class.java).setAction(AppleRemoteService.ACTION_START)
        runCatching { ContextCompat.startForegroundService(context, intent) }
            .onFailure {
                android.util.Log.w("AppleRemoteIdentity", "Startup rejected; category=${it.javaClass.simpleName}")
                mutableState.value = State(phase = Phase.Error)
            }
    }

    internal fun markReady(context: Context, pin: String?) {
        val enabled = isEnabled(context)
        mutableState.value = State(
            phase = if (enabled) Phase.Ready else Phase.Off,
            pin = pin.takeIf { enabled && !isPaired(context) },
            paired = isPaired(context),
        )
    }

    internal fun markPaired(context: Context) {
        prefs(context).edit().putBoolean(KEY_PAIRED, true).apply()
        mutableState.value = mutableState.value.copy(paired = true)
    }

    internal fun markError(context: Context) {
        prefs(context).edit().putBoolean(KEY_ENABLED, false).apply()
        mutableState.value = State(phase = Phase.Error, paired = isPaired(context))
    }

    internal fun markOff(context: Context) {
        mutableState.value = State(paired = isPaired(context))
    }

    internal fun markConnecting(context: Context) {
        mutableState.value = State(phase = Phase.Connecting, paired = isPaired(context))
    }

    internal fun pairingCode(): String = SecureRandom().nextInt(10_000).toString().padStart(4, '0')

    internal fun serverIdentifier(context: Context): String {
        val prefs = prefs(context)
        val stored = prefs.getString(KEY_SERVER_ID, null)
        android.util.Log.i("AppleRemoteIdentity", "server ID source=${if (stored == null) "generated" else "stored"}")
        return stored ?: UUID.randomUUID().toString().uppercase().also {
            prefs.edit().putString(KEY_SERVER_ID, it).apply()
        }
    }

    internal fun deviceIdentifier(context: Context): String {
        val prefs = prefs(context)
        val stored = prefs.getString(KEY_DEVICE_ID, null)
        android.util.Log.i("AppleRemoteIdentity", "device ID source=${if (stored == null) "generated" else "stored"}")
        return stored ?: newDeviceIdentifier().also {
            prefs.edit().putString(KEY_DEVICE_ID, it).apply()
        }
    }

    @Synchronized
    internal fun signingSeed(context: Context): ByteArray {
        val prefs = prefs(context)
        val stored = prefs.getString(KEY_SIGNING_SEED, null)
        if (stored != null) {
            return android.util.Base64.decode(stored, android.util.Base64.NO_WRAP)
                .also { check(it.size == 32) }
        }
        val seed = ByteArray(32).also { SecureRandom().nextBytes(it) }
        // Persist before advertising; the old ephemeral key cannot be recovered.
        check(prefs.edit()
            .putString(KEY_SIGNING_SEED, android.util.Base64.encodeToString(seed, android.util.Base64.NO_WRAP))
            .putBoolean(KEY_PAIRED, false)
            .commit())
        return seed
    }

    private fun newDeviceIdentifier(): String {
        val bytes = ByteArray(6).also { SecureRandom().nextBytes(it); it[0] = ((it[0].toInt() and 0xfe) or 0x02).toByte() }
        return bytes.joinToString(":") { "%02X".format(it) }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
