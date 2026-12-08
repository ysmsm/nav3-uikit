<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/images/hero-dark.png">
    <img src="docs/images/hero-light.png" alt="Nav3 UIKit: 같은 Compose 화면이 iPhone, iPad, 접은 iPhone Duo에서 네이티브 UIKit 컨테이너로 표시된다. iPhone Duo에서는 뒤로 버튼, 바 버튼, 탭 바가 세로 바로 옮겨 간다" width="880">
  </picture>
</p>

<p align="center"><b>Navigation 3으로 만든 Compose Multiplatform 앱에 네이티브 UIKit 내비게이션을 제공합니다.</b></p>

<p align="center">
  <img src="https://img.shields.io/badge/status-experimental-orange" alt="상태: 실험 단계">
  <a href="https://central.sonatype.com/artifact/dev.seungmin.nav3/nav3-uikit"><img src="https://img.shields.io/maven-central/v/dev.seungmin.nav3/nav3-uikit" alt="Maven Central"></a>
  <img src="https://img.shields.io/badge/Kotlin-2.4.20-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin 2.4.20">
  <img src="https://img.shields.io/badge/Compose_Multiplatform-1.12.1-4285F4" alt="Compose Multiplatform 1.12.1">
  <img src="https://img.shields.io/badge/platforms-iOS_|_Android_|_JVM-lightgrey" alt="플랫폼: iOS, Android, JVM">
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-Apache_2.0-blue.svg" alt="라이선스: Apache 2.0"></a>
</p>

<p align="center"><a href="README.md">English</a> · <b>한국어</b></p>

nav3-uikit는 Navigation 3의 iOS 구현입니다. 백 스택, 탭, 시트를 UIKit 자체의 컨테이너로 보여 주고, 바와 시트에 무엇을 보여 줄지는 넘겨주는 UIKit 객체를 통해 앱에 맡깁니다. 백 스택은 `UINavigationController`에서, 탭은 `UITabBarController`에서 동작하고, 시트는 `UISheetPresentationController`가 띄웁니다. 그래서 스와이프로 뒤로 가기, 뒤로 버튼과 그 기록 메뉴, 시트를 아래로 끌어 닫기가 모두 시스템의 동작입니다. Android와 데스크톱에서는 디스플레이가 Navigation 3의 `NavDisplay`를 보여 줍니다.

도입하려면 `NavDisplay`를 `NativeNavDisplay`로 바꿉니다.

```diff
- NavDisplay(
+ NativeNavDisplay(
      backStack = backStack,
      onBack = { backStack.removeLastOrNull() },
      entryProvider = entryProvider { /* 그대로 */ },
  )
```

탭이 있다면 앱의 `NavDisplay`와 앱이 직접 그리는 탭 바를 `NativeTabDisplay` 하나로 바꾸고, 그 탭 바를 `tabBar`로 넘깁니다. Android와 데스크톱에서는 이 탭 바를 보여 주고, iOS에서는 대신 `UITabBarController`의 탭 바를 보여 주며 `tabBar`가 그 탭들을 바꿀 수 있습니다.

