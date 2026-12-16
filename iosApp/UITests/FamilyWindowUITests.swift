import XCTest
import UIKit

@MainActor
final class FamilyWindowUITests: XCTestCase {
    func testFamilyFitsWideWindowsWithOrWithoutASavedSession() throws {
        continueAfterFailure = false
        XCUIDevice.shared.orientation = .landscapeLeft
        defer { XCUIDevice.shared.orientation = .portrait }
        let app = XCUIApplication()
        app.launchArguments = ["--start-family", "--desktop-navigation", "-deenly_guide_tips_enabled", "NO"]
        app.launch()
        let window = app.windows.firstMatch.frame
        guard window.width >= 800, window.height >= 600 else {
            throw XCTSkip("Run with a wide iPad or Mac window.")
        }
        let back = app.buttons["family-back-to-app"]
        XCTAssertTrue(back.waitForExistence(timeout: 30))
        let search = app.textFields["Search family"]
        if search.waitForExistence(timeout: 5) {
            // A saved Family session exercises both panes without opening or
            // marking any conversation as read.
            let detail = app.descendants(matching: .any)["family-conversation-placeholder"].firstMatch
            XCTAssertTrue(detail.waitForExistence(timeout: 5))
            XCTAssertLessThan(search.frame.maxX, detail.frame.minX)
            XCTAssertLessThanOrEqual(search.frame.width, 400)
            XCTAssertTrue(app.buttons["Family settings"].isHittable)
        } else {
            let login = app.buttons["Connect with family"]
            XCTAssertTrue(login.waitForExistence(timeout: 5))
            XCTAssertLessThanOrEqual(login.frame.width, 520)
            XCTAssertGreaterThan(login.frame.minX, back.frame.maxX)
        }
    }
}
