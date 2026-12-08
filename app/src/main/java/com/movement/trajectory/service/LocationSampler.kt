package com.movement.trajectory.service

/** Uses fix elapsed time, not wall time or a sleeping timer; duplicate providers cannot add points. */
internal class LocationSampler {
    private var lastRecordedNanos: Long? = null

    fun shouldRecord(fixNanos: Long, intervalNanos: Long): Boolean {
        if (fixNanos <= 0) return false
        val previous = lastRecordedNanos
        if (previous != null && (fixNanos <= previous || fixNanos - previous < intervalNanos)) return false
        lastRecordedNanos = fixNanos
        return true
    }
}
