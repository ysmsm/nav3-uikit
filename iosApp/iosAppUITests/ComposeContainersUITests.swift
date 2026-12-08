import XCTest

extension SampleUITestCase {
    /// Passes when a tab button labelled `name` shows `badge`.
    func expectTabBadge(_ name: String, _ badge: String, file: StaticString = #filePath, line: UInt = #line) {
        let matches = app.buttons.matching(NSPredicate(format: "label == %@", name))
        let deadline = Date().addingTimeInterval(5)
        repeat {
            if matches.allElementsBoundByIndex.contains(where: { tabBadge($0) == badge }) { return }
            usleep(200_000)
        } while Date() < deadline
        snapshot("failure")
        XCTFail(
            "tab \(name) has no badge \(badge):\n" + matches.debugDescription
                + "\ntab bar:\n" + app.tabBars.firstMatch.debugDescription,
            file: file, line: line
        )
    }

    /// The badge of a tab button, or nil without a badge. UIKit reports it in the button's value,
    /// badge "1" as "1 item" and badge "2" as "2 items". Where the value is empty, as on iOS 26,
    /// the badge is a text inside the button or over it in the tab bar.
    func tabBadge(_ button: XCUIElement) -> String? {
        if let value = button.value as? String, !value.isEmpty {
            return value.split(separator: " ").first.map(String.init)
        }
        guard button.exists else { return nil }
        let isBadge = { (text: XCUIElement) in text.exists && !text.label.isEmpty && text.label != button.label }
        if let inside = button.staticTexts.allElementsBoundByIndex.first(where: isBadge) {
            return inside.label
        }
        let tabBar = app.tabBars.firstMatch
        guard tabBar.exists else { return nil }
        let frame = button.frame
        return tabBar.staticTexts.allElementsBoundByIndex
            .first { isBadge($0) && $0.frame.intersects(frame) }?
            .label
    }
}

/// `NAV3_CONTAINERS=compose`: the tab sample with `NativeContainers.Compose`, where the displays
/// are drawn in Compose as on Android and desktop. There is no UIKit navigation or tab bar, so the
/// tests only use the sample's own labels.
final class ComposeContainersUITests: SampleUITestCase {
    override var sample: String? { "tabs" }

    override var environment: [String: String] { ["NAV3_CONTAINERS": "compose"] }

    func testNoUIKitContainers() {
        expectBackStack("Home: Home")
        tap("Open detail 1")
        expectBackStack("Home: Home > Detail(id=1)")
        settle()
        XCTAssertEqual(app.navigationBars.count, 0, "UIKit navigation bar shown")
        XCTAssertEqual(app.tabBars.count, 0, "UIKit tab bar shown")
        expectVisible("Search")
        snapshot("compose-detail")
    }

    func testPushAndPopThroughButtons() {
        tap("Open detail 1")
        expectBackStack("Home: Home > Detail(id=1)")
        tap("Push detail 2")
        expectBackStack("Home: Home > Detail(id=1) > Detail(id=2)")
        tap("Pop to root")
        expectBackStack("Home: Home")
        expectVisible("Open detail 1")
    }

    /// NativeSheetSceneStrategy gives no scene, so a sheet entry is shown as a screen in place of
    /// the one below it.
    func testSheetEntryIsShownAsScreen() {
        tap("Open settings sheet")
        expectBackStack("Home: Home > Settings")
        settle()
        XCTAssertFalse(element("Open detail 1").exists, "screen below the sheet entry still shown")
        tap("Close sheet")
        expectBackStack("Home: Home")
    }

    func testEdgeSwipeBack() {
        tap("Open detail 1")
        tap("Push detail 2")
        expectBackStack("Home: Home > Detail(id=1) > Detail(id=2)")
        settle()
        edgeSwipeBack()
        expectBackStack("Home: Home > Detail(id=1)")
    }

    /// Back at the root of another tab selects the first tab, as in Navigation 3's multiple back
    /// stack recipe.
    func testEdgeSwipeBackAtTabRootSelectsFirstTab() {
        tap("Profile")
        expectBackStack("Profile: Profile")
        settle()
        edgeSwipeBack()
        expectBackStack("Home: Home")
    }

    func testSwitchTabsThroughComposeTabBar() {
        tap("Open detail 1")
        expectBackStack("Home: Home > Detail(id=1)")
        tap("Search")
        expectBackStack("Search: SearchHome")
        tap("Open detail 2")
        expectBackStack("Search: SearchHome > Detail(id=2)")
        tap("Home")
        expectBackStack("Home: Home > Detail(id=1)")
        tap("Search")
        expectBackStack("Search: SearchHome > Detail(id=2)")
    }

    func testTabBarHiddenHidesComposeTabBar() {
        expectVisible("Search")
        tap("Open focus")
        expectVisible("Tab bar hidden here")
        settle()
        XCTAssertFalse(element("Search").exists, "Compose tab bar shown")
        snapshot("compose-focus")
        tap("Next step")
        expectBackStack("Home: Home > Focus > Detail(id=1)")
        settle()
        XCTAssertFalse(element("Search").exists, "Compose tab bar shown inside the flow")
        tap("Pop to root")
        expectBackStack("Home: Home")
        expectVisible("Search")
    }

    /// `NativeTabBarHidden` leaves out the Compose tab bar while the screen asks for it.
    func testNativeTabBarHiddenHidesComposeTabBar() {
        tap("Profile")
        expectBackStack("Profile: Profile")
        tap("Expand")
        settle()
        XCTAssertFalse(element("Search").exists, "Compose tab bar shown while expanded")
        snapshot("compose-expanded")
        tap("Collapse")
        expectVisible("Search")
    }

    /// The sample's tab bar draws the badge itself when the display draws `tabBar`.
    func testBadgeInComposeTabBar() {
        tap("Profile")
        tap("Search badge: 0")
        expectVisible("Search badge: 1")
        expectVisible("1")
    }
}

/// `NAV3_SAMPLE=restart`, as `TabRestartUITests`: what a new root does to a tab's sheet and badge.
final class TabRestartSheetUITests: SampleUITestCase {
    override var sample: String? { "restart" }

    /// A new root replaces the tab's UITab, and the sample's `tabBar` sets the badge on the new one.
    func testBadgeSurvivesNewRoots() {
        tap("Second badge: 0")
        expectTabBadge("Second", "1")
        tap("Restart on First")
        expectBackStack("First: TabRoot(session=1, tab=0)")
        expectTabBadge("Second", "1")
        tap("Second badge: 1")
        expectTabBadge("Second", "2")
    }

    /// A sheet of the old stack goes away with it, and the new stack can present its own.
    func testNewRootDismissesSheet() {
        tap("Open sheet")
        expectBackStack("First: TabRoot(session=0, tab=0) > Settings")
        tap("Restart from sheet")
        expectBackStack("First: TabRoot(session=1, tab=0)")
        expectVisible("native=1,1")
        settle()
        XCTAssertFalse(element("Restart from sheet").exists, "sheet of the old stack still shown")
        tap("Open sheet")
        expectBackStack("First: TabRoot(session=1, tab=0) > Settings")
        expectVisible("Restart from sheet")
        tap("Close sheet")
        expectBackStack("First: TabRoot(session=1, tab=0)")
        settle()
        XCTAssertFalse(element("Restart from sheet").exists, "sheet still shown after closing")
    }
}
