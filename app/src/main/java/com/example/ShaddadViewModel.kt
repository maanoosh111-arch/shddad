package com.example

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PortSaidPrayerCalculator
import com.example.data.ShaddadPreferencesRepository
import com.example.media.AdhanAudioManager
import com.example.media.PlaybackUiState
import com.example.model.ActivePhase
import com.example.model.AlertMode
import com.example.model.AudioKind
import com.example.model.AudioTrack
import com.example.model.DayPrayerSchedule
import com.example.model.IqamahCounterMode
import com.example.model.PrayerTimeEntry
import com.example.model.PrayerType
import com.example.model.ShaddadPreferences
import com.example.model.ThemeMode
import com.example.notifications.FloatingTopBarService
import com.example.notifications.ShaddadActionBus
import com.example.notifications.ShaddadAlarmScheduler
import com.example.notifications.ShaddadNotificationHelper
import com.example.notifications.ShaddadWidgetProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.TimeZone

data class SimulationSession(
    val prayer: PrayerTimeEntry,
    val startedAtMillis: Long,
    val adhanDurationMillis: Long = 10_000L,
    val iqamahDurationMillis: Long = 60_000L,
    val adhanAlertTriggered: Boolean = false,
    val iqamahStartedTriggered: Boolean = false,
)

data class ShaddadUiState(
    val preferences: ShaddadPreferences = ShaddadPreferences(),
    val todaySchedule: DayPrayerSchedule? = null,
    val activePhase: ActivePhase? = null,
    val nowMillis: Long = System.currentTimeMillis(),
    val playback: PlaybackUiState = PlaybackUiState(),
    val isSimulating: Boolean = false,
    val notificationsGranted: Boolean = true,
    val exactAlarmsAllowed: Boolean = true,
    val overlayPermissionGranted: Boolean = false,
    val userNotice: String? = null,
)

class ShaddadViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext: Context = application.applicationContext
    private val prefsRepo = ShaddadPreferencesRepository(appContext)
    private val _uiState = MutableStateFlow(ShaddadUiState())
    val uiState: StateFlow<ShaddadUiState> = _uiState.asStateFlow()

    private var yesterdaySchedule: DayPrayerSchedule? = null
    private var todaySchedule: DayPrayerSchedule? = null
    private var tomorrowSchedule: DayPrayerSchedule? = null
    private var lastScheduleDayKey: Int = -1
    private var lastOffsetMinutes: Int = Int.MIN_VALUE
    private var lastSyncedPhaseKey: String? = null
    private var simulation: SimulationSession? = null
    private var tickerJob: Job? = null
    private var isUiVisible: Boolean = true

    init {
        AdhanAudioManager.refreshCacheState(appContext)
        refreshPermissionStatus()

        viewModelScope.launch {
            prefsRepo.preferencesFlow.collect { prefs ->
                val prev = _uiState.value.preferences
                _uiState.update { it.copy(preferences = prefs) }
                ensureSchedules(System.currentTimeMillis(), prefs.minuteOffset)
                recomputeTick(System.currentTimeMillis(), forceNotifPush = (prev != prefs))
                if (prev.minuteOffset != prefs.minuteOffset ||
                    prev.adhanDurationMinutes != prefs.adhanDurationMinutes ||
                    prev.fajrIqamahMinutes != prefs.fajrIqamahMinutes ||
                    prev.dhuhrIqamahMinutes != prefs.dhuhrIqamahMinutes ||
                    prev.asrIqamahMinutes != prefs.asrIqamahMinutes ||
                    prev.maghribIqamahMinutes != prefs.maghribIqamahMinutes ||
                    prev.ishaIqamahMinutes != prefs.ishaIqamahMinutes ||
                    prev.manualAdhanEndPrayerKey != prefs.manualAdhanEndPrayerKey ||
                    prev.manualAdhanEndAtMillis != prefs.manualAdhanEndAtMillis
                ) {
                    ShaddadAlarmScheduler.scheduleNextTransition(appContext, prefs)
                }
            }
        }

        viewModelScope.launch {
            AdhanAudioManager.state.collect { playback ->
                _uiState.update { it.copy(playback = playback) }
            }
        }

        viewModelScope.launch {
            ShaddadActionBus.endAdhanRequests.collect {
                if (simulation != null) {
                    skipSimulationToIqamah()
                }
            }
        }

        setUiVisible(true)
    }

    /**
     * Pauses the 1-second Compose ticker completely when the app is stopped/backgrounded.
     * AlarmManager handles prayer transitions and native Chronometer handles live overlay/notification ticks.
     */
    fun setUiVisible(visible: Boolean) {
        FloatingTopBarService.setAppInForeground(appContext, visible, _uiState.value.preferences)
        if (isUiVisible == visible && (visible == (tickerJob?.isActive == true))) return
        isUiVisible = visible
        if (visible) {
            recomputeTick(System.currentTimeMillis(), forceNotifPush = false)
            startTickerIfNeeded()
        } else {
            tickerJob?.cancel()
            tickerJob = null
        }
    }

    private fun startTickerIfNeeded() {
        if (tickerJob?.isActive == true) return
        tickerJob = viewModelScope.launch {
            while (isActive && isUiVisible) {
                delay(1_000L)
                if (!isUiVisible) break
                recomputeTick(System.currentTimeMillis(), forceNotifPush = false)
            }
        }
    }

    fun refreshPermissionStatus() {
        val overlayGranted = FloatingTopBarService.canDrawOverlays(appContext)
        _uiState.update {
            it.copy(
                notificationsGranted = ShaddadNotificationHelper.hasNotificationPermission(appContext),
                exactAlarmsAllowed = ShaddadAlarmScheduler.canScheduleExactAlarms(appContext),
                overlayPermissionGranted = overlayGranted,
            )
        }
    }

    fun clearUserNotice() {
        _uiState.update { it.copy(userNotice = null) }
        AdhanAudioManager.clearStatusMessage()
    }

    fun syncLiveBarAndAlarmNow() {
        refreshPermissionStatus()
        val prefs = _uiState.value.preferences
        val now = System.currentTimeMillis()
        ensureSchedules(now, prefs.minuteOffset)
        val phase = resolveCurrentPhase(now, prefs) ?: return
        ShaddadNotificationHelper.updateLiveBar(appContext, phase, prefs)
        FloatingTopBarService.sync(appContext, phase, prefs)
        ShaddadWidgetProvider.refreshAllWidgets(appContext, phase, prefs)
        ShaddadAlarmScheduler.scheduleNextTransition(appContext, prefs, now)
    }

    fun setIqamahCounterMode(mode: IqamahCounterMode) {
        viewModelScope.launch {
            prefsRepo.setIqamahCounterMode(mode)
            recomputeTick(System.currentTimeMillis(), forceNotifPush = true)
        }
    }

    fun toggleIqamahCounterMode() {
        viewModelScope.launch {
            prefsRepo.toggleIqamahCounterMode()
            recomputeTick(System.currentTimeMillis(), forceNotifPush = true)
        }
    }

    fun setTopLiveBarEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setTopLiveBarEnabled(enabled)
            if (!enabled && !_uiState.value.preferences.floatingOverlayEnabled) {
                ShaddadNotificationHelper.cancelLiveBar(appContext)
            } else {
                syncLiveBarAndAlarmNow()
            }
        }
    }

    fun setFloatingOverlayEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setFloatingOverlayEnabled(enabled)
            val prefs = _uiState.value.preferences.copy(floatingOverlayEnabled = enabled)
            if (!enabled) {
                FloatingTopBarService.stop(appContext)
                _uiState.update { it.copy(userNotice = "تم إخفاء النافذة العائمة أعلى الشاشة") }
            } else if (FloatingTopBarService.canDrawOverlays(appContext)) {
                val now = System.currentTimeMillis()
                ensureSchedules(now, prefs.minuteOffset)
                val phase = resolveCurrentPhase(now, prefs)
                if (phase != null) {
                    FloatingTopBarService.sync(appContext, phase, prefs)
                    ShaddadNotificationHelper.updateLiveBar(appContext, phase, prefs)
                }
                _uiState.update {
                    it.copy(
                        userNotice = "تم تفعيل النافذة العائمة — ستظهر أعلى الشاشة عند خروجك من التطبيق"
                    )
                }
            }
        }
    }

    fun setShowInAppMiniBar(show: Boolean) {
        viewModelScope.launch { prefsRepo.setShowInAppMiniBar(show) }
    }

    fun setAdhanAlertMode(mode: AlertMode) {
        viewModelScope.launch { prefsRepo.setAdhanAlertMode(mode) }
    }

    fun setIqamahAlertMode(mode: AlertMode) {
        viewModelScope.launch { prefsRepo.setIqamahAlertMode(mode) }
    }

    fun selectAdhanTrack(trackId: String) {
        viewModelScope.launch { prefsRepo.setSelectedAdhanTrack(trackId) }
    }

    fun selectIqamahTrack(trackId: String) {
        viewModelScope.launch { prefsRepo.setSelectedIqamahTrack(trackId) }
    }

    fun setCustomAudio(kind: AudioKind, uri: Uri) {
        runCatching {
            appContext.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        val name = queryDisplayName(uri) ?: if (kind == AudioKind.ADHAN) "صوت أذان مخصص" else "صوت إقامة مخصص"
        viewModelScope.launch {
            if (kind == AudioKind.ADHAN) {
                prefsRepo.setCustomAdhanAudio(uri.toString(), name)
            } else {
                prefsRepo.setCustomIqamahAudio(uri.toString(), name)
            }
            _uiState.update { it.copy(userNotice = "تم اختيار «$name» بنجاح") }
        }
    }

    fun previewTrack(track: AudioTrack) {
        AdhanAudioManager.togglePreview(appContext, track)
    }

    fun previewCustom(kind: AudioKind, uriString: String) {
        AdhanAudioManager.togglePreviewCustom(appContext, kind, uriString)
    }

    fun downloadTrack(track: AudioTrack) {
        AdhanAudioManager.downloadTrack(appContext, track)
    }

    fun stopAudio() {
        AdhanAudioManager.stop()
    }

    fun testVibration(isAdhan: Boolean) {
        AdhanAudioManager.vibratePattern(appContext, isAdhan)
        _uiState.update {
            it.copy(
                userNotice = if (isAdhan) "تم تشغيل تجربة اهتزاز الأذان" else "تم تشغيل تجربة اهتزاز الإقامة"
            )
        }
    }

    fun setAdhanDurationMinutes(minutes: Int) {
        viewModelScope.launch { prefsRepo.setAdhanDurationMinutes(minutes) }
    }

    fun setIqamahMinutes(prayer: PrayerType, minutes: Int) {
        viewModelScope.launch { prefsRepo.setIqamahMinutes(prayer, minutes) }
    }

    fun setMinuteOffset(offset: Int) {
        viewModelScope.launch { prefsRepo.setMinuteOffset(offset) }
    }

    fun setUse24HourFormat(use24: Boolean) {
        viewModelScope.launch { prefsRepo.setUse24HourFormat(use24) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    }

    /**
     * Allows user to immediately preview the Adhan -> Iqamah countdown/count-up experience
     * and the live top notification bar without waiting for the next prayer.
     */
    fun startSimulationPreview() {
        val now = System.currentTimeMillis()
        val prefs = _uiState.value.preferences
        val prayer = (_uiState.value.activePhase as? ActivePhase.WaitingForAdhan)?.nextPrayer
            ?: todaySchedule?.entryFor(PrayerType.DHUHR)
            ?: PrayerTimeEntry(PrayerType.DHUHR, "الظهر", now)

        simulation = SimulationSession(
            prayer = prayer,
            startedAtMillis = now,
            adhanDurationMillis = 12_000L,
            iqamahDurationMillis = 60_000L,
            adhanAlertTriggered = true,
        )
        _uiState.update {
            it.copy(
                isSimulating = true,
                userNotice = "وضع التجربة: سيبدأ الأذان (12 ث) ثم ينتقل تلقائياً لعدّاد الإقامة"
            )
        }

        triggerPhaseAlert(isAdhan = true, prayerName = prayer.displayName, prefs = prefs)
        recomputeTick(now, forceNotifPush = true)
    }

    fun markAdhanEndedNow() {
        val now = System.currentTimeMillis()
        AdhanAudioManager.stop()
        if (simulation != null) {
            skipSimulationToIqamah()
            _uiState.update { it.copy(userNotice = "تم إنهاء الأذان وبدء عدّاد الإقامة") }
            return
        }
        val currentPhase = _uiState.value.activePhase
        if (currentPhase is ActivePhase.AdhanInProgress && !currentPhase.isSimulation) {
            viewModelScope.launch {
                prefsRepo.setManualAdhanEnd(
                    prayerKey = currentPhase.prayer.type.key,
                    originalStartMillis = currentPhase.prayer.timeMillis,
                    endedAtMillis = now,
                )
                val updatedPrefs = _uiState.value.preferences.copy(
                    manualAdhanEndPrayerKey = currentPhase.prayer.type.key,
                    manualAdhanOriginalStartMillis = currentPhase.prayer.timeMillis,
                    manualAdhanEndAtMillis = now,
                )
                _uiState.update {
                    it.copy(
                        preferences = updatedPrefs,
                        userNotice = "تم إنهاء الأذان وبدء عدّاد الإقامة",
                    )
                }
                recomputeTick(now, forceNotifPush = true)
                ShaddadAlarmScheduler.scheduleNextTransition(appContext, updatedPrefs, now)
            }
        }
    }

    fun skipSimulationToIqamah() {
        val sim = simulation ?: return
        val now = System.currentTimeMillis()
        simulation = sim.copy(
            startedAtMillis = now - sim.adhanDurationMillis,
            adhanAlertTriggered = true,
            iqamahStartedTriggered = true,
        )
        AdhanAudioManager.stop()
        recomputeTick(now, forceNotifPush = true)
    }

    fun stopSimulationPreview() {
        simulation = null
        AdhanAudioManager.stop()
        _uiState.update { it.copy(isSimulating = false) }
        recomputeTick(System.currentTimeMillis(), forceNotifPush = true)
    }

    private fun triggerPhaseAlert(isAdhan: Boolean, prayerName: String, prefs: ShaddadPreferences) {
        val mode = if (isAdhan) prefs.adhanAlertMode else prefs.iqamahAlertMode
        val kind = if (isAdhan) AudioKind.ADHAN else AudioKind.IQAMAH
        ShaddadNotificationHelper.showPhaseAlert(appContext, isAdhan, prayerName, mode)
        when (mode) {
            AlertMode.FULL_AUDIO -> AdhanAudioManager.playConfiguredAudio(
                appContext, kind, prefs, asAlarm = false
            )
            AlertMode.VIBRATION_ONLY -> AdhanAudioManager.vibratePattern(appContext, isAdhan)
            AlertMode.NOTIFICATION_ONLY, AlertMode.SILENT -> Unit
        }
    }

    private fun ensureSchedules(nowMillis: Long, minuteOffset: Int) {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Africa/Cairo")).apply {
            timeInMillis = nowMillis
        }
        val dayKey = cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
        if (todaySchedule == null || dayKey != lastScheduleDayKey || minuteOffset != lastOffsetMinutes) {
            yesterdaySchedule = PortSaidPrayerCalculator.calculateScheduleForOffsetDays(-1, minuteOffset, nowMillis)
            todaySchedule = PortSaidPrayerCalculator.calculateScheduleForOffsetDays(0, minuteOffset, nowMillis)
            tomorrowSchedule = PortSaidPrayerCalculator.calculateScheduleForOffsetDays(1, minuteOffset, nowMillis)
            lastScheduleDayKey = dayKey
            lastOffsetMinutes = minuteOffset
        }
    }

    private fun resolveCurrentPhase(nowMillis: Long, prefs: ShaddadPreferences): ActivePhase? {
        val sim = simulation
        if (sim != null) {
            val elapsedTotal = nowMillis - sim.startedAtMillis
            if (elapsedTotal < sim.adhanDurationMillis) {
                val rem = (sim.adhanDurationMillis - elapsedTotal).coerceAtLeast(0L)
                return ActivePhase.AdhanInProgress(
                    prayer = sim.prayer,
                    startedAtMillis = sim.startedAtMillis,
                    endsAtMillis = sim.startedAtMillis + sim.adhanDurationMillis,
                    remainingMillis = rem,
                    progress = (elapsedTotal.toFloat() / sim.adhanDurationMillis).coerceIn(0f, 1f),
                    isSimulation = true,
                )
            }
            val iqamahElapsed = elapsedTotal - sim.adhanDurationMillis
            if (iqamahElapsed < sim.iqamahDurationMillis) {
                if (!sim.iqamahStartedTriggered) {
                    simulation = sim.copy(iqamahStartedTriggered = true)
                    AdhanAudioManager.stop()
                }
                val rem = (sim.iqamahDurationMillis - iqamahElapsed).coerceAtLeast(0L)
                return ActivePhase.IqamahWaiting(
                    prayer = sim.prayer,
                    iqamahStartedAtMillis = sim.startedAtMillis + sim.adhanDurationMillis,
                    iqamahTargetMillis = sim.startedAtMillis + sim.adhanDurationMillis + sim.iqamahDurationMillis,
                    elapsedMillis = iqamahElapsed,
                    remainingMillis = rem,
                    totalDurationMillis = sim.iqamahDurationMillis,
                    progress = (iqamahElapsed.toFloat() / sim.iqamahDurationMillis).coerceIn(0f, 1f),
                    isSimulation = true,
                )
            }
            // Simulation ended cleanly
            simulation = null
            _uiState.update { it.copy(isSimulating = false, userNotice = "انتهت تجربة الأذان والإقامة") }
            triggerPhaseAlert(isAdhan = false, prayerName = sim.prayer.displayName, prefs = prefs)
        }

        val y = yesterdaySchedule ?: return null
        val t = todaySchedule ?: return null
        val m = tomorrowSchedule ?: return null
        return PortSaidPrayerCalculator.resolveActivePhase(nowMillis, y, t, m, prefs)
    }

    private fun recomputeTick(nowMillis: Long, forceNotifPush: Boolean) {
        val prefs = _uiState.value.preferences
        ensureSchedules(nowMillis, prefs.minuteOffset)
        val previousPhase = _uiState.value.activePhase
        val phase = resolveCurrentPhase(nowMillis, prefs)

        _uiState.update {
            it.copy(
                todaySchedule = todaySchedule,
                activePhase = phase,
                nowMillis = nowMillis,
                isSimulating = simulation != null,
            )
        }

        if (phase != null) {
            val phaseKey = when (phase) {
                is ActivePhase.WaitingForAdhan -> "wait:${phase.nextPrayer.type.key}:${phase.nextPrayer.timeMillis}"
                is ActivePhase.AdhanInProgress -> "adhan:${phase.prayer.type.key}:${phase.isSimulation}:${phase.endsAtMillis}"
                is ActivePhase.IqamahWaiting -> "iqamah:${phase.prayer.type.key}:${phase.isSimulation}:${phase.iqamahTargetMillis}:${prefs.iqamahCounterMode.key}"
            }
            if (forceNotifPush || phaseKey != lastSyncedPhaseKey) {
                lastSyncedPhaseKey = phaseKey
                ShaddadNotificationHelper.updateLiveBar(appContext, phase, prefs)
                FloatingTopBarService.sync(appContext, phase, prefs)
                ShaddadWidgetProvider.refreshAllWidgets(appContext, phase, prefs)
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    }.getOrNull()
}
