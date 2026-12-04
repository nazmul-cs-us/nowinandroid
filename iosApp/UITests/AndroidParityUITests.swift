import XCTest
import UIKit

@MainActor
final class AndroidParityUITests: XCTestCase {
    func testExpandedQuranShowsReaderAndCloseAction() {
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launchArguments = ["--expand-insight=2"]
        app.launch()
        let heading = app.staticTexts["todayQuranSurahName"]
        XCTAssertTrue(heading.waitForExistence(timeout: 30), app.debugDescription)
        XCTAssertTrue(app.buttons["Collapse insight"].exists, app.debugDescription)
        let play = app.descendants(matching: .any)["todayQuranPlayback"].firstMatch
        let close = app.buttons["Collapse insight"].firstMatch
        XCTAssertTrue(play.waitForExistence(timeout: 10), app.debugDescription)
        XCTAssertEqual(play.frame.midY, close.frame.midY, accuracy: 0.5)
        let passageCount = app.staticTexts.matching(NSPredicate(format: "label MATCHES %@", "^[0-9]+ · [0-9]+ AYAT$")).firstMatch
        XCTAssertTrue(passageCount.waitForExistence(timeout: 30), app.debugDescription)
        let page = app.staticTexts.matching(NSPredicate(format: "label MATCHES %@", "^Page [0-9]+ of [0-9]+$")).firstMatch
        XCTAssertTrue(page.waitForExistence(timeout: 30), app.debugDescription)
        let image = XCTAttachment(screenshot: app.screenshot())
        image.name = "Expanded Quran parity"
        image.lifetime = .keepAlways
        add(image)
    }

    func testExpandedPrayerNowAlignsItsHeaderAndFooter() {
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launchArguments = ["--expand-insight=0"]
        app.launch()
        let headline = app.descendants(matching: .any)["prayerNowHeadline"].firstMatch
        XCTAssertTrue(headline.waitForExistence(timeout: 30), app.debugDescription)
        let footer = app.descendants(matching: .any)["prayerNowFooter"].firstMatch
        XCTAssertTrue(footer.waitForExistence(timeout: 10), app.debugDescription)
        let window = app.windows.firstMatch.frame
        XCTAssertGreaterThanOrEqual(headline.frame.minX, window.minX + 23)
        XCTAssertEqual(footer.frame.minX, headline.frame.minX, accuracy: 1)
        XCTAssertLessThanOrEqual(footer.frame.maxY, window.maxY - 23)
        let next = app.staticTexts["Next Prayer"].firstMatch
        let forecast = app.staticTexts["Forecast"].firstMatch
        if forecast.exists {
            XCTAssertEqual(next.frame.minY, forecast.frame.minY, accuracy: 2)
        }
        let compass = app.descendants(matching: .any)["prayerNowCompass"].firstMatch
        let close = app.buttons["Collapse insight"].firstMatch
        XCTAssertTrue(compass.exists && close.exists, app.debugDescription)
        XCTAssertEqual(compass.frame.midY, close.frame.midY, accuracy: 2)
        let image = XCTAttachment(screenshot: app.screenshot())
        image.name = "Aligned Prayer now reader"
        image.lifetime = .keepAlways
        add(image)
    }

