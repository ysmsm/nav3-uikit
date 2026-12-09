# Changelog

Every user-visible change to `dev.seungmin.nav3:nav3-uikit` is recorded here, in the [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) format. A pull request with such a change adds a line under **Unreleased**; a release moves those lines under its version. The release workflow publishes a version's section as its GitHub release notes.

## [Unreleased]

### Fixed

- iOS: the app no longer crashes when a sheet's entry becomes the pushed root while the sheet is still up, or when a tab gets a new root while its sheet is being dismissed and the new stack shows the same sheet. The screen waits until the sheet's content has left.
- iOS: with the single back stack overload of `NativeTabDisplay`, the app no longer crashes when an entry moves to a tab that comes earlier in the tab bar, for example when the app removes a tab's root from the back stack.
- iOS 18: a change UIKit defers until the running transition ends no longer leaves the display waiting for it when UIKit never applies it, for example when the tab is switched away during the transition, which stopped swipe-back from reaching `onBack`. Screens such a change removes stay drawn until UIKit applies it, instead of going blank during the transition.

## [0.1.0-dev02] - 2026-12-08

The library now implements what Navigation 3 supports on each platform and hands the app the UIKit objects, instead of describing bars, tabs, and sheets in its own types. On iOS the app sets titles, bar buttons, tab images, badges, colors, and sheet detents on the `UINavigationItem`, `UITab`, `UITabBarController`, and `UISheetPresentationController` it is given. Code written for 0.1.0-dev01 needs changes; the README shows the new API.

### Added

- `NativeSheetSceneStrategy`, which goes in `sceneStrategies` like `DialogSceneStrategy` and presents entries with its `sheet()` metadata as native sheets on iOS. Other platforms return no scene, so the next strategy shows the entry.
- `NativeNavigation.navigationBar()` metadata, which shows the native navigation bar on iOS while the entry is on top.
- `NativeTabBarHidden`, which hides the tab bar of `NativeTabDisplay` from a screen's state ([#7](https://github.com/ysmsm/nav3-uikit/issues/7)).
- iOS: `NativeNavigationConfiguration`, passed to `NativeNavigationViewController` or through `LocalNativeNavigationConfiguration`. It configures every `UINavigationController` and `UITabBarController` the displays create, and makes each tab's `UITab` from a `NativeTabContext`. Tab bar colors are set on the `UITabBarController` here; on other platforms the app's own `tabBar` draws them ([#9](https://github.com/ysmsm/nav3-uikit/issues/9)).
- iOS: `NativeNavigation.navigationItem { }` and `LocalNativeNavigationItem`, which set up an entry's `UINavigationItem` before the push and change it from the entry's content.
- iOS: `NativeSheetSceneStrategy.sheet { }` and `LocalNativeSheetPresentation`, which set up a sheet's `UISheetPresentationController` before it is presented and change it while it is shown.
- iOS: `LocalNativeTabs`, the display's `UITab`s inside `tabBar`, through which `tabBar` sets badges, titles, and images that change while the app runs. Tab badges are the `UITab`'s `badgeValue`; on other platforms the app's own `tabBar` draws them ([#7](https://github.com/ysmsm/nav3-uikit/issues/7)).
- iOS: `NativeContainers`, chosen in `NativeNavigationConfiguration.containers`. `NativeContainers.Compose` shows the displays in Compose, as on Android and desktop, for example where Liquid Glass is off.

### Changed

- `NativeTabDisplay` takes the back stacks themselves: `backStacks: List<List<T>>` for one back stack per tab, and `tabRoots: List<T>` for a single back stack. `tabBar` is required. It is drawn on Android and desktop, and on iOS with UIKit containers it is composed without being shown, with `LocalNativeTabs` set.
- On iOS the native navigation bar is hidden for an entry without `navigationBar()` metadata, so a screen that draws its own top app bar looks as it does under `NavDisplay`. `LocalNativeNavigationBar` now tells whether the native bar is shown for the entry.
- On iOS a sheet has UIKit's default look, a large detent without a grabber, until the app sets it up.
- `tabBarHidden()` now hides the tab bar on Android and desktop too, where `NativeTabDisplay` leaves out `tabBar`. On every platform the tab bar stays hidden while later entries are pushed above the entry, and `tabBarHidden()` on a tab's root has no effect.
- `NativeNavigationViewController` takes a `configuration`.

### Removed

- `NativeNavigation.title()`, `Title`, and `LargeTitle`. Set the title on the entry's `UINavigationItem`, and large titles with `navigationBar.prefersLargeTitles` in `NativeNavigationConfiguration.navigationController`.
- `NativeNavigation.navigationBarHidden()` and `NavigationBarHidden`. An entry without `navigationBar()` metadata has no native bar.
- `NativeNavigation.sheet()`, `Presentation`, `NativePresentation`, and `SheetDetent`. Use `NativeSheetSceneStrategy` and `NativeSheetSceneStrategy.sheet { }`.
- `NativeNavigationBarItems` and `NativeBarButton`. Set bar buttons on `LocalNativeNavigationItem`.
- `NativeTab`, `NativeTabRoot`, and the default tab bar on Android and desktop. Tab titles and images come from `NativeNavigationConfiguration.tab` on iOS, and from the app's `tabBar` elsewhere.

### Fixed

- iOS: the app no longer crashes when a screen is added again while the controller that showed it is still leaving, for example when it is reopened during the pop animation.

## [0.1.0-dev01] - 2026-10-17

The first public build on Maven Central. The API is experimental and may change in any `0.x` release.

### Added

- `NativeNavDisplay`, a drop-in replacement for `NavDisplay` that runs iOS entries in a `UINavigationController` with system swipe-back, large titles, and sheets.
- `NativeTabDisplay`, which shows a native `UITabBarController`, with overloads for one back stack per tab (`NativeTab`) and for a single back stack split into tabs (`NativeTabRoot`).
- `NativeNavigation` entry metadata: `title`, `sheet` with `SheetDetent`, `navigationBarHidden`, and `tabBarHidden`.
- `NativeNavigationBarItems` and `NativeBarButton` for setting the native bar's title and trailing buttons from inside a screen, and `LocalNativeNavigationBar` for screens that also run where the native bar is not available.
- `NativeNavigationViewController`, the iOS root view controller, which the tab bar needs on an open iPhone Duo.
- On Android and desktop, `NativeNavDisplay` and `NativeTabDisplay` fall back to `NavDisplay`.

[Unreleased]: https://github.com/ysmsm/nav3-uikit/compare/v0.1.0-dev02...HEAD
[0.1.0-dev02]: https://github.com/ysmsm/nav3-uikit/compare/v0.1.0-dev01...v0.1.0-dev02
[0.1.0-dev01]: https://github.com/ysmsm/nav3-uikit/releases/tag/v0.1.0-dev01
