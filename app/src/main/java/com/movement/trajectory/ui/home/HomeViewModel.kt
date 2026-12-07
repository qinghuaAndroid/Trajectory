package com.movement.trajectory.ui.home

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.movement.trajectory.data.db.TrackDatabaseHelper
import com.movement.trajectory.data.model.TrackPoint
import com.movement.trajectory.data.pref.PreferenceManager
import com.movement.trajectory.service.LocationService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val dbHelper = TrackDatabaseHelper.getInstance(application)
    private val prefManager = PreferenceManager.getInstance(application)

    val isRecording: StateFlow<Boolean> = LocationService.isRecording
    val intervalSeconds: StateFlow<Int> = prefManager.intervalSeconds

    private val _pointCount = MutableStateFlow(0)
    val pointCount: StateFlow<Int> = _pointCount.asStateFlow()

    private val _lastPoint = MutableStateFlow<TrackPoint?>(null)
    val lastPoint: StateFlow<TrackPoint?> = _lastPoint.asStateFlow()

    init {
        refreshStats()
        viewModelScope.launch {
            LocationService.lastPoint.collect { point ->
                if (point != null) {
                    _lastPoint.value = point
                    refreshStats()
                }
            }
        }
    }

    fun refreshStats() {
        viewModelScope.launch(Dispatchers.IO) {
            val count = dbHelper.getTrackPointCount()
            val last = dbHelper.getLastTrackPoint()
            withContext(Dispatchers.Main) {
                _pointCount.value = count
                _lastPoint.value = last
            }
        }
    }

    fun startRecording(context: Context) {
        LocationService.startService(context)
    }

    fun stopRecording(context: Context) {
        LocationService.stopService(context)
        refreshStats()
    }
}
