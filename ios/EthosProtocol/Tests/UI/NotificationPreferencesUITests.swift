import XCTest

final class NotificationPreferencesUITests: XCTestCase {

    var app: XCUIApplication!

    override func setUpWithError() throws {
        continueAfterFailure = false
        app = XCUIApplication()
        app.launchEnvironment[UITestLaunchEnvironment.mockAuthenticated] = "1"
        app.launchEnvironment[UITestLaunchEnvironment.seedVaults] = "1"
        app.launch()
    }

    override func tearDownWithError() throws {
        app = nil
    }

    /// Opens Notification Preferences from Settings, toggles a preference,
    /// navigates back, re-opens the screen, and verifies the saved value persisted.
    func testNotificationPreferences_openFromSettingsAndSaveChange() throws {
        app.navigateToVaultListIfAuthenticated()

        // Open the secondary actions menu on VaultListView, then navigate to Settings.
        let moreMenu = app.navigationBars.buttons["ellipsis.circle"]
        guard app.waitForElement(moreMenu) else { return }
        moreMenu.tap()

        let settingsButton = app.buttons[AccessibilityIdentifiers.settingsButton]
        guard app.waitForElement(settingsButton) else { return }
        settingsButton.tap()

        // Open Notification Preferences from Settings.
        let notificationPrefsLink = app.buttons[AccessibilityIdentifiers.notificationPreferencesLink]
        let linkByLabel = app.buttons["Notification Preferences"]
        if app.waitForElement(notificationPrefsLink) {
            notificationPrefsLink.tap()
        } else if app.waitForElement(linkByLabel) {
            linkByLabel.tap()
        } else {
            XCTFail("Settings should present a row linking to Notification Preferences")
            return
        }

        let navBar = app.navigationBars["Notification Preferences"]
        XCTAssertTrue(navBar.waitForExistence(timeout: 5), "Notification Preferences view should be pushed")

        let quietHoursToggle = app.switches["Enable Quiet Hours"]
        guard app.waitForElement(quietHoursToggle) else {
            XCTFail("Enable Quiet Hours toggle should be visible")
            return
        }

        let initialValue = (quietHoursToggle.value as? String) ?? "0"
        quietHoursToggle.tap()

        let expectedValue = initialValue == "1" ? "0" : "1"
        XCTAssertEqual(
            quietHoursToggle.value as? String,
            expectedValue,
            "Toggling Enable Quiet Hours should update its value"
        )

        // Navigate back to Settings and re-open to confirm the preference was saved.
        navBar.buttons.element(boundBy: 0).tap()
        let reopenedLink = app.buttons[AccessibilityIdentifiers.notificationPreferencesLink]
        guard app.waitForElement(reopenedLink) else { return }
        reopenedLink.tap()

        let reloadedToggle = app.switches["Enable Quiet Hours"]
        XCTAssertTrue(reloadedToggle.waitForExistence(timeout: 5))
        XCTAssertEqual(
            reloadedToggle.value as? String,
            expectedValue,
            "Saved quiet hours preference should persist after navigating back"
        )
    }
}
