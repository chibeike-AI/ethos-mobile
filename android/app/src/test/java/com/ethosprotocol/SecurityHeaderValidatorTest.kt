package com.ethosprotocol

import com.ethosprotocol.api.SecurityHeaderTelemetry
import com.ethosprotocol.api.SecurityHeaderValidator
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SecurityHeaderValidatorTest {

    private val validHeaders = mapOf(
        "X-Content-Type-Options" to "nosniff",
        "Strict-Transport-Security" to "max-age=31536000; includeSubDomains",
        "X-Frame-Options" to "DENY"
    )

    @Before
    fun setUp() {
        SecurityHeaderTelemetry.reset()
    }

    @After
    fun tearDown() {
        SecurityHeaderTelemetry.reset()
    }

    @Test
    fun `valid security headers pass validation`() {
        val report = SecurityHeaderValidator.validate(validHeaders)

        assertTrue(report.isValid)
        assertTrue(report.invalidHeaders.isEmpty())
        assertEquals(0L, SecurityHeaderTelemetry.totalInvalid)
    }

    @Test
    fun `validation is case-insensitive for header names`() {
        val report = SecurityHeaderValidator.validate(
            mapOf(
                "x-content-type-options" to "NOSNIFF",
                "strict-transport-security" to "MAX-AGE=600",
                "x-frame-options" to "sameorigin"
            )
        )

        assertTrue(report.isValid)
    }

    @Test
    fun `missing X-Content-Type-Options is rejected`() {
        val report = SecurityHeaderValidator.validate(validHeaders - "X-Content-Type-Options")

        assertFalse(report.isValid)
        assertEquals(
            listOf(SecurityHeaderValidator.X_CONTENT_TYPE_OPTIONS),
            report.invalidHeaders.map { it.name }
        )
        assertEquals("missing", report.invalidHeaders.single().reason)
        assertEquals(1L, SecurityHeaderTelemetry.totalInvalid)
        assertEquals(
            1L,
            SecurityHeaderTelemetry.invalidCount(SecurityHeaderValidator.X_CONTENT_TYPE_OPTIONS)
        )
    }

    @Test
    fun `wrong X-Content-Type-Options value is rejected`() {
        val report = SecurityHeaderValidator.validate(validHeaders + ("X-Content-Type-Options" to "sniff"))

        assertFalse(report.isValid)
        assertEquals("expected 'nosniff' but was 'sniff'", report.invalidHeaders.single().reason)
    }

    @Test
    fun `missing Strict-Transport-Security is rejected`() {
        val report = SecurityHeaderValidator.validate(validHeaders - "Strict-Transport-Security")

        assertFalse(report.isValid)
        assertEquals(
            listOf(SecurityHeaderValidator.STRICT_TRANSPORT_SECURITY),
            report.invalidHeaders.map { it.name }
        )
        assertEquals("missing", report.invalidHeaders.single().reason)
    }

    @Test
    fun `Strict-Transport-Security without max-age is rejected`() {
        val report = SecurityHeaderValidator.validate(
            validHeaders + ("Strict-Transport-Security" to "includeSubDomains")
        )

        assertFalse(report.isValid)
        assertEquals("missing or invalid max-age", report.invalidHeaders.single().reason)
    }

    @Test
    fun `Strict-Transport-Security with zero max-age is rejected`() {
        val report = SecurityHeaderValidator.validate(
            validHeaders + ("Strict-Transport-Security" to "max-age=0")
        )

        assertFalse(report.isValid)
        assertEquals("max-age must be greater than 0", report.invalidHeaders.single().reason)
    }

    @Test
    fun `missing X-Frame-Options is rejected`() {
        val report = SecurityHeaderValidator.validate(validHeaders - "X-Frame-Options")

        assertFalse(report.isValid)
        assertEquals(
            listOf(SecurityHeaderValidator.X_FRAME_OPTIONS),
            report.invalidHeaders.map { it.name }
        )
        assertEquals("missing", report.invalidHeaders.single().reason)
    }

    @Test
    fun `invalid X-Frame-Options value is rejected`() {
        val report = SecurityHeaderValidator.validate(validHeaders + ("X-Frame-Options" to "ALLOWALL"))

        assertFalse(report.isValid)
        assertEquals(
            "expected DENY or SAMEORIGIN but was 'ALLOWALL'",
            report.invalidHeaders.single().reason
        )
    }

    @Test
    fun `multiple missing headers are tracked per header name`() {
        val report = SecurityHeaderValidator.validate(emptyMap())

        assertFalse(report.isValid)
        assertEquals(3, report.invalidHeaders.size)
        assertEquals(3L, SecurityHeaderTelemetry.totalInvalid)
        assertEquals(1L, SecurityHeaderTelemetry.invalidCount(SecurityHeaderValidator.X_CONTENT_TYPE_OPTIONS))
        assertEquals(1L, SecurityHeaderTelemetry.invalidCount(SecurityHeaderValidator.STRICT_TRANSPORT_SECURITY))
        assertEquals(1L, SecurityHeaderTelemetry.invalidCount(SecurityHeaderValidator.X_FRAME_OPTIONS))
    }
}
