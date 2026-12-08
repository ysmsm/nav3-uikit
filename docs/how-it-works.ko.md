# iOS에서의 동작 원리

[English](how-it-works.md) · **한국어**

이 문서는 기본값인 `NativeContainers.UIKit`에서 디스플레이(`NativeNavDisplay`, `NativeTabDisplay`)가 UIKit으로 무엇을 하는지 설명합니다. 다른 선택지는 [Compose 컨테이너](#compose-컨테이너)에서 설명합니다. 설정과 사용법은 [README](../README.ko.md)를 보세요.

## 내비게이션 스택

- UIKit 컨테이너에는 Compose가 측정할 콘텐츠 크기가 없으므로 Compose 안에 들어간 디스플레이는 `modifier`가 허용하는 공간을 모두 채웁니다. 화면을 꽉 채워 보여 주는 `NavDisplay`와 같은 동작이므로, 호출하는 쪽에서 `Modifier.fillMaxSize()`를 빼먹어도 화면은 그대로 보입니다.
- 엔트리마다 별도의 `ComposeUIViewController`에 담기고, 이 컨트롤러들이 `UINavigationController` 스택에 쌓입니다. `NativeSheetSceneStrategy`가 보여 주는 엔트리는 스택 위에 시트로 띄웁니다. 자세한 내용은 [시트](#시트)를 보세요.
- `sceneStrategies`는 `NavDisplay`에서와 같이 실행됩니다. 전략이 `OverlayScene`으로 보여 주는 엔트리(예: `DialogSceneStrategy` 다이얼로그)는 배경이 투명한 전체 화면 컨트롤러에 씬의 콘텐츠를 담아 띄우므로, 아래에 있는 화면이 계속 보입니다. 다른 씬에 속한 엔트리는 하나씩 푸시합니다.
- 백 스택이 기준입니다. 백 스택이 바뀌면 `contentKey`와 위치를 기준으로 엔트리와 현재 컨트롤러를 비교합니다. 앞에서부터 일치하는 부분은 그대로 두고 나머지는 교체합니다.

## 뒤로 가기 제스처와 백 핸들러

- UIKit이 직접 컨트롤러를 제거하면(가장자리 스와이프로 뒤로 가기, 뒤로 버튼, 시트를 아래로 끌어 닫기) 제거된 엔트리마다 `onBack`을 한 번씩 호출합니다. 스와이프를 도중에 취소하면 아무 일도 일어나지 않습니다. 화면이 작업 중이라는 등의 이유로 앱이 백 스택을 바꾸지 않으면 디스플레이는 제거된 화면을 되돌려 놓습니다. 사용자가 누른 탭도 앱이 그 탭을 선택해야 표시됩니다. `NavDisplay`가 넘겨받은 백 스택만 보여 주는 것과 같은 원리입니다.
- 맨 위 엔트리의 콘텐츠에 활성화된 백 핸들러(`NavigationBackHandler`, `BackHandler`, 열려 있는 `ModalBottomSheet` 등)가 있으면 UIKit은 그 화면을 팝하지 않습니다. 뒤로 버튼, 가장자리 스와이프, 뒤로 버튼의 기록 메뉴, 시트를 아래로 끌어 닫기는 모두 그 핸들러로 전달됩니다. `NavDisplay`에서 시스템 뒤로 가기가 핸들러로 전달되는 것과 같습니다.

## 라이브러리 관리 범위

라이브러리는 내비게이션의 상태와 시점을 맡습니다. 스택, 탭 선택, 컨테이너의 delegate, 뒤로 버튼의 `backAction`, 바 표시 여부, 표시 방식이 여기에 해당합니다. 바와 시트에 무엇을 어떤 모양으로 보여 줄지는 앱이 넘겨받은 UIKit 객체로 정합니다. 앱이 넘기는 함수는 해당 객체가 화면에 나오기 전에 실행됩니다. 컨테이너를 따로 보관하지 말고, 라이브러리가 관리하는 속성은 바꾸지 마세요.

| UIKit 객체 | 앱의 설정 API | 라이브러리 관리 속성 |
|---|---|---|
| 각 `NativeNavDisplay`와 각 탭의 `UINavigationController` | `NativeNavigationConfiguration.navigationController` | `delegate`, `viewControllers`, `navigationBarHidden`, 팝 제스처 인식기의 활성화 여부. `navigationBar.prefersLargeTitles`는 앱이 켜지 않는 한 꺼진 상태 |
| 각 `NativeTabDisplay`의 `UITabBarController` | `NativeNavigationConfiguration.tabBarController` | `delegate`, `tabs`, `selectedTab`, 탭 바의 숨김 여부(`setTabBarHidden(_:animated:)`) |
| 각 탭의 `UITab` | 탭을 직접 만드는 `NativeNavigationConfiguration.tab`, 이후 `tabBar` 안의 `LocalNativeTabs` | 없음. 단, 탭은 `NativeTabContext`의 식별자와 뷰 컨트롤러를 써야 함 |
| 엔트리의 `UINavigationItem` | `NativeNavigation.navigationItem { }`, 이후 `LocalNativeNavigationItem` | `backAction`. 엔트리의 컨트롤러에는 `tabBarHidden()`에 따라 `hidesBottomBarWhenPushed`도 설정 |
| 시트의 `UISheetPresentationController` | `NativeSheetSceneStrategy.sheet { }`, 이후 `LocalNativeSheetPresentation` | 프레젠테이션 컨트롤러의 `delegate`, 컨트롤러의 `modalPresentationStyle` |

디스플레이는 자신이 호출된 위치에서 `LocalNativeNavigationConfiguration`으로 `NativeNavigationConfiguration`을 읽습니다. `NativeNavigationViewController`는 `configuration` 매개변수를 여기에 제공합니다. 디스플레이를 자체 `ComposeUIViewController` 안에 넣는 앱은 설정을 직접 제공합니다. 제공하지 않으면 디스플레이는 `NativeNavigationConfiguration()`을 씁니다.

이 API들은 UIKit 타입을 쓰므로 `iosMain`에 있습니다. `commonMain`에 있는 화면이나 엔트리 프로바이더는 `expect`/`actual`로 이 API를 씁니다. Android와 데스크톱의 `actual`은 빈 메타데이터를 반환하거나 화면 자체의 Compose 바를 그립니다.

## 내비게이션 바

- 네이티브 내비게이션 바는 맨 위에 푸시된 엔트리에 `NativeNavigation.NavigationBar` 메타데이터가 있는 동안에만 표시됩니다. 이 메타데이터는 `navigationBar()`와 `navigationItem { }`이 추가합니다. 다른 엔트리에서는 바가 숨겨지므로, 상단 바를 직접 그리는 화면은 `NavDisplay`에서와 똑같이 보입니다. 시트와 오버레이에는 네이티브 내비게이션 바가 없습니다.
- `LocalNativeNavigationBar`는 이 메타데이터가 있는 푸시된 엔트리 안에서 `true`이고, 시트, 오버레이, 다른 엔트리, 다른 플랫폼, Compose 컨테이너에서는 `false`입니다. `false`인 화면은 상단 앱 바를 직접 그립니다.
- `navigationItem { }` 함수는 엔트리의 컨트롤러를 만들 때, 푸시하기 전에 한 번 실행됩니다. 그래서 뷰가 한 번도 로드되지 않은 엔트리라도 푸시 전환, 다음 화면의 뒤로 버튼, 뒤로 버튼의 기록 메뉴에 제목이 미리 들어가 있습니다. 엔트리의 메타데이터가 바뀌어도 다시 실행되지 않습니다. Navigation 3은 백 스택이 바뀔 때마다 메타데이터를 새로 만드는데, 그때마다 함수를 다시 실행하면 그사이 콘텐츠가 바꾼 내용이 되돌아가기 때문입니다.
- 큰 제목을 쓰려면 `NativeNavigationConfiguration.navigationController`에서 `navigationBar.prefersLargeTitles`를 켜고, 엔트리마다 `navigationItem { }`에서 `largeTitleDisplayMode`를 지정합니다. 라이브러리는 둘 다 설정하지 않습니다.
- `LocalNativeNavigationItem`은 `LocalNativeNavigationBar`가 `true`인 곳에서는 엔트리의 `UINavigationItem`이고, 그 밖에서는 `null`입니다. 콘텐츠는 이펙트 안에서 이 항목을 바꿉니다. 불러온 데이터에 따라 바뀌는 제목이나 상태에 따라 바뀌는 버튼이 그런 예입니다. 바꾼 내용은 이펙트가 컴포지션에서 빠진 뒤에도 남으므로 `onDispose`에서 되돌립니다. `UIAction` 핸들러는 리컴포지션보다 오래 살아남으므로, 최신 콜백은 `rememberUpdatedState`로 읽고 핸들러 안에서 엔트리의 컨트롤러를 캡처하지 마세요.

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

- 라이브러리는 뒤로 버튼을 엔트리의 백 핸들러로 보내기 위해 항목의 `backAction`을 설정하고, 앱이 설정한 action은 라이브러리의 것으로 바꿉니다. leading 항목이 있으면 `leftItemsSupplementBackButton`을 설정하지 않는 한 뒤로 버튼이 가려집니다.

## 시트

- 네이티브 시트는 `sceneStrategies`에 넣은 `NativeSheetSceneStrategy`로만 띄울 수 있습니다. 이 전략이 없으면 `NativeSheetSceneStrategy.sheet()` 메타데이터는 아무 효과가 없고 엔트리는 푸시됩니다. 다른 플랫폼에서는 이 전략이 씬을 반환하지 않으므로 목록의 다음 전략이 엔트리를 보여 줍니다.
- 엔트리의 컨트롤러는 `UIModalPresentationPageSheet`로 아래 화면들 위에 뜹니다. 시트를 아래로 끌어 닫으면 `onBack`이 호출됩니다. 콘텐츠에 활성화된 백 핸들러가 있으면 끌어 닫기가 멈추고 그 핸들러가 뒤로 가기 이벤트를 받습니다.
- UIKit은 시트를 내비게이션 스택 위에 띄우므로, 백 스택에서 시트 뒤에 오는 엔트리도 시트로 뜹니다. 백 스택의 첫 엔트리는 시트를 띄울 바탕 화면이 없으므로 항상 푸시됩니다.
- 시트의 기본 모양은 UIKit 기본값(large detent, grabber 없음)입니다. `sheet { }` 함수는 시트를 띄우기 전에 `UISheetPresentationController`를 설정합니다. 사용자가 끌어 닫은 엔트리를 앱이 백 스택에 남겨 두어 라이브러리가 시트를 다시 띄우면, 프레젠테이션마다 프레젠테이션 컨트롤러가 따로 있을 수 있으므로 이 함수도 다시 실행됩니다. 엔트리의 메타데이터가 바뀔 때는 다시 실행되지 않습니다.
- `LocalNativeSheetPresentation`은 시트 콘텐츠 안에서는 그 시트의 `UISheetPresentationController`이고, 그 밖에서는 `null`입니다. 콘텐츠는 시트가 떠 있는 동안 이 값으로 시트를 바꿉니다. `animateChanges` 안에서 detent를 선택하는 것이 그런 예입니다.
- 시트에는 네이티브 내비게이션 바가 없습니다. 시트 안에서 `LocalNativeNavigationBar`는 `false`이므로 시트 화면은 상단 바를 직접 그립니다.

## 컴포지션, 데코레이터, CompositionLocal

- `NativeNavigationViewController`의 `configure` 블록은 각 엔트리의 컨트롤러에도 똑같이 적용됩니다. 엔트리 컨트롤러는 Compose의 `Info.plist` 검사를 건너뜁니다. 앱의 루트 컨트롤러가 이미 검사했기 때문입니다.
- 데코레이터는 호스트 컴포지션에서 Navigation 3의 `rememberDecoratedNavEntries`를 거쳐 실행됩니다. 각 엔트리의 콘텐츠는 그 엔트리의 컨트롤러 안에서 컴포즈됩니다. 팝된 엔트리는 전환 애니메이션이 끝나면 콘텐츠가 컴포지션에서 빠지고, Navigation 3이 데코레이터의 `onPop`을 호출합니다. 그래서 saveable 상태 데코레이터와 ViewModel 데코레이터가 수정 없이 그대로 동작합니다.
- 컨트롤러마다 컴포지션이 따로 있으므로, 디스플레이를 호출한 곳의 CompositionLocal(테마, DI 등)을 컨트롤러마다 다시 제공합니다. 컨트롤러 자체의 플랫폼 CompositionLocal(lifecycle, `LocalUIViewController` 등)이 이보다 우선합니다.

## 탭

- 각 탭은 `NativeNavDisplay`가 쓰는 것과 같은 내비게이션 코디네이터이므로 모든 탭 안에서 푸시, 스와이프로 뒤로 가기, 시트, 메타데이터가 동작합니다.
- 백 스택 하나를 쓰는 오버로드에서는 각 탭이 백 스택 중 자기 몫을 보여 줍니다. 자기 루트 키부터 다음 탭의 루트 키 직전까지입니다. 루트 키가 가장 뒤에 있는 탭이 선택된 탭입니다. 백 스택에 두 번 나오는 탭은 뒤쪽 구간을 보여 주고, 백 스택에 없는 탭은 비어 있습니다. 이런 빈 탭을 누르면 탭은 바뀌지 않고 `onTabSelected`만 호출됩니다. 백 스택에 그 탭이 들어와야 UIKit이 탭을 선택하므로 빈 탭이 화면에 보이는 일은 없습니다. 엔트리는 `NavDisplay`와 같이 백 스택 순서대로 한 번씩 데코레이트되므로, 백 스택에서 빠진 엔트리는 여기서도 상태를 잃습니다.
- `backStacks` 오버로드에서는 선택된 탭을 호출하는 쪽이 관리합니다. 다른 탭을 누르면 탭은 바뀌지 않고 `onTabSelected`만 호출됩니다. UIKit에서 탭이 선택되는 것은 `selectedTab`이 바뀌었을 때입니다. 이미 선택된 탭을 다시 누르면 UIKit이 그 탭을 루트까지 팝합니다. 이 팝도 다른 UIKit 팝처럼 `onBack(tab)`을 거쳐 백 스택에 반영됩니다.
- `backStacks` 오버로드에서는 숨겨진 탭의 엔트리도 계속 데코레이트된 상태로 남으므로 탭을 바꿔도 `remember`, `rememberSaveable`, ViewModel이 유지됩니다. 라이브러리는 각 엔트리의 `contentKey` 앞에 탭 정보를 붙이므로, 두 탭에 같은 키가 있어도 saveable 상태와 ViewModel은 따로 생깁니다.
- 탭이 숨겨진 동안에도 그 탭의 백 스택은 바뀔 수 있습니다. 다른 탭에서 화면을 열 때가 그런 경우입니다. 탭은 선택될 때 바뀐 스택을 보여 줍니다. 같은 프레임에서 다른 탭을 선택하면서 모든 탭의 루트를 새로 바꿀 수도 있습니다. 어떤 흐름이 끝난 뒤 앱이 메인 탭을 다시 구성하는 경우가 여기에 해당합니다.
- 라이브러리는 각 탭의 `UINavigationController`를 만든 뒤 `NativeNavigationConfiguration.tab`을 `NativeTabContext`와 함께 호출합니다. `NativeTabContext`에는 탭의 인덱스, 루트 키, 식별자, `viewController`로 넘기는 내비게이션 컨트롤러가 들어 있습니다. 루트 키는 `tabRoots[index]`이거나 `backStacks[index]`의 첫 키이며, 백 스택이 비어 있으면 `null`입니다. 반환하는 `UITab`은 이 식별자를 가져야 하고, 뷰 컨트롤러 프로바이더는 이 컨트롤러를 반환해야 합니다. 식별자가 다른 탭을 반환하면 두 식별자를 모두 적은 오류와 함께 앱이 중단됩니다. `UISearchTab`도 쓸 수 있습니다. 탭의 루트 키가 바뀌면 그 탭에는 새 `UINavigationController`가 만들어집니다. 라이브러리는 새 컨트롤러를 `NativeNavigationConfiguration.navigationController`로 구성한 뒤 함수를 다시 호출해 탭을 교체합니다. 새 스택은 푸시나 팝 전환 없이 나타나고, 이전 스택에 열려 있던 시트는 닫힙니다. 기본 탭의 제목은 루트 키의 `toString()`이고 이미지는 없습니다.
- `NativeNavigation.tabBarHidden()` 메타데이터를 지정한 엔트리가 탭의 백 스택에서 루트 위에 있는 동안에는, 그 위에 다른 엔트리가 더 푸시되어도 탭 바가 숨겨집니다. UIKit의 `hidesBottomBarWhenPushed`를 쓰므로, 지정한 컨트롤러가 팝될 때까지 바가 숨겨진 상태로 유지됩니다. 탭의 루트에 지정하면 효과가 없습니다. 다른 플랫폼에서는 `NativeTabDisplay`가 같은 규칙으로 `tabBar`를 빼고 보여 줍니다.
- `NativeTabBarHidden(hidden)`은 화면의 상태에 따라 탭 바를 숨깁니다. 호출한 엔트리가 선택된 탭의 맨 위에 푸시된 엔트리인 동안 라이브러리가 `UITabBarController.setTabBarHidden(_:animated:)`을 호출합니다. 그 엔트리가 탭의 루트여도 마찬가지입니다. 맨 위가 아닌 화면, 시트, 오버레이, 다른 탭에서 한 호출은 효과가 없고, 엔트리가 팝되면 탭 바가 다시 나타납니다. 선택된 탭의 스택에 있는 `tabBarHidden()` 메타데이터가 탭 바를 숨기는 동안에는 UIKit의 푸시와 팝이 탭 바를 처리하므로 호출이 아무것도 바꾸지 않습니다. 푸시나 팝 도중에 생긴 변경은 전환이 끝난 뒤에 적용합니다. iOS 27은 전환 도중에 바꾼 탭 바를 화면에 반영하지 않기 때문입니다. 다른 플랫폼과 Compose 컨테이너에서는 `NativeTabDisplay`가 보여 주는 화면 중 하나라도 이 함수를 호출하는 동안 `tabBar`를 빼고 보여 줍니다. `NativeTabDisplay` 밖에서는 아무 효과가 없습니다.
- 엔트리 호스트마다 호출 기록을 따로 둡니다. 이전 컨트롤러가 아직 사라지는 중에 같은 화면이 다시 추가되면 그 컨트롤러의 호스트를 다시 쓰며, 탭의 새 내비게이션 컨트롤러나, 백 스택 하나를 쓰는 오버로드에서는 다른 탭의 내비게이션 컨트롤러에서 쓰일 수도 있습니다. 이때 호스트는 지금 자신을 보여 주는 내비게이터에 호출을 알리므로, 탭 바는 전과 같이 콘텐츠의 요청을 따릅니다. 콘텐츠가 이 기록에 닿으므로 기록은 [메모리 규칙](../CONTRIBUTING.md#memory-rule-for-ios-code)에 따라 내비게이터를 약한 참조로만 가집니다.

### 실행 중 탭 속성

- `NativeNavigationConfiguration.tab`은 탭을 만들 때와 루트 키가 바뀔 때만 실행되므로 앱 상태를 따라갈 수 없습니다. 엔트리 콘텐츠도 마찬가지입니다. UIKit은 숨겨진 탭의 뷰를 로드하지 않으므로, 사용자가 한 번도 열지 않은 탭에는 컴포즈된 화면이 없습니다.
- 그래서 `NativeTabDisplay`는 UIKit 컨테이너에서도 `tabBar`를 컴포즈합니다. 디스플레이를 호출한 위치, 즉 디스플레이 자체의 컴포지션에서 공간을 차지하지 않고 그려지지도 않는 레이아웃 안에 시맨틱스를 비운 채 컴포즈하므로, 그 안의 어떤 것도 화면에 보이거나 접근성에 노출되지 않습니다. 어느 탭이 보이든, 탭 바 컨트롤러가 `NativeNavigationViewController`의 루트에 있는 동안에도 계속 실행됩니다.
- `tabBar` 안에서 `LocalNativeTabs`는 디스플레이의 `UITab`들을 탭 인덱스 순서대로 담은 목록입니다. UIKit 컨테이너에서는 `tabBar` 안에서 `null`이 아니지만, 탭이 만들어지기 전에는 비어 있습니다. 탭이 추가되거나 제거될 때, 그리고 루트 키가 바뀌어 탭이 교체될 때 목록이 바뀌므로 이펙트의 키로 `UITab`을 씁니다. 그 밖의 위치와 `tabBar`를 그리는 Compose 컨테이너에서는 `null`입니다.
- `badgeValue`, `title`, `image` 같은 속성은 콘텐츠가 이펙트에서 설정합니다. 이펙트가 컴포지션에서 빠져도 값은 `UITab`에 남으므로 `onDispose`에서 되돌립니다. 교체된 탭은 `NativeNavigationConfiguration.tab`이 첫 값으로 만들고, 그 탭을 키로 하는 이펙트가 현재 값을 다시 설정합니다.
- 다른 플랫폼과 Compose 컨테이너에서 Compose 바를 그리는 `tabBar`는 `LocalNativeTabs`를 보고 동작을 고릅니다. `null`이면 바를 그리고, 그렇지 않으면 탭을 설정하고 아무것도 그리지 않습니다. [README](../README.ko.md#탭-배지-제목-이미지)에 `expect`/`actual` `AppTabBar`로 만든 예가 있습니다.
- 이 목록은 탭 코디네이터가 갱신하는 Compose 상태이고 UIKit은 이 목록을 참조하지 않으므로 [메모리 규칙](../CONTRIBUTING.md#memory-rule-for-ios-code)(영어)이 지켜집니다.

## 탭 화면과 다른 화면의 연결

Navigation 3에는 화면 계층 구조가 없습니다. 화면 사이의 연결은 앱이 어느 디스플레이를 컴포즈하는지, 백 스택에 무엇이 들어 있는지로 정해집니다.

- **탭 화면 전후**(로그인, 온보딩 등): `sample/src/commonMain/kotlin/dev/seungmin/nav3/sample/Swap.kt`처럼 앱이 자체 상태로 디스플레이를 전환합니다. `NativeNavigationViewController` 아래에서는 `NativeNavDisplay`를 대신하는 탭 디스플레이가 루트를 차지합니다. 자세한 내용은 [iPhone Duo](#iphone-duo)를 보세요.
- **탭 위의 전체 화면 흐름**(결제, 카메라 등): 선택된 탭에 흐름을 푸시하고 흐름의 첫 엔트리에 `tabBarHidden()`을 지정합니다. 흐름이 끝나면 그 엔트리들을 백 스택에서 제거합니다. 흐름의 모든 화면에서 탭 바가 숨겨지고, 첫 엔트리가 팝되면 다시 나타납니다.
- **탭 위의 짧은 흐름**(필터, 글쓰기 등): 선택된 탭에서 `NativeSheetSceneStrategy`의 시트나 `DialogSceneStrategy`의 다이얼로그로 띄웁니다.

`NativeNavDisplay`의 엔트리 안에 `NativeTabDisplay`를 넣지 마세요. `NativeNavigationViewController` 아래에서는 안쪽 탭 디스플레이가 루트를 차지해 바깥 스택을 가립니다. Compose 안에 들어가면 바깥 스택의 바와 탭 자체의 바, 두 개의 내비게이션 바가 보입니다.

## Compose 컨테이너

`NativeNavigationConfiguration(containers = NativeContainers.Compose)`를 쓰면 iOS에서도 Android, 데스크톱과 똑같이 디스플레이를 보여 줍니다.

- `NativeNavDisplay`는 모든 매개변수를 받는 `NavDisplay`이므로 전환 관련 매개변수와 공유 요소 전환이 적용됩니다.
- `NativeTabDisplay`는 선택된 백 스택을 `NavDisplay`로 보여 주고 그 아래에 앱의 `tabBar`를 그립니다. `tabBarHidden()` 규칙에 따라, 그리고 화면이 `NativeTabBarHidden`을 호출하는 동안 `tabBar`를 빼고 보여 주며, `backStacks` 오버로드에서는 다른 탭의 루트에서 뒤로 가면 첫 번째 탭을 선택합니다. 백 스택 하나를 쓰는 오버로드는 백 스택 전체를 보여 주므로, 뒤로 가면 한 탭에서 그 앞의 탭으로 넘어갑니다.
- 디스플레이는 `sceneStrategies`에서 `NativeSheetSceneStrategy`를 모두 뺀 뒤 넘깁니다. 그래서 시트 메타데이터가 있는 엔트리는 다음 전략, 보통 `SinglePaneSceneStrategy`가 화면으로 보여 줍니다. 시트가 필요한 앱은 Compose 시트 전략을 직접 추가합니다.
- `LocalNativeNavigationBar`는 `false`이고 `LocalNativeNavigationItem`, `LocalNativeSheetPresentation`, `LocalNativeTabs`는 `null`입니다. UIKit 컨테이너를 쓰는 디스플레이의 화면 안에서도 마찬가지입니다. `navigationBar()`, `navigationItem { }`, `sheet { }` 메타데이터는 효과가 없고 `navigationController`, `tabBarController`, `tab`은 호출되지 않습니다. 화면은 Android에서처럼 상단 앱 바를 직접 그립니다.
- 화면 가장자리에서 스와이프해 뒤로 가기와 백 핸들러는 iOS의 다른 `NavDisplay`와 같이 Compose Multiplatform이 처리합니다.
- `NativeNavigationViewController`는 루트로 계속 쓸 수 있습니다. 루트에 올릴 UIKit 탭 컨테이너가 없으므로 모든 디스플레이를 Compose 안에 그립니다.

대표적인 용도는 Liquid Glass가 없는 iOS입니다. 라이브러리는 이를 확인하지 않고, 앱이 정합니다. 예를 들면 다음과 같습니다.

```kotlin
// iosMain
fun usesLiquidGlass(): Boolean {
    val major = NSProcessInfo.processInfo.operatingSystemVersion.useContents { majorVersion }
    // Info.plist의 UIDesignRequiresCompatibility는 iOS 26 이상에서 이전 디자인을 유지한다
    val compatibility = NSBundle.mainBundle.objectForInfoDictionaryKey("UIDesignRequiresCompatibility") as? NSNumber
    return major >= 26 && compatibility?.boolValue != true
}
```

컨테이너는 디스플레이를 컴포즈하기 전에 한 번만 정합니다. 어느 쪽을 골라도 백 스택이 기준이므로 같은 앱 상태가 양쪽에서 동작하고, 바꿀 때 앱 상태는 고치지 않아도 됩니다.

## iPhone Duo

iPhone Duo는 내비게이션 바 항목과 탭 바를 화면 한쪽(시뮬레이터에서는 trailing 쪽)의 세로 바(vertical bar)로 옮길 수 있습니다. 탭 바는 세로 바의 아래쪽에 놓입니다. 디스플레이가 시스템 컨테이너를 쓰기 때문에 이 배치는 UIKit이 직접 합니다. 탭 버튼과 뒤로 버튼이 세로 바로 옮겨 가고, 세로 바의 너비는 leading 또는 trailing safe area inset으로 Compose에 전달됩니다. 따라서 `WindowInsets.safeDrawing`만큼 패딩을 준 콘텐츠는 세로 바에 가려지지 않습니다.

이 배치는 네이티브 컨테이너가 Compose 안에 들어가 있지 않을 때만 제대로 동작합니다. `UIKitViewController` interop으로 `ComposeUIViewController` 안에 넣은 `UITabBarController`는 접은 상태의 바깥 화면에서는 세로 탭 바를 보여 줍니다. 하지만 펼친 상태의 안쪽 화면에서는 시스템이 세로 바 자리만 잡아 두고 탭을 그리지 않습니다. 일반 `UIViewController`의 직계 자식인 `UITabBarController`는 올바르게 배치됩니다.

`NativeNavigationViewController`가 바로 이 구조를 만들어 줍니다. 그 안에서 처음 컴포즈된 `NativeTabDisplay`는 자신의 탭 바 컨트롤러를 루트 뷰 컨트롤러에 넘기고, 루트 뷰 컨트롤러는 이 컨트롤러를 Compose 뷰 안이 아니라 Compose 뷰 위에 올립니다. 이 디스플레이가 컴포지션에서 빠지면, 가장 오래 기다린 탭 디스플레이가 그 자리를 넘겨받습니다. 컨테이너가 항상 화면 전체를 채우므로 루트를 차지한 탭 디스플레이의 `modifier`는 무시됩니다. 그 디스플레이 바깥에 그린 Compose 콘텐츠는 컨테이너에 가려집니다. `NativeNavDisplay`는 항상 Compose 안에 들어간 채로 있으므로 로그인 디스플레이나 `NativeNavDisplay`를 감싼 앱 자체의 Compose 탭 바는 어느 루트 컨트롤러를 쓰든 똑같이 보입니다.

`UITraitCollection.verticalBarEdge`를 비롯한 iPhone Duo API는 iOS 27.1 SDK에 있습니다. Kotlin/Native는 자기 툴체인을 빌드할 때 쓴 Xcode의 SDK를 기준으로 UIKit 바인딩을 만듭니다(Kotlin/Native 배포판의 `konan/konan.properties`에 있는 `targetToolchain` 항목). 바인딩이 이보다 오래된 SDK 기준이면, Kotlin 코드에서는 `sample/src/iosMain/kotlin/dev/seungmin/nav3/sample/VerticalBarEdge.kt`처럼 키-값 코딩(KVC)으로 이 API를 읽습니다. 세로 바 레이아웃 자체는 바인딩과 관계없이 동작합니다. Xcode가 앱 타깃을 Xcode 자신의 SDK로 링크하기 때문입니다.

---

이 문서는 [영어 원문](how-it-works.md)을 번역한 것입니다. 두 문서의 내용이 다르면 영어 원문이 기준입니다.
