package com.movement.trajectory.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.movement.trajectory.MainActivity
import com.movement.trajectory.R
import com.movement.trajectory.data.db.TrackDatabaseHelper
import com.movement.trajectory.data.model.TrackPoint
import com.movement.trajectory.data.pref.PreferenceManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext
import kotlin.time.Duration.Companion.milliseconds

class LocationService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var recordingJob: Job? = null
    private lateinit var dbHelper: TrackDatabaseHelper
    private lateinit var prefManager: PreferenceManager
    private lateinit var locationHelper: LocationManagerHelper

    companion object {
        const val CHANNEL_ID = "trajectory_location_channel"
        const val NOTIFICATION_ID = 1001

        const val ACTION_START = "com.movement.trajectory.action.START_RECORDING"
        const val ACTION_STOP = "com.movement.trajectory.action.STOP_RECORDING"
        const val ACTION_UPDATE_INTERVAL = "com.movement.trajectory.action.UPDATE_INTERVAL"

        private val _isRecording = MutableStateFlow(false)
        val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

        private val _lastPoint = MutableStateFlow<TrackPoint?>(null)
        val lastPoint: StateFlow<TrackPoint?> = _lastPoint.asStateFlow()

        fun startService(context: Context) {
            val intent = Intent(context, LocationService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopService(context: Context) {
            val intent = Intent(context, LocationService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun updateInterval(context: Context) {
            val intent = Intent(context, LocationService::class.java).apply {
                action = ACTION_UPDATE_INTERVAL
            }
            context.startService(intent)
        }
    }

    override fun onCreate() {
        super.onCreate()
        dbHelper = TrackDatabaseHelper.getInstance(this)
        prefManager = PreferenceManager.getInstance(this)
        locationHelper = LocationManagerHelper(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startRecording()
            ACTION_STOP -> stopRecording()
            ACTION_UPDATE_INTERVAL -> {
                if (_isRecording.value) {
                    restartRecordingLoop()
                }
            }
        }
        return START_STICKY
    }

    private fun startRecording() {
        if (_isRecording.value) return
        _isRecording.value = true

        startForegroundNotification()

        recordingJob = serviceScope.launch {
            // Step 1: Immediate first point capture and DB insert
            captureAndRecordPoint()

            // Step 2: Loop based on current interval
            while (_isRecording.value) {
                val intervalSec = prefManager.getRecordIntervalSeconds()
                delay((intervalSec * 1000L).milliseconds)
                if (_isRecording.value) {
                    captureAndRecordPoint()
                }
            }
        }
    }

    private fun restartRecordingLoop() {
        recordingJob?.cancel()
        recordingJob = serviceScope.launch {
            while (_isRecording.value) {
                val intervalSec = prefManager.getRecordIntervalSeconds()
                updateNotificationContent(intervalSec)
                delay((intervalSec * 1000L).milliseconds)
                if (_isRecording.value) {
                    captureAndRecordPoint()
                }
            }
        }
    }

    private suspend fun captureAndRecordPoint() {
        try {
            val location = locationHelper.getCurrentLocation()
            if (location == null) {
                coroutineContext.ensureActive()
                updateNotificationContent(
                    prefManager.getRecordIntervalSeconds(),
                    getString(R.string.location_fallback_warning)
                )
                return
            }
            val address = locationHelper.getAddress(location.latitude, location.longitude)
            coroutineContext.ensureActive()
            val point = TrackPoint(
                latitude = location.latitude,
                longitude = location.longitude,
                address = address,
                timestamp = location.time
            )
            dbHelper.insertTrackPoint(point)
            _lastPoint.value = point
            updateNotificationContent(prefManager.getRecordIntervalSeconds())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("LocationService", "Failed to capture track point", e)
        }
    }

    private fun stopRecording() {
        _isRecording.value = false
        recordingJob?.cancel()
        recordingJob = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startForegroundNotification() {
        val intervalSec = prefManager.getRecordIntervalSeconds()
        val notification = buildNotification(intervalSec)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotificationContent(intervalSec: Int, status: String? = null) {
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(NOTIFICATION_ID, buildNotification(intervalSec, status))
    }

    private fun buildNotification(intervalSec: Int, status: String? = null): Notification {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val intervalDesc = if (intervalSec % 60 == 0) {
            getString(R.string.unit_minutes, intervalSec / 60)
        } else {
            getString(R.string.unit_seconds, intervalSec)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(status ?: getString(R.string.notification_content_format, intervalDesc))
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
            }
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        _isRecording.value = false
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