    func testIPadReadersFillWindowWithReadableContent() throws {
        continueAfterFailure = false
        defer { XCUIDevice.shared.orientation = .portrait }
        for orientation: UIDeviceOrientation in [.landscapeLeft, .portrait] {
            XCUIDevice.shared.orientation = orientation
            for page in [0, 2, 4] {
                let app = XCUIApplication()
                app.launchArguments = ["--start-home", "--expand-insight=\(page)"]
                app.launch()
                let reader = app.descendants(matching: .any)["home-insight-reader"].firstMatch
                XCTAssertTrue(reader.waitForExistence(timeout: 30), app.debugDescription)
                let close = app.buttons["Collapse insight"].firstMatch
                XCTAssertTrue(close.waitForExistence(timeout: 10), app.debugDescription)
                let window = app.windows.firstMatch.frame
                guard min(window.width, window.height) >= 600 else {
                    throw XCTSkip("Run this layout check on an iPad.")
                }
                XCTAssertEqual(reader.frame.width, window.width, accuracy: 2)
                XCTAssertGreaterThanOrEqual(close.frame.minY, window.minY + 24)
                XCTAssertLessThanOrEqual(close.frame.maxX, window.maxX)
                if page == 0 {
                    let footer = app.descendants(matching: .any)["prayerNowFooter"].firstMatch
                    XCTAssertTrue(footer.waitForExistence(timeout: 10))
                    XCTAssertLessThanOrEqual(footer.frame.width, 721)
                    XCTAssertEqual(footer.frame.midX, window.midX, accuracy: 2)
                } else if page == 2 {
                    let mushaf = app.descendants(matching: .any)["todayQuranMushaf"].firstMatch
                    XCTAssertTrue(mushaf.waitForExistence(timeout: 30), app.debugDescription)
                    XCTAssertLessThanOrEqual(mushaf.frame.width, 641)
                    XCTAssertEqual(mushaf.frame.midX, window.midX, accuracy: 2)
                    XCTAssertLessThanOrEqual(mushaf.frame.maxY, window.maxY - 12)
                }
                let title = app.descendants(matching: .any)["insight-reader-title"].firstMatch
                if page != 0 {
                    let content = app.descendants(matching: .any)["insight-expanded-content"].firstMatch
                    XCTAssertTrue(content.waitForExistence(timeout: 10), app.debugDescription)
                    XCTAssertEqual(title.frame.minX, content.frame.minX, accuracy: 2)
                    XCTAssertEqual(close.frame.maxX, content.frame.maxX + 10, accuracy: 2)
                }
                let image = XCTAttachment(screenshot: app.screenshot())
                image.name = "iPad reader \(page) \(orientation == .portrait ? "portrait" : "landscape")"
                image.lifetime = .keepAlways
                add(image)
                app.terminate()
            }
        }
    }

    func testDesktopHomePlacesPrayerTimesBesideInsights() throws {
        continueAfterFailure = false
        XCUIDevice.shared.orientation = .landscapeLeft
        defer { XCUIDevice.shared.orientation = .portrait }
        let app = XCUIApplication()
        app.launchArguments = ["--start-home", "--desktop-navigation"]
        app.launch()
        let window = app.windows.firstMatch.frame
        guard window.width >= 800 else { throw XCTSkip("Use a wide iPad simulator for the Mac layout.") }
        let rail = app.descendants(matching: .any)["desktopNavigation"].firstMatch
        let artwork = app.descendants(matching: .any)["desktop-home-canvas"].firstMatch
        let schedule = app.descendants(matching: .any)["home-prayer-schedule"].firstMatch
        let location = app.descendants(matching: .any)["home-location-weather"].firstMatch
        XCTAssertTrue(rail.waitForExistence(timeout: 30), app.debugDescription)
        XCTAssertTrue(artwork.exists && schedule.exists && location.exists, app.debugDescription)
        XCTAssertLessThan(rail.frame.maxX, artwork.frame.minX)
        XCTAssertLessThan(artwork.frame.maxX, schedule.frame.minX)
        XCTAssertGreaterThan(location.frame.minY, artwork.frame.maxY)
        XCTAssertEqual(location.frame.minX, artwork.frame.minX, accuracy: 2)
        XCTAssertEqual(artwork.frame.width, schedule.frame.width, accuracy: 2)
        let voice = app.buttons["nowNudgeVoiceButton"].firstMatch
        XCTAssertTrue(voice.exists)
        XCTAssertLessThan(voice.frame.maxX, artwork.frame.minX)
        XCTAssertFalse(app.tabBars.firstMatch.exists)
        artwork.swipeLeft()
        XCTAssertTrue(app.staticTexts["TODAY'S SALAH"].waitForExistence(timeout: 10), app.debugDescription)
    }

