# How it works on iOS

**English** · [한국어](how-it-works.ko.md)

This page explains what the displays do with UIKit, with the default `NativeContainers.UIKit`. [Compose containers](#compose-containers) describes the other choice. For setup and usage, see the [README](../README.md).

## Navigation stack

- An embedded display fills the space its `modifier` leaves it, because a UIKit container has no content size for Compose to measure. This matches `NavDisplay` showing screens that fill the screen, so a call site without `Modifier.fillMaxSize()` still shows its screens.
- Each entry is placed in its own `ComposeUIViewController`, and those controllers are kept in the `UINavigationController` stack. Entries that `NativeSheetSceneStrategy` shows are presented as sheets on top of the stack; see [Sheets](#sheets).
- `sceneStrategies` run as in `NavDisplay`. An entry that a strategy shows in an `OverlayScene`, such as a `DialogSceneStrategy` dialog, is presented over a clear full-screen controller with the scene's own content, so the screens below stay visible. Entries of other scenes are pushed one by one.
- The back stack is the source of truth. When the back stack changes, the entries are compared against the hosted controllers by `contentKey` and position: the common prefix is kept and the rest is replaced.

## Back gestures and back handlers

- When UIKit removes a controller itself (edge swipe-back, the back button, dragging a sheet down), `onBack` is called once per removed entry. Cancelling a swipe partway changes nothing. If the app leaves its back stack unchanged, for example because the screen is busy, the display puts the removed screens back. A tab the user picks is not shown until the app selects it, as `NavDisplay` only shows the back stack it is given.
- When the top entry's content has an enabled back handler (`NavigationBackHandler`, `BackHandler`, an open `ModalBottomSheet`, and so on), UIKit does not pop it. The back button, the edge swipe, the back button's history menu, and dragging a sheet down all go to that handler, as system back does under `NavDisplay`.

## What the library manages

The library owns navigation state and timing: the stack, tab selection, the containers' delegates, the back button's `backAction`, bar visibility, and the presentation style. The app owns what the bars and sheets show and how they look, through the UIKit objects it is handed. Each function the app passes runs for its object before the object is shown. Do not keep the containers, and do not change the properties the library manages:

| UIKit object | Set up by the app in | Managed by the library |
|---|---|---|
| `UINavigationController` of each `NativeNavDisplay` and each tab | `NativeNavigationConfiguration.navigationController` | `delegate`, `viewControllers`, `navigationBarHidden`, whether the pop gesture recognizers are enabled. `navigationBar.prefersLargeTitles` stays off unless the app sets it |
| `UITabBarController` of each `NativeTabDisplay` | `NativeNavigationConfiguration.tabBarController` | `delegate`, `tabs`, `selectedTab`, and whether the tab bar is hidden (`setTabBarHidden(_:animated:)`) |
| `UITab` of each tab | `NativeNavigationConfiguration.tab`, which makes it, then `LocalNativeTabs` in `tabBar` | None, but the tab must use the identifier and view controller from `NativeTabContext` |
| `UINavigationItem` of an entry | `NativeNavigation.navigationItem { }`, then `LocalNativeNavigationItem` | `backAction`. The entry's controller also gets `hidesBottomBarWhenPushed` from `tabBarHidden()` |
| `UISheetPresentationController` of a sheet | `NativeSheetSceneStrategy.sheet { }`, then `LocalNativeSheetPresentation` | The presentation controller's `delegate`, and the controller's `modalPresentationStyle` |

The displays read `NativeNavigationConfiguration` from `LocalNativeNavigationConfiguration` where they are called. `NativeNavigationViewController` provides its `configuration` parameter there. An app that embeds the displays in its own `ComposeUIViewController` provides the configuration itself; without it, the displays use `NativeNavigationConfiguration()`.

These APIs use UIKit types, so they live in `iosMain`. A screen or entry provider in `commonMain` reaches them through `expect`/`actual`, with an Android and desktop `actual` that returns empty metadata or draws the screen's own Compose bar.

## Navigation bar

- The native navigation bar is shown only while the top pushed entry has `NativeNavigation.NavigationBar` metadata, which `navigationBar()` and `navigationItem { }` add. Other entries keep it hidden, so screens that draw their own top bar look as they do under `NavDisplay`. Sheets and overlays have no native navigation bar.
- `LocalNativeNavigationBar` is `true` inside a pushed entry with that metadata, and `false` in sheets, in overlays, in other entries, on other platforms, and with Compose containers. A screen draws its own top app bar where it is `false`.
- The `navigationItem { }` function runs once, when the entry's controller is created and before it is pushed. The title is then in place for the push transition, for the next screen's back button, and for the back button's history menu, even for an entry whose view never loads. It does not run again when the entry's metadata changes: Navigation 3 makes new metadata whenever the back stack changes, and running the function again would undo what the content changed since.
- For large titles, set `navigationBar.prefersLargeTitles` in `NativeNavigationConfiguration.navigationController`, and `largeTitleDisplayMode` per entry in `navigationItem { }`. The library sets neither.
- `LocalNativeNavigationItem` is the entry's `UINavigationItem` where `LocalNativeNavigationBar` is `true`, and `null` elsewhere. Content changes it from effects, for example a title that follows loaded data or buttons that follow state. Changes stay after the effect leaves composition, so undo them in `onDispose`. A `UIAction` handler outlives recomposition: read the latest callback through `rememberUpdatedState`, and do not capture the entry's controller in it.

```kotlin
// iosMain
@Composable
actual fun EditButton(onEdit: () -> Unit) {
    val item = LocalNativeNavigationItem.current ?: return
    val currentOnEdit by rememberUpdatedState(onEdit)
    DisposableEffect(item) {
        val action = UIAction.actionWithTitle(
            title = "Edit",
            image = UIImage.systemImageNamed("pencil"),
            identifier = null,
            handler = { _ -> currentOnEdit() },
        )
        item.rightBarButtonItem = UIBarButtonItem(primaryAction = action)
        onDispose { item.rightBarButtonItem = null }
    }
}
```

- The library sets the item's `backAction`, which sends the back button to the entry's back handlers, and replaces an action the app sets there. Leading items hide the back button unless `leftItemsSupplementBackButton` is set.

## Sheets

- `NativeSheetSceneStrategy` in `sceneStrategies` is the only way to get a native sheet. Without it, `NativeSheetSceneStrategy.sheet()` metadata does nothing and the entry is pushed. On other platforms the strategy returns no scene, so the next strategy in the list shows the entry.
- The entry's controller is presented with `UIModalPresentationPageSheet` over the screens below it. Dragging it down calls `onBack`; an enabled back handler in its content stops the drag and receives the back event.
- UIKit presents sheets above the navigation stack, so an entry that comes after a sheet in the back stack is presented as a sheet too. The first entry of a back stack is always pushed, because there is nothing to present it from.
- A sheet has UIKit's default look: a large detent and no grabber. The `sheet { }` function sets up the `UISheetPresentationController` before the sheet is presented. It runs again if the library presents the sheet again after the app kept an entry the user dragged down, because each presentation can have its own presentation controller, and not when the entry's metadata changes.
- `LocalNativeSheetPresentation` is the `UISheetPresentationController` inside a sheet's content, and `null` elsewhere. Content uses it to change the sheet while it is shown, for example to select a detent in `animateChanges`.
- Sheets have no native navigation bar. `LocalNativeNavigationBar` is `false` in them, so a sheet's screen draws its own top bar.

## Composition, decorators, and CompositionLocals

- The `configure` block of `NativeNavigationViewController` also configures every entry's controller. Entry controllers skip Compose's `Info.plist` check, which the app's root controller has already made.
- Decorators run through Navigation 3's `rememberDecoratedNavEntries` in the host composition. Each entry's content is composed inside its own controller. Once a popped entry finishes its transition, its content leaves composition, and Navigation 3 calls the decorators' `onPop`. Because of this, the saveable state and ViewModel decorators work unchanged.
- Since each controller is a separate composition, the CompositionLocals from the display's call site (theme, DI, and so on) are re-provided to each one. The controller's own platform locals (lifecycle, `LocalUIViewController`, and so on) take precedence over them.

## Tabs

- Each tab is the same navigation coordinator `NativeNavDisplay` uses, so pushes, swipe-back, sheets, and metadata work inside every tab.
- With the single back stack overload, each tab shows its part of the back stack, from its root key up to the next tab's root key. The tab whose root key comes last is selected. A tab that occurs twice shows its last part, and a tab that is not in the back stack is empty. Tapping such a tab calls `onTabSelected` without switching, and UIKit selects the tab once the back stack holds it, so the empty tab is never shown. Its entries are decorated once in back stack order, as `NavDisplay` decorates them, so an entry that leaves the back stack loses its state there too.
- With the `backStacks` overload, the caller owns the selection. Tapping another tab calls `onTabSelected` without switching; changing `selectedTab` selects the tab in UIKit. Tapping the selected tab again makes UIKit pop that tab to its root, which reaches the back stack through `onBack(tab)` like any other native pop.
- With the `backStacks` overload, every tab's entries stay decorated while the tab is hidden, so `remember`, `rememberSaveable`, and ViewModels survive tab switches. The library prefixes each entry's `contentKey` with its tab, so the same key on two tabs gets separate saveable state and a separate ViewModel.
- A back stack can change while its tab is hidden, for example to open a screen in another tab. The tab shows the new stack when it is selected. Every tab can also get a new root while another tab is selected in the same frame, as when an app rebuilds its main tabs after a flow finishes.
- The library builds each tab's `UINavigationController`, then calls `NativeNavigationConfiguration.tab` with a `NativeTabContext`: the tab's index, its root key, the identifier, and the navigation controller as `viewController`. The root key is `tabRoots[index]`, or the first key of `backStacks[index]`, which is `null` for an empty back stack. The returned `UITab` must have that identifier and a view controller provider that returns that controller; a tab with another identifier stops the app with an error naming both. A `UISearchTab` works too. When a tab's root key changes, the tab gets a new `UINavigationController`: the library runs `NativeNavigationConfiguration.navigationController` for it, calls the function again with it, and replaces the tab. The new stack appears without a push or pop transition, and a sheet open in the old stack is dismissed. The default tab's title is the root key's `toString()`, without an image.
- `NativeNavigation.tabBarHidden()` metadata hides the tab bar while that entry is in its tab's back stack above the tab's root, including while later entries are pushed on top of it. This is UIKit's `hidesBottomBarWhenPushed`, which keeps the bar hidden until the marked controller is popped. On a tab's root it has no effect. On other platforms `NativeTabDisplay` leaves out `tabBar` by the same rule.
- `NativeTabBarHidden(hidden)` hides the tab bar from a screen's state. The library calls `UITabBarController.setTabBarHidden(_:animated:)` while the calling entry is the top pushed entry of the selected tab, at the tab's root too. Calls from screens below the top one, from sheets, from overlays, and from other tabs have no effect, and the tab bar comes back when the entry is popped. While `tabBarHidden()` metadata in the selected tab's stack hides the tab bar, UIKit's push and pop handle it and the calls change nothing. A change that comes during a push or pop is made once the transition has finished, because iOS 27 does not show a tab bar change made during the transition. On other platforms, and with Compose containers, `NativeTabDisplay` leaves out `tabBar` while any screen it shows makes the call. Outside `NativeTabDisplay` the call does nothing.
- Each entry host keeps its calls. A screen added again while its previous controller is still leaving gets that controller's host back, possibly in a tab's new navigation controller or, with the single back stack overload, in another tab's, and the host then reports its calls to the navigator that shows it now, so the tab bar follows its content as before. Content reaches this record, so it holds the navigator only weakly, as the [memory rule](../CONTRIBUTING.md#memory-rule-for-ios-code) requires.

### Tab properties at runtime

- `NativeNavigationConfiguration.tab` runs only when a tab is made or its root key changes, so it cannot follow app state. Entry content cannot either: UIKit does not load a hidden tab's views, so a tab the user has never opened has no composed screens.
- `NativeTabDisplay` therefore also composes `tabBar` with UIKit containers. It is composed in the display's own composition, at the display's call site, in a layout that takes no space and is not drawn, and with its semantics cleared, so nothing in it is visible or reaches accessibility. It keeps running whichever tab is shown, and while the tab bar controller sits in the root of `NativeNavigationViewController`.
- Inside `tabBar`, `LocalNativeTabs` is the display's `UITab`s by tab index. It is never `null` there with UIKit containers, but it is empty before the tabs exist. It changes when tabs are added or removed, and when a tab is replaced after its root key changes, so key effects on the `UITab`. Elsewhere, and with Compose containers, where `tabBar` is drawn, it is `null`.
- Content sets properties such as `badgeValue`, `title`, and `image` from effects. Values stay on the `UITab` after the effect leaves composition, so undo them in `onDispose`. A replaced tab is made by `NativeNavigationConfiguration.tab` with its first values, and the effect keyed on it sets the current ones again.
- A `tabBar` that also draws a Compose bar, on other platforms and with Compose containers, reads `LocalNativeTabs` to choose: where it is `null`, draw the bar; otherwise set the tabs and draw nothing. The [README](../README.md#tab-badges-titles-and-images) shows this as an `expect`/`actual` `AppTabBar`.
- The list is Compose state that the tab coordinator updates; UIKit keeps no reference to it, so the [memory rule](../CONTRIBUTING.md#memory-rule-for-ios-code) holds.

## Tab and non-tab screens

Navigation 3 has no screen hierarchy. Screens connect through which display the app composes and what the back stacks hold.

- **Before or after the tabs**, such as sign-in or onboarding: the app switches displays from its own state, as `sample/src/commonMain/kotlin/dev/seungmin/nav3/sample/Swap.kt` does. Under `NativeNavigationViewController`, the tab display that replaces a `NativeNavDisplay` takes the root, as described in [iPhone Duo](#iphone-duo).
- **A full-screen flow over the tabs**, such as a checkout or a camera: push the flow on the selected tab with `tabBarHidden()` on its first entry, and remove the flow's entries from the back stack when it ends. The tab bar stays hidden for every screen of the flow and returns when its first entry is popped.
- **A short flow over the tabs**, such as a filter or a compose screen: a sheet from `NativeSheetSceneStrategy`, or a dialog from `DialogSceneStrategy`, on the selected tab.

Do not place a `NativeTabDisplay` inside an entry of a `NativeNavDisplay`. Under `NativeNavigationViewController` the inner tab display takes the root and covers the outer stack; embedded in Compose, it shows two navigation bars, the outer stack's and the tab's own.

## Compose containers

`NativeNavigationConfiguration(containers = NativeContainers.Compose)` shows the displays on iOS exactly as on Android and desktop:

- `NativeNavDisplay` is a `NavDisplay` with every parameter, so the transition parameters and shared element transitions apply.
- `NativeTabDisplay` shows the selected back stack in a `NavDisplay` with the app's `tabBar` below it, leaves out `tabBar` under the `tabBarHidden()` rule and while a screen calls `NativeTabBarHidden`, and, with the `backStacks` overload, selects the first tab when back is used at another tab's root. The single back stack overload shows the whole back stack, so back crosses from one tab to the one before it.
- The displays drop every `NativeSheetSceneStrategy` from `sceneStrategies` before passing them on, so an entry with sheet metadata goes to the next strategy, usually `SinglePaneSceneStrategy`, which shows it as a screen. An app that wants sheets there adds its own Compose sheet strategy.
- `LocalNativeNavigationBar` is `false`, and `LocalNativeNavigationItem`, `LocalNativeSheetPresentation`, and `LocalNativeTabs` are `null`, even inside a screen of a display with UIKit containers. The `navigationBar()`, `navigationItem { }`, and `sheet { }` metadata have no effect, and `navigationController`, `tabBarController`, and `tab` are never called. Screens draw their own top app bars, as on Android.
- Edge swipe-back and back handlers are Compose Multiplatform's, as in any `NavDisplay` on iOS.
- `NativeNavigationViewController` still works as the root. There is no UIKit tab container to place in it, so every display is drawn in Compose.

A typical use is iOS without Liquid Glass. The library has no check for it; the app decides, for example:

```kotlin
// iosMain
fun usesLiquidGlass(): Boolean {
    val major = NSProcessInfo.processInfo.operatingSystemVersion.useContents { majorVersion }
    // UIDesignRequiresCompatibility in Info.plist keeps the previous design on iOS 26 and later.
    val compatibility = NSBundle.mainBundle.objectForInfoDictionaryKey("UIDesignRequiresCompatibility") as? NSNumber
    return major >= 26 && compatibility?.boolValue != true
}
```

Choose the containers once, before the displays are composed. The back stacks are the source of truth with either choice, so the same app state works with both, and switching needs no change to it.

## iPhone Duo

iPhone Duo can move the navigation bar items and the tab bar into a vertical bar on one side of the display (the trailing side in the simulator), with the tab bar at the bottom of it. Because the displays use the system containers, UIKit does this layout itself: the tab buttons and the back button move into the vertical bar, and the bar's width reaches Compose as a leading or trailing safe area inset, so content padded with `WindowInsets.safeDrawing` stays clear of it.

This only works when the native container is not embedded in Compose. A `UITabBarController` placed inside a `ComposeUIViewController` through `UIKitViewController` interop shows its vertical tab bar on the closed (outer) display, but on the open inner display the system reserves the vertical bar and draws no tabs in it. A `UITabBarController` that is a direct child of a plain `UIViewController` is laid out correctly.

`NativeNavigationViewController` provides that structure. The first `NativeTabDisplay` composed inside it hands its tab bar controller to the root view controller, which places it above the Compose view instead of inside it. When that display leaves composition, the tab display that has waited longest takes its place. The root tab display's `modifier` is ignored, because the container always fills the screen, and Compose content drawn outside that display is covered by it. `NativeNavDisplay` always stays embedded in Compose, so a sign-in display or an app's own Compose tab bar around a `NativeNavDisplay` look the same under either root controller.

`UITraitCollection.verticalBarEdge` and the other iPhone Duo APIs are iOS 27.1 SDK API. Kotlin/Native binds UIKit from the SDK of the Xcode its toolchain was built with (the `targetToolchain` entry of the Kotlin/Native distribution's `konan/konan.properties`). With an older binding, Kotlin code reads these APIs through key-value coding, as `sample/src/iosMain/kotlin/dev/seungmin/nav3/sample/VerticalBarEdge.kt` does. The vertical bar layout itself does not depend on the binding, because Xcode links the app target against its own SDK.
