import XCTest
@testable import EthosProtocol

final class VaultDeletionFeatureTests: XCTestCase {

    func testDeleteActionIsHiddenByDefault() {
        XCTAssertFalse(
            VaultDeletionFeature.isEnabled,
            "The backend has no delete-vault endpoint, so deletion must stay off (#984)"
        )
        XCTAssertFalse(
            VaultRowView.deleteActionAvailable(),
            "The destructive Delete swipe action must be absent while the feature flag is off"
        )
    }

    func testDeleteActionIsAbsentWhenFeatureFlagIsOff() {
        XCTAssertFalse(VaultRowView.deleteActionAvailable(featureEnabled: false))
    }

    func testDeleteActionBecomesAvailableWhenFeatureFlagIsOn() {
        XCTAssertTrue(VaultRowView.deleteActionAvailable(featureEnabled: true))
    }
}
