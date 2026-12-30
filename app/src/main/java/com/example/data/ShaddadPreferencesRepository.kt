package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AlertMode
import com.example.model.IqamahCounterMode
import com.example.model.PrayerType
import com.example.model.ShaddadPreferences
import com.example.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.shaddadDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "shaddad_prefs"
)

class ShaddadPreferencesRepository(private val context: Context) {

    private object Keys {
        val ADHAN_ALERT_MODE = stringPreferencesKey("adhan_alert_mode")
        val IQAMAH_ALERT_MODE = stringPreferencesKey("iqamah_alert_mode")
        val SELECTED_ADHAN_TRACK = stringPreferencesKey("selected_adhan_track")
        val SELECTED_IQAMAH_TRACK = stringPreferencesKey("selected_iqamah_track")
        val CUSTOM_ADHAN_URI = stringPreferencesKey("custom_adhan_uri")
        val CUSTOM_ADHAN_NAME = stringPreferencesKey("custom_adhan_name")
        val CUSTOM_IQAMAH_URI = stringPreferencesKey("custom_iqamah_uri")
        val CUSTOM_IQAMAH_NAME = stringPreferencesKey("custom_iqamah_name")
        val IQAMAH_COUNTER_MODE = stringPreferencesKey("iqamah_counter_mode")
        val ADHAN_DURATION_MIN = intPreferencesKey("adhan_duration_min")
        val FAJR_IQAMAH_MIN = intPreferencesKey("fajr_iqamah_min")
        val DHUHR_IQAMAH_MIN = intPreferencesKey("dhuhr_iqamah_min")
        val ASR_IQAMAH_MIN = intPreferencesKey("asr_iqamah_min")
        val MAGHRIB_IQAMAH_MIN = intPreferencesKey("maghrib_iqamah_min")
        val ISHA_IQAMAH_MIN = intPreferencesKey("isha_iqamah_min")
        val MINUTE_OFFSET = intPreferencesKey("minute_offset")
        val TOP_LIVE_BAR_ENABLED = booleanPreferencesKey("top_live_bar_enabled")
        val FLOATING_OVERLAY_ENABLED = booleanPreferencesKey("floating_overlay_enabled")
        val SHOW_IN_APP_MINI_BAR = booleanPreferencesKey("show_in_app_mini_bar")
        val USE_24_HOUR = booleanPreferencesKey("use_24_hour")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val MANUAL_ADHAN_END_PRAYER_KEY = stringPreferencesKey("manual_adhan_end_prayer_key")
        val MANUAL_ADHAN_END_AT_MILLIS = longPreferencesKey("manual_adhan_end_at_millis")
        val MANUAL_ADHAN_ORIGINAL_START_MILLIS = longPreferencesKey("manual_adhan_original_start_millis")
    }

    val preferencesFlow: Flow<ShaddadPreferences> = context.shaddadDataStore.data.map { p ->
        mapPreferences(p)
    }

    suspend fun currentPreferences(): ShaddadPreferences =
        mapPreferences(context.shaddadDataStore.data.first())

    private fun mapPreferences(p: Preferences): ShaddadPreferences = ShaddadPreferences(
        adhanAlertMode = AlertMode.fromKey(p[Keys.ADHAN_ALERT_MODE]),
        iqamahAlertMode = AlertMode.fromKey(p[Keys.IQAMAH_ALERT_MODE]),
        selectedAdhanTrackId = p[Keys.SELECTED_ADHAN_TRACK] ?: "adhan_makkah_1",
        selectedIqamahTrackId = p[Keys.SELECTED_IQAMAH_TRACK] ?: "iqamah_makkah_basnawi",
        customAdhanUri = p[Keys.CUSTOM_ADHAN_URI],
        customAdhanName = p[Keys.CUSTOM_ADHAN_NAME],
        customIqamahUri = p[Keys.CUSTOM_IQAMAH_URI],
        customIqamahName = p[Keys.CUSTOM_IQAMAH_NAME],
        iqamahCounterMode = IqamahCounterMode.fromKey(p[Keys.IQAMAH_COUNTER_MODE]),
        adhanDurationMinutes = (p[Keys.ADHAN_DURATION_MIN] ?: 3).coerceIn(1, 10),
        fajrIqamahMinutes = (p[Keys.FAJR_IQAMAH_MIN] ?: 20).coerceIn(1, 60),
        dhuhrIqamahMinutes = (p[Keys.DHUHR_IQAMAH_MIN] ?: 15).coerceIn(1, 60),
        asrIqamahMinutes = (p[Keys.ASR_IQAMAH_MIN] ?: 15).coerceIn(1, 60),
        maghribIqamahMinutes = (p[Keys.MAGHRIB_IQAMAH_MIN] ?: 10).coerceIn(1, 60),
        ishaIqamahMinutes = (p[Keys.ISHA_IQAMAH_MIN] ?: 15).coerceIn(1, 60),
        minuteOffset = (p[Keys.MINUTE_OFFSET] ?: 0).coerceIn(-10, 10),
        topLiveBarEnabled = p[Keys.TOP_LIVE_BAR_ENABLED] ?: true,
        floatingOverlayEnabled = p[Keys.FLOATING_OVERLAY_ENABLED] ?: false,
        showInAppMiniBar = p[Keys.SHOW_IN_APP_MINI_BAR] ?: true,
        use24HourFormat = p[Keys.USE_24_HOUR] ?: false,
        themeMode = ThemeMode.fromKey(p[Keys.THEME_MODE]),
        manualAdhanEndPrayerKey = p[Keys.MANUAL_ADHAN_END_PRAYER_KEY],
        manualAdhanEndAtMillis = p[Keys.MANUAL_ADHAN_END_AT_MILLIS] ?: 0L,
        manualAdhanOriginalStartMillis = p[Keys.MANUAL_ADHAN_ORIGINAL_START_MILLIS] ?: 0L,
    )