    func testIPadUsesDashboardInBothOrientations() throws {
        continueAfterFailure = false
        defer { XCUIDevice.shared.orientation = .portrait }
        for orientation: UIDeviceOrientation in [.landscapeLeft, .portrait] {
            XCUIDevice.shared.orientation = orientation
            let app = XCUIApplication()
            app.launch()
            let skip = app.buttons["Skip for now"]
            if skip.waitForExistence(timeout: 5) { skip.tap() }
            let window = app.windows.firstMatch.frame
            guard min(window.width, window.height) >= 600 else { throw XCTSkip("Run on an iPad.") }
            let home = app.descendants(matching: .any)["desktop-home"].firstMatch
            XCTAssertTrue(home.waitForExistence(timeout: 30), app.debugDescription)
            XCTAssertTrue(app.staticTexts["Insights"].exists)
            XCTAssertTrue(app.staticTexts["Prayer times"].exists)
            let image = XCTAttachment(screenshot: app.screenshot())
            image.name = orientation == .portrait ? "iPad Home portrait" : "iPad Home landscape"
            image.lifetime = .keepAlways
            add(image)
            app.terminate()
        }
    }

    func testHomeFitsTheWindowAndScrollsToItsLocationRow() throws {
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launchArguments = []
        app.launch()
        let skip = app.buttons["Skip for now"]
        if skip.waitForExistence(timeout: 5) { skip.tap() }
        XCTAssertTrue(app.buttons["Settings"].waitForExistence(timeout: 30), app.debugDescription)
        for _ in 0..<8 {
            let dismiss = app.buttons["appGuideTipDismiss"]
            if !dismiss.waitForExistence(timeout: 1) { break }
            dismiss.tap()
        }
        let window = app.windows.firstMatch.frame
        guard min(window.width, window.height) < 600 else { throw XCTSkip("Run this phone layout test on an iPhone.") }
        XCTAssertFalse(app.staticTexts["Prayer times"].exists, "Prayer times starts inside the closed disclosure.")
        let toggle = app.descendants(matching: .any)["homeExploreDividerToggle"].firstMatch
        XCTAssertTrue(toggle.waitForExistence(timeout: 10), app.debugDescription)
        for _ in 0..<4 {
            if toggle.isHittable { break }
            app.swipeUp()
        }
        toggle.tap()
        XCTAssertTrue(app.staticTexts["Prayer times"].waitForExistence(timeout: 10), app.debugDescription)
        let schedule = app.descendants(matching: .any)["home-prayer-schedule"].firstMatch
        XCTAssertTrue(schedule.waitForExistence(timeout: 10), app.debugDescription)
        let expanded = XCTAttachment(screenshot: app.screenshot())
        expanded.name = "Expanded prayer schedule on iOS"
        expanded.lifetime = .keepAlways
        add(expanded)
        XCTAssertGreaterThanOrEqual(schedule.frame.minX, window.minX)
        XCTAssertLessThanOrEqual(schedule.frame.maxX, window.maxX)
        for name in ["Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha"] {
            let card = app.descendants(matching: .any)["home-prayer-" + name].firstMatch
            if card.exists {
                XCTAssertGreaterThanOrEqual(card.frame.minX, window.minX)
                XCTAssertLessThanOrEqual(card.frame.maxX, window.maxX)
                XCTAssertLessThanOrEqual(card.frame.width, 550)
            }
        }
        app.swipeDown()
        XCTAssertTrue(app.staticTexts["Prayer times"].waitForNonExistence(timeout: 10),
                      "Scrolling back toward the top must collapse the prayer section.")
        let location = app.descendants(matching: .any)["home-location-weather"].firstMatch
        XCTAssertTrue(location.exists, app.debugDescription)
        for _ in 0..<10 {
            if location.isHittable { break }
            app.swipeUp()
        }
        XCTAssertTrue(location.isHittable, "The bottom of Home must remain reachable by scrolling.")
        XCTAssertLessThanOrEqual(location.frame.maxY, window.maxY)
        let image = XCTAttachment(screenshot: app.screenshot())
        image.name = "Responsive Android-parity Home"
        image.lifetime = .keepAlways
        add(image)
    }

    func testFamilyIsReachableFromTabNavigation() throws {
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launch()
        let family = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", "Family")).firstMatch
        XCTAssertTrue(family.waitForExistence(timeout: 30), app.debugDescription)
        family.tap()
        XCTAssertTrue(app.staticTexts["Family"].waitForExistence(timeout: 10) ||
            app.buttons["Family contacts"].waitForExistence(timeout: 10), app.debugDescription)
        let back = app.buttons["family-back-to-app"]
        XCTAssertTrue(back.waitForExistence(timeout: 10), app.debugDescription)
        back.tap()
        let homeSelected = NSPredicate { _, _ in app.buttons["Home"].isSelected }
        expectation(for: homeSelected, evaluatedWith: nil)
        waitForExpectations(timeout: 10)
    }

