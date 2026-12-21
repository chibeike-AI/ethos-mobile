import XCTest
@testable import EthosProtocol

final class ExpiryRiskLevelTests: XCTestCase {

    // MARK: - Helpers

    private let baseDate = Date(timeIntervalSince1970: 1_700_000_000)

    private func makeVault(checkInInterval: TimeInterval, lastCheckIn: Date) -> Vault {
        Vault(
            id: UUID(),
            name: "Test Vault",
            lastCheckIn: lastCheckIn,
            checkInInterval: checkInInterval
        )
    }

    // MARK: - Zero / negative interval

    func testZeroCheckInIntervalIsSafe() {
        let vault = makeVault(checkInInterval: 0, lastCheckIn: baseDate)
        let now = baseDate.addingTimeInterval(3600)
        XCTAssertEqual(vault.expiryRiskLevel(asOf: now), .safe)
    }

    func testNegativeCheckInIntervalIsSafe() {
        let vault = makeVault(checkInInterval: -3600, lastCheckIn: baseDate)
        let now = baseDate.addingTimeInterval(3600)
        XCTAssertEqual(vault.expiryRiskLevel(asOf: now), .safe)
    }

    // MARK: - Negative elapsed time

    func testNegativeElapsedTimeIsSafe() {
        let vault = makeVault(checkInInterval: 1000, lastCheckIn: baseDate)
        let now = baseDate.addingTimeInterval(-500)
        XCTAssertEqual(vault.expiryRiskLevel(asOf: now), .safe)
    }

    // MARK: - 70% boundary (approaching)

    func testJustBelowSeventyPercentIsSafe() {
        let interval: TimeInterval = 1000
        let vault = makeVault(checkInInterval: interval, lastCheckIn: baseDate)
        let now = baseDate.addingTimeInterval(interval * 0.699)
        XCTAssertEqual(vault.expiryRiskLevel(asOf: now), .safe)
    }

    func testExactlySeventyPercentIsApproaching() {
        let interval: TimeInterval = 1000
        let vault = makeVault(checkInInterval: interval, lastCheckIn: baseDate)
        let now = baseDate.addingTimeInterval(interval * 0.70)
        XCTAssertEqual(vault.expiryRiskLevel(asOf: now), .approaching)
    }

    func testJustAboveSeventyPercentIsApproaching() {
        let interval: TimeInterval = 1000
        let vault = makeVault(checkInInterval: interval, lastCheckIn: baseDate)
        let now = baseDate.addingTimeInterval(interval * 0.701)
        XCTAssertEqual(vault.expiryRiskLevel(asOf: now), .approaching)
    }

    // MARK: - 90% boundary (critical)

    func testJustBelowNinetyPercentIsApproaching() {
        let interval: TimeInterval = 1000
        let vault = makeVault(checkInInterval: interval, lastCheckIn: baseDate)
        let now = baseDate.addingTimeInterval(interval * 0.899)
        XCTAssertEqual(vault.expiryRiskLevel(asOf: now), .approaching)
    }

    func testExactlyNinetyPercentIsCritical() {
        let interval: TimeInterval = 1000
        let vault = makeVault(checkInInterval: interval, lastCheckIn: baseDate)
        let now = baseDate.addingTimeInterval(interval * 0.90)
        XCTAssertEqual(vault.expiryRiskLevel(asOf: now), .critical)
    }

    func testAboveNinetyPercentIsCritical() {
        let interval: TimeInterval = 1000
        let vault = makeVault(checkInInterval: interval, lastCheckIn: baseDate)
        let now = baseDate.addingTimeInterval(interval * 0.95)
        XCTAssertEqual(vault.expiryRiskLevel(asOf: now), .critical)
    }

    func testPastFullIntervalIsCritical() {
        let interval: TimeInterval = 1000
        let vault = makeVault(checkInInterval: interval, lastCheckIn: baseDate)
        let now = baseDate.addingTimeInterval(interval * 1.5)
        XCTAssertEqual(vault.expiryRiskLevel(asOf: now), .critical)
    }
}