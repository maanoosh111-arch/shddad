package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.PortSaidPrayerCalculator
import com.example.data.ShaddadPreferencesRepository
import com.example.media.AdhanAudioManager
import com.example.model.ActivePhase
import com.example.model.AlertMode
import com.example.model.AudioKind
import com.example.model.PrayerType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch

internal object ShaddadActionBus {
    val endAdhanRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
}

class PrayerPhaseReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val eventKey = intent.getStringExtra(ShaddadAlarmScheduler.EXTRA_EVENT_TYPE).orEmpty()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = ShaddadPreferencesRepository(context)
                val prefs = repo.currentPreferences()
                val now = System.currentTimeMillis()
                val yesterday = PortSaidPrayerCalculator.calculateScheduleForOffsetDays(-1, prefs.minuteOffset, now)
                val today = PortSaidPrayerCalculator.calculateScheduleForOffsetDays(0, prefs.minuteOffset, now)
                val tomorrow = PortSaidPrayerCalculator.calculateScheduleForOffsetDays(1, prefs.minuteOffset, now)

                val phase = PortSaidPrayerCalculator.resolveActivePhase(now, yesterday, today, tomorrow, prefs)
                val prayerKey = eventKey.substringAfter(":", "")
                val prayerName = today.entries.firstOrNull { it.type.key == prayerKey }?.displayName
                    ?: PrayerType.entries.firstOrNull { it.key == prayerKey }?.arabicName
                    ?: "الصلاة"

                when {
                    eventKey.startsWith("adhan_start:") -> {
                        ShaddadNotificationHelper.showPhaseAlert(
                            context = context,
                            isAdhan = true,
                            prayerName = prayerName,
                            alertMode = prefs.adhanAlertMode,
                        )
                        when (prefs.adhanAlertMode) {
                            AlertMode.FULL_AUDIO -> AdhanAudioManager.playConfiguredAudio(
                                context, AudioKind.ADHAN, prefs, asAlarm = true
                            )
                            AlertMode.VIBRATION_ONLY -> AdhanAudioManager.vibratePattern(
                                context, isAdhan = true
                            )
                            AlertMode.NOTIFICATION_ONLY, AlertMode.SILENT -> Unit
                        }
                    }
                    eventKey.startsWith("iqamah_end:") -> {
                        ShaddadNotificationHelper.showPhaseAlert(
                            context = context,
                            isAdhan = false,
                            prayerName = prayerName,
                            alertMode = prefs.iqamahAlertMode,
                        )
                        when (prefs.iqamahAlertMode) {
                            AlertMode.FULL_AUDIO -> AdhanAudioManager.playConfiguredAudio(
                                context, AudioKind.IQAMAH, prefs, asAlarm = true
                            )
                            AlertMode.VIBRATION_ONLY -> AdhanAudioManager.vibratePattern(
                                context, isAdhan = false
                            )
                            AlertMode.NOTIFICATION_ONLY, AlertMode.SILENT -> Unit
                        }
                    }
                }

                ShaddadNotificationHelper.updateLiveBar(context, phase, prefs)
                FloatingTopBarService.sync(context, phase, prefs)
                ShaddadWidgetProvider.refreshAllWidgets(context, phase, prefs)
                ShaddadAlarmScheduler.scheduleNextTransition(context, prefs, now)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class ToggleCounterModeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = ShaddadPreferencesRepository(context)
                repo.toggleIqamahCounterMode()
                val prefs = repo.currentPreferences()
                val now = System.currentTimeMillis()
                val yesterday = PortSaidPrayerCalculator.calculateScheduleForOffsetDays(-1, prefs.minuteOffset, now)
                val today = PortSaidPrayerCalculator.calculateScheduleForOffsetDays(0, prefs.minuteOffset, now)
                val tomorrow = PortSaidPrayerCalculator.calculateScheduleForOffsetDays(1, prefs.minuteOffset, now)
                val phase = PortSaidPrayerCalculator.resolveActivePhase(now, yesterday, today, tomorrow, prefs)
                ShaddadNotificationHelper.updateLiveBar(context, phase, prefs)
                FloatingTopBarService.sync(context, phase, prefs)
                ShaddadWidgetProvider.refreshAllWidgets(context, phase, prefs)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class StopAudioReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AdhanAudioManager.stop()
    }
}

class EndAdhanReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AdhanAudioManager.stop()
        ShaddadActionBus.endAdhanRequests.tryEmit(Unit)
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
                if (phase is ActivePhase.AdhanInProgress && !phase.isSimulation) {
                    repo.setManualAdhanEnd(
                        prayerKey = phase.prayer.type.key,
                        originalStartMillis = phase.prayer.timeMillis,
                        endedAtMillis = now,
                    )
                    val updatedPrefs = repo.currentPreferences()
                    val updatedPhase = PortSaidPrayerCalculator.resolveActivePhase(now, yesterday, today, tomorrow, updatedPrefs)
                    ShaddadNotificationHelper.updateLiveBar(context, updatedPhase, updatedPrefs)
                    FloatingTopBarService.sync(context, updatedPhase, updatedPrefs)
                    ShaddadWidgetProvider.refreshAllWidgets(context, updatedPhase, updatedPrefs)
                    ShaddadAlarmScheduler.scheduleNextTransition(context, updatedPrefs, now)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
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
                ShaddadNotificationHelper.updateLiveBar(context, phase, prefs)
                FloatingTopBarService.sync(context, phase, prefs)
                ShaddadWidgetProvider.refreshAllWidgets(context, phase, prefs)
                ShaddadAlarmScheduler.scheduleNextTransition(context, prefs, now)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
