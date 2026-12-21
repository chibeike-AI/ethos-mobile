package com.ethosprotocol.services

import android.content.ContentResolver
import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ReduceMotionCheckerTest {

    private lateinit var context: Context
    private lateinit var contentResolver: ContentResolver
    private lateinit var accessibilityManager: AccessibilityManager
    private lateinit var checker: ReduceMotionChecker

    @Before
    fun setUp() {
        mockkStatic(Settings.Global::class)
        context = mockk(relaxed = true)
        contentResolver = mockk(relaxed = true)
        accessibilityManager = mockk(relaxed = true)

        every { context.contentResolver } returns contentResolver
        every { context.getSystemService(Context.ACCESSIBILITY_SERVICE) } returns accessibilityManager

        checker = ReduceMotionChecker(context)
    }

    @After
    fun tearDown() {
        unmockkStatic(Settings.Global::class)
    }

    @Test
    fun `isReduceMotionEnabled returns true when animator duration scale is zero`() {
        every {
            Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        } returns 0f

        assertTrue(checker.isReduceMotionEnabled)
    }

    @Test
    fun `isReduceMotionEnabled returns false when animator duration scale is one`() {
        every {
            Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        } returns 1f

        assertFalse(checker.isReduceMotionEnabled)
    }

    @Test
    fun `isReduceMotionEnabled returns false when animator duration scale is another non-zero value`() {
        every {
            Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        } returns 0.5f

        assertFalse(checker.isReduceMotionEnabled)
    }

    @Test
    fun `isReduceMotionEnabled returns false when setting is absent and default is used`() {
        every {
            Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        } answers { thirdArg() }

        assertFalse(checker.isReduceMotionEnabled)
    }

    @Test
    fun `isReduceMotionEnabled returns false when reading setting throws`() {
        every {
            Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        } throws SecurityException("Setting not readable")

        assertFalse(checker.isReduceMotionEnabled)
    }

    @Test
    fun `hasAccessibilityServiceEnabled returns true when accessibility manager is enabled`() {
        every { accessibilityManager.isEnabled } returns true

        assertTrue(checker.hasAccessibilityServiceEnabled)
    }

    @Test
    fun `hasAccessibilityServiceEnabled returns false when accessibility manager is disabled`() {
        every { accessibilityManager.isEnabled } returns false

        assertFalse(checker.hasAccessibilityServiceEnabled)
    }

    @Test
    fun `hasAccessibilityServiceEnabled returns false when accessibility service is unavailable`() {
        every { context.getSystemService(Context.ACCESSIBILITY_SERVICE) } returns null

        assertFalse(checker.hasAccessibilityServiceEnabled)
        verify(exactly = 0) { accessibilityManager.isEnabled }
    }
}