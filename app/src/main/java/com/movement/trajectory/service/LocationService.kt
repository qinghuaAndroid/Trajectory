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
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import androidx.core.content.edit

class LocationService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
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
                if (_isRecording.value) updateNotificationContent(prefManager.getRecordIntervalSeconds())
            }
            null -> {
                if (getSharedPreferences("recording_service", MODE_PRIVATE).getBoolean("active", false)) {
                    startRecording()
                } else {
                    stopSelf(startId)
                }
            }
        }
        return if (_isRecording.value) START_STICKY else START_NOT_STICKY
    }

    private fun startRecording() {
        if (_isRecording.value) return
        // Promote before subscribing; never report recording when foreground promotion fails.
        startForegroundNotification()
        _isRecording.value = true
        getSharedPreferences("recording_service", MODE_PRIVATE).edit { putBoolean("active", true) }
        val previous = recordingJob
        recordingJob = serviceScope.launch {
            previous?.cancel()
            previous?.join()
            try {
                kotlinx.coroutines.coroutineScope {
                    val sampler = LocationSampler()
                    // One worker and one pending address: a slow geocoder never blocks point storage.
                    val enrichment = kotlinx.coroutines.channels.Channel<TrackPoint>(
                        kotlinx.coroutines.channels.Channel.CONFLATED
                    )
                    launch(Dispatchers.IO) {
                        for (point in enrichment) {
                            try {
                                val address = locationHelper.getAddress(point.latitude, point.longitude)
                                ensureActive()
                                dbHelper.updateAddress(point.id, address)
                                _lastPoint.compareAndSet(point, point.copy(address = address))
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Log.w("LocationService", "Address enrichment failed", e)
                            }
                        }
                    }
                    locationHelper.locationUpdates().collect { location ->
                        if (sampler.shouldRecord(location.elapsedRealtimeNanos,
                                prefManager.getRecordIntervalSeconds().coerceAtLeast(1) * 1_000_000_000L)) {
                            val point = TrackPoint(
                                latitude = location.latitude,
                                longitude = location.longitude,
                                address = getString(R.string.address_unavailable_format, location.latitude, location.longitude),
                                timestamp = location.time
                            )
                            val id = kotlinx.coroutines.withContext(Dispatchers.IO) {
                                dbHelper.insertTrackPoint(point)
                            }
                            this@coroutineScope.ensureActive()
                            if (id != -1L) {
                                val saved = point.copy(id = id)
                                _lastPoint.value = saved
                                enrichment.trySend(saved)
                                updateNotificationContent(prefManager.getRecordIntervalSeconds())
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("LocationService", "Location subscription failed", e)
                stopRecording()
            }
        }
    }

    private fun stopRecording() {
        getSharedPreferences("recording_service", MODE_PRIVATE).edit { putBoolean("active", false) }
        _isRecording.value = false
        recordingJob?.cancel()
        // Retain the job so a rapid restart joins its subscription cleanup first.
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
