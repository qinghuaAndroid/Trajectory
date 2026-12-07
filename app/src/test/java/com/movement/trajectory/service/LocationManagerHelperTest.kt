package com.movement.trajectory.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationManagerHelperTest {
    private val nowNanos = 120_000_000_000L

    @Test
    fun rejectsStaleAndFutureFixes() {
        assertFalse(isUsableLocationFix(nowNanos - 30_000_000_001L, nowNanos, 10f))
        assertFalse(isUsableLocationFix(nowNanos + 1, nowNanos, 10f))
        assertFalse(isUsableLocationFix(0L, nowNanos, 10f))
        assertTrue(isUsableLocationFix(nowNanos - 30_000_000_000L, nowNanos, 10f))
    }

    @Test
    fun rejectsUnknownOrUnreliableAccuracy() {
        for (accuracy in listOf(null, -1f, Float.NaN, Float.POSITIVE_INFINITY, 100.01f, 10_000f)) {
            assertFalse(isUsableLocationFix(nowNanos, nowNanos, accuracy))
        }
        assertTrue(isUsableLocationFix(nowNanos, nowNanos, 100f))
        assertTrue(isUsableLocationFix(nowNanos, nowNanos, 15f))
    }

    @Test
    fun blankAddressLinesUseStructuredDetailsWithoutRepeatingCity() {
        assertEquals(
            "广东省深圳市光明区光明大道1号",
            buildAddressText(
                listOf(null, "  "),
                listOf("广东省", "深圳市", "光明区", "光明大道", "1号", null, "1号")
            )
        )
        assertEquals("深圳市光明区", buildAddressText(emptyList(), listOf("深圳市", "深圳市", "光明区")))
        assertEquals(
            "深圳市光明区光明大道1号",
            buildAddressText(emptyList(), listOf("深圳市", "光明区", "深圳市光明区光明大道1号"))
        )
    }

    @Test
    fun keepsAllAddressLinesAndPrefersMoreCompleteStructuredAddress() {
        assertEquals(
            "广东省深圳市光明区 光明大道1号",
            buildAddressText(listOf(" 广东省深圳市光明区 ", "光明大道1号", "光明大道1号"), emptyList())
        )
        assertEquals(
            "广东省深圳市光明区光明大道1号",
            buildAddressText(
                listOf("广东省深圳市"),
                listOf("广东省", "深圳市", "光明区", "光明大道", "1号")
            )
        )
    }

    @Test
    fun missingAddressStaysMissingSoCallerCanRetry() {
        assertNull(buildAddressText(listOf(null, ""), listOf(null, " ")))
    }
}
