# Contributing

## Repository layout

- `nav3-uikit/` is the library. It targets Android, JVM, `iosArm64`, and `iosSimulatorArm64`. Android and JVM share the `nonIos` source set, which delegates to `NavDisplay`.
- `sample/` is the sample app. The `NAV3_SAMPLE` launch environment variable picks the sample; without it, the single-stack sample starts.

  | `NAV3_SAMPLE` | Sample |
  |---|---|
  | `tabs` | The tab sample, with one back stack per tab through the `backStacks` overload. The Profile tab's "Search badge" button sets the Search tab's badge through `tabBar`, and its "Expand" button and the Panel screen it opens hide the tab bar from their state with `NativeTabBarHidden`. Home opens a full-screen flow (Focus) that hides the tab bar; Focus can restart the tab at itself or at a root that hides the tab bar |
  | `swap` | A sign-in display that the tab sample replaces |
  | `restart` | Two tabs that get new roots when a flow finishes. A sheet shows that a new root dismisses the old stack's sheet, and the "Second badge" button sets a badge that stays when the tab's `UITab` is replaced |
  | `stack-tabs` | The `commonui` recipe's `TopLevelBackStack` with three tabs, through the `tabRoots` overload |
  | `showcase` | A travel app with realistic content, used for the README images. `NAV3_SHOWCASE` opens it on a pushed screen (`trip`), a sheet (`sheet`), or another tab (`saved`, `profile`); `NAV3_SHOWCASE=tour` plays the push, sheet, pop, and tab sequence of `docs/images/demo.gif` |
  | `swiftui-tabs`, `uikit-tabs` | A SwiftUI `TabView` and a plain `UITabBarController` without Compose, for comparing the system layout |

  In the single-stack sample, `NAV3_LAYOUT=plain` calls the display without a modifier and `NAV3_LAYOUT=bar` places it above a Compose bar of the app's own. `NAV3_HOST=interop` uses a plain `ComposeUIViewController` as the root, which embeds the native containers in Compose. On iOS, `NAV3_CONTAINERS=compose` uses `NativeContainers.Compose`, so every sample shows its displays in Compose, as on Android and desktop.
- `androidApp/` is the Android app shell for the sample. The launch variables are intent extras there; `NAV3_HOST` and `NAV3_CONTAINERS` apply only on iOS.

  ```sh
  ./gradlew :androidApp:installDebug
  adb shell am start -S -n dev.seungmin.nav3.sample/.MainActivity -e NAV3_SAMPLE tabs
  ```
- `iosApp/` is the iOS app shell and the XCUITest target. The Xcode project is generated from `project.yml` with XcodeGen.

## Build

Building needs JDK 21, the Android SDK, Xcode, and XcodeGen. The Kotlin, Compose Multiplatform, and Navigation 3 versions are in `gradle/libs.versions.toml`. The iPhone Duo tests need the iOS 27.1 simulator runtime.

```sh
./gradlew :nav3-uikit:compileKotlinIosSimulatorArm64 :nav3-uikit:compileKotlinJvm :nav3-uikit:compileAndroidMain
./gradlew :nav3-uikit:jvmTest          # unit tests of how a single back stack is split into tabs and when the tab bar is hidden
./gradlew :nav3-uikit:checkKotlinAbi   # fails when the public API differs from nav3-uikit/api
./gradlew :nav3-uikit:updateKotlinAbi  # rewrites nav3-uikit/api after an intended API change
./gradlew :androidApp:assembleDebug     # the sample's Android app
./gradlew :nav3-uikit:publishToMavenLocal
```

`publishToMavenLocal` publishes `dev.seungmin.nav3:nav3-uikit` with Android, JVM, and iOS variants under one coordinate, so Gradle picks the variant for each consumer. The version is the `-SNAPSHOT` default in `nav3-uikit/build.gradle.kts` unless the `nav3.version` Gradle property sets another. Without a signing key the local publication is unsigned.

## UI tests

Generate the Xcode project, then run the tests on a regular iPhone simulator and on an iPhone Duo simulator. Replace the simulator names with ones from `xcrun simctl list devices`.

```sh
(cd iosApp && xcodegen generate)
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp \
  -destination 'platform=iOS Simulator,name=<iPhone simulator>' test
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp \
  -destination 'platform=iOS Simulator,name=<iPhone Duo simulator>' test
```

The test classes and what each covers:

