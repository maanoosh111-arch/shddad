package com.example.notifications

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.PortSaidPrayerCalculator
import com.example.data.ShaddadPreferencesRepository
import com.example.model.ActivePhase
import com.example.model.IqamahCounterMode
import com.example.model.ShaddadPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ShaddadWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = ShaddadPreferencesRepository(context)
                val prefs = repo.currentPreferences()
                val now = System.currentTimeMillis()
                val yesterday = PortSaidPrayerCalculator.calculateScheduleForOffsetDays(-1, prefs.minuteOffset, now)
                val today = PortSaidPrayerCalculator.calculateScheduleForOffsetDays(0, prefs.minuteOffset, now)
                val tomorrow = PortSaidPrayerCalculator.calculateScheduleForOffsetDays(1, prefs.minuteOffset, now)
                val phase = PortSaidPrayerCalculator.resolveActivePhase(now, yesterday, today, tomorrow, prefs)
                for (id in appWidgetIds) {
                    appWidgetManager.updateAppWidget(id, buildRemoteViews(context, phase, prefs))
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        fun refreshAllWidgets(
            context: Context,
            phase: ActivePhase,
            prefs: ShaddadPreferences,
        ) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, ShaddadWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val views = buildRemoteViews(context, phase, prefs)
            for (id in ids) {
                manager.updateAppWidget(id, views)
            }
        }

        private fun buildRemoteViews(
            context: Context,
            phase: ActivePhase,
            prefs: ShaddadPreferences,
        ): RemoteViews {
            val rv = RemoteViews(context.packageName, R.layout.widget_shaddad)
            val elapsed = SystemClock.elapsedRealtime()

            when (phase) {
                is ActivePhase.WaitingForAdhan -> {
                    rv.setTextViewText(R.id.tv_widget_phase, "الأذان القادم • بورسعيد")
                    rv.setTextViewText(R.id.tv_widget_prayer, phase.nextPrayer.displayName)
                    rv.setTextViewText(
                        R.id.tv_widget_time,
                        PortSaidPrayerCalculator.formatClockTime(
                            phase.nextPrayer.timeMillis,
                            prefs.use24HourFormat
                        )
                    )
                    rv.setChronometer(R.id.chrono_widget_timer, elapsed + phase.remainingMillis, null, true)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                        rv.setChronometerCountDown(R.id.chrono_widget_timer, true)
                    }
                }
                is ActivePhase.AdhanInProgress -> {
                    rv.setTextViewText(R.id.tv_widget_phase, "حان وقت الأذان الآن")
                    rv.setTextViewText(R.id.tv_widget_prayer, phase.prayer.displayName)
                    rv.setTextViewText(R.id.tv_widget_time, "بورسعيد")
                    rv.setChronometer(R.id.chrono_widget_timer, elapsed + phase.remainingMillis, null, true)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                        rv.setChronometerCountDown(R.id.chrono_widget_timer, true)
                    }
                }
                is ActivePhase.IqamahWaiting -> {
                    val isDown = prefs.iqamahCounterMode == IqamahCounterMode.COUNTDOWN
                    rv.setTextViewText(
                        R.id.tv_widget_phase,
                        if (isDown) "المتبقي للإقامة" else "العد التصاعدي للإقامة"
                    )
                    rv.setTextViewText(R.id.tv_widget_prayer, phase.prayer.displayName)
                    rv.setTextViewText(
                        R.id.tv_widget_time,
                        "من ${(phase.totalDurationMillis / 60_000L).coerceAtLeast(1L)} د"
                    )
                    val base = if (isDown) elapsed + phase.remainingMillis else elapsed - phase.elapsedMillis
                    rv.setChronometer(R.id.chrono_widget_timer, base, null, true)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                        rv.setChronometerCountDown(R.id.chrono_widget_timer, isDown)
                    }
                }
            }

            rv.setTextViewText(
                R.id.btn_widget_toggle_mode,
                if (prefs.iqamahCounterMode == IqamahCounterMode.COUNTDOWN) "تنازلي ⇄" else "تصاعدي ⇄"
            )

            val openIntent = PendingIntent.getActivity(
                context,
                501,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val toggleIntent = PendingIntent.getBroadcast(
                context,
                502,
                Intent(context, ToggleCounterModeReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            rv.setOnClickPendingIntent(R.id.widget_root_click, openIntent)
            rv.setOnClickPendingIntent(R.id.btn_widget_toggle_mode, toggleIntent)
            return rv
        }
    }
}
