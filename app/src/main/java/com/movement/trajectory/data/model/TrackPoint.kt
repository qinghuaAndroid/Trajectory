package com.movement.trajectory.data.model

data class TrackPoint(
    val id: Long = 0,
    val latitude: Double,
    val longitude: Double,
    val address: String,
    val timestamp: Long
)
