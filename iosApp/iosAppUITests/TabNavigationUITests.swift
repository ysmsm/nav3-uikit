import XCTest

/// Drives the tab sample (`NAV3_SAMPLE=tabs`): one Navigation 3 back stack per tab inside a
/// native UITabBarController. Every screen prints "backStack: <tab>: <stack>" at the top.
///
/// The tests find tab buttons and the back button by label and identifier rather than through
/// `app.tabBars` and `app.navigationBars`, because on iPhone Duo the system moves both into the
/// vertical bar.
final class TabNavigationUITests: SampleUITestCase {
    override var sample: String? { "tabs" }

    override func tearDown() {
        XCUIDevice.shared.orientation = .portrait
    }

    func testEachTabKeepsItsOwnStack() {
        expectBackStack("Home: Home")
        tap("Open detail 1")
        expectBackStack("Home: Home > Detail(id=1)")
        snapshot("home-detail")

        selectTab("Search")
        expectBackStack("Search: SearchHome")
        tap("Open detail 1")
        expectBackStack("Search: SearchHome > Detail(id=1)")
        tap("ViewModel taps: 0")
        expectVisible("ViewModel taps: 1")

        // Detail(1) is on both stacks, but each tab has its own ViewModel for it.
        selectTab("Home")
        expectBackStack("Home: Home > Detail(id=1)")
        expectVisible("ViewModel taps: 0")

        selectTab("Search")
        expectBackStack("Search: SearchHome > Detail(id=1)")
        expectVisible("ViewModel taps: 1")
        XCTAssertTrue(isTabSelected("Search"))
    }

    func testStateSurvivesTabSwitch() {
        tap("remember: 0")
        tap("rememberSaveable: 0")
        selectTab("Profile")
        expectBackStack("Profile: Profile")
        selectTab("Home")
        expectBackStack("Home: Home")
        expectVisible("remember: 1")
        expectVisible("rememberSaveable: 1")
    }

    func testBackInsideTab() {
        tap("Open detail 1")
        tap("Push detail 2")
        expectBackStack("Home: Home > Detail(id=1) > Detail(id=2)")
        snapshot("detail-2")
        edgeSwipeBack()
        expectBackStack("Home: Home > Detail(id=1)")
        tapBack()
        expectBackStack("Home: Home")
    }

    /// Tapping the selected tab again pops its navigation stack to the root, which UIKit does on
    /// its own; the back stack has to follow.
    func testReselectingTabPopsToRoot() {
        tap("Open detail 1")
        tap("Push detail 2")
        expectBackStack("Home: Home > Detail(id=1) > Detail(id=2)")
        selectTab("Home")
        expectBackStack("Home: Home")
    }

    func testProgrammaticTabSelection() {
        tap("Go to Profile tab")
        expectBackStack("Profile: Profile")
        XCTAssertTrue(isTabSelected("Profile"))
        tap("Go to Home tab")
        expectBackStack("Home: Home")
        XCTAssertTrue(isTabSelected("Home"))
    }

    func testPushIntoHiddenTab() {
        tap("Push detail 7 in Search tab")
        expectBackStack("Home: Home")
        selectTab("Search")
        expectBackStack("Search: SearchHome > Detail(id=7)")
        XCTAssertTrue(app.navigationBars["Detail 7"].waitForExistence(timeout: 5))
        tapBack()
        expectBackStack("Search: SearchHome")
    }

    /// A sheet added to a tab that is not on screen is presented once that tab appears.
    func testSheetInHiddenTab() {
        tap("Open sheet in Search tab")
        expectBackStack("Home: Home")
        selectTab("Search")
        expectBackStack("Search: SearchHome > Settings")
        tap("Close sheet")
        expectBackStack("Search: SearchHome")
    }

    func testSheetInsideTab() {
        tap("Open settings sheet")
        expectBackStack("Home: Home > Settings")
        snapshot("settings-sheet")
        tap("Close sheet")
        expectBackStack("Home: Home")
    }

