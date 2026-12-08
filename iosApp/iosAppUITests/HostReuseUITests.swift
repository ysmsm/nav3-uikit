import XCTest

/// Adds an entry back while the screen that showed it is still composed: its controller has left
/// the navigation stack, but Compose has not yet disposed its content. The sample schedules the
/// change itself, because XCUITest waits for UIKit to be idle before each tap and so never lands
/// inside these windows. The screen must come back with UIKit and the back stack in step
/// ("native=" is how many screens the navigation stack holds).
final class HostReuseUITests: SampleUITestCase {
    override var environment: [String: String] {
        ProcessInfo.processInfo.environment["NAV3_DECORATORS"].map { ["NAV3_DECORATORS": $0] } ?? [:]
    }

    /// The entry comes back once the pop animation has finished.
    func testReopenAfterPop() {
        reopen(with: "Pop and reopen")
    }

    /// The entry comes back while the pop still animates.
    func testReopenDuringPop() {
        reopen(with: "Pop and reopen fast")
    }

    private func reopen(with button: String, file: StaticString = #filePath, line: UInt = #line) {
        tap("Open detail 1")
        expectBackStack("Home > Detail(id=1)", file: file, line: line)
        tap(button)
        settle()
        XCTAssertEqual(app.state, .runningForeground, "the app stopped", file: file, line: line)
        expectBackStack("Home > Detail(id=1)", file: file, line: line)
        expectVisible("native=2", file: file, line: line)
        XCTAssertTrue(app.navigationBars["Detail 1"].waitForExistence(timeout: 5), file: file, line: line)
        snapshot("reopened")

        // The screen works and UIKit follows the back stack from here on.
        tap("Push detail 2")
        expectBackStack("Home > Detail(id=1) > Detail(id=2)", file: file, line: line)
        expectVisible("native=3", file: file, line: line)
        tapBack()
        expectBackStack("Home > Detail(id=1)", file: file, line: line)
        expectVisible("native=2", file: file, line: line)
        tapBack()
        expectBackStack("Home", file: file, line: line)
    }

    /// Screens below the top one leave the navigation stack without disappearing again.
    func testReopenAfterPopFromDeepStack() {
        tap("Push ten")
        expectBackStack("Home > " + (1...10).map { "Detail(id=\($0))" }.joined(separator: " > "))
        tap("Pop to root")
        expectBackStack("Home")
        tap("Open detail 1")
        XCTAssertEqual(app.state, .runningForeground, "the app stopped")
        expectBackStack("Home > Detail(id=1)")
        expectVisible("native=2")
        tapBack()
        expectBackStack("Home")
    }

    /// A sheet's entry becomes the pushed root while its sheet is still up, so the screen waits for
    /// the sheet's content to leave instead of composing the entry a second time.
    func testSheetBecomesRoot() {
        tap("Open settings sheet")
        expectVisible("Settings sheet")
        tap("Show as screen")
        settle()
        XCTAssertEqual(app.state, .runningForeground, "the app stopped")
        expectBackStack("Settings")
        tap("Open filter sheet")
        expectBackStack("Settings > Filter")
        expectVisible("Filter sheet")
    }

    /// A screen leaves the stack while the push of the next one still animates, which UIKit applies
    /// after the push on iOS 18 and at once on later versions. UIKit's stack follows the back stack,
    /// and its pops still reach the app.
    func testDropScreenDuringPush() {
        tap("Open detail 1")
        tap("Push next and drop this")
        settle()
        XCTAssertEqual(app.state, .runningForeground, "the app stopped")
        expectBackStack("Home > Detail(id=2)")
        expectVisible("native=2")
        tap("Push detail 3")
        expectBackStack("Home > Detail(id=2) > Detail(id=3)")
        edgeSwipeBack()
        expectBackStack("Home > Detail(id=2)")
        expectVisible("native=2")
        tapBack()
        expectBackStack("Home")
        assertLiveControllers(1)
    }

    /// Reopening repeatedly leaves no screen behind.
    func testReopenedControllersAreReleased() {
        tap("Open detail 1")
        tap("Pop and reopen")
        settle()
        tap("Pop and reopen fast")
        settle()
        expectBackStack("Home > Detail(id=1)")
        expectVisible("native=2")
        tap("Pop to root")
        expectBackStack("Home")
        assertLiveControllers(1)
    }
}

