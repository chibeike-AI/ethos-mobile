import XCTest
@testable import EthosProtocol

// MARK: - #1007 ErrorPresentation Mapping Tests
//
// ErrorPresentation maps APIError cases to message, recoverySuggestion, showsRetry,
// and showsContactSupport. These flags drive the error UI (ErrorActionView), so the
// mapping must be pinned against each APIError case and the non-API fallback path.

final class ErrorPresentationTests: XCTestCase {

    // MARK: - APIError.unauthorized

    func test_unauthorized_setsExpectedMessage() {
        let presentation = ErrorPresentation(APIError.unauthorized)
        XCTAssertEqual(presentation.message, "Authentication required")
    }

    func test_unauthorized_setsExpectedRecoverySuggestion() {
        let presentation = ErrorPresentation(APIError.unauthorized)
        XCTAssertEqual(presentation.recoverySuggestion, "Sign in again to continue.")
    }

    func test_unauthorized_isNotRetryable() {
        let presentation = ErrorPresentation(APIError.unauthorized)
        XCTAssertFalse(presentation.showsRetry)
    }

    func test_unauthorized_doesNotSuggestContactSupport() {
        let presentation = ErrorPresentation(APIError.unauthorized)
        XCTAssertFalse(presentation.showsContactSupport)
    }

    // MARK: - APIError.notFound

    func test_notFound_setsExpectedMessage() {
        let presentation = ErrorPresentation(APIError.notFound)
        XCTAssertEqual(presentation.message, "Resource not found")
    }

    func test_notFound_hasNoRecoverySuggestion() {
        let presentation = ErrorPresentation(APIError.notFound)
        XCTAssertNil(presentation.recoverySuggestion)
    }

    func test_notFound_isNotRetryable() {
        let presentation = ErrorPresentation(APIError.notFound)
        XCTAssertFalse(presentation.showsRetry)
    }

    func test_notFound_doesNotSuggestContactSupport() {
        let presentation = ErrorPresentation(APIError.notFound)
        XCTAssertFalse(presentation.showsContactSupport)
    }

    // MARK: - APIError.serverError

    func test_serverError_setsMessageFromAssociatedValue() {
        let presentation = ErrorPresentation(APIError.serverError("Internal Server Error"))
        XCTAssertEqual(presentation.message, "Internal Server Error")
    }

    func test_serverError_setsExpectedRecoverySuggestion() {
        let presentation = ErrorPresentation(APIError.serverError("oops"))
        XCTAssertEqual(presentation.recoverySuggestion, "Try again. If the problem continues, contact support.")
    }

    func test_serverError_isRetryable() {
        let presentation = ErrorPresentation(APIError.serverError("oops"))
        XCTAssertTrue(presentation.showsRetry)
    }

    func test_serverError_suggestsContactSupport() {
        let presentation = ErrorPresentation(APIError.serverError("oops"))
        XCTAssertTrue(presentation.showsContactSupport)
    }

    // MARK: - APIError.networkUnavailable

    func test_networkUnavailable_setsExpectedMessage() {
        let presentation = ErrorPresentation(APIError.networkUnavailable)
        XCTAssertEqual(presentation.message, "No internet connection")
    }

    func test_networkUnavailable_setsExpectedRecoverySuggestion() {
        let presentation = ErrorPresentation(APIError.networkUnavailable)
        XCTAssertEqual(presentation.recoverySuggestion, "Check your connection and try again.")
    }

    func test_networkUnavailable_isRetryable() {
        let presentation = ErrorPresentation(APIError.networkUnavailable)
        XCTAssertTrue(presentation.showsRetry)
    }

    func test_networkUnavailable_doesNotSuggestContactSupport() {
        let presentation = ErrorPresentation(APIError.networkUnavailable)
        XCTAssertFalse(presentation.showsContactSupport)
    }

    // MARK: - APIError.decodingFailed

    func test_decodingFailed_setsExpectedMessage() {
        let presentation = ErrorPresentation(APIError.decodingFailed)
        XCTAssertEqual(presentation.message, "We couldn't read the server's response")
    }

    func test_decodingFailed_setsExpectedRecoverySuggestion() {
        let presentation = ErrorPresentation(APIError.decodingFailed)
        XCTAssertEqual(
            presentation.recoverySuggestion,
            "Try again. If the problem continues, contact support — this has been logged for us to investigate."
        )
    }

    func test_decodingFailed_isRetryable() {
        let presentation = ErrorPresentation(APIError.decodingFailed)
        XCTAssertTrue(presentation.showsRetry)
    }

    func test_decodingFailed_suggestsContactSupport() {
        let presentation = ErrorPresentation(APIError.decodingFailed)
        XCTAssertTrue(presentation.showsContactSupport)
    }

    // MARK: - Non-API error fallback

    func test_nonAPIError_usesLocalizedDescription() {
        struct PlainError: LocalizedError {
            var errorDescription: String? { "Something exploded" }
        }
        let presentation = ErrorPresentation(PlainError())
        XCTAssertEqual(presentation.message, "Something exploded")
    }

    func test_nonAPIError_hasNoRecoverySuggestion() {
        let presentation = ErrorPresentation(NSError(domain: "test", code: 42))
        XCTAssertNil(presentation.recoverySuggestion)
    }

    func test_nonAPIError_isNotRetryable() {
        let presentation = ErrorPresentation(NSError(domain: "test", code: 42))
        XCTAssertFalse(presentation.showsRetry)
    }

    func test_nonAPIError_doesNotSuggestContactSupport() {
        let presentation = ErrorPresentation(NSError(domain: "test", code: 42))
        XCTAssertFalse(presentation.showsContactSupport)
    }
}
