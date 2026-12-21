package com.example.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.local.ConfigPrefs
import com.example.model.AppLanguage
import com.example.service.EmergencyForegroundService

/**
 * Native Home Screen Widget implementing the 3-second Double-Tap Safeguard.
 * Can trigger EmergencyForegroundService directly from cold start using ConfigPrefs mirror.
 */
class SosHomeWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (widgetId in appWidgetIds) {
            renderWidget(context, appWidgetManager, widgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_WIDGET_TAP -> handleWidgetTap(context)
            ACTION_WIDGET_RESET -> {
                val prefs = ConfigPrefs(context)
                if (System.currentTimeMillis() >= prefs.getWidgetArmedUntil()) {
                    prefs.setWidgetArmedUntil(0L)
                    updateAllWidgets(context)
                }
            }
        }
    }

    private fun handleWidgetTap(context: Context) {
        val prefs = ConfigPrefs(context)
        val contacts = prefs.readContactsMirror()
        if (contacts.isEmpty()) {
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            context.startActivity(openAppIntent)
            return
        }

        val now = System.currentTimeMillis()
        val armedUntil = prefs.getWidgetArmedUntil()

        if (now < armedUntil) {
            // Second tap within 3 seconds -> Confirmed SOS!
            prefs.setWidgetArmedUntil(0L)
            cancelResetAlarm(context)
            vibrateFeedback(context, isConfirmation = true)
            updateAllWidgets(context)

            EmergencyForegroundService.startEmergency(context, isDryRun = false)

            val openDispatch = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(MainActivity.EXTRA_OPEN_DISPATCH, true)
            }
            context.startActivity(openDispatch)
        } else {
            // First tap -> Arm widget for 3 seconds
            prefs.setWidgetArmedUntil(now + ARM_WINDOW_MS)
            vibrateFeedback(context, isConfirmation = false)
            updateAllWidgets(context)
            scheduleAutoReset(context, now + ARM_WINDOW_MS + 100L)
        }
    }

    private fun scheduleAutoReset(context: Context, triggerAtMillis: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val resetIntent = Intent(context, SosHomeWidgetProvider::class.java).apply {
            action = ACTION_WIDGET_RESET
        }
        val pi = PendingIntent.getBroadcast(
            context,
            RESET_REQUEST_CODE,
            resetIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        }
    }

    private fun cancelResetAlarm(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val resetIntent = Intent(context, SosHomeWidgetProvider::class.java).apply {
            action = ACTION_WIDGET_RESET
        }
        val pi = PendingIntent.getBroadcast(
            context,
            RESET_REQUEST_CODE,
            resetIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pi)
    }

    private fun vibrateFeedback(context: Context, isConfirmation: Boolean) {
        runCatching {
            val duration = if (isConfirmation) 180L else 60L
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.vibrate(
                    VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            } else {
                @Suppress("DEPRECATION")
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(
                        VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(duration)
                }
            }
        }
    }

    companion object {
        const val ACTION_WIDGET_TAP = "com.example.ACTION_WIDGET_TAP"
        const val ACTION_WIDGET_RESET = "com.example.ACTION_WIDGET_RESET"
        const val ARM_WINDOW_MS = 3_000L
        private const val TAP_REQUEST_CODE = 7101
        private const val RESET_REQUEST_CODE = 7102

        fun requestWidgetUpdate(context: Context) {
            updateAllWidgets(context)
        }

        fun updateAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, SosHomeWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            for (id in ids) {
                renderWidget(context, manager, id)
            }
        }

        private fun renderWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val prefs = ConfigPrefs(context)
            val config = prefs.readConfig()
            val contacts = prefs.readContactsMirror()
            val isSwahili = config.language == AppLanguage.SW
            val isArmed = System.currentTimeMillis() < prefs.getWidgetArmedUntil()

            val views = RemoteViews(context.packageName, R.layout.widget_sos_layout)

            if (isArmed) {
                views.setInt(R.id.widget_root, "setBackgroundResource", R.drawable.widget_bg_armed)
                views.setTextViewText(
                    R.id.widget_title,
                    if (isSwahili) "GUSA TENA!" else "TAP AGAIN!"
                )
                views.setTextViewText(
                    R.id.widget_subtitle,
                    if (isSwahili) "Thibitisha Dharura (3s)" else "Confirm SOS (3s)"
                )
            } else {
                views.setInt(R.id.widget_root, "setBackgroundResource", R.drawable.widget_bg_idle)
                views.setTextViewText(R.id.widget_title, "DHARURA SOS")
                val subtitle = when {
                    contacts.isEmpty() && isSwahili -> "Gusa kuongeza namba"
                    contacts.isEmpty() -> "Tap to add contacts"
                    isSwahili -> "Gusa mara 2 • Watu ${contacts.size}"
                    else -> "Tap twice • ${contacts.size} ready"
                }
                views.setTextViewText(R.id.widget_subtitle, subtitle)
            }

            val tapIntent = Intent(context, SosHomeWidgetProvider::class.java).apply {
                action = ACTION_WIDGET_TAP
            }
            val tapPi = PendingIntent.getBroadcast(
                context,
                TAP_REQUEST_CODE,
                tapIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, tapPi)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
