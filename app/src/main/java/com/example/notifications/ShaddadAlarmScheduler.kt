package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.data.PortSaidPrayerCalculator
import com.example.model.ShaddadPreferences

object ShaddadAlarmScheduler {

    const val EXTRA_EVENT_TYPE = "extra_event_type"
    private const val REQUEST_CODE_NEXT_TRANSITION = 4001

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(AlarmManager::class.java) ?: return false
        return am.canScheduleExactAlarms()
    }

    fun scheduleNextTransition(
        context: Context,
        prefs: ShaddadPreferences,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val yesterday = PortSaidPrayerCalculator.calculateScheduleForOffsetDays(-1, prefs.minuteOffset, nowMillis)
        val today = PortSaidPrayerCalculator.calculateScheduleForOffsetDays(0, prefs.minuteOffset, nowMillis)
        val tomorrow = PortSaidPrayerCalculator.calculateScheduleForOffsetDays(1, prefs.minuteOffset, nowMillis)

        val (triggerAtMillis, eventKey) = PortSaidPrayerCalculator.nextAlarmTransitionMillis(
            nowMillis = nowMillis,
            yesterdaySchedule = yesterday,
            todaySchedule = today,
            tomorrowSchedule = tomorrow,
            prefs = prefs,
        )

        val intent = Intent(context, PrayerPhaseReceiver::class.java).apply {
            putExtra(EXTRA_EVENT_TYPE, eventKey)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_NEXT_TRANSITION,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val safeTrigger = triggerAtMillis.coerceAtLeast(nowMillis + 1_000L)
        runCatching {
            if (canScheduleExactAlarms(context)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeTrigger, pendingIntent)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeTrigger, pendingIntent)
            }
        }
    }
}
