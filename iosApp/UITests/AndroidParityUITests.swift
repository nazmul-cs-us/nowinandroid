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

    func testExpandedPrayerNowShowsDisplayStylesAndAlignsHeaderActions() {
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launchArguments = ["--expand-insight=0"]
        app.launch()
        let stage = app.descendants(matching: .any)["expandedPrayerCopy"].firstMatch
        XCTAssertTrue(stage.waitForExistence(timeout: 30), app.debugDescription)
        let style = app.buttons["Prayer display style"].firstMatch
        XCTAssertTrue(style.exists, app.debugDescription)
        style.tap()
        XCTAssertTrue(app.staticTexts["Precision dial"].waitForExistence(timeout: 10))
        XCTAssertTrue(app.staticTexts["Minimal arc"].exists)
        XCTAssertTrue(app.staticTexts["Countdown first"].exists)
        app.buttons["Done"].tap()
        let compass = app.descendants(matching: .any)["prayerNowCompass"].firstMatch
        let close = app.buttons["Collapse insight"].firstMatch
        XCTAssertTrue(compass.exists && close.exists, app.debugDescription)
        XCTAssertEqual(compass.frame.midY, close.frame.midY, accuracy: 2)
        let image = XCTAttachment(screenshot: app.screenshot())
        image.name = "Expanded Prayer Now clock"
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
                let skip = app.buttons["Skip for now"]
                if skip.waitForExistence(timeout: 3) { skip.tap() }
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
                    let clock = app.descendants(matching: .any)["expandedPrayerCopy"].firstMatch
                    XCTAssertTrue(clock.waitForExistence(timeout: 10))
                    XCTAssertLessThanOrEqual(clock.frame.width, 721)
                    XCTAssertEqual(clock.frame.midX, window.midX, accuracy: 2)
                } else if page == 2 {
                    let mushaf = app.descendants(matching: .any)["todayQuranMushaf"].firstMatch
                    XCTAssertTrue(mushaf.waitForExistence(timeout: 30), app.debugDescription)
                    XCTAssertEqual(mushaf.frame.width, min(window.width - 44, 1120), accuracy: 2)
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

    func testDesktopHomeKeepsArtworkBesideSchedule() throws {
        continueAfterFailure = false
        XCUIDevice.shared.orientation = .landscapeLeft
        defer { XCUIDevice.shared.orientation = .portrait }
        let app = XCUIApplication()
        app.launchArguments = ["--start-home", "--desktop-navigation", "-deenly_guide_tips_enabled", "NO"]
        app.launch()
        let window = app.windows.firstMatch.frame
        guard window.width >= 1160 else { throw XCTSkip("Use a wide iPad simulator for the Mac layout.") }
        let rail = app.descendants(matching: .any)["desktopNavigation"].firstMatch
        let skip = app.buttons["Skip for now"]
        if skip.waitForExistence(timeout: 5) { skip.tap() }
        let artwork = app.descendants(matching: .any)["desktop-home-canvas"].firstMatch
        let schedule = app.descendants(matching: .any)["home-prayer-schedule"].firstMatch
        let location = app.descendants(matching: .any)["home-location-weather"].firstMatch
        XCTAssertTrue(rail.waitForExistence(timeout: 30), app.debugDescription)
        XCTAssertTrue(artwork.waitForExistence(timeout: 20) && schedule.exists && location.exists, app.debugDescription)
        XCTAssertLessThanOrEqual(rail.frame.maxX, artwork.frame.minX + 1)
        XCTAssertLessThan(artwork.frame.maxX, schedule.frame.minX)
        XCTAssertGreaterThan(artwork.frame.height, window.height * 0.85)
        XCTAssertLessThan(artwork.frame.width, window.width * 0.5)
        XCTAssertTrue(artwork.frame.contains(location.frame))
        XCTAssertGreaterThan(location.frame.minX, artwork.frame.minX)
        XCTAssertGreaterThan(schedule.frame.width, window.width * 0.4)
        let voice = app.buttons["nowNudgeVoiceButton"].firstMatch
        XCTAssertTrue(voice.exists)
        XCTAssertLessThan(voice.frame.maxX, artwork.frame.minX)
        XCTAssertFalse(app.tabBars.firstMatch.exists)
        let guide = app.buttons["appGuideNext"]
        if guide.waitForExistence(timeout: 2) { guide.tap() }
        XCTAssertLessThan(artwork.frame.minX - rail.frame.maxX, 64)
        XCTAssertFalse(app.staticTexts.matching(NSPredicate(format: "label BEGINSWITH %@", "Make time for ")).firstMatch.exists)
        let dashboard = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        dashboard.name = "Desktop home"
        dashboard.lifetime = .keepAlways
        add(dashboard)
        artwork.swipeLeft()
        XCTAssertTrue(app.staticTexts["TODAY'S SALAH"].waitForExistence(timeout: 10), app.debugDescription)
        app.buttons["Show insight 4 of 5"].tap()
        XCTAssertTrue(app.staticTexts["QIBLA DIRECTION"].waitForExistence(timeout: 10))
        let courtyard = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        courtyard.name = "Desktop courtyard"
        courtyard.lifetime = .keepAlways
        add(courtyard)
        let pinned = artwork.frame
        schedule.swipeUp()
        XCTAssertEqual(artwork.frame.minY, pinned.minY, accuracy: 2)

    }

    func testWideWindowKeepsOneLeadingRailAcrossTabs() throws {
        continueAfterFailure = false
        XCUIDevice.shared.orientation = .landscapeLeft
        defer { XCUIDevice.shared.orientation = .portrait }
        let app = XCUIApplication()
        app.launchArguments = ["--start-home", "--desktop-navigation", "-deenly_guide_tips_enabled", "NO"]
        app.launch()
        let window = app.windows.firstMatch.frame
        guard window.width >= 1160, window.height >= 600 else { throw XCTSkip("Use a wide iPad or Mac.") }
        let home = app.buttons["desktopNavigationTab-0"]
        XCTAssertTrue(home.waitForExistence(timeout: 30), app.debugDescription)
        let leadingX = home.frame.midX
        XCTAssertLessThan(leadingX, window.minX + 76)
        for tab in [2, 3, 4, 5, 7, 0] {
            let button = app.buttons["desktopNavigationTab-\(tab)"]
            XCTAssertTrue(button.isHittable, app.debugDescription)
            button.tap()
            expectation(for: NSPredicate(format: "selected == true"), evaluatedWith: button)
            waitForExpectations(timeout: 10)
            XCTAssertEqual(home.frame.midX, leadingX, accuracy: 2)
            let image = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
            image.name = "Desktop tab \(tab)"
            image.lifetime = .keepAlways
            add(image)
            XCTAssertFalse(app.tabBars.firstMatch.isHittable)
            XCTAssertEqual(app.buttons.matching(identifier: "nowNudgeVoiceButton").count, tab == 7 ? 0 : 1)
        }
        XCTAssertTrue(app.descendants(matching: .any)["desktop-home-canvas"].waitForExistence(timeout: 10))
    }

    func testIPadKeepsSelectedInsightAcrossRotation() throws {
        continueAfterFailure = false
        XCUIDevice.shared.orientation = .landscapeLeft
        defer { XCUIDevice.shared.orientation = .portrait }
        let app = XCUIApplication()
        app.launchArguments = ["--start-home", "-deenly_guide_tips_enabled", "NO"]
        app.launch()
        guard min(app.windows.firstMatch.frame.width, app.windows.firstMatch.frame.height) >= 600 else {
            throw XCTSkip("Use an iPad simulator.")
        }
        let reading = app.buttons["Show insight 3 of 5"].firstMatch
        XCTAssertTrue(reading.waitForExistence(timeout: 30), app.debugDescription)
        reading.tap()
        let reflection = app.descendants(matching: .any)["desktop-home-reflection"].firstMatch
        XCTAssertTrue(reflection.waitForExistence(timeout: 10), app.debugDescription)
        let today = app.staticTexts["TODAY'S READING"].firstMatch
        XCTAssertTrue(today.waitForExistence(timeout: 10))
        XCUIDevice.shared.orientation = .portrait
        let artwork = app.descendants(matching: .any)["desktop-home-canvas"].firstMatch
        let fits = NSPredicate { _, _ in
            let window = app.windows.firstMatch.frame
            return window.height > window.width && today.exists &&
                artwork.frame.minX >= app.buttons["desktopNavigationTab-0"].frame.maxX &&
                artwork.frame.maxX <= window.maxX
        }
        expectation(for: fits, evaluatedWith: nil)
        waitForExpectations(timeout: 10)
        XCTAssertFalse(app.buttons["homeExploreDividerToggle"].exists)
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
            XCTAssertTrue(app.descendants(matching: .any)["desktop-home-canvas"].exists)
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
        let hidden = NSPredicate { _, _ in
            !app.tabBars.firstMatch.isHittable && !app.buttons["phoneNavigationTab-0"].isHittable &&
                !app.buttons["desktopNavigationTab-0"].isHittable
        }
        expectation(for: hidden, evaluatedWith: nil)
        waitForExpectations(timeout: 10)
    }
    func testDesktopSearchAndSettings() throws {
        continueAfterFailure = false
        XCUIDevice.shared.orientation = .landscapeLeft
        defer { XCUIDevice.shared.orientation = .portrait }
        let app = XCUIApplication()
        app.launchArguments = ["--start-home", "--desktop-navigation", "-deenly_guide_tips_enabled", "NO"]
        app.launch()
        let window = app.windows.firstMatch.frame
        guard window.width >= 1100 else { throw XCTSkip("Use a wide iPad simulator.") }
        let guide = app.buttons["appGuideNext"]
        if guide.waitForExistence(timeout: 4) { guide.tap() }
        let search = app.buttons["desktopToolbarSearch"]
        XCTAssertTrue(search.waitForExistence(timeout: 20))
        search.tap()
        let close = app.buttons["Close search"]
        XCTAssertTrue(close.waitForExistence(timeout: 10))
        let overlay = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        overlay.name = "Desktop search"
        overlay.lifetime = .keepAlways
        add(overlay)
        close.tap()
        let settings = app.buttons["desktopToolbarSettings"]
        XCTAssertTrue(settings.waitForExistence(timeout: 10))
        settings.tap()
        XCTAssertTrue(app.staticTexts["Settings"].waitForExistence(timeout: 15))
        let image = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        image.name = "Desktop settings"
        image.lifetime = .keepAlways
        add(image)
    }

    func testDesktopReadingPages() throws {
        continueAfterFailure = false
        XCUIDevice.shared.orientation = .landscapeLeft
        defer { XCUIDevice.shared.orientation = .portrait }
        for destination in ["fortress", "dua", "bukhari"] {
            let app = XCUIApplication()
            app.launchArguments = ["--start-\(destination)=1", "--desktop-navigation", "-deenly_guide_tips_enabled", "NO"]
            app.launch()
            let window = app.windows.firstMatch.frame
            guard window.width >= 1100 else { throw XCTSkip("Use a wide iPad simulator.") }
            let back = app.buttons["Back"].firstMatch
            XCTAssertTrue(back.waitForExistence(timeout: 15), app.debugDescription)
            XCTAssertLessThan(back.frame.minX, window.minX + 100)
            let image = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
            image.name = "Desktop \(destination)"
            image.lifetime = .keepAlways
            add(image)
            app.terminate()
        }
    }

    func testDesktopSurahReader() throws {
        continueAfterFailure = false
        XCUIDevice.shared.orientation = .landscapeLeft
        defer { XCUIDevice.shared.orientation = .portrait }
        let app = XCUIApplication()
        app.launchArguments = ["--start-surah=27", "--desktop-navigation", "-deenly_guide_tips_enabled", "NO"]
        app.launch()
        let window = app.windows.firstMatch.frame
        guard window.width >= 900 else { throw XCTSkip("Use a wide iPad simulator for the Mac reader.") }
        let guide = app.buttons["appGuideNext"]
        if guide.waitForExistence(timeout: 4) { guide.tap() }
        // Native tab restoration may return to Home after a cold launch.
        if app.descendants(matching: .any)["desktop-home"].firstMatch.exists {
            let link = app.staticTexts.matching(NSPredicate(format: "label BEGINSWITH %@", "Surah ")).firstMatch
            XCTAssertTrue(link.waitForExistence(timeout: 15))
            link.tap()
        }
        let chapter = app.descendants(matching: .any)["desktop-surah-panel"].firstMatch
        let verses = app.descendants(matching: .any)["desktop-surah-verses"].firstMatch
        XCTAssertTrue(chapter.waitForExistence(timeout: 20) && verses.exists, app.debugDescription)
        XCTAssertLessThan(chapter.frame.maxX, verses.frame.minX)
        XCTAssertGreaterThan(verses.frame.height, window.height * 0.75)
        XCTAssertTrue(app.buttons["Play surah audio"].exists)
        let reciter = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", "Change reciter, selected:")).firstMatch
        XCTAssertTrue(reciter.exists)
        XCTAssertGreaterThan(reciter.frame.width, 180)
        let image = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        image.name = "Desktop Surah"
        image.lifetime = .keepAlways
        add(image)
        reciter.tap()
        XCTAssertTrue(app.staticTexts["Choose reciter"].waitForExistence(timeout: 10))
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
