package com.movement.trajectory.ui.settings

import android.app.Application
import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.movement.trajectory.data.db.TrackDatabaseHelper
import com.movement.trajectory.data.pref.PreferenceManager
import com.movement.trajectory.service.LocationService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val dbHelper = TrackDatabaseHelper.getInstance(application)
    private val prefManager = PreferenceManager.getInstance(application)

    val intervalSeconds: StateFlow<Int> = prefManager.intervalSeconds

    private val _pointCount = MutableStateFlow(0)
    val pointCount: StateFlow<Int> = _pointCount.asStateFlow()

    private val _currentLanguage = MutableStateFlow(prefManager.getAppLanguage())
    val currentLanguage: StateFlow<String> = _currentLanguage.asStateFlow()

    init {
        loadPointCount()
    }

    fun loadPointCount() {
        viewModelScope.launch(Dispatchers.IO) {
            val count = dbHelper.getTrackPointCount()
            withContext(Dispatchers.Main) {
                _pointCount.value = count
            }
        }
    }

    fun setIntervalSeconds(context: Context, seconds: Int) {
        prefManager.setRecordIntervalSeconds(seconds)
        if (LocationService.isRecording.value) {
            LocationService.updateInterval(context)
        }
    }

    fun setLanguage(languageTag: String) {
        prefManager.setAppLanguage(languageTag)
        _currentLanguage.value = languageTag
        val localeList = if (languageTag.isEmpty()) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(languageTag)
        }
        AppCompatDelegate.setApplicationLocales(localeList)
    }

    fun clearAllData(context: Context, onCleared: () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            if (LocationService.isRecording.value) {
                withContext(Dispatchers.Main) {
                    LocationService.stopService(context)
                }
            }
            dbHelper.deleteAllTrackPoints()
            val newCount = dbHelper.getTrackPointCount()
            withContext(Dispatchers.Main) {
                _pointCount.value = newCount
                onCleared()
            }
        }
    }
}
