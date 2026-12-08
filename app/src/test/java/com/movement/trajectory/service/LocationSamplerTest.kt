package com.movement.trajectory.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationSamplerTest {
    private val second = 1_000_000_000L

    @Test fun firstFixIsImmediateAndThirtySecondBoundaryIsInclusive() {
        val sampler = LocationSampler()
        assertTrue(sampler.shouldRecord(second, 30 * second))
        assertFalse(sampler.shouldRecord(30 * second, 30 * second))
        assertTrue(sampler.shouldRecord(31 * second, 30 * second))
    }

    @Test fun rejectsDuplicateOutOfOrderAndInvalidFixes() {
        val sampler = LocationSampler()
        assertFalse(sampler.shouldRecord(0, second))
        assertTrue(sampler.shouldRecord(40 * second, second))
        assertFalse(sampler.shouldRecord(40 * second, second))
        assertFalse(sampler.shouldRecord(39 * second, second))
    }

    @Test fun providerGapsDoNotCreateCatchUpPointsAndIntervalCanChange() {
        val sampler = LocationSampler()
        assertTrue(sampler.shouldRecord(second, 30 * second))
        assertTrue(sampler.shouldRecord(100 * second, 30 * second))
        assertFalse(sampler.shouldRecord(101 * second, 30 * second))
        assertTrue(sampler.shouldRecord(110 * second, 10 * second))
    }

    @Test fun newRecordingResetsSampling() {
        assertTrue(LocationSampler().shouldRecord(second, 30 * second))
        assertTrue(LocationSampler().shouldRecord(2 * second, 30 * second))
    }
}
