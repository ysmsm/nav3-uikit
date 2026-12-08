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
