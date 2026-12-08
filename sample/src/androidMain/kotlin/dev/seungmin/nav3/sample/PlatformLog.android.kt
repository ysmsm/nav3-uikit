package dev.seungmin.nav3.sample

import android.util.Log

actual fun platformLog(message: String) {
    Log.i("nav3-sample", message)
}

/**
 * The launch flags of the Android app, which reads them from its launch intent's string extras
 * (`adb shell am start ... -e NAV3_SAMPLE tabs`) before it shows [App].
 */
object LaunchFlags {
    var values: Map<String, String> = emptyMap()
}

actual fun launchFlag(name: String): String? = LaunchFlags.values[name]