    func testFamilyCanLaunchDirectlyAndReturnHome() {
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launchArguments = ["--start-family", "--classic-tabs"]
        app.launch()
        let family = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", "Family")).firstMatch
        let back = app.buttons["family-back-to-app"]
        XCTAssertTrue(back.waitForExistence(timeout: 30), app.debugDescription)
        if family.exists { XCTAssertTrue(family.isSelected, app.debugDescription) }
        XCTAssertFalse(app.sheets.firstMatch.exists, app.debugDescription)
        XCTAssertTrue(back.waitForExistence(timeout: 10), app.debugDescription)
        back.tap()
        XCTAssertTrue(app.buttons["Home"].isSelected, app.debugDescription)
    }

    func testHomeHeaderActionsWorkAfterTheLandingMorph() {
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launchArguments = ["--start-home"]
        app.launch()
        let search = app.buttons["Search"].firstMatch
        let settings = app.buttons["Settings"].firstMatch
        XCTAssertTrue(search.waitForExistence(timeout: 30), app.debugDescription)
        XCTAssertTrue(settings.waitForExistence(timeout: 10), app.debugDescription)
        XCTAssertTrue(search.isEnabled && settings.isEnabled)
        XCTAssertGreaterThan(settings.frame.midX, search.frame.midX)
        XCTAssertGreaterThanOrEqual(search.frame.height, 44)
        search.tap()
        let close = app.buttons["Close search"].firstMatch
        XCTAssertTrue(close.waitForExistence(timeout: 10), app.debugDescription)
        close.tap()
        XCTAssertTrue(settings.waitForExistence(timeout: 10), app.debugDescription)
        settings.tap()
        XCTAssertTrue(app.staticTexts["Settings"].firstMatch.waitForExistence(timeout: 10), app.debugDescription)
    }

    func testSettingsHidesTabNavigation() {
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launchArguments = ["--start-settings"]
        app.launch()
        XCTAssertTrue(app.staticTexts["Settings"].waitForExistence(timeout: 30))
        let hidden = NSPredicate { _, _ in !app.tabBars.firstMatch.isHittable && !app.buttons["phoneNavigationTab-0"].isHittable }
        expectation(for: hidden, evaluatedWith: nil)
        waitForExpectations(timeout: 10)
    }
    func testSurahReciterPickerHasScrollableFiltersAndSearch() {
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launchArguments = ["--start-surah=1"]
        app.launch()
        let change = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", "Change reciter, selected:")).firstMatch
        XCTAssertTrue(change.waitForExistence(timeout: 30), app.debugDescription)
        change.tap()
        XCTAssertTrue(app.staticTexts["Choose reciter"].waitForExistence(timeout: 10), app.debugDescription)
        XCTAssertTrue(app.textViews["reciter-search"].exists, app.debugDescription)
        XCTAssertTrue(app.buttons["Preview Mishary Rashid Al-Alafasy"].exists, app.debugDescription)
        app.textViews["reciter-search"].tap()
        app.textViews["reciter-search"].typeText("no-such-reciter-987654")
        XCTAssertTrue(app.staticTexts["No matching reciters"].waitForExistence(timeout: 10), app.debugDescription)
        app.buttons["Clear filters"].tap()
        XCTAssertTrue(app.buttons["Preview Mishary Rashid Al-Alafasy"].waitForExistence(timeout: 10), app.debugDescription)
        let image = XCTAttachment(screenshot: app.screenshot())
        image.name = "Surah reciter picker"
        image.lifetime = .keepAlways
        add(image)
    }

    func testStorageOpensDedicatedReciterLibrary() {
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launchArguments = ["--start-settings", "--start-reciter-storage"]
        app.launch()
        XCTAssertTrue(app.staticTexts["Reciters & offline audio"].waitForExistence(timeout: 30), app.debugDescription)
        XCTAssertTrue(app.textViews["reciter-search"].exists, app.debugDescription)
        XCTAssertTrue(app.buttons["Close reciters"].exists, app.debugDescription)
        let image = XCTAttachment(screenshot: app.screenshot())
        image.name = "Content and Storage reciter library"
        image.lifetime = .keepAlways
        add(image)
    }

}
