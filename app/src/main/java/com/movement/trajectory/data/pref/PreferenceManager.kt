package com.movement.trajectory.data.pref

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class PreferenceManager private constructor(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    private val _intervalSeconds = MutableStateFlow(getRecordIntervalSeconds())
    val intervalSeconds: StateFlow<Int> = _intervalSeconds.asStateFlow()

    companion object {
        private const val PREF_NAME = "trajectory_prefs"
        private const val KEY_RECORD_INTERVAL = "record_interval_seconds"
        private const val KEY_LANGUAGE = "app_language"
        const val DEFAULT_INTERVAL_SECONDS = 60

        @Volatile
        private var INSTANCE: PreferenceManager? = null

        fun getInstance(context: Context): PreferenceManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: PreferenceManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    fun getRecordIntervalSeconds(): Int {
        return prefs.getInt(KEY_RECORD_INTERVAL, DEFAULT_INTERVAL_SECONDS)
    }

    fun setRecordIntervalSeconds(seconds: Int) {
        val valToSave = if (seconds < 5) 5 else seconds
        prefs.edit().putInt(KEY_RECORD_INTERVAL, valToSave).apply()
        _intervalSeconds.value = valToSave
    }

    fun getAppLanguage(): String {
        return prefs.getString(KEY_LANGUAGE, "") ?: ""
    }

    fun setAppLanguage(language: String) {
        prefs.edit().putString(KEY_LANGUAGE, language).apply()
    }
}
