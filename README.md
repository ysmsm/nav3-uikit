<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/images/hero-dark.png">
    <img src="docs/images/hero-light.png" alt="Nav3 UIKit: the same Compose screens in native UIKit containers on iPhone, iPad, and a closed iPhone Duo, where the back button, bar buttons, and tab bar move into the vertical bar" width="880">
  </picture>
</p>

<p align="center"><b>Native UIKit navigation for Compose Multiplatform apps built on Navigation 3.</b></p>

<p align="center">
  <img src="https://img.shields.io/badge/status-experimental-orange" alt="Status: experimental">
  <a href="https://central.sonatype.com/artifact/dev.seungmin.nav3/nav3-uikit"><img src="https://img.shields.io/maven-central/v/dev.seungmin.nav3/nav3-uikit" alt="Maven Central"></a>
  <img src="https://img.shields.io/badge/Kotlin-2.4.20-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin 2.4.20">
  <img src="https://img.shields.io/badge/Compose_Multiplatform-1.12.1-4285F4" alt="Compose Multiplatform 1.12.1">
  <img src="https://img.shields.io/badge/platforms-iOS_|_Android_|_JVM-lightgrey" alt="Platforms: iOS, Android, JVM">
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-Apache_2.0-blue.svg" alt="License: Apache 2.0"></a>
</p>

<p align="center"><b>English</b> · <a href="README.ko.md">한국어</a></p>

nav3-uikit is Navigation 3's iOS implementation: it shows the back stack, tabs, and sheets in UIKit's own containers, and leaves what the bars and sheets show to the app, through the UIKit objects it hands over. A back stack runs in a `UINavigationController`, tabs in a `UITabBarController`, and sheets are presented by a `UISheetPresentationController`, so swipe-back, the back button and its history menu, and dragging a sheet down are the system's. On Android and desktop the displays show Navigation 3's `NavDisplay`.

To adopt it, rename `NavDisplay` to `NativeNavDisplay`:

```diff
- NavDisplay(
+ NativeNavDisplay(
      backStack = backStack,
      onBack = { backStack.removeLastOrNull() },
      entryProvider = entryProvider { /* unchanged */ },
  )
```

For tabs, replace the app's `NavDisplay` and its own tab bar with one `NativeTabDisplay`, and pass that tab bar as `tabBar`. Android and desktop show it; iOS shows the `UITabBarController`'s tab bar instead, and `tabBar` can update its tabs.