    func testNavigationBarHiddenInsideTab() {
        selectTab("Profile")
        tap("Open immersive")
        expectBackStack("Profile: Profile > Immersive")
        snapshot("immersive")
        tap("Back")
        expectBackStack("Profile: Profile")
    }

    /// Screens popped inside any tab must be released; only the three tab roots stay alive.
    func testPoppedControllersAreReleased() {
        tap("Open detail 1")
        tap("Push detail 2")
        tap("Pop to root")
        expectBackStack("Home: Home")
        selectTab("Search")
        tap("Open detail 1")
        tap("Push detail 2")
        tapBack()
        tapBack()
        expectBackStack("Search: SearchHome")
        selectTab("Home")
        tap("Open settings sheet")
        tap("Close sheet")
        expectBackStack("Home: Home")
        assertLiveControllers(3)
    }

    func testContainerPlacement() {
        XCTAssertTrue(element(expectedPlacement).waitForExistence(timeout: 5))
    }

    func testTabBarHiddenWhenPushed() {
        tap("Open focus")
        expectVisible("Tab bar hidden here")
        settle()
        let search = tabButton("Search")
        XCTAssertFalse(search.exists && search.isHittable, "tab bar still shown")
        snapshot("focus")
        tapBack()
        expectBackStack("Home: Home")
        XCTAssertTrue(tabButton("Search").waitForExistence(timeout: 5))
        XCTAssertTrue(tabButton("Search").isHittable)
    }

    /// A full-screen flow over the tabs: `tabBarHidden()` on its first screen keeps the tab bar
    /// hidden while later screens are pushed on top, until that screen is popped.
    func testFullScreenFlowKeepsTabBarHidden() {
        let search = tabButton("Search")
        tap("Open focus")
        tap("Next step")
        expectBackStack("Home: Home > Focus > Detail(id=1)")
        settle()
        XCTAssertFalse(search.exists && search.isHittable, "tab bar shown inside the flow")
        snapshot("flow-detail")

        tapBack()
        expectBackStack("Home: Home > Focus")
        settle()
        XCTAssertFalse(search.exists && search.isHittable, "tab bar shown inside the flow")

        tapBack()
        expectBackStack("Home: Home")
        XCTAssertTrue(search.waitForExistence(timeout: 5))
        XCTAssertTrue(search.isHittable)
    }

    /// `tabBarHidden()` on a tab's root has no effect: the tab bar stays shown on a root that has
    /// it and on the screens pushed after it.
    func testTabBarShownOnRootWithTabBarHidden() {
        let search = tabButton("Search")
        tap("Open focus")
        expectBackStack("Home: Home > Focus")
        tap("Restart tab at focus root")
        expectBackStack("Home: FocusRoot")
        settle()
        snapshot("focus-root")
        XCTAssertTrue(search.exists && search.isHittable, "tab bar hidden on a root with tabBarHidden()")

        tap("Next step")
        expectBackStack("Home: FocusRoot > Detail(id=1)")
        settle()
        XCTAssertTrue(search.exists && search.isHittable, "tab bar hidden above a root with tabBarHidden()")

        tapBack()
        expectBackStack("Home: FocusRoot")
        settle()
        XCTAssertTrue(search.exists && search.isHittable, "tab bar hidden after popping back to the root")
    }

    /// The sample's `tabBar` sets the Search tab's badge from state through `LocalNativeTabs`.
    func testBadgeFollowsState() {
        selectTab("Profile")
        expectBackStack("Profile: Profile")
        XCTAssertNil(tabBadge(tabButton("Search")), "badge before any was set: \(String(describing: tabButton("Search").value))")
        tap("Search badge: 0")
        expectTabBadge("Search", "1")
        tap("Search badge: 1")
        expectTabBadge("Search", "2")
        snapshot("search-badge")
        selectTab("Search")
        expectBackStack("Search: SearchHome")
        expectTabBadge("Search", "2")
    }
}