- `NativeNavigationUITests` drives the single-stack sample and checks the `backStack: ...` label at the top of each screen: the back button, edge swipe-back and a cancelled swipe, state across push and pop, a programmatic pop to the root and replacement, sheets and dragging them down, two pushes in one frame, a screen without the navigation bar, and controller release.
- `TabNavigationUITests` drives the tab sample: tab switching, per-tab state, reselecting a tab, programmatic selection, pushing into and opening a sheet in a hidden tab, sheets, a screen without the navigation bar, a screen that hides the tab bar, a full-screen flow that keeps it hidden over several screens, a badge that `tabBar` sets from state through `LocalNativeTabs`, a tab root with `tabBarHidden()` that still shows the tab bar, a screen that hides the tab bar from its state with `NativeTabBarHidden` (at a tab's root, popped, under a screen with `tabBarHidden()`, and in a tab that is not selected), where the tab container sits, and controller release.
- `StandardAppUITests` drives the single-stack sample's Lab screen: a back the app refuses, a `NavigationBackHandler` that receives native back, a `DialogSceneStrategy` dialog, a screen without `navigationBar()` metadata that shows no native bar, a title and bar buttons set from content through `LocalNativeNavigationItem`, and controller release.
- `RootSwapUITests` replaces the sign-in display with the tab display, checks where each container ends up, and signs out and in again to check that the root holds no container of a display that left.
- `DefaultSizeUITests` and `ComposeBarUITests` run the single-stack sample without a modifier and above a Compose bar.
- `TabRestartUITests` gives every tab a new root, with and without selecting another tab in the same frame, and checks that each tab's `UINavigationController` holds as many screens as its back stack.
- `TabRestartSheetUITests` drives the restart sample: a badge that stays on its tab when new roots replace the tab's `UITab`, and a sheet that a new root dismisses.
- `StackTabsUITests` drives the single back stack tab sample: each tab's part of the back stack, selecting a tab that is not in the back stack, swipe-back, reselecting a tab, programmatic selection, a sheet, a screen that hides the tab bar, and controller release.
- `ComposeContainersUITests` runs the tab sample with `NAV3_CONTAINERS=compose`: no UIKit navigation or tab bar, push and pop through the app's buttons, a sheet entry shown as a screen, edge swipe-back, back at another tab's root selecting the first tab, switching tabs and the badge in the Compose tab bar, and `tabBarHidden()` and `NativeTabBarHidden` leaving out that bar.
- `HostReuseUITests`, `TabHostReuseUITests`, and `StackTabHostReuseUITests` add a screen again while the screen that showed it is still leaving or still shown another way: reopening it during and just after the pop animation, from a deeper stack, a sheet whose entry becomes the pushed root, a tab whose new root is an entry its old stack had composed, a tab's root leaving under a pushed screen, a tab that gets a new root while its sheet is being dismissed, and a screen that moves to a tab earlier in the tab bar with the single back stack overload. They also drop a screen while the next push still animates and switch tabs while a push waits for the running one, the changes iOS 18 defers until a transition ends. They check that the app keeps running, that the native stack matches the back stack, that UIKit's pops still reach the app, and that the controllers are released. Controls such as `Pop and reopen`, `Push next and drop this`, `Restart tab under sheet`, and `Push two and switch tab` schedule their changes from the app, because XCUITest waits for UIKit to be idle before each tap and so never lands inside a transition.
- `VerticalBarUITests` reads the vertical bar edge each screen reports and checks that the tab buttons and the back button sit on that edge and that the Compose content stays clear of them. Where the device reports no vertical bar, it checks that the tab bar is at the bottom.

Two environment variables change what the tests run. `xcodebuild` passes a variable prefixed with `TEST_RUNNER_` to the test runner without the prefix.

- `TEST_RUNNER_NAV3_DECORATORS` set to `none`, `saveable`, or `viewmodel` changes which decorators the single-stack sample uses.
- `TEST_RUNNER_NAV3_HOST=interop` runs the tests with the containers embedded in Compose.

The tests find the back button by its `BackButton` identifier and the tabs by label, not through `app.navigationBars` or `app.tabBars`, because on iPhone Duo both move into the vertical bar.

A tab's badge is read from its button's accessibility value ("1 item"). iOS 26 leaves the badge out of the accessibility tree, so where the value is empty the tests read the `tabBadges=Home:-,Search:1,Profile:-` label that the tab and restart samples show on iOS, which reads each `UITab`'s `badgeValue` back from the tab bar controller.

### Testing on iPhone Duo

A new iPhone Duo simulator starts closed and shows the outer display, so the commands above cover the closed device. Neither `simctl` nor XCUITest can open the device, so open it by hand before running the tests on the inner display. The outer display does not rotate, so `testTabBarPlacementLandscape` skips itself there.

Do not reach the inner display by toggling display power with `xcrun simctl io <udid> screenConfig`. A simulator in that state stops accepting edge swipe gestures, even in the single-stack sample, so swipe test failures there do not point to a bug in the library.

## Memory rule for iOS code

Kotlin/Native's garbage collector cannot collect reference cycles that pass through Objective-C objects. Nothing reachable from a hosted controller's content lambda, a `UITab`'s view controller provider, or a UIKit delegate may hold a strong reference to `EntryHost` or a coordinator. That includes what content reports to, such as an entry's back input and its `NativeTabBarHidden` requests, whose callbacks hold their coordinator weakly. The same goes for the functions the app passes in (`NativeNavigationConfiguration` and the `navigationItem { }` and `sheet { }` metadata): do not store them where a UIKit object keeps them together with a coordinator, and keep `NativeTabContext` free of coordinator references. Breaking this rule leaks popped screens. `testPoppedControllersAreReleased` in the UI test classes checks it.

## Pull requests

Fork the repository, make the change on a branch, and open a pull request against `main`. Open an issue first for a change to the public API or to behavior that apps rely on, so the approach can be agreed before the work. A bug fix should come with a test that fails without it, where the bug can be tested.

CI compiles the library for every target, runs `jvmTest`, and runs `checkKotlinAbi`. A pull request that changes the public API commits the new dump from `updateKotlinAbi`, so the change shows up in review. CI does not run the UI tests, because they take about 30 minutes. For a change to the iOS code, run them as described in [UI tests](#ui-tests) on a regular iPhone simulator and mention the result in the pull request; the maintainer can also run the [UI tests](https://github.com/ysmsm/nav3-uikit/actions/workflows/ui-tests.yml) workflow on GitHub.

A change that users will notice adds a line under **Unreleased** in `CHANGELOG.md`. Pull requests are squash-merged, so the pull request title becomes the commit message.
