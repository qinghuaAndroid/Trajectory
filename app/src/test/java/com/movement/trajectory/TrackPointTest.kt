package com.movement.trajectory

import com.movement.trajectory.data.model.TrackPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class TrackPointTest {

    @Test
    fun testTrackPointCreation() {
        val now = System.currentTimeMillis()
        val point = TrackPoint(
            id = 10,
            latitude = 39.9042,
            longitude = 116.4074,
            address = "北京市东城区天安门广场",
            timestamp = now
        )

        assertEquals(10L, point.id)
        assertEquals(39.9042, point.latitude, 0.0001)
        assertEquals(116.4074, point.longitude, 0.0001)
        assertEquals("北京市东城区天安门广场", point.address)
        assertEquals(now, point.timestamp)
        assertNotNull(point)
    }

    @Test
    fun testIntervalFormatting() {
        val seconds60 = 60
        val display60 = if (seconds60 % 60 == 0) "${seconds60 / 60} 分钟" else "$seconds60 秒"
        assertEquals("1 分钟", display60)

        val seconds30 = 30
        val display30 = if (seconds30 % 60 == 0) "${seconds30 / 60} 分钟" else "$seconds30 秒"
        assertEquals("30 秒", display30)
    }
}
