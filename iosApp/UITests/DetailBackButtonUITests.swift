import XCTest

@MainActor
final class DetailBackButtonUITests: XCTestCase {
    private var app: XCUIApplication!

    override func setUp() {
        super.setUp()
        continueAfterFailure = false
        app = XCUIApplication()
    }

    /// Launches with the given detail-screen hook, taps the toolbar Back
    /// button, and asserts the reader pops back to the home tab.
    private func assertBackPopsHome(launchArguments: [String], screen: String) {
        app.launchArguments = launchArguments
        app.launch()

        let back = app.buttons["Back"].firstMatch
        XCTAssertTrue(back.waitForExistence(timeout: 30), "Back button missing on \(screen)")
        back.tap()

        let homeMic = app.buttons["Voice search"].firstMatch
        XCTAssertTrue(homeMic.waitForExistence(timeout: 15), "Back on \(screen) did not return to home")
    }

    func testFortressChapterBackPopsToHome() {
        assertBackPopsHome(launchArguments: ["--start-fortress=1"], screen: "Fortress chapter")
    }

    func testDuaDetailBackPopsToHome() {
        assertBackPopsHome(launchArguments: ["--start-dua=1"], screen: "Dua detail")
    }

    func testBukhariHadithBackPopsToHome() {
        assertBackPopsHome(launchArguments: ["--start-bukhari=1"], screen: "Bukhari hadith detail")
    }

    private func openInterestsOnPhone(launchArguments: [String] = []) throws {
        XCUIDevice.shared.orientation = .portrait
        app.launchArguments = ["--start-home"] + launchArguments
        app.launch()
        guard app.windows.firstMatch.frame.width < 600 else {
            throw XCTSkip("Run this navigation check on an iPhone.")
        }

        let more = app.buttons["More"].firstMatch
        XCTAssertTrue(more.waitForExistence(timeout: 15), app.debugDescription)
        more.tap()

        let interests = app.buttons["Interests"]
        XCTAssertTrue(interests.waitForExistence(timeout: 10))
        interests.tap()
    }

    func testTopicDetailUsesOnlyItsOwnBackButton() throws {
        try openInterestsOnPhone()
        let topic = app.descendants(matching: .any)
            .matching(NSPredicate(format: "label BEGINSWITH %@", "Holy Quran topic"))
            .firstMatch
        let outerBar = app.navigationBars.firstMatch
        XCTAssertTrue(topic.waitForExistence(timeout: 20))
        XCTAssertTrue(outerBar.exists)
        let interestsScreenshot = XCTAttachment(screenshot: app.screenshot())
        interestsScreenshot.name = "Interests navigation bar"
        interestsScreenshot.lifetime = .keepAlways
        add(interestsScreenshot)
        topic.tap()

        let back = app.buttons["Back"].firstMatch
        XCTAssertTrue(back.waitForExistence(timeout: 10))
        XCTAssertTrue(outerBar.waitForNonExistence(timeout: 10))

        let screenshot = XCTAttachment(screenshot: app.screenshot())
        screenshot.name = "Interests topic with one Back button"
        screenshot.lifetime = .keepAlways
        add(screenshot)

        back.tap()
        XCTAssertTrue(outerBar.waitForExistence(timeout: 10))
        XCTAssertTrue(topic.waitForExistence(timeout: 10))
    }

    func testShamayelTopicOpensHadithBooks() throws {
        try openInterestsOnPhone()
        let topic = app.buttons.matching(NSPredicate(format: "label BEGINSWITH[c] %@", "Shamai"))
            .firstMatch
        for _ in 0..<5 {
            if topic.isHittable { break }
            app.swipeUp()
        }
        XCTAssertTrue(topic.isHittable, app.debugDescription)
        topic.tap()

        let firstBook = app.buttons.matching(NSPredicate(format: "label CONTAINS %@", "Physical Description of Rasoolullah"))
            .firstMatch
        XCTAssertTrue(firstBook.waitForExistence(timeout: 15), app.debugDescription)
        XCTAssertTrue(firstBook.label.contains("Book 1 · 11 hadiths"))
        XCTAssertFalse(app.staticTexts["Dua 🤲"].exists)

        let screenshot = XCTAttachment(screenshot: app.screenshot())
        screenshot.name = "Shamayel topic and status bar"
        screenshot.lifetime = .keepAlways
        add(screenshot)

        firstBook.tap()
        XCTAssertTrue(app.staticTexts["Book 1"].waitForExistence(timeout: 10))
        XCTAssertTrue(app.staticTexts["11 narrations"].exists)
    }

    func testRestoredHadithCollectionHasSearchableBooks() throws {
        try openInterestsOnPhone()
        let muslim = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", "Sahih Muslim topic"))
            .firstMatch
        XCTAssertTrue(muslim.waitForExistence(timeout: 15), app.debugDescription)
        muslim.tap()

        let search = app.textViews.firstMatch
        XCTAssertTrue(search.waitForExistence(timeout: 15))
        search.tap()
        search.typeText("Purification")
        XCTAssertTrue(app.staticTexts["The Book of Purification"].waitForExistence(timeout: 10))
        XCTAssertFalse(app.staticTexts["The Book of Faith"].exists)
    }

    func testShamayelCollectionPlaybackActions() throws {
        try openInterestsOnPhone(launchArguments: ["-shared_hadith_translation_language", "en"])
        let topic = app.buttons.matching(NSPredicate(format: "label BEGINSWITH[c] %@", "Shamai")).firstMatch
        XCTAssertTrue(topic.waitForExistence(timeout: 15))
        topic.tap()

        let playAll = app.buttons["Play all"].firstMatch
        XCTAssertTrue(playAll.waitForExistence(timeout: 15))
        playAll.tap()
        let ordered = app.staticTexts.matching(NSPredicate(format: "label BEGINSWITH %@", "Play all ·")).firstMatch
        XCTAssertTrue(ordered.waitForExistence(timeout: 15), app.debugDescription)
        XCTAssertTrue(ordered.label.contains("of 322"))
        app.buttons["Stop playback"].tap()
        XCTAssertTrue(ordered.waitForNonExistence(timeout: 10))

        app.buttons["Feeling blessed"].firstMatch.tap()
        let shuffled = app.staticTexts.matching(NSPredicate(format: "label BEGINSWITH %@", "Feeling blessed ·")).firstMatch
        XCTAssertTrue(shuffled.waitForExistence(timeout: 15), app.debugDescription)
        XCTAssertTrue(shuffled.label.contains("of 322"))
        let screenshot = XCTAttachment(screenshot: app.screenshot())
        screenshot.name = "Feeling blessed playback"
        screenshot.lifetime = .keepAlways
        add(screenshot)
        app.buttons["Stop playback"].tap()
    }
}
