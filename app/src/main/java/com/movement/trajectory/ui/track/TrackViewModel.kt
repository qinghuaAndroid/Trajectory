package com.movement.trajectory.ui.track

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.movement.trajectory.data.db.TrackDatabaseHelper
import com.movement.trajectory.data.model.TrackPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TrackViewModel(application: Application) : AndroidViewModel(application) {

    private val dbHelper = TrackDatabaseHelper.getInstance(application)

    private val _trackPoints = MutableStateFlow<List<TrackPoint>>(emptyList())
    val trackPoints: StateFlow<List<TrackPoint>> = _trackPoints.asStateFlow()

    private val _selectedPoint = MutableStateFlow<TrackPoint?>(null)
    val selectedPoint: StateFlow<TrackPoint?> = _selectedPoint.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    init {
        loadTrackPoints()
    }

    fun loadTrackPoints() {
        viewModelScope.launch(Dispatchers.IO) {
            _isLoading.value = true
            val points = dbHelper.getAllTrackPoints()
            withContext(Dispatchers.Main) {
                _trackPoints.value = points
                _isLoading.value = false
            }
        }
    }

    fun selectPoint(point: TrackPoint?) {
        _selectedPoint.value = point
    }
}
