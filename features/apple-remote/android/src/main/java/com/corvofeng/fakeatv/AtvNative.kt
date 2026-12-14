package com.corvofeng.fakeatv

/** JNI surface kept under upstream's symbol package to minimize changes to the vendored binding. */
object AtvNative {
    init { System.loadLibrary("atv_android") }

    interface Callback {
        fun onButton(name: String)
        fun onTouch(dx: Double, dy: Double, phase: Int)
        fun onAudio(volume: Double, muted: Boolean)
        fun onEvent(kind: String, detail: String)
    }

    external fun nativeStartServer(name: String, pin: Int, deviceId: String, serverId: String, signingSeed: ByteArray, localIp: String, callback: Callback): Boolean
    external fun nativeStopServer()
    external fun nativeIsRunning(): Boolean
}
