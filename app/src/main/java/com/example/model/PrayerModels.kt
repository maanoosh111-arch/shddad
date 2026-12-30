package com.example.model

enum class PrayerType(
    val key: String,
    val arabicName: String,
    val isFard: Boolean,
    val defaultIqamahMinutes: Int,
) {
    FAJR("fajr", "الفجر", true, 20),
    SUNRISE("sunrise", "الشروق", false, 0),
    DHUHR("dhuhr", "الظهر", true, 15),
    ASR("asr", "العصر", true, 15),
    MAGHRIB("maghrib", "المغرب", true, 10),
    ISHA("isha", "العشاء", true, 15);

    companion object {
        val fardPrayers: List<PrayerType> = listOf(FAJR, DHUHR, ASR, MAGHRIB, ISHA)
    }
}

enum class AlertMode(val key: String, val arabicLabel: String) {
    FULL_AUDIO("full_audio", "صوت كامل"),
    VIBRATION_ONLY("vibration", "اهتزاز فقط"),
    NOTIFICATION_ONLY("notification", "إشعار فقط"),
    SILENT("silent", "صامت");

    companion object {
        fun fromKey(key: String?): AlertMode = entries.firstOrNull { it.key == key } ?: FULL_AUDIO
    }
}

enum class IqamahCounterMode(val key: String, val arabicLabel: String) {
    COUNTDOWN("countdown", "تنازلي"),
    COUNT_UP("count_up", "تصاعدي");

    fun toggle(): IqamahCounterMode = if (this == COUNTDOWN) COUNT_UP else COUNTDOWN

    companion object {
        fun fromKey(key: String?): IqamahCounterMode =
            entries.firstOrNull { it.key == key } ?: COUNTDOWN
    }
}

enum class ThemeMode(val key: String, val arabicLabel: String) {
    SYSTEM("system", "تلقائي"),
    LIGHT("light", "فاتح"),
    DARK("dark", "داكن");

    companion object {
        fun fromKey(key: String?): ThemeMode = entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

enum class AudioKind {
    ADHAN,
    IQAMAH,
}

data class AudioTrack(
    val id: String,
    val title: String,
    val subtitle: String,
    val url: String,
    val kind: AudioKind,
    val fileName: String,
)

data class PrayerTimeEntry(
    val type: PrayerType,
    val displayName: String,
    val timeMillis: Long,
)

data class DayPrayerSchedule(
    val entries: List<PrayerTimeEntry>,
    val hijriDateArabic: String,
    val gregorianDateArabic: String,
    val isFriday: Boolean,
) {
    fun fardEntries(): List<PrayerTimeEntry> = entries.filter { it.type.isFard }
    fun entryFor(type: PrayerType): PrayerTimeEntry = entries.first { it.type == type }
}

sealed interface ActivePhase {
    data class WaitingForAdhan(
        val nextPrayer: PrayerTimeEntry,
        val previousPrayerMillis: Long,
        val remainingMillis: Long,
        val progress: Float,
    ) : ActivePhase

    data class AdhanInProgress(
        val prayer: PrayerTimeEntry,
        val startedAtMillis: Long,
        val endsAtMillis: Long,
        val remainingMillis: Long,
        val progress: Float,
        val isSimulation: Boolean = false,
    ) : ActivePhase

    data class IqamahWaiting(
        val prayer: PrayerTimeEntry,
        val iqamahStartedAtMillis: Long,
        val iqamahTargetMillis: Long,
        val elapsedMillis: Long,
        val remainingMillis: Long,
        val totalDurationMillis: Long,
        val progress: Float,
        val isSimulation: Boolean = false,
    ) : ActivePhase
}

data class ShaddadPreferences(
    val adhanAlertMode: AlertMode = AlertMode.FULL_AUDIO,
    val iqamahAlertMode: AlertMode = AlertMode.FULL_AUDIO,
    val selectedAdhanTrackId: String = "adhan_makkah_1",
    val selectedIqamahTrackId: String = "iqamah_makkah_basnawi",
    val customAdhanUri: String? = null,
    val customAdhanName: String? = null,
    val customIqamahUri: String? = null,
    val customIqamahName: String? = null,
    val iqamahCounterMode: IqamahCounterMode = IqamahCounterMode.COUNTDOWN,
    val adhanDurationMinutes: Int = 3,
    val fajrIqamahMinutes: Int = 20,
    val dhuhrIqamahMinutes: Int = 15,
    val asrIqamahMinutes: Int = 15,
    val maghribIqamahMinutes: Int = 10,
    val ishaIqamahMinutes: Int = 15,
    val minuteOffset: Int = 0,
    val topLiveBarEnabled: Boolean = true,
    val floatingOverlayEnabled: Boolean = false,
    val showInAppMiniBar: Boolean = true,
    val use24HourFormat: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val manualAdhanEndPrayerKey: String? = null,
    val manualAdhanEndAtMillis: Long = 0L,
    val manualAdhanOriginalStartMillis: Long = 0L,
) {
    fun iqamahMinutesFor(type: PrayerType): Int = when (type) {
        PrayerType.FAJR -> fajrIqamahMinutes
        PrayerType.DHUHR -> dhuhrIqamahMinutes
        PrayerType.ASR -> asrIqamahMinutes
        PrayerType.MAGHRIB -> maghribIqamahMinutes
        PrayerType.ISHA -> ishaIqamahMinutes
        PrayerType.SUNRISE -> 0
    }
}
