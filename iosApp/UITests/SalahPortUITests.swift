import XCTest
import UIKit

@MainActor
final class SalahPortUITests: XCTestCase {
    private func openTraining(_ app: XCUIApplication) {
        app.launchArguments = ["--start-settings"]
        app.launch()
        XCTAssertTrue(app.staticTexts["Settings"].waitForExistence(timeout: 30), app.debugDescription)
        let entry = app.descendants(matching: .any)["salah-training-entry"].firstMatch
        for _ in 0..<12 {
            if entry.exists && entry.isHittable { break }
            app.swipeUp()
        }
        XCTAssertTrue(entry.isHittable, app.debugDescription)
        entry.tap()
        XCTAssertTrue(app.staticTexts["Salah Training Lab"].waitForExistence(timeout: 10), app.debugDescription)
        XCTAssertFalse(app.buttons["Open Training Lab"].exists)
    }

    func testDirectTrainingNavigationAndUnavailableSensorsPreserveLibrary() {
        continueAfterFailure = false
        let app = XCUIApplication()
        openTraining(app)
        XCTAssertTrue(app.staticTexts["Record a full prayer"].exists, app.debugDescription)
        app.buttons["Start full-prayer recording"].tap()
        let unavailable = app.staticTexts.matching(NSPredicate(format: "label CONTAINS %@", "Motion sensors are unavailable")).firstMatch
        XCTAssertTrue(unavailable.waitForExistence(timeout: 15), app.debugDescription)
        app.buttons["Library"].tap()
        XCTAssertTrue(app.staticTexts["Review & explore"].waitForExistence(timeout: 10), app.debugDescription)
        app.buttons["Testing"].tap()
        XCTAssertTrue(app.staticTexts["Model testing"].waitForExistence(timeout: 10), app.debugDescription)
        XCTAssertTrue(app.staticTexts.matching(NSPredicate(format: "label CONTAINS %@", "App-open monitoring only")).firstMatch.exists)
        let attachment = XCTAttachment(screenshot: app.screenshot())
        attachment.name = "Training Lab app-open limitation"
        attachment.lifetime = .keepAlways
        add(attachment)
    }

    #if targetEnvironment(simulator)
    func testRecoveryExplainsMissingMotionHardware() {
        let app = XCUIApplication()
        openTraining(app)
        app.buttons["Testing"].tap()
        let unavailable = app.staticTexts.matching(NSPredicate(
            format: "label CONTAINS %@", "Motion history is unavailable on this device."
        )).firstMatch
        for _ in 0..<6 {
            if unavailable.exists { break }
            app.swipeUp()
        }
        XCTAssertTrue(unavailable.waitForExistence(timeout: 5), app.debugDescription)
        let toggle = app.descendants(matching: .any)["prayer-motion-recovery"].firstMatch
        XCTAssertTrue(toggle.exists)
        XCTAssertFalse(toggle.isEnabled)
    }
    #endif

    func testTrainingRemainsReachableInLandscapeWithLargeText() {
        continueAfterFailure = false
        XCUIDevice.shared.orientation = .landscapeLeft
        defer { XCUIDevice.shared.orientation = .portrait }
        let app = XCUIApplication()
        app.launchArguments = ["--start-settings", "-UIPreferredContentSizeCategoryName", "UICTContentSizeCategoryAccessibilityXL"]
        app.launch()
        let entry = app.descendants(matching: .any)["salah-training-entry"].firstMatch
        for _ in 0..<16 {
            if entry.exists && entry.isHittable { break }
            app.swipeUp()
        }
        XCTAssertTrue(entry.isHittable, app.debugDescription)
        entry.tap()
        XCTAssertTrue(app.staticTexts["Salah Training Lab"].waitForExistence(timeout: 10), app.debugDescription)
        for name in ["Record", "Library", "Testing"] {
            XCTAssertTrue(app.buttons[name].isHittable, app.debugDescription)
        }
    }
}
