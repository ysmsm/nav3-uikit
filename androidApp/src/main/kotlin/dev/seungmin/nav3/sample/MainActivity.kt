package dev.seungmin.nav3.sample

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

/**
 * Shows the sample picked by the launch intent's string extras, which stand in for the iOS launch
 * environment: `adb shell am start -n dev.seungmin.nav3.sample/.MainActivity -e NAV3_SAMPLE tabs`.
 * Without extras the single-stack sample starts.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val extras = intent.extras
        LaunchFlags.values = extras?.keySet().orEmpty()
            .filter { it.startsWith("NAV3_") }
            .mapNotNull { key -> extras?.getString(key)?.let { key to it } }
            .toMap()
        setContent { App() }
    }
}
