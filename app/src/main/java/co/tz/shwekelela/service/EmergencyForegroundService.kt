package com.example.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.DharuraApplication
import com.example.MainActivity
import com.example.R
import com.example.dispatch.CachedCoordinate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 100% offline satellite GPS Foreground Service (zero Google Play Services).
 * Survives screen-off with foregroundServiceType="location" and a bounded partial WakeLock.
 */
class EmergencyForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var locationManager: LocationManager? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var activeLocationListener: LocationListener? = null
    private var gpsTimeoutJob: Job? = null
    private var bestFixDuringWindow: Location? = null
    private var currentSessionId: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        locationManager = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START_EMERGENCY
        val isDryRun = intent?.getBooleanExtra(EXTRA_IS_DRY_RUN, false) ?: false

        when (action) {
            ACTION_START_EMERGENCY -> {
                promoteToForeground(isDryRun)
                startTwoPhaseEmergency(isDryRun)
            }

            ACTION_RETRY_GPS -> {
                val app = applicationContext as DharuraApplication
                val session = app.dispatchCoordinator.activeSession.value
                if (session != null) {
                    promoteToForeground(session.isDryRun)
                    currentSessionId = session.sessionId
                    beginOfflineGpsAcquisition(
                        sessionId = session.sessionId,
                        timeoutSeconds = app.repository.getCurrentConfig().gpsTimeoutSeconds,
                        isDryRun = session.isDryRun
                    )
                } else {
                    stopSelfCleanly()
                }
            }

            ACTION_CANCEL_GPS -> {
                val app = applicationContext as DharuraApplication
                currentSessionId?.let { app.dispatchCoordinator.onGpsCancelled(it) }
                stopSelfCleanly()
            }
        }
        return START_NOT_STICKY
    }

    private fun startTwoPhaseEmergency(isDryRun: Boolean) {
        val app = applicationContext as DharuraApplication
        val config = app.repository.getCurrentConfig()
        val activeSims = app.dualSimHelper.getActiveSims()

        // Synchronous mirror ensures instant cold-start launch from Home Screen Widget
        val syncContacts = app.repository.getContactsMirrorSync()
        if (syncContacts.isNotEmpty()) {
            val cached = readLastKnownLocation()?.let {
                CachedCoordinate(it.latitude, it.longitude, it.accuracy, it.time)
            }
            val session = app.dispatchCoordinator.startEmergency(
                contacts = syncContacts,
                config = config,
                activeSims = activeSims,
                isDryRun = isDryRun,
                recentCachedLocation = cached
            )
            currentSessionId = session.sessionId
            beginOfflineGpsAcquisition(session.sessionId, config.gpsTimeoutSeconds, isDryRun)
        } else {
            serviceScope.launch {
                val dbContacts = app.repository.getContactsOnce()
                if (dbContacts.isEmpty()) {
                    stopSelfCleanly()
                    return@launch
                }
                val cached = readLastKnownLocation()?.let {
                    CachedCoordinate(it.latitude, it.longitude, it.accuracy, it.time)
                }
                val session = app.dispatchCoordinator.startEmergency(
                    contacts = dbContacts,
                    config = config,
                    activeSims = activeSims,
                    isDryRun = isDryRun,
                    recentCachedLocation = cached
                )
                currentSessionId = session.sessionId
                beginOfflineGpsAcquisition(session.sessionId, config.gpsTimeoutSeconds, isDryRun)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun beginOfflineGpsAcquisition(
        sessionId: String,
        timeoutSeconds: Int,
        isDryRun: Boolean
    ) {
        cleanupGpsWatch()
        bestFixDuringWindow = null

        val app = applicationContext as DharuraApplication
        val lm = locationManager
        val hasFine = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (lm == null || !hasFine) {
            if (isDryRun) {
                simulateDryRunGpsLock(sessionId, timeoutSeconds)
            } else {
                app.dispatchCoordinator.onGpsDisabled(sessionId)
                stopSelfCleanly()
            }
            return
        }

        val gpsEnabled = runCatching {
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
        }.getOrDefault(false)

        if (!gpsEnabled) {
            if (isDryRun) {
                simulateDryRunGpsLock(sessionId, timeoutSeconds)
            } else {
                app.dispatchCoordinator.onGpsDisabled(sessionId)
                stopSelfCleanly()
            }
            return
        }

        acquireWakeLock((timeoutSeconds + 5) * 1000L)

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                if (bestFixDuringWindow == null || location.accuracy < bestFixDuringWindow!!.accuracy) {
                    bestFixDuringWindow = location
                }
                if (location.accuracy <= TARGET_ACCURACY_METERS) {
                    deliverGpsAndStop(sessionId, location, isCachedFallback = false)
                }
            }

            @Deprecated("Deprecated in API 29")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            override fun onProviderDisabled(provider: String) {
                if (provider == LocationManager.GPS_PROVIDER) {
                    app.dispatchCoordinator.onGpsDisabled(sessionId)
                    stopSelfCleanly()
                }
            }
        }
        activeLocationListener = listener

        runCatching {
            lm.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                1000L,
                0f,
                listener,
                Looper.getMainLooper()
            )
        }.onFailure {
            if (isDryRun) {
                simulateDryRunGpsLock(sessionId, timeoutSeconds)
            } else {
                app.dispatchCoordinator.onGpsTimedOut(sessionId)
                stopSelfCleanly()
            }
            return
        }

        gpsTimeoutJob = serviceScope.launch {
            val effectiveTimeout = if (isDryRun) minOf(timeoutSeconds, 8) else timeoutSeconds
            for (elapsed in 1..effectiveTimeout) {
                delay(1000L)
                app.dispatchCoordinator.onGpsSearching(sessionId, elapsed, effectiveTimeout)
                val currentBest = bestFixDuringWindow
                if (currentBest != null && currentBest.accuracy <= TARGET_ACCURACY_METERS) {
                    deliverGpsAndStop(sessionId, currentBest, isCachedFallback = false)
                    return@launch
                }
            }

            // Timeout reached: prefer best live fix captured, otherwise cached location, otherwise report timeout
            val bestLive = bestFixDuringWindow
            if (bestLive != null) {
                deliverGpsAndStop(sessionId, bestLive, isCachedFallback = false)
                return@launch
            }

            val cached = readLastKnownLocation()
            if (cached != null) {
                deliverGpsAndStop(sessionId, cached, isCachedFallback = true)
            } else if (isDryRun) {
                // In Dry-Run inside emulators/indoors with no GPS mock injected, deliver a clear simulated fix
                app.dispatchCoordinator.onGpsLocked(
                    sessionId = sessionId,
                    latitude = -6.792400,
                    longitude = 39.208300,
                    accuracyMeters = 14.0f,
                    timestampMillis = System.currentTimeMillis(),
                    isCachedFallback = false
                )
                stopSelfCleanly()
            } else {
                app.dispatchCoordinator.onGpsTimedOut(sessionId)
                stopSelfCleanly()
            }
        }
    }

    private fun simulateDryRunGpsLock(sessionId: String, timeoutSeconds: Int) {
        val app = applicationContext as DharuraApplication
        gpsTimeoutJob = serviceScope.launch {
            for (elapsed in 1..3) {
                app.dispatchCoordinator.onGpsSearching(sessionId, elapsed, minOf(timeoutSeconds, 8))
                delay(700L)
            }
            app.dispatchCoordinator.onGpsLocked(
                sessionId = sessionId,
                latitude = -6.792400,
                longitude = 39.208300,
                accuracyMeters = 12.0f,
                timestampMillis = System.currentTimeMillis(),
                isCachedFallback = false
            )
            stopSelfCleanly()
        }
    }

    private fun deliverGpsAndStop(
        sessionId: String,
        location: Location,
        isCachedFallback: Boolean
    ) {
        val app = applicationContext as DharuraApplication
        app.dispatchCoordinator.onGpsLocked(
            sessionId = sessionId,
            latitude = location.latitude,
            longitude = location.longitude,
            accuracyMeters = if (location.hasAccuracy()) location.accuracy else 25f,
            timestampMillis = if (isCachedFallback && location.time > 0L) location.time else System.currentTimeMillis(),
            isCachedFallback = isCachedFallback
        )
        stopSelfCleanly()
    }

    @SuppressLint("MissingPermission")
    private fun readLastKnownLocation(): Location? {
        val hasFine = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasFine) return null
        val lm = locationManager ?: return null
        return runCatching {
            lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
        }.getOrNull()
    }

    private fun promoteToForeground(isDryRun: Boolean) {
        val notification = buildNotification(isDryRun)
        val hasLocationPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        runCatching {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && hasLocationPermission) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
        }
    }

    private fun buildNotification(isDryRun: Boolean): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_DISPATCH, true)
        }
        val pendingOpen = PendingIntent.getActivity(
            this,
            901,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = getString(
            if (isDryRun) R.string.notification_title_dryrun else R.string.notification_title_live
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.dharura_app_icon)
            .setContentTitle(title)
            .setContentText(getString(R.string.notification_text_locating))
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setContentIntent(pendingOpen)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = getString(R.string.notification_channel_desc)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun acquireWakeLock(timeoutMillis: Long) {
        releaseWakeLock()
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "dharura:offline_gps_lock").apply {
            setReferenceCounted(false)
            acquire(timeoutMillis)
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        }
        wakeLock = null
    }

    private fun cleanupGpsWatch() {
        gpsTimeoutJob?.cancel()
        gpsTimeoutJob = null
        activeLocationListener?.let { listener ->
            runCatching { locationManager?.removeUpdates(listener) }
        }
        activeLocationListener = null
    }

    private fun stopSelfCleanly() {
        cleanupGpsWatch()
        releaseWakeLock()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        cleanupGpsWatch()
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "dharura_emergency_channel"
        const val NOTIFICATION_ID = 4110
        const val TARGET_ACCURACY_METERS = 30f

        const val ACTION_START_EMERGENCY = "com.example.service.ACTION_START_EMERGENCY"
        const val ACTION_RETRY_GPS = "com.example.service.ACTION_RETRY_GPS"
        const val ACTION_CANCEL_GPS = "com.example.service.ACTION_CANCEL_GPS"
        const val EXTRA_IS_DRY_RUN = "extra_is_dry_run"

        fun startEmergency(context: Context, isDryRun: Boolean = false) {
            val intent = Intent(context, EmergencyForegroundService::class.java).apply {
                action = ACTION_START_EMERGENCY
                putExtra(EXTRA_IS_DRY_RUN, isDryRun)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun retryGps(context: Context) {
            val intent = Intent(context, EmergencyForegroundService::class.java).apply {
                action = ACTION_RETRY_GPS
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun cancelGps(context: Context) {
            val intent = Intent(context, EmergencyForegroundService::class.java).apply {
                action = ACTION_CANCEL_GPS
            }
            context.startService(intent)
        }
    }
}
