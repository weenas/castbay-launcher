package app.orchard.tv.appleremote

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import app.orchard.tv.MainActivity
import app.orchard.tv.R
import app.orchard.tv.system.DiagLog
import com.corvofeng.fakeatv.AtvNative
import dadb.AdbKeyPair
import dadb.AdbShellStream
import dadb.Dadb
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/** Runs the Apple Companion receiver only while the user has explicitly enabled the feature. */
class AppleRemoteService : Service(), AtvNative.Callback {
    private val worker = Executors.newSingleThreadExecutor()
    private val starting = AtomicBoolean(false)
    private val startAttempts = AtomicInteger(0)
    private val activeConnections = AtomicInteger(0)
    private val lastButtonDiagnosticAt = ConcurrentHashMap<String, Long>()
    private var dadb: Dadb? = null
    private var shell: AdbShellStream? = null
    private var multicastLock: WifiManager.MulticastLock? = null

    override fun onCreate() {
        super.onCreate()
        DiagLog.i("AppleRemote service created")
        createNotificationChannel()
        startInForeground()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISABLE -> {
                DiagLog.i("AppleRemote disabled; paired=${AppleRemoteController.isPaired(this)}")
                AppleRemoteController.markOff(this)
                // Keep Bonjour/Companion alive for an already paired phone, but ignore its
                // remote input until the user enables the feature again.
                if (!AppleRemoteController.isPaired(this)) stopSelf(startId)
            }
            ACTION_RESTART -> restartReceiver()
            ACTION_START, null -> {
                if (AtvNative.nativeIsRunning()) {
                    DiagLog.i("AppleRemote start requested; receiver already running")
                    AppleRemoteController.markReady(this, null)
                } else if (starting.compareAndSet(false, true)) {
                    DiagLog.i("AppleRemote start requested; scheduling receiver start")
                    startReceiver()
                } else {
                    DiagLog.i("AppleRemote start requested; start already in progress")
                }
            }
        }
        return START_STICKY
    }

    private fun startReceiver() {
        worker.execute {
            try {
                startReceiverNow()
            } finally {
                starting.set(false)
            }
        }
    }

    private fun restartReceiver() {
        if (!starting.compareAndSet(false, true)) {
            DiagLog.i("AppleRemote restart skipped; start already in progress")
            return
        }
        DiagLog.i("AppleRemote restart requested")
        AppleRemoteController.markConnecting(this)
        worker.execute {
            try {
                AtvNative.nativeStopServer()
                closeAdb()
                if (AppleRemoteController.isEnabled(this) || AppleRemoteController.isPaired(this)) {
                    startReceiverNow()
                } else {
                    AppleRemoteController.markOff(this)
                    stopSelf()
                }
            } finally {
                starting.set(false)
            }
        }
    }

    private fun startReceiverNow() {
        val attempt = startAttempts.incrementAndGet()
        val startedAt = SystemClock.elapsedRealtime()
        var phase = "network"
        DiagLog.i("AppleRemote receiver start attempt=$attempt")
        try {
            var readyIp: String? = null
            for (attemptIndex in 0..2) {
                try {
                    phase = "network"
                    val candidate = localIpv4() ?: error("network unavailable")
                    phase = "local_adb"
                    connectLoopbackAdb()
                    readyIp = candidate
                    break
                } catch (e: Exception) {
                    closeAdb()
                    if (attemptIndex == 2 || !AppleRemoteController.isEnabled(this)) throw e
                    DiagLog.i("AppleRemote waiting for startup prerequisites; phase=$phase retry=${attemptIndex + 1}")
                    Thread.sleep(1_000L * (attemptIndex + 1))
                    if (!AppleRemoteController.isEnabled(this)) return
                }
            }
            val ip = checkNotNull(readyIp)
            val pin = AppleRemoteController.pairingCode()
            val deviceModel = Build.MODEL.orEmpty().trim().ifBlank { Build.DEVICE.orEmpty().trim() }
            val advertisedName = if (deviceModel.isBlank()) {
                getString(R.string.apple_remote_product_name)
            } else {
                getString(
                    R.string.apple_remote_advertised_name,
                    getString(R.string.apple_remote_product_name),
                    deviceModel,
                )
            }
            phase = "native_receiver"
            val nativeStartedAt = SystemClock.elapsedRealtime()
            val started = AtvNative.nativeStartServer(
                advertisedName,
                pin.toInt(),
                AppleRemoteController.deviceIdentifier(this),
                AppleRemoteController.serverIdentifier(this),
                AppleRemoteController.signingSeed(this),
                ip,
                this,
            )
            check(started) { "receiver start failed" }
            AppleRemoteController.markReady(this, pin)
            DiagLog.i("AppleRemote receiver ready; nativeStartMs=${SystemClock.elapsedRealtime() - nativeStartedAt} totalMs=${SystemClock.elapsedRealtime() - startedAt}")
        } catch (e: Exception) {
            DiagLog.i("AppleRemote receiver start failed; phase=$phase category=${e.javaClass.simpleName} totalMs=${SystemClock.elapsedRealtime() - startedAt}")
            closeAdb()
            AppleRemoteController.markError(this)
            stopSelf()
        }
    }

    private fun connectLoopbackAdb() {
        val startedAt = SystemClock.elapsedRealtime()
        closeAdb()
        val keyDir = File(filesDir, "apple-remote-adb").apply { mkdirs() }
        val privateKey = File(keyDir, "adbkey")
        val publicKey = File(keyDir, "adbkey.pub")
        if (!privateKey.exists() || !publicKey.exists()) AdbKeyPair.generate(privateKey, publicKey)
        val keyPair = AdbKeyPair.read(privateKey, publicKey)
        val connection = Dadb.create("127.0.0.1", ADB_PORT, keyPair)
        val stream = connection.openShell()
        dadb = connection
        shell = stream
        DiagLog.i("AppleRemote local ADB connected; elapsedMs=${SystemClock.elapsedRealtime() - startedAt}")
        try {
            multicastLock = (getSystemService(WIFI_SERVICE) as WifiManager)
                .createMulticastLock("WeenasAppleRemote")
                .apply { setReferenceCounted(false); acquire() }
            DiagLog.i("AppleRemote multicast lock acquired")
        } catch (e: Exception) {
            DiagLog.i("AppleRemote multicast lock failed; category=${e.javaClass.simpleName}")
            throw e
        }
    }

    override fun onButton(name: String) {
        val normalized = name.lowercase()
        val keyCode = KEY_CODES[normalized]
        if (keyCode == null) {
            DiagLog.i("AppleRemote input ignored; action=unknown")
            return
        }
        if (!AppleRemoteController.isEnabled(this)) {
            DiagLog.i("AppleRemote input ignored; action=$normalized feature=disabled")
            return
        }
        val receivedAt = SystemClock.elapsedRealtime()
        try {
            worker.execute {
                val injectedAt = SystemClock.elapsedRealtime()
                runCatching {
                    synchronized(this) {
                        checkNotNull(shell) { "ADB shell is not connected" }.write("input keyevent $keyCode\n")
                    }
                }
                    .onSuccess {
                        val now = SystemClock.elapsedRealtime()
                        val previous = lastButtonDiagnosticAt.put(normalized, now)
                        if (previous == null || now - previous >= BUTTON_DIAGNOSTIC_INTERVAL_MS) {
                            DiagLog.i("AppleRemote input injected; action=$normalized queueMs=${injectedAt - receivedAt} totalMs=${now - receivedAt}")
                        }
                    }
                    .onFailure {
                        DiagLog.i("AppleRemote input injection failed; action=$normalized category=${it.javaClass.simpleName} queueMs=${injectedAt - receivedAt}")
                    }
            }
        } catch (e: Exception) {
            DiagLog.i("AppleRemote input queue failed; action=$normalized category=${e.javaClass.simpleName}")
        }
    }

    override fun onTouch(dx: Double, dy: Double, phase: Int) = Unit
    override fun onAudio(volume: Double, muted: Boolean) = Unit
    override fun onEvent(kind: String, detail: String) {
        when (kind) {
            "ClientConnected" -> {
                val count = activeConnections.incrementAndGet()
                DiagLog.i("AppleRemote client connected; active=$count")
            }
            "ClientDisconnected" -> {
                val count = synchronized(activeConnections) {
                    (activeConnections.get() - 1).coerceAtLeast(0).also(activeConnections::set)
                }
                DiagLog.i("AppleRemote client disconnected; reason=${disconnectCategory(detail)} active=$count")
            }
            "PairingProgress" -> DiagLog.i("AppleRemote pairing progress; step=${safePairingStep(detail)}")
            "PairingRejected" -> DiagLog.i("AppleRemote pairing rejected; reason=${safePairingFailure(detail)}")
            "Paired" -> {
                AppleRemoteController.markPaired(this)
                DiagLog.i("AppleRemote pairing completed")
            }
            "Verified" -> DiagLog.i("AppleRemote controller verified; encrypted channel ready")
            "SessionStarted" -> DiagLog.i("AppleRemote remote session started")
            "RemoteReady" -> DiagLog.i("AppleRemote controller ready")
            "SessionStopped" -> DiagLog.i("AppleRemote remote session stopped")
            "PowerState" -> DiagLog.i("AppleRemote power action; state=${if (detail == "on" || detail == "off") detail else "unknown"}")
            "LaunchApp" -> DiagLog.i("AppleRemote app-launch action received")
            "MouseClick" -> DiagLog.i("AppleRemote trackpad click received")
            // Control messages may contain identifiers and arbitrary payloads; never log their body.
            "ControlMessage", "Capabilities" -> Unit
        }
    }

    private fun safePairingStep(detail: String) = when (detail) {
        "pair_setup_start", "pair_setup_proof", "pair_setup_identity",
        "pair_verify_start", "pair_verify_identity", "pair_verify_response_sent",
        "background_probe_wait_1000ms", "remote_session_wait_2500ms", "session_start_received" -> detail
        else -> if (detail.matches(Regex("identity:[0-9a-f]{12}:[0-9a-f]{12}:[0-9a-f]{12}"))) detail else "unknown"
    }

    private fun safePairingFailure(detail: String) = when (detail) {
        "pair_setup_proof_invalid", "pair_verify_unknown_controller", "pair_verify_signature_invalid",
        "pair_setup_start_io_error", "pair_setup_start_opack_error", "pair_setup_start_crypto_error",
        "pair_setup_start_srp_error", "pair_setup_start_mdns_error", "pair_setup_start_protocol_error",
        "pair_setup_step_io_error", "pair_setup_step_opack_error", "pair_setup_step_crypto_error",
        "pair_setup_step_srp_error", "pair_setup_step_mdns_error", "pair_setup_step_protocol_error",
        "pair_verify_start_io_error", "pair_verify_start_opack_error", "pair_verify_start_crypto_error",
        "pair_verify_start_srp_error", "pair_verify_start_mdns_error", "pair_verify_start_protocol_error",
        "pair_verify_step_io_error", "pair_verify_step_opack_error", "pair_verify_step_crypto_error",
        "pair_verify_step_srp_error", "pair_verify_step_mdns_error", "pair_verify_step_protocol_error" -> detail
        else -> "other"
    }

    private fun disconnectCategory(detail: String): String {
        val reason = detail.substringAfter("reason=", "unknown").substringBefore(' ')
        return when {
            reason == "peer_closed" -> "remote_closed"
            reason == "sessionless_timeout" -> "session_start_timeout"
            reason == "superseded" -> "replaced_by_new_connection"
            reason.startsWith("error:") -> "protocol_or_transport_error"
            reason.startsWith("incomplete_frame:") -> "incomplete_frame"
            else -> "other"
        }
    }

    private fun localIpv4(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .sortedBy { if (it.name.startsWith("wlan") || it.name.startsWith("eth")) 0 else 1 }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .firstOrNull { it.isSiteLocalAddress && !it.isLoopbackAddress }
            ?.hostAddress
    }.getOrNull()

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.apple_remote_notification_title), NotificationManager.IMPORTANCE_LOW),
        )
    }

    private fun startInForeground() {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle(getString(R.string.apple_remote_notification_title))
            .setContentText(getString(R.string.apple_remote_notification_body))
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        else startForeground(NOTIFICATION_ID, notification)
    }

    override fun onDestroy() {
        worker.shutdownNow()
        runCatching { if (AtvNative.nativeIsRunning()) AtvNative.nativeStopServer() }
        closeAdb()
        @Suppress("DEPRECATION")
        stopForeground(true)
        super.onDestroy()
    }

    private fun closeAdb() {
        runCatching { shell?.close() }
        runCatching { dadb?.close() }
        shell = null
        dadb = null
        multicastLock?.let { runCatching { if (it.isHeld) it.release() } }
        multicastLock = null
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "app.orchard.tv.appleremote.START"
        const val ACTION_DISABLE = "app.orchard.tv.appleremote.DISABLE"
        const val ACTION_RESTART = "app.orchard.tv.appleremote.RESTART"
        private const val TAG = "AppleRemote"
        private const val CHANNEL_ID = "apple_remote"
        private const val NOTIFICATION_ID = 0x4154
        private const val ADB_PORT = 5555
        private const val BUTTON_DIAGNOSTIC_INTERVAL_MS = 1_000L
        private val KEY_CODES = mapOf(
            "up" to 19, "down" to 20, "left" to 21, "right" to 22,
            "select" to 23, "menu" to 4, "home" to 3, "play_pause" to 85,
            "volume_up" to 24, "volume_down" to 25, "mute" to 164,
            "power" to 26, "siri" to 84,
        )
    }
}

class AppleRemoteBootReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            DiagLog.i("AppleRemote startup broadcast; action=${intent.action}")
            AppleRemoteController.startAfterBoot(context)
        }
    }
}