[설치](#설치) · [빠른 시작](#빠른-시작) · [탭](#탭) · [UIKit 객체](#uikit-객체) · [Compose 컨테이너](#ios의-compose-컨테이너) · [호환성](#호환성) · [제한 사항](#제한-사항) · [동작 원리](docs/how-it-works.ko.md)

## 특징

- **`NavDisplay` 자리에 그대로 넣을 수 있습니다.** `NativeNavDisplay`에는 `NavDisplay`의 두 오버로드(`backStack`, `entries`)와 모든 매개변수가 있습니다. 데코레이터, `sceneStrategies`, `DialogSceneStrategy`, 백 핸들러도 그대로 동작합니다.
- **iOS에서는 네이티브 스택을 씁니다.** 엔트리마다 별도의 `ComposeUIViewController`가 되어 `UINavigationController`에 쌓이므로, 뒤로 버튼, 화면 가장자리에서 스와이프해 뒤로 가기, 뒤로 버튼을 길게 누르면 나오는 기록 메뉴가 모두 UIKit 자체의 동작입니다.
- **iOS에서는 네이티브 탭을 씁니다.** `NativeTabDisplay`는 탭마다 내비게이션 스택을 둔 `UITabBarController`를 보여 줍니다. Navigation 3 `commonui` 레시피처럼 백 스택 하나로 모든 탭을 관리하는 방식과, 탭마다 백 스택을 따로 두는 방식을 모두 지원합니다.
- **네이티브 시트는 씬 전략으로 씁니다.** `NativeSheetSceneStrategy`를 `DialogSceneStrategy`처럼 `sceneStrategies`에 넣으면, 이 전략의 메타데이터가 있는 엔트리를 UIKit 시트로 띄웁니다.
- **래퍼 없이 UIKit 객체를 그대로 넘겨줍니다.** 스택, 탭 선택, 표시 방식은 라이브러리가 관리합니다. 제목, 바 버튼, 탭 이미지, 시트 detent(시트 높이 단계)는 앱이 넘겨받은 `UINavigationItem`, `UITab`, `UISheetPresentationController`에 직접 설정합니다.
- **백 스택이 항상 기준입니다.** UIKit이 화면을 팝하면 `onBack`이 호출됩니다. 앱이 그 팝을 받아들이지 않으면 화면을 원래대로 되돌려 놓습니다.
- **원하면 iOS에서도 Compose로 보여 줍니다.** `NativeContainers.Compose`를 쓰면 iOS에서도 Android, 데스크톱과 같은 방식으로 디스플레이를 보여 줍니다. Liquid Glass가 꺼진 환경이 그 예입니다.
- **iPhone Duo를 지원합니다.** 탭 바와 뒤로 버튼이 iPhone Duo의 세로 바로 옮겨 가며, 배치는 UIKit이 직접 합니다.

<p align="center">
  <img src="docs/images/demo.gif" alt="푸시, 시트, 팝, 탭 전환이 모두 UIKit 애니메이션으로 진행된다" width="300">
</p>

## 설치

라이브러리는 Maven Central에 있습니다. `commonMain`에 의존성을 추가합니다.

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

Maven 좌표(coordinate) 하나로 Android, JVM, `iosArm64`, `iosSimulatorArm64`를 모두 지원합니다. 라이브러리가 Navigation 3(`org.jetbrains.androidx.navigation3:navigation3-ui`)을 `api` 의존성으로 노출하므로 앱에서 따로 선언하지 않아도 됩니다. 탭 디스플레이는 `UITab`을 쓰기 때문에 iOS 18 이상이 필요합니다.

## 빠른 시작

1. iOS에서는 `NativeNavigationViewController`로 루트 뷰 컨트롤러를 만듭니다. `NativeTabDisplay`를 쓰는 앱은 이렇게 해야 펼친 iPhone Duo에서 탭 바가 나타납니다. 컨테이너 설정은 `configuration` 매개변수로 넘깁니다. 자세한 내용은 [UIKit 객체](#uikit-객체)를 보세요.

```kotlin
// iosMain
fun MainViewController(): UIViewController = NativeNavigationViewController { App() }
```

2. `NavDisplay`를 `NativeNavDisplay`로 바꿉니다. 네이티브 시트를 쓰려면 `sceneStrategies`에 `NativeSheetSceneStrategy`를 추가합니다. 네이티브 내비게이션 바나 시트를 쓸 엔트리에는 메타데이터를 추가합니다.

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
        entry<Detail>(metadata = { detailBar(it.id) }) { DetailScreen(it.id) }  // 내비게이션 바 절 참고
        entry<Settings>(metadata = NativeSheetSceneStrategy.sheet()) { SettingsSheet() }
        entry<Player> { PlayerScreen() }
        entry<ConfirmDelete>(metadata = DialogSceneStrategy.dialog()) { ConfirmDeleteDialog() }
    },
)
```

| 메타데이터 | 효과 |
|---|---|
| `NativeNavigation.navigationBar()` | 이 엔트리가 맨 위에 있는 동안 iOS에서 네이티브 내비게이션 바 표시 |
| `NativeNavigation.navigationItem { }` (iOS) | 바를 표시하고 엔트리의 `UINavigationItem` 설정 |
| `NativeSheetSceneStrategy.sheet()` | `sceneStrategies`에 `NativeSheetSceneStrategy`가 있을 때 iOS에서 엔트리를 시트로 표시 |
| `NativeSheetSceneStrategy.sheet { }` (iOS) | 엔트리를 시트로 표시하고 `UISheetPresentationController` 설정 |
| `NativeNavigation.tabBarHidden()` | 이 엔트리가 탭의 루트 위에 있는 동안 모든 플랫폼에서 탭 바 숨김 |

위의 `Player`처럼 내비게이션 바 메타데이터가 없는 엔트리는 네이티브 바를 숨긴 채 `NavDisplay`를 쓸 때와 똑같이 상단 바를 직접 그립니다.

### 내비게이션 바

바를 보여 주는 것은 라이브러리가, 바에 무엇을 보여 줄지는 앱이 엔트리의 `UINavigationItem`으로 정합니다. 엔트리 프로바이더는 `commonMain`에 있고 UIKit 타입은 iOS에만 있으므로, 화면의 바는 `expect`/`actual`로 지정합니다. Android와 데스크톱에서는 화면이 상단 앱 바를 직접 그리며, 언제 그려야 하는지는 `LocalNativeNavigationBar`가 알려 줍니다.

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

// androidMain, jvmMain
actual fun detailBar(id: Int): Map<String, Any> = emptyMap()
```

