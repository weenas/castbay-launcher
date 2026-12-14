package app.orchard.tv.system

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings

/** Settings navigation only: do not scan devices, request Bluetooth permissions or toggle radios. */
internal object BluetoothSettings {
    fun intents(context: Context): List<Intent> {
        val candidates = mutableListOf(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        // AOSP TV's connected-device slice works on Sony BRAVIA VH22 (Android 12), whose
        // settings app does not expose ACTION_BLUETOOTH_SETTINGS. Gate on the provider, not model.
        if (context.packageManager.resolveContentProvider("com.android.tv.settings.accessories.sliceprovider", 0)?.exported == true) {
            candidates += Intent("android.settings.SLICE_SETTINGS")
                .putExtra("slice_uri", "content://com.android.tv.settings.accessories.sliceprovider/general")
        }
        return candidates.filter { intent ->
            val activity = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo
            activity != null && activity.exported &&
                (activity.permission == null || context.checkCallingOrSelfPermission(activity.permission) == PackageManager.PERMISSION_GRANTED)
        }.map { it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) } + SystemProbe.settingsIntent(context)
    }
}