[Install](#install) · [Quick start](#quick-start) · [Tabs](#tabs) · [UIKit objects](#uikit-objects) · [Compose containers](#compose-containers-on-ios) · [Compatibility](#compatibility) · [Limitations](#limitations) · [How it works](docs/how-it-works.md)

## Features

- **Drop-in for `NavDisplay`.** `NativeNavDisplay` has both overloads (`backStack` and `entries`) and every parameter of `NavDisplay`. Decorators, `sceneStrategies`, `DialogSceneStrategy`, and back handlers keep working.
- **Native stack on iOS.** Each entry is its own `ComposeUIViewController` in a `UINavigationController`, so the back button, edge swipe-back, and the back button's history menu are UIKit's own.
- **Native tabs on iOS.** `NativeTabDisplay` shows a `UITabBarController` with a navigation stack per tab. It accepts either the single back stack of Navigation 3's `commonui` recipe or one back stack per tab.
- **Native sheets as a scene strategy.** `NativeSheetSceneStrategy` goes in `sceneStrategies` like `DialogSceneStrategy`, and presents entries with its metadata as UIKit sheets.
- **UIKit objects, not a wrapper.** The library manages the stack, tab selection, and presentation. The app sets titles, bar buttons, tab images, and sheet detents on the `UINavigationItem`, `UITab`, and `UISheetPresentationController` it is handed.
- **Back stack stays the source of truth.** Native pops call `onBack`. If the app refuses a pop, the screen is put back.
- **Compose on iOS when the app wants it.** `NativeContainers.Compose` shows the displays on iOS as on Android and desktop, for example where Liquid Glass is off.
- **iPhone Duo ready.** The tab bar and the back button move into the iPhone Duo vertical bar, laid out by UIKit itself.

<p align="center">
  <img src="docs/images/demo.gif" alt="A push, a sheet, a pop, and tab switches, each animated by UIKit" width="300">
</p>

## Install

The library is on Maven Central. Depend on it from `commonMain`:

```kotlin
// build.gradle.kts
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation("dev.seungmin.nav3:nav3-uikit:0.1.0-dev01")
        }
    }
}
```

One coordinate serves Android, JVM, `iosArm64`, and `iosSimulatorArm64`. The library exposes Navigation 3 (`org.jetbrains.androidx.navigation3:navigation3-ui`) as an `api` dependency, so the app does not have to declare it. The tab display uses `UITab` and requires iOS 18 or later.

## Quick start

1. On iOS, create the root view controller with `NativeNavigationViewController`. Apps that use `NativeTabDisplay` need it for the tab bar to appear on an open iPhone Duo. Its `configuration` parameter is where the app sets up the containers; see [UIKit objects](#uikit-objects).

```kotlin
// iosMain
fun MainViewController(): UIViewController = NativeNavigationViewController { App() }
```

2. Replace `NavDisplay` with `NativeNavDisplay`. For native sheets, add `NativeSheetSceneStrategy` to `sceneStrategies`. Add metadata to the entries that use the native navigation bar or a sheet.

```kotlin
NativeNavDisplay(
    backStack = backStack,
    onBack = { backStack.removeLastOrNull() },
    entryDecorators = listOf(
        rememberSaveableStateHolderNavEntryDecorator(),
        rememberViewModelStoreNavEntryDecorator(),
    ),
    sceneStrategies = remember {
        listOf(NativeSheetSceneStrategy(), DialogSceneStrategy(), SinglePaneSceneStrategy())
    },
    entryProvider = entryProvider {
        entry<Home>(metadata = NativeNavigation.navigationBar()) { HomeScreen() }
        entry<Detail>(metadata = { detailBar(it.id) }) { DetailScreen(it.id) }  // see Navigation bar
        entry<Settings>(metadata = NativeSheetSceneStrategy.sheet()) { SettingsSheet() }
        entry<Player> { PlayerScreen() }
        entry<ConfirmDelete>(metadata = DialogSceneStrategy.dialog()) { ConfirmDeleteDialog() }
    },
)
```

| Metadata | Effect |
|---|---|
| `NativeNavigation.navigationBar()` | Shows the native navigation bar on iOS while this entry is on top |
| `NativeNavigation.navigationItem { }` (iOS) | Shows the bar and sets up the entry's `UINavigationItem` |
| `NativeSheetSceneStrategy.sheet()` | Presents the entry as a sheet on iOS, with `NativeSheetSceneStrategy` in `sceneStrategies` |
| `NativeSheetSceneStrategy.sheet { }` (iOS) | Presents the entry as a sheet and sets up its `UISheetPresentationController` |
| `NativeNavigation.tabBarHidden()` | Hides the tab bar while this entry is above its tab's root, on every platform |

An entry without navigation bar metadata, such as `Player` above, keeps the native bar hidden and draws its own top bar, exactly as under `NavDisplay`.

### Navigation bar

The library shows the bar; the app sets what it shows, on the entry's `UINavigationItem`. Entry providers live in `commonMain` and UIKit types exist only on iOS, so a screen's bar goes through `expect`/`actual`. On Android and desktop the screen draws its own top app bar, and `LocalNativeNavigationBar` tells it when to:

```kotlin
// commonMain
expect fun detailBar(id: Int): Map<String, Any>

@Composable
fun DetailScreen(id: Int) {
    Column {
        if (!LocalNativeNavigationBar.current) TopAppBar(title = { Text("Detail $id") })
        // ...
    }
}

// iosMain
actual fun detailBar(id: Int): Map<String, Any> =
    NativeNavigation.navigationItem { it.title = "Detail $id" }

// androidMain and jvmMain
actual fun detailBar(id: Int): Map<String, Any> = emptyMap()
```

The `navigationItem { }` function runs once, before the push, so the title is in place for the push transition, the next screen's back button, and the back button's history menu. To change the item later, for example to set a title from loaded data or add bar buttons, the screen uses `LocalNativeNavigationItem` from an effect. Large titles need `navigationBar.prefersLargeTitles`, which the library leaves off; set it in `NativeNavigationConfiguration.navigationController`. See [How it works](docs/how-it-works.md#navigation-bar).

### Sheets

`NativeSheetSceneStrategy` is the only way to get a native sheet. Without it in `sceneStrategies`, sheet metadata does nothing and the entry is pushed. On Android and desktop the strategy returns no scene, so the next strategy in the list shows the entry.

A sheet has UIKit's default look, a large detent without a grabber, until the iOS-only `sheet { }` sets up its `UISheetPresentationController`:

```kotlin
// commonMain
expect fun settingsSheet(): Map<String, Any>

entry<Settings>(metadata = settingsSheet()) { SettingsSheet() }

// iosMain
actual fun settingsSheet(): Map<String, Any> = NativeSheetSceneStrategy.sheet { sheet ->
    sheet.detents = listOf(
        UISheetPresentationControllerDetent.mediumDetent(),
        UISheetPresentationControllerDetent.largeDetent(),
    )
    sheet.prefersGrabberVisible = true
}

// androidMain and jvmMain
actual fun settingsSheet(): Map<String, Any> = NativeSheetSceneStrategy.sheet()
```

On iOS an entry that comes after a sheet in the back stack is presented as a sheet too, because UIKit presents sheets above the navigation stack. Sheets have no native navigation bar, so a sheet's screen draws its own top bar.

## Tabs

`NavDisplay` has no tabs; an app's tab bar is its own UI next to it. To get a native tab bar, replace the app's tab bar and `NavDisplay` with one `NativeTabDisplay` call, and pass the tab bar as `tabBar`. Choose the overload that matches how the app already stores its navigation state.

**One back stack holding every tab**, as the `TopLevelBackStack` of Navigation 3's `commonui` recipe does. The selected tab is read from the back stack.

```kotlin
// e.g. [Home, Detail(1), Search, Detail(2)]
val tabs = listOf(Home, Search)
val topLevelBackStack = remember { TopLevelBackStack<NavKey>(Home) }

NativeTabDisplay(
    backStack = topLevelBackStack.backStack,
    tabRoots = tabs,
    onTabSelected = { topLevelBackStack.addTopLevel(it) },
    tabBar = { AppTabBar(tabs.indexOf(topLevelBackStack.topLevelKey), onSelect = { topLevelBackStack.addTopLevel(tabs[it]) }) },
    onBack = { topLevelBackStack.removeLast() },
    entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
    entryProvider = entryProvider { /* entries for every tab */ },
)
```

**One back stack per tab**, as Navigation 3's `multiplestacks` recipe does. The app owns the selection.

```kotlin
val home = rememberNavBackStack(config, Home)
val search = rememberNavBackStack(config, SearchHome)
var selected by rememberSaveable { mutableIntStateOf(0) }

NativeTabDisplay(
    backStacks = listOf(home, search),
    selectedTab = selected,
    onTabSelected = { selected = it },
    tabBar = { AppTabBar(selected, onSelect = { selected = it }) },
    entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
    entryProvider = entryProvider { /* entries for every tab */ },
)
```

With one back stack per tab, every tab keeps its `rememberSaveable` state and ViewModels while it is hidden. An app that wants to keep its Compose tab bar on iOS too can use `NativeNavDisplay` alone, which keeps the native stack, or [Compose containers](#compose-containers-on-ios); the tab bar then stays a Compose view and does not move into the iPhone Duo vertical bar.

On iOS each tab is a `UITab` that the app makes in `NativeNavigationConfiguration.tab`, passed as shown in [UIKit objects](#uikit-objects). By default its title is the root key's `toString()` and it has no image. The tab must have the identifier it is given, and its view controller provider must return the tab's view controller:

```kotlin
// iosMain
fun appTab(context: NativeTabContext): UITab {
    val (title, symbol) = when (context.root) {
        Home -> "Home" to "house"
        else -> "Search" to "magnifyingglass"
    }
    val controller = context.viewController
    return UITab(title, UIImage.systemImageNamed(symbol), context.identifier) { controller }
}
```

`NativeNavigation.tabBarHidden()` on an entry hides the tab bar while that entry is above its tab's root, as detail screens in many apps do. It works on every platform: iOS uses `hidesBottomBarWhenPushed`, and Android and desktop leave out `tabBar`.

### Tab badges, titles, and images

`NativeNavigationConfiguration.tab` runs only when a tab is made, so a badge, title, or image that changes while the app runs is set from `tabBar`. With UIKit containers, iOS composes `tabBar` without giving it space or showing it, and provides the display's `UITab`s, by tab index, as `LocalNativeTabs`. It is composed whichever tab is shown, so it reaches tabs the user has never opened. A tab whose root key changes is replaced by a new `UITab`, so key effects on the tab:

```kotlin
// commonMain
@Composable
expect fun AppTabBar(selected: Int, badges: List<String?> = emptyList(), onSelect: (Int) -> Unit)

@Composable
fun MaterialTabBar(selected: Int, badges: List<String?>, onSelect: (Int) -> Unit) {
    NavigationBar {
        appTabs.forEachIndexed { index, tab ->  // the app's titles and icons
            NavigationBarItem(
                selected = index == selected,
                onClick = { onSelect(index) },
                icon = {
                    BadgedBox(badge = { badges.getOrNull(index)?.let { Badge { Text(it) } } }) {
                        Icon(tab.icon, contentDescription = null)
                    }
                },
                label = { Text(tab.title) },
            )
        }
    }
}

// iosMain
@Composable
actual fun AppTabBar(selected: Int, badges: List<String?>, onSelect: (Int) -> Unit) {
    // null with NativeContainers.Compose, where the display draws tabBar
    val tabs = LocalNativeTabs.current ?: return MaterialTabBar(selected, badges, onSelect)
    tabs.forEachIndexed { index, tab ->
        val badge = badges.getOrNull(index)
        DisposableEffect(tab, badge) {
            tab.badgeValue = badge
            onDispose { tab.badgeValue = null }
        }
    }
}

// androidMain and jvmMain
@Composable
actual fun AppTabBar(selected: Int, badges: List<String?>, onSelect: (Int) -> Unit) =
    MaterialTabBar(selected, badges, onSelect)
```

The `UITab` keeps a value after the effect leaves composition, so undo it in `onDispose`. `title` and `image` change the same way; `NativeNavigationConfiguration.tab` still makes each tab and sets its first values.

### Tab and non-tab screens

Navigation 3 has no screen hierarchy. Screens connect through which display the app composes and what the back stacks hold.

| Situation | Example | How |
|---|---|---|
| Before or after the tabs | Sign-in, onboarding | The app switches displays from its own state: `if (signedIn) NativeTabDisplay(...) else NativeNavDisplay(...)` |
| Full-screen flow over the tabs | Checkout, camera | Push the flow on the selected tab with `tabBarHidden()` on its first entry, and remove its entries when it ends |
| Short flow over the tabs | Filter, compose | A sheet from `NativeSheetSceneStrategy`, or a dialog |

Do not place a `NativeTabDisplay` inside an entry of a `NativeNavDisplay`. Under `NativeNavigationViewController` the inner tab display takes the root and covers the outer stack; embedded in Compose, it shows two navigation bars.

## UIKit objects

The library manages navigation state and timing: the stack, tab selection, the containers' delegates, the back button's `backAction`, bar visibility, and the presentation style. The app sets what bars and sheets show and how they look, on the UIKit objects it is handed. These APIs are iOS-only.

| UIKit object | API |
|---|---|
| Every `UINavigationController` and `UITabBarController` | `NativeNavigationConfiguration.navigationController`, `tabBarController` |
| Each tab's `UITab` | `NativeNavigationConfiguration.tab` |
| An entry's `UINavigationItem` | `NativeNavigation.navigationItem { }` before the push, `LocalNativeNavigationItem` in its content |
| A sheet's `UISheetPresentationController` | `NativeSheetSceneStrategy.sheet { }` before presentation, `LocalNativeSheetPresentation` in its content |

```kotlin
// iosMain
fun MainViewController(): UIViewController = NativeNavigationViewController(
    configuration = NativeNavigationConfiguration(
        navigationController = { it.navigationBar.prefersLargeTitles = true },
        tab = ::appTab,
    ),
) { App() }
```

What the library manages on each object, which the app must not change, is listed in [How it works](docs/how-it-works.md#what-the-library-manages).

### Badges and a hidden tab bar

`badge` puts a badge on a tab, such as an unread count. On iOS it is the tab's `badgeValue`, so UIKit draws the badge and only its text is up to the app.

```kotlin
NativeTab(messages, "Messages", icon = "message", badge = unread.takeIf { it > 0 }?.toString())
```

A screen hides the tab bar from its own state with `NativeTabBarHidden`. The tab bar comes back when the state changes or the screen is popped. A screen that always hides the tab bar uses `NativeNavigation.tabBarHidden()` metadata instead, which also hides it during the push.

```kotlin
@Composable
fun DetailScreen() {
    var expanded by remember { mutableStateOf(false) }
    NativeTabBarHidden(hidden = expanded)
    // ...
}
```

### Tab bar colors

`tabBarColors` sets the colors of the tab icons and titles and of the badges. A color left at `Color.Unspecified` keeps the system color. On iOS the colors go into the tab bar's item appearance, and the tab bar's background and material stay with the system. The Liquid Glass tab bar of iOS 27 draws unselected tabs in the system color, whatever `unselectedIcon` is.

```kotlin
NativeTabDisplay(
    tabs = tabs,
    selectedTab = selected,
    onTabSelected = { selected = it },
    tabBarColors = NativeTabBarColors(
        selectedIcon = Brand.primary,
        badge = Brand.accent,
        badgeContent = Color.White,
    ),
    entryProvider = entryProvider { /* entries for every tab */ },
)
```

## On Android and desktop

`NativeNavDisplay` passes every parameter to `NavDisplay`. `NativeTabDisplay` shows a `NavDisplay` above the app's `tabBar`, and leaves out `tabBar` while an entry above the selected tab's root has `tabBarHidden()`. `NativeSheetSceneStrategy` returns no scene, the navigation bar metadata has no effect, and `LocalNativeNavigationBar` is `false`, so screens draw their own top app bars. Back behaves as before: the single back stack overload follows the back stack exactly, and the per-tab overload returns to the first tab from the root of any other tab.

## Compose containers on iOS

An app can show the displays on iOS the way Android and desktop do, for example where Liquid Glass is off. With `NativeContainers.Compose`, `NativeNavDisplay` is a `NavDisplay`, `NativeTabDisplay` draws the app's `tabBar`, and `NativeSheetSceneStrategy` is left out, so sheet entries go to the next strategy. The native metadata, locals, and configuration functions have no effect, and edge swipe-back is Compose Multiplatform's.

```kotlin
// iosMain
fun MainViewController(): UIViewController = NativeNavigationViewController(
    configuration = NativeNavigationConfiguration(
        containers = if (usesLiquidGlass()) NativeContainers.UIKit else NativeContainers.Compose,
        tab = ::appTab,
    ),
) { App() }
```

The library has no Liquid Glass check: the app decides from the OS version and from `UIDesignRequiresCompatibility` in `Info.plist`, which turns Liquid Glass off on iOS 26 and later. Choose the containers once, before the displays are composed. The back stacks are the source of truth either way, so switching needs no change to the app's state. See [How it works](docs/how-it-works.md#compose-containers).

## Compatibility

| Dependency | Tested with |
|---|---|
| Navigation 3 (`org.jetbrains.androidx.navigation3:navigation3-ui`) | 1.1.2 |
| Compose Multiplatform | 1.12.1 |
| Kotlin | 2.4.20 |

The tested versions are the ones in `gradle/libs.versions.toml` (last checked 2026-10-16); update this table when that file changes. If the app declares Navigation 3 itself, Gradle uses the higher of the two versions.

- Navigation 3 1.1.0 is the lowest version that can work. It introduced `NavMetadataKey`, the `metadata { }` builder, and `SceneDecoratorStrategy`, which the public API uses. Navigation 3 1.2.0 and 1.3.0-alpha02 keep the signatures of every function the library calls.
- On iOS the library computes scenes with `rememberSceneState` itself instead of calling `NavDisplay`. A Navigation 3 release that changes how scenes or overlays are computed can therefore change iOS behavior without a compile error, and the iOS code also relies on Compose Multiplatform's partly experimental UIKit interop. After moving to a version outside the table, run the UI tests described in [CONTRIBUTING.md](CONTRIBUTING.md#ui-tests).

## Limitations

- With UIKit containers, transitions are UIKit's. Shared element transitions, the transition parameters, and scenes other than overlays do not apply on iOS. An overlay scene that shows more than one entry has its entries pushed instead.
- Sheet and overlay entries must come after all pushed entries in the back stack; a pushed entry that follows them is presented as a sheet too. A sheet on a hidden tab appears when that tab is selected.
- Sheets and overlays have no native navigation bar.
- The `navigationItem { }` and `sheet { }` functions run when the controller is created, not when the entry's metadata changes. Later changes go through `LocalNativeNavigationItem` and `LocalNativeSheetPresentation`.
- Tabs must be keys in the back stack. Tabs that one screen draws inside its own content are invisible to the display, so make each tab's root a key, or keep the Compose tab bar.
- A `NativeTabDisplay` cannot be nested in an entry of a `NativeNavDisplay`; see [Tab and non-tab screens](#tab-and-non-tab-screens).
- The single back stack tab overload has no `entries` form, because `NavEntry` does not expose its key. Apps that build `entries` from several back stacks pass those back stacks to the `backStacks` overload.
- The single back stack must start with one of `tabRoots`. Screens before the tabs, such as sign-in, belong in another display that the app switches from.
- On iOS, back does not go from one tab's root to another tab, because UIKit has no back action at a tab's root. Android and desktop keep that `NavDisplay` behavior.

## Learn more

- [How it works on iOS](docs/how-it-works.md): how entries map to controllers, how native pops reach the back stack, what the library manages on each UIKit object, the navigation bar, sheets, tabs, and the iPhone Duo layout.
- [CONTRIBUTING.md](CONTRIBUTING.md): repository layout, the sample app, building, and the UI test suite.
- `sample/`: runnable single-stack and tab samples for iOS and desktop.

## License

```
Copyright 2026 Seungmin Yang

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

   https://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
```