    suspend fun setAdhanAlertMode(mode: AlertMode) {
        context.shaddadDataStore.edit { it[Keys.ADHAN_ALERT_MODE] = mode.key }
    }

    suspend fun setIqamahAlertMode(mode: AlertMode) {
        context.shaddadDataStore.edit { it[Keys.IQAMAH_ALERT_MODE] = mode.key }
    }

    suspend fun setSelectedAdhanTrack(trackId: String) {
        context.shaddadDataStore.edit { it[Keys.SELECTED_ADHAN_TRACK] = trackId }
    }

    suspend fun setSelectedIqamahTrack(trackId: String) {
        context.shaddadDataStore.edit { it[Keys.SELECTED_IQAMAH_TRACK] = trackId }
    }

    suspend fun setCustomAdhanAudio(uri: String, displayName: String) {
        context.shaddadDataStore.edit {
            it[Keys.CUSTOM_ADHAN_URI] = uri
            it[Keys.CUSTOM_ADHAN_NAME] = displayName
            it[Keys.SELECTED_ADHAN_TRACK] = AudioCatalog.CUSTOM_ADHAN_ID
        }
    }

    suspend fun setCustomIqamahAudio(uri: String, displayName: String) {
        context.shaddadDataStore.edit {
            it[Keys.CUSTOM_IQAMAH_URI] = uri
            it[Keys.CUSTOM_IQAMAH_NAME] = displayName
            it[Keys.SELECTED_IQAMAH_TRACK] = AudioCatalog.CUSTOM_IQAMAH_ID
        }
    }

    suspend fun setIqamahCounterMode(mode: IqamahCounterMode): IqamahCounterMode {
        context.shaddadDataStore.edit { it[Keys.IQAMAH_COUNTER_MODE] = mode.key }
        return mode
    }

    suspend fun toggleIqamahCounterMode(): IqamahCounterMode {
        var newMode = IqamahCounterMode.COUNTDOWN
        context.shaddadDataStore.edit { prefs ->
            val current = IqamahCounterMode.fromKey(prefs[Keys.IQAMAH_COUNTER_MODE])
            newMode = current.toggle()
            prefs[Keys.IQAMAH_COUNTER_MODE] = newMode.key
        }
        return newMode
    }

    suspend fun setAdhanDurationMinutes(minutes: Int) {
        context.shaddadDataStore.edit { it[Keys.ADHAN_DURATION_MIN] = minutes.coerceIn(1, 10) }
    }

    suspend fun setIqamahMinutes(prayer: PrayerType, minutes: Int) {
        val clamped = minutes.coerceIn(1, 60)
        val key = when (prayer) {
            PrayerType.FAJR -> Keys.FAJR_IQAMAH_MIN
            PrayerType.DHUHR -> Keys.DHUHR_IQAMAH_MIN
            PrayerType.ASR -> Keys.ASR_IQAMAH_MIN
            PrayerType.MAGHRIB -> Keys.MAGHRIB_IQAMAH_MIN
            PrayerType.ISHA -> Keys.ISHA_IQAMAH_MIN
            PrayerType.SUNRISE -> return
        }
        context.shaddadDataStore.edit { it[key] = clamped }
    }

    suspend fun setMinuteOffset(offset: Int) {
        context.shaddadDataStore.edit { it[Keys.MINUTE_OFFSET] = offset.coerceIn(-10, 10) }
    }

    suspend fun setTopLiveBarEnabled(enabled: Boolean) {
        context.shaddadDataStore.edit { it[Keys.TOP_LIVE_BAR_ENABLED] = enabled }
    }

    suspend fun setFloatingOverlayEnabled(enabled: Boolean) {
        context.shaddadDataStore.edit { it[Keys.FLOATING_OVERLAY_ENABLED] = enabled }
    }

    suspend fun setShowInAppMiniBar(show: Boolean) {
        context.shaddadDataStore.edit { it[Keys.SHOW_IN_APP_MINI_BAR] = show }
    }

    suspend fun setUse24HourFormat(use24: Boolean) {
        context.shaddadDataStore.edit { it[Keys.USE_24_HOUR] = use24 }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.shaddadDataStore.edit { it[Keys.THEME_MODE] = mode.key }
    }

    suspend fun setManualAdhanEnd(
        prayerKey: String,
        originalStartMillis: Long,
        endedAtMillis: Long,
    ) {
        context.shaddadDataStore.edit {
            it[Keys.MANUAL_ADHAN_END_PRAYER_KEY] = prayerKey
            it[Keys.MANUAL_ADHAN_ORIGINAL_START_MILLIS] = originalStartMillis
            it[Keys.MANUAL_ADHAN_END_AT_MILLIS] = endedAtMillis
        }
    }
}