`navigationItem { }` 함수는 푸시 전에 한 번 실행됩니다. 그래서 푸시 전환, 다음 화면의 뒤로 버튼, 뒤로 버튼의 기록 메뉴에 제목이 미리 들어가 있습니다. 불러온 데이터로 제목을 정하거나 바 버튼을 추가하는 등 나중에 항목을 바꾸려면 화면이 이펙트 안에서 `LocalNativeNavigationItem`을 씁니다. 큰 제목을 쓰려면 `navigationBar.prefersLargeTitles`가 필요합니다. 라이브러리는 이 값을 꺼 두므로 `NativeNavigationConfiguration.navigationController`에서 켭니다. 자세한 내용은 [동작 원리](docs/how-it-works.ko.md#내비게이션-바)를 보세요.

### 시트

네이티브 시트는 `NativeSheetSceneStrategy`로만 띄울 수 있습니다. `sceneStrategies`에 이 전략이 없으면 시트 메타데이터는 아무 효과가 없고 엔트리는 푸시됩니다. Android와 데스크톱에서는 이 전략이 씬을 반환하지 않으므로 목록의 다음 전략이 엔트리를 보여 줍니다.

시트는 iOS 전용 `sheet { }`로 `UISheetPresentationController`를 설정하기 전까지 UIKit 기본 모양(large detent, grabber 없음)을 씁니다.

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

// androidMain, jvmMain
actual fun settingsSheet(): Map<String, Any> = NativeSheetSceneStrategy.sheet()
```

UIKit은 시트를 내비게이션 스택 위에 띄우므로, iOS에서는 백 스택에서 시트 뒤에 오는 엔트리도 시트로 뜹니다. 시트에는 네이티브 내비게이션 바가 없으므로 시트 화면은 상단 바를 직접 그립니다.

## 탭

`NavDisplay`에는 탭 기능이 없습니다. 앱의 탭 바는 `NavDisplay` 옆에 앱이 따로 그리는 UI입니다. 네이티브 탭 바를 쓰려면 앱의 탭 바와 `NavDisplay`를 `NativeTabDisplay` 호출 하나로 바꾸고, 탭 바는 `tabBar`로 넘깁니다. 오버로드는 앱이 이미 내비게이션 상태를 저장하는 방식에 맞춰 고릅니다.

**백 스택 하나에 모든 탭을 담는 방식**은 Navigation 3 `commonui` 레시피의 `TopLevelBackStack`과 같습니다. 선택된 탭은 백 스택을 보고 정합니다.

```kotlin
// 예: [Home, Detail(1), Search, Detail(2)]
val tabs = listOf(Home, Search)
val topLevelBackStack = remember { TopLevelBackStack<NavKey>(Home) }

NativeTabDisplay(
    backStack = topLevelBackStack.backStack,
    tabRoots = tabs,
    onTabSelected = { topLevelBackStack.addTopLevel(it) },
    tabBar = { AppTabBar(tabs.indexOf(topLevelBackStack.topLevelKey), onSelect = { topLevelBackStack.addTopLevel(tabs[it]) }) },
    onBack = { topLevelBackStack.removeLast() },
    entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
    entryProvider = entryProvider { /* 모든 탭의 엔트리 */ },
)
```

**탭마다 백 스택을 따로 두는 방식**은 Navigation 3 `multiplestacks` 레시피와 같습니다. 어느 탭을 선택할지는 앱이 관리합니다.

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
    entryProvider = entryProvider { /* 모든 탭의 엔트리 */ },
)
```

탭마다 백 스택을 따로 두면, 화면에 보이지 않는 탭도 `rememberSaveable` 상태와 ViewModel을 그대로 유지합니다. iOS에서도 Compose로 만든 탭 바를 계속 쓰고 싶다면 네이티브 스택을 유지하는 `NativeNavDisplay`만 쓰거나 [Compose 컨테이너](#ios의-compose-컨테이너)를 씁니다. 이때 탭 바는 Compose 뷰로 남고 iPhone Duo의 세로 바로 옮겨 가지 않습니다.

iOS에서 각 탭은 앱이 `NativeNavigationConfiguration.tab`에서 만드는 `UITab`이며, 이 설정은 [UIKit 객체](#uikit-객체)의 예처럼 넘깁니다. 기본 제목은 루트 키의 `toString()`이고 이미지는 없습니다. 탭은 넘겨받은 식별자를 써야 하고, 탭의 뷰 컨트롤러 프로바이더는 넘겨받은 뷰 컨트롤러를 반환해야 합니다.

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

엔트리에 `NativeNavigation.tabBarHidden()`을 지정하면 그 엔트리가 탭의 루트 위에 있는 동안 탭 바가 숨겨집니다. 많은 앱이 상세 화면에서 탭 바를 숨기는 것과 같은 동작입니다. 이 메타데이터는 모든 플랫폼에서 동작합니다. iOS에서는 `hidesBottomBarWhenPushed`를 쓰고, Android와 데스크톱에서는 `tabBar`를 빼고 보여 줍니다.

화면의 상태에 따라 탭 바를 숨길 때는 `NativeTabBarHidden`을 호출합니다. 상태가 바뀌거나 화면이 팝되면 탭 바가 다시 나타납니다. iOS에서는 호출한 화면이 선택된 탭의 맨 위에 푸시된 화면인 동안 적용되며, 탭의 루트에서도 마찬가지입니다. Android와 데스크톱에서는 보이는 화면 중 하나라도 이 함수를 호출하는 동안 `tabBar`를 빼고 보여 줍니다.

```kotlin
@Composable
fun DetailScreen() {
    var expanded by rememberSaveable { mutableStateOf(false) }
    NativeTabBarHidden(hidden = expanded)
    // ...
}
```

### 탭 배지, 제목, 이미지

`NativeNavigationConfiguration.tab`은 탭을 만들 때만 실행되므로, 앱이 실행되는 동안 바뀌는 배지, 제목, 이미지는 `tabBar`에서 설정합니다. UIKit 컨테이너를 쓰는 iOS에서는 `tabBar`를 공간도 차지하지 않고 화면에도 보이지 않게 컴포즈하고, 디스플레이의 `UITab`들을 탭 인덱스 순서대로 `LocalNativeTabs`로 제공합니다. 어느 탭이 보이든 컴포즈되므로 사용자가 한 번도 열지 않은 탭도 바꿀 수 있습니다. 루트 키가 바뀐 탭은 새 `UITab`으로 교체되므로 이펙트의 키로 탭을 씁니다.

```kotlin
// commonMain
@Composable
expect fun AppTabBar(selected: Int, badges: List<String?> = emptyList(), onSelect: (Int) -> Unit)

@Composable
fun MaterialTabBar(selected: Int, badges: List<String?>, onSelect: (Int) -> Unit) {
    NavigationBar {
        appTabs.forEachIndexed { index, tab ->  // 앱의 제목과 아이콘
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
    // NativeContainers.Compose에서는 null이고, 디스플레이가 tabBar를 그린다
    val tabs = LocalNativeTabs.current ?: return MaterialTabBar(selected, badges, onSelect)
    tabs.forEachIndexed { index, tab ->
        val badge = badges.getOrNull(index)
        DisposableEffect(tab, badge) {
            tab.badgeValue = badge
            onDispose { tab.badgeValue = null }
        }
    }
}

// androidMain, jvmMain
@Composable
actual fun AppTabBar(selected: Int, badges: List<String?>, onSelect: (Int) -> Unit) =
    MaterialTabBar(selected, badges, onSelect)
```

이펙트가 컴포지션에서 빠져도 `UITab`에 설정한 값은 남으므로 `onDispose`에서 되돌립니다. `title`과 `image`도 같은 방식으로 바꿉니다. 각 탭을 만들고 첫 값을 정하는 것은 여전히 `NativeNavigationConfiguration.tab`입니다.

### 탭 화면과 다른 화면의 연결

Navigation 3에는 화면 계층 구조가 없습니다. 화면 사이의 연결은 앱이 어느 디스플레이를 컴포즈하는지, 백 스택에 무엇이 들어 있는지로 정해집니다.

| 상황 | 예 | 방법 |
|---|---|---|
| 탭 화면 전후 | 로그인, 온보딩 | 앱이 자체 상태로 디스플레이 전환: `if (signedIn) NativeTabDisplay(...) else NativeNavDisplay(...)` |
| 탭 위의 전체 화면 흐름 | 결제, 카메라 | 선택된 탭에 흐름을 푸시하고 첫 엔트리에 `tabBarHidden()` 지정, 흐름이 끝나면 그 엔트리들을 제거 |
| 탭 위의 짧은 흐름 | 필터, 글쓰기 | `NativeSheetSceneStrategy`의 시트나 다이얼로그 |

`NativeNavDisplay`의 엔트리 안에 `NativeTabDisplay`를 넣지 마세요. `NativeNavigationViewController` 아래에서는 안쪽 탭 디스플레이가 루트를 차지해 바깥 스택을 가리고, Compose 안에 들어가면 내비게이션 바가 두 개 보입니다.

## UIKit 객체

라이브러리는 내비게이션의 상태와 시점을 관리합니다. 스택, 탭 선택, 컨테이너의 delegate, 뒤로 버튼의 `backAction`, 바 표시 여부, 표시 방식이 여기에 해당합니다. 바와 시트에 무엇을 어떤 모양으로 보여 줄지는 앱이 넘겨받은 UIKit 객체로 정합니다. 아래 API는 iOS 전용입니다.

| UIKit 객체 | API |
|---|---|
| 모든 `UINavigationController`와 `UITabBarController` | `NativeNavigationConfiguration.navigationController`, `tabBarController` |
| 각 탭의 `UITab` | `NativeNavigationConfiguration.tab` |
| 엔트리의 `UINavigationItem` | 푸시 전에는 `NativeNavigation.navigationItem { }`, 콘텐츠 안에서는 `LocalNativeNavigationItem` |
| 시트의 `UISheetPresentationController` | 표시 전에는 `NativeSheetSceneStrategy.sheet { }`, 콘텐츠 안에서는 `LocalNativeSheetPresentation` |

```kotlin
// iosMain
fun MainViewController(): UIViewController = NativeNavigationViewController(
    configuration = NativeNavigationConfiguration(
        navigationController = { it.navigationBar.prefersLargeTitles = true },
        tab = ::appTab,
    ),
) { App() }
```

라이브러리가 각 객체에서 관리하므로 앱이 바꾸면 안 되는 속성은 [동작 원리](docs/how-it-works.ko.md#라이브러리-관리-범위)에 정리되어 있습니다.

예를 들어 탭 바의 색은 `UITabBarController`에서 정합니다. `tabBarController`에서 `tabBar.tintColor`나 `UITabBarAppearance`를 설정합니다. 탭 배지는 `UITab`의 `badgeValue`이며, [탭 배지, 제목, 이미지](#탭-배지-제목-이미지)에서처럼 설정합니다.

## Android와 데스크톱에서

`NativeNavDisplay`는 모든 매개변수를 `NavDisplay`에 그대로 넘깁니다. `NativeTabDisplay`는 앱의 `tabBar` 위에 `NavDisplay`를 보여 주고, 선택된 탭의 루트 위에 `tabBarHidden()`이 지정된 엔트리가 있거나 화면이 `NativeTabBarHidden`을 호출하는 동안에는 `tabBar`를 빼고 보여 줍니다. `NativeSheetSceneStrategy`는 씬을 반환하지 않고, 내비게이션 바 메타데이터는 효과가 없으며, `LocalNativeNavigationBar`는 `false`입니다. 따라서 화면이 상단 앱 바를 직접 그립니다. 뒤로 가기 동작은 기존과 같습니다. 백 스택 하나를 쓰는 오버로드는 백 스택을 그대로 따르고, 탭마다 백 스택을 두는 오버로드는 다른 탭의 루트에서 뒤로 가면 첫 번째 탭으로 돌아갑니다.

## iOS의 Compose 컨테이너

앱은 iOS에서도 Android, 데스크톱과 같은 방식으로 디스플레이를 보여 줄 수 있습니다. Liquid Glass가 꺼진 환경이 그 예입니다. `NativeContainers.Compose`를 쓰면 `NativeNavDisplay`는 `NavDisplay`가 되고, `NativeTabDisplay`는 앱의 `tabBar`를 그리며, `NativeSheetSceneStrategy`는 빠지므로 시트 엔트리는 다음 전략이 보여 줍니다. 네이티브 메타데이터, CompositionLocal, 설정 함수는 효과가 없고, 화면 가장자리에서 스와이프해 뒤로 가기는 Compose Multiplatform이 처리합니다.

```kotlin
// iosMain
fun MainViewController(): UIViewController = NativeNavigationViewController(
    configuration = NativeNavigationConfiguration(
        containers = if (usesLiquidGlass()) NativeContainers.UIKit else NativeContainers.Compose,
        tab = ::appTab,
    ),
) { App() }
```

라이브러리는 Liquid Glass 여부를 확인하지 않습니다. 앱이 OS 버전과 `Info.plist`의 `UIDesignRequiresCompatibility`(iOS 26 이상에서 Liquid Glass를 끔)를 보고 정합니다. 컨테이너는 디스플레이를 컴포즈하기 전에 한 번만 정합니다. 어느 쪽이든 백 스택이 기준이므로, 바꿀 때 앱의 상태는 고치지 않아도 됩니다. 자세한 내용은 [동작 원리](docs/how-it-works.ko.md#compose-컨테이너)를 보세요.

## 호환성

| 의존성 | 테스트한 버전 |
|---|---|
| Navigation 3 (`org.jetbrains.androidx.navigation3:navigation3-ui`) | 1.1.2 |
| Compose Multiplatform | 1.12.1 |
| Kotlin | 2.4.20 |

테스트한 버전은 `gradle/libs.versions.toml`에 적힌 버전입니다(마지막 확인 2026-10-16). 이 파일이 바뀌면 표도 함께 고칩니다. 앱이 Navigation 3을 직접 선언하면 Gradle은 두 버전 중 높은 쪽을 씁니다.

- 동작할 수 있는 가장 낮은 버전은 Navigation 3 1.1.0입니다. 공개 API가 쓰는 `NavMetadataKey`, `metadata { }` 빌더, `SceneDecoratorStrategy`가 이 버전에서 추가되었습니다. Navigation 3 1.2.0과 1.3.0-alpha02에서도 라이브러리가 호출하는 함수의 시그니처는 모두 같습니다.
- iOS에서는 라이브러리가 `NavDisplay`를 호출하지 않고 `rememberSceneState`로 씬을 직접 계산합니다. 그래서 씬이나 오버레이를 계산하는 방식이 바뀐 Navigation 3 릴리스가 나오면 컴파일 오류 없이 iOS 동작이 달라질 수 있습니다. iOS 코드는 일부가 실험 단계인 Compose Multiplatform의 UIKit interop에도 기댑니다. 표에 없는 버전으로 올린 뒤에는 [CONTRIBUTING.md](CONTRIBUTING.md#ui-tests)(영어)에 설명된 UI 테스트를 실행하세요.

## 제한 사항

- UIKit 컨테이너에서는 화면 전환 애니메이션으로 UIKit의 것을 씁니다. 공유 요소 전환, 전환 관련 매개변수, 오버레이가 아닌 씬은 iOS에서 적용되지 않습니다. 엔트리를 둘 이상 보여 주는 오버레이 씬은 그 엔트리들을 차례로 푸시합니다.
- 시트와 오버레이 엔트리는 백 스택에서 푸시되는 엔트리들보다 뒤에 와야 합니다. 그보다 뒤에 있는 푸시 엔트리도 시트로 뜹니다. 숨겨진 탭에 있는 시트는 그 탭을 선택할 때 나타납니다.
- 시트와 오버레이에는 네이티브 내비게이션 바가 없습니다.
- `navigationItem { }`과 `sheet { }` 함수는 컨트롤러를 만들 때 실행되고, 엔트리의 메타데이터가 바뀔 때는 다시 실행되지 않습니다. 이후의 변경은 `LocalNativeNavigationItem`과 `LocalNativeSheetPresentation`으로 합니다.
- 탭은 백 스택의 키여야 합니다. 화면 하나가 자기 콘텐츠 안에 그리는 탭은 디스플레이가 알아볼 수 없습니다. 각 탭의 루트를 키로 만들거나 Compose 탭 바를 계속 쓰세요.
- `NativeNavDisplay`의 엔트리 안에 `NativeTabDisplay`를 넣을 수 없습니다. [탭 화면과 다른 화면의 연결](#탭-화면과-다른-화면의-연결)을 보세요.
- 백 스택 하나를 쓰는 탭 오버로드에는 `entries`를 받는 형태가 없습니다. `NavEntry`가 자신의 키를 노출하지 않기 때문입니다. 여러 백 스택으로 `entries`를 만드는 앱은 그 백 스택들을 `backStacks` 오버로드에 넘기세요.
- 백 스택 하나를 쓸 때는 백 스택이 `tabRoots` 중 하나로 시작해야 합니다. 로그인처럼 탭 화면 전에 오는 화면은 다른 디스플레이에 두고, 앱이 디스플레이를 전환합니다.
- iOS에서는 한 탭의 루트에서 뒤로 가도 다른 탭으로 이동하지 않습니다. UIKit에는 탭의 루트에서 뒤로 가는 동작이 없기 때문입니다. Android와 데스크톱에서는 `NavDisplay`의 이 동작이 그대로 유지됩니다.

## 더 알아보기

- [iOS에서의 동작 원리](docs/how-it-works.ko.md): 엔트리가 컨트롤러에 대응되는 방식, UIKit의 팝이 백 스택에 전달되는 과정, 각 UIKit 객체에서 라이브러리가 관리하는 속성, 내비게이션 바, 시트, 탭, iPhone Duo 레이아웃을 설명합니다.
- [CONTRIBUTING.md](CONTRIBUTING.md)(영어): 저장소 구성, 샘플 앱, 빌드 방법, UI 테스트 모음을 설명합니다.
- `sample/`: iOS와 데스크톱에서 실행할 수 있는 단일 스택 샘플과 탭 샘플이 있습니다.

## 라이선스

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

---

이 문서는 [영어 README](README.md)를 번역한 것입니다. 두 문서의 내용이 다르면 영어 README가 기준입니다.