/// The tab sample: a tab whose new root was already in its back stack (`[Home, Focus]` becomes
/// `[Focus]`). The tab gets a new navigation stack while that screen's content is still composed.
final class TabHostReuseUITests: SampleUITestCase {
    override var sample: String? { "tabs" }

    /// The new root is the screen on top.
    func testNewRootIsShownEntry() {
        tap("Open focus")
        expectBackStack("Home: Home > Focus")
        tap("Restart tab at focus")
        checkFocusRoot()
    }

    /// The new root is a screen below the top one, which is off screen.
    func testNewRootIsCoveredEntry() {
        tap("Open focus")
        tap("Next step")
        expectBackStack("Home: Home > Focus > Detail(id=1)")
        tap("Restart tab at focus")
        checkFocusRoot()
    }

    /// The tab's root leaves the back stack under a pushed screen (`[Home, Focus, Detail]` becomes
    /// `[Focus, Detail]`), so the new navigation controller takes over the shown screen's
    /// controller. Its back button and swipe-back still pop it.
    func testShownEntryMovesToNewRoot() {
        tap("Open focus")
        tap("Next step")
        expectBackStack("Home: Home > Focus > Detail(id=1)")
        tap("Drop tab root")
        settle()
        XCTAssertEqual(app.state, .runningForeground, "the app stopped")
        expectBackStack("Home: Focus > Detail(id=1)")
        tapBack()
        expectBackStack("Home: Focus")
        expectVisible("native=1,1,1")
        tap("Next step")
        expectBackStack("Home: Focus > Detail(id=1)")
        edgeSwipeBack()
        expectBackStack("Home: Focus")
    }

    /// The tab gets a new root while its sheet is still being dismissed, and the new stack shows
    /// the same sheet.
    func testNewRootWhileSheetDismisses() {
        tap("Open settings sheet")
        expectVisible("Settings sheet")
        tap("Restart tab under sheet")
        settle()
        XCTAssertEqual(app.state, .runningForeground, "the app stopped")
        expectBackStack("Home: Focus > Settings")
        expectVisible("Settings sheet")
        tap("Close sheet")
        expectBackStack("Home: Focus")
        expectVisible("native=1,1,1")
    }

    /// The tab is switched away while UIKit still has a push to apply after the running one. The
    /// tab shows its back stack when it comes back, and its pops reach the app.
    func testTabSwitchedDuringPush() {
        tap("Push two and switch tab")
        expectBackStack("Search: SearchHome")
        settle()
        selectTab("Home")
        expectBackStack("Home: Home > Detail(id=1) > Detail(id=2)")
        settle()
        edgeSwipeBack()
        expectBackStack("Home: Home > Detail(id=1)")
        tapBack()
        expectBackStack("Home: Home")
        assertLiveControllers(3)
    }

    private func checkFocusRoot() {
        settle()
        XCTAssertEqual(app.state, .runningForeground, "the app stopped")
        expectBackStack("Home: Focus")
        expectVisible("native=1,1,1")
        // A root shows the tab bar, even with tabBarHidden().
        let search = tabButton("Search")
        XCTAssertTrue(search.waitForExistence(timeout: 5))
        XCTAssertTrue(search.isHittable, "tab bar hidden on the new root")
        snapshot("focus-as-root")

        tap("Next step")
        expectBackStack("Home: Focus > Detail(id=1)")
        tapBack()
        expectBackStack("Home: Focus")
        expectVisible("native=1,1,1")

        selectTab("Search")
        expectBackStack("Search: SearchHome")
        selectTab("Focus")
        expectBackStack("Home: Focus")
    }
}

/// The single back stack tab sample: a screen moves to a tab that comes earlier in the tab bar,
/// whose navigation stack is updated before the stack the screen leaves.
final class StackTabHostReuseUITests: SampleUITestCase {
    override var sample: String? { "stack-tabs" }

    func testScreenMovesToEarlierTab() {
        selectTab("Search")
        tap("Open detail 2")
        tap("ViewModel taps: 0")
        expectVisible("ViewModel taps: 1")
        tap("Move to Home tab")
        settle()
        XCTAssertEqual(app.state, .runningForeground, "the app stopped")
        expectVisible("backStack: SearchHome > Home > Detail(id=2)")
        expectVisible("native=2,1,0")
        XCTAssertTrue(isTabSelected("Home"))
        // The screen kept its state.
        expectVisible("ViewModel taps: 1")
        tapBack()
        expectVisible("backStack: SearchHome > Home")
        expectVisible("native=1,1,0")
        assertLiveControllers(2)
    }
}
