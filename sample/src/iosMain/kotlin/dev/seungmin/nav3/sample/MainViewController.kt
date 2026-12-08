package dev.seungmin.nav3.sample

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.window.ComposeUIViewController
import dev.seungmin.nav3.uikit.LocalNativeNavigationConfiguration
import dev.seungmin.nav3.uikit.NativeContainers
import dev.seungmin.nav3.uikit.NativeNavDiagnostics
import dev.seungmin.nav3.uikit.NativeNavigationConfiguration
import dev.seungmin.nav3.uikit.NativeNavigationViewController
import platform.Foundation.NSLog
import platform.Foundation.NSProcessInfo
import platform.UIKit.UIImage
import platform.UIKit.UITab
import platform.UIKit.UIViewController

actual fun platformLog(message: String) {
    NSLog(message.replace("%", "%%"))
}

/**
 * How the sample's native containers look: large titles, and each tab's title and SF Symbol.
 * NAV3_CONTAINERS=compose shows the displays in Compose, as on Android and desktop.
 */
private val sampleConfiguration = NativeNavigationConfiguration(
    containers = when (launchFlag("NAV3_CONTAINERS")) {
        "compose" -> NativeContainers.Compose
        else -> NativeContainers.UIKit
    },
    navigationController = { it.navigationBar.prefersLargeTitles = true },
    tab = { context ->
        val item = tabItem(context.root)
        // UIKit keeps the provider block, so it captures only the controller, not the context.
        val controller = context.viewController
        UITab(item.title, UIImage.systemImageNamed(item.symbol), context.identifier) { controller }
    },
)

// NAV3_HOST=interop embeds the native containers in Compose instead of hoisting them to the root.
fun MainViewController(): UIViewController = when (launchFlag("NAV3_HOST")) {
    "interop" -> ComposeUIViewController {
        CompositionLocalProvider(LocalNativeNavigationConfiguration provides sampleConfiguration) { App() }
    }
    else -> NativeNavigationViewController(configuration = sampleConfiguration) { App() }
}

actual suspend fun liveViewControllerCount(): Int? = NativeNavDiagnostics.liveViewControllerCount()

actual fun launchFlag(name: String): String? =
    NSProcessInfo.processInfo.environment[name] as? String
