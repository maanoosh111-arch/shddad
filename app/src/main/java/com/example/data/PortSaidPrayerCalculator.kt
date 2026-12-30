package com.example.data

import com.example.model.ActivePhase
import com.example.model.DayPrayerSchedule
import com.example.model.PrayerTimeEntry
import com.example.model.PrayerType
import com.example.model.ShaddadPreferences
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/**
 * Offline astronomical prayer time calculator tailored specifically for Port Said, Egypt
 * using the Egyptian General Authority of Survey method (Fajr 19.5°, Isha 17.5°, Shafi'i Asr).
 */
object PortSaidPrayerCalculator {

    const val PORT_SAID_LATITUDE = 31.2653
    const val PORT_SAID_LONGITUDE = 32.3019
    private const val FAJR_ANGLE = 19.5
    private const val ISHA_ANGLE = 17.5
    private const val SUNRISE_ANGLE = 0.833
    private val CAIRO_TZ: TimeZone = TimeZone.getTimeZone("Africa/Cairo")

    private val hijriMonths = listOf(
        "محرم", "صفر", "ربيع الأول", "ربيع الآخر",
        "جمادى الأولى", "جمادى الآخرة", "رجب", "شعبان",
        "رمضان", "شوال", "ذو القعدة", "ذو الحجة"
    )

    private val arabicMonths = listOf(
        "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
    )

    private val arabicWeekDays = mapOf(
        Calendar.SUNDAY to "الأحد",
        Calendar.MONDAY to "الاثنين",
        Calendar.TUESDAY to "الثلاثاء",
        Calendar.WEDNESDAY to "الأربعاء",
        Calendar.THURSDAY to "الخميس",
        Calendar.FRIDAY to "الجمعة",
        Calendar.SATURDAY to "السبت",
    )

    fun calculateScheduleForOffsetDays(
        dayOffset: Int,
        minuteOffset: Int = 0,
        referenceMillis: Long = System.currentTimeMillis(),
    ): DayPrayerSchedule {
        val cal = Calendar.getInstance(CAIRO_TZ).apply {
            timeInMillis = referenceMillis
            add(Calendar.DAY_OF_YEAR, dayOffset)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return calculateSchedule(cal, minuteOffset)
    }

    fun calculateSchedule(
        baseCalendar: Calendar,
        minuteOffset: Int = 0,
    ): DayPrayerSchedule {
        val year = baseCalendar.get(Calendar.YEAR)
        val month = baseCalendar.get(Calendar.MONTH) + 1
        val day = baseCalendar.get(Calendar.DAY_OF_MONTH)
        val isFriday = baseCalendar.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY

        // Timezone offset in hours including Egypt DST for this exact date
        val tzHours = CAIRO_TZ.getOffset(baseCalendar.timeInMillis) / 3_600_000.0
        val jd = julianDate(year, month, day) - PORT_SAID_LONGITUDE / (15.0 * 24.0)

        val (dhuhrDecl, eqTime) = sunPosition(jd + 0.5)
        val dhuhrHours = fixHour(12.0 + tzHours - PORT_SAID_LONGITUDE / 15.0 - eqTime)

        val fajrHours = sunAngleTime(FAJR_ANGLE, jd + 5.0 / 24.0, dhuhrHours, tzHours, isMorning = true)
        val sunriseHours = sunAngleTime(SUNRISE_ANGLE, jd + 6.0 / 24.0, dhuhrHours, tzHours, isMorning = true)
        val asrHours = asrTime(1.0, jd + 13.0 / 24.0, dhuhrHours, tzHours)
        val maghribHours = sunAngleTime(SUNRISE_ANGLE, jd + 18.0 / 24.0, dhuhrHours, tzHours, isMorning = false)
        val ishaHours = sunAngleTime(ISHA_ANGLE, jd + 19.0 / 24.0, dhuhrHours, tzHours, isMorning = false)

        // Small Egyptian Survey safety margin (+1 min on Fajr/Dhuhr/Asr/Maghrib/Isha stays faithful)
        val _unused = dhuhrDecl // keep sunPosition pairing readable

        val entries = listOf(
            buildEntry(year, month, day, PrayerType.FAJR, "الفجر", fajrHours, minuteOffset),
            buildEntry(year, month, day, PrayerType.SUNRISE, "الشروق", sunriseHours, minuteOffset),
            buildEntry(
                year,
                month,
                day,
                PrayerType.DHUHR,
                if (isFriday) "الجمعة" else "الظهر",
                dhuhrHours,
                minuteOffset
            ),
            buildEntry(year, month, day, PrayerType.ASR, "العصر", asrHours, minuteOffset),
            buildEntry(year, month, day, PrayerType.MAGHRIB, "المغرب", maghribHours, minuteOffset),
            buildEntry(year, month, day, PrayerType.ISHA, "العشاء", ishaHours, minuteOffset),
        )

        val dayName = arabicWeekDays[baseCalendar.get(Calendar.DAY_OF_WEEK)] ?: ""
        val gregorianLabel = "$dayName $day ${arabicMonths[month - 1]} $year"
        val hijriLabel = gregorianToHijriArabic(year, month, day)

        return DayPrayerSchedule(
            entries = entries,
            hijriDateArabic = hijriLabel,
            gregorianDateArabic = gregorianLabel,
            isFriday = isFriday,
        )
    }

    fun resolveActivePhase(
        nowMillis: Long,
        yesterdaySchedule: DayPrayerSchedule,
        todaySchedule: DayPrayerSchedule,
        tomorrowSchedule: DayPrayerSchedule,
        prefs: ShaddadPreferences,
    ): ActivePhase {
        val adhanDurationMs = prefs.adhanDurationMinutes.coerceIn(1, 10) * 60_000L
        val allFards = yesterdaySchedule.fardEntries() +
            todaySchedule.fardEntries() +
            tomorrowSchedule.fardEntries()

        for (entry in allFards) {
            val adhanStart = entry.timeMillis
            val adhanEnd = effectiveAdhanEndMillis(entry, adhanDurationMs, prefs)
            val iqamahDurationMs = prefs.iqamahMinutesFor(entry.type).coerceIn(1, 60) * 60_000L
            val iqamahEnd = adhanEnd + iqamahDurationMs

            if (nowMillis in adhanStart until adhanEnd) {
                val effectiveAdhanDuration = (adhanEnd - adhanStart).coerceAtLeast(1L)
                val remaining = (adhanEnd - nowMillis).coerceAtLeast(0L)
                val progress = ((nowMillis - adhanStart).toFloat() / effectiveAdhanDuration.toFloat())
                    .coerceIn(0f, 1f)
                return ActivePhase.AdhanInProgress(
                    prayer = entry,
                    startedAtMillis = adhanStart,
                    endsAtMillis = adhanEnd,
                    remainingMillis = remaining,
                    progress = progress,
                    isSimulation = false,
                )
            }

            if (nowMillis in adhanEnd until iqamahEnd) {
                val elapsed = (nowMillis - adhanEnd).coerceAtLeast(0L)
                val remaining = (iqamahEnd - nowMillis).coerceAtLeast(0L)
                val progress = (elapsed.toFloat() / iqamahDurationMs.toFloat()).coerceIn(0f, 1f)
                return ActivePhase.IqamahWaiting(
                    prayer = entry,
                    iqamahStartedAtMillis = adhanEnd,
                    iqamahTargetMillis = iqamahEnd,
                    elapsedMillis = elapsed,
                    remainingMillis = remaining,
                    totalDurationMillis = iqamahDurationMs,
                    progress = progress,
                    isSimulation = false,
                )
            }
        }

        val nextEntry = allFards.firstOrNull { it.timeMillis > nowMillis }
            ?: tomorrowSchedule.entryFor(PrayerType.FAJR)
        val prevEntry = allFards.lastOrNull { it.timeMillis <= nowMillis }
        val prevBoundary = if (prevEntry != null) {
            effectiveAdhanEndMillis(prevEntry, adhanDurationMs, prefs) +
                prefs.iqamahMinutesFor(prevEntry.type).coerceIn(1, 60) * 60_000L
        } else {
            nowMillis - 3_600_000L
        }

        val totalSpan = (nextEntry.timeMillis - prevBoundary).coerceAtLeast(1L)
        val remaining = (nextEntry.timeMillis - nowMillis).coerceAtLeast(0L)
        val progress = ((nowMillis - prevBoundary).toFloat() / totalSpan.toFloat()).coerceIn(0f, 1f)

        return ActivePhase.WaitingForAdhan(
            nextPrayer = nextEntry,
            previousPrayerMillis = prevBoundary,
            remainingMillis = remaining,
            progress = progress,
        )
    }

    private fun effectiveAdhanEndMillis(
        entry: PrayerTimeEntry,
        adhanDurationMs: Long,
        prefs: ShaddadPreferences,
    ): Long {
        val adhanStart = entry.timeMillis
        return if (
            prefs.manualAdhanEndPrayerKey == entry.type.key &&
            prefs.manualAdhanOriginalStartMillis == adhanStart &&
            prefs.manualAdhanEndAtMillis >= adhanStart
        ) {
            prefs.manualAdhanEndAtMillis
        } else {
            adhanStart + adhanDurationMs
        }
    }

    fun nextAlarmTransitionMillis(
        nowMillis: Long,
        yesterdaySchedule: DayPrayerSchedule,
        todaySchedule: DayPrayerSchedule,
        tomorrowSchedule: DayPrayerSchedule,
        prefs: ShaddadPreferences,
    ): Pair<Long, String> {
        val phase = resolveActivePhase(nowMillis, yesterdaySchedule, todaySchedule, tomorrowSchedule, prefs)
        return when (phase) {
            is ActivePhase.WaitingForAdhan -> phase.nextPrayer.timeMillis to "adhan_start:${phase.nextPrayer.type.key}"
            is ActivePhase.AdhanInProgress -> phase.endsAtMillis to "iqamah_start:${phase.prayer.type.key}"
            is ActivePhase.IqamahWaiting -> phase.iqamahTargetMillis to "iqamah_end:${phase.prayer.type.key}"
        }
    }

    fun formatClockTime(timeMillis: Long, use24Hour: Boolean): String {
        val cal = Calendar.getInstance(CAIRO_TZ).apply { timeInMillis = timeMillis }
        val minute = cal.get(Calendar.MINUTE)
        return if (use24Hour) {
            val hour = cal.get(Calendar.HOUR_OF_DAY)
            String.format(Locale.US, "%02d:%02d", hour, minute)
        } else {
            val hour24 = cal.get(Calendar.HOUR_OF_DAY)
            val suffix = if (hour24 < 12) "ص" else "م"
            val hour12 = when {
                hour24 == 0 -> 12
                hour24 > 12 -> hour24 - 12
                else -> hour24
            }
            String.format(Locale.US, "%02d:%02d %s", hour12, minute, suffix)
        }
    }

    fun formatDurationHms(millis: Long): String {
        val totalSeconds = (millis.coerceAtLeast(0L) + 500L) / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0) {
            String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatCompactRemainingArabic(millis: Long): String {
        val totalMinutes = (millis.coerceAtLeast(0L) + 30_000L) / 60_000L
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return when {
            hours > 0 && minutes > 0 -> "بعد $hours س و $minutes د"
            hours > 0 -> "بعد $hours ساعة"
            minutes > 0 -> "بعد $minutes دقيقة"
            else -> "أقل من دقيقة"
        }
    }

    private fun buildEntry(
        year: Int,
        month: Int,
        day: Int,
        type: PrayerType,
        displayName: String,
        hoursDecimal: Double,
        minuteOffset: Int,
    ): PrayerTimeEntry {
        val totalMinutes = (hoursDecimal * 60.0).roundToInt() + minuteOffset
        val cal = Calendar.getInstance(CAIRO_TZ).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.MINUTE, totalMinutes)
        }
        return PrayerTimeEntry(
            type = type,
            displayName = displayName,
            timeMillis = cal.timeInMillis,
        )
    }

    private fun julianDate(year: Int, month: Int, day: Int): Double {
        var y = year
        var m = month
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = floor(y / 100.0)
        val b = 2.0 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    private fun sunPosition(jd: Double): Pair<Double, Double> {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * dSin(g) + 0.020 * dSin(2 * g))
        val e = 23.439 - 0.00000036 * d
        val ra = dAtan2(dCos(e) * dSin(l), dCos(l)) / 15.0
        val eqTime = q / 15.0 - fixHour(ra)
        val declination = dAsin(dSin(e) * dSin(l))
        return declination to eqTime
    }

    private fun sunAngleTime(
        angle: Double,
        jdGuess: Double,
        dhuhrHours: Double,
        tzHours: Double,
        isMorning: Boolean,
    ): Double {
        val (decl, eqTime) = sunPosition(jdGuess)
        val noon = fixHour(12.0 + tzHours - PORT_SAID_LONGITUDE / 15.0 - eqTime)
        val cosH = ((-dSin(angle) - dSin(decl) * dSin(PORT_SAID_LATITUDE)) /
            (dCos(decl) * dCos(PORT_SAID_LATITUDE))).coerceIn(-1.0, 1.0)
        val haHours = dAcos(cosH) / 15.0
        val candidate = if (isMorning) noon - haHours else noon + haHours
        return if (candidate.isNaN()) dhuhrHours else fixHour(candidate)
    }

    private fun asrTime(
        shadowFactor: Double,
        jdGuess: Double,
        dhuhrHours: Double,
        tzHours: Double,
    ): Double {
        val (decl, eqTime) = sunPosition(jdGuess)
        val noon = fixHour(12.0 + tzHours - PORT_SAID_LONGITUDE / 15.0 - eqTime)
        val angle = -dAcot(shadowFactor + dTan(abs(PORT_SAID_LATITUDE - decl)))
        val cosH = ((-dSin(angle) - dSin(decl) * dSin(PORT_SAID_LATITUDE)) /
            (dCos(decl) * dCos(PORT_SAID_LATITUDE))).coerceIn(-1.0, 1.0)
        val haHours = dAcos(cosH) / 15.0
        val candidate = noon + haHours
        return if (candidate.isNaN()) dhuhrHours + 3.5 else fixHour(candidate)
    }

    /** Standard tabular Islamic/Hijri conversion for clean offline Hijri date display. */
    private fun gregorianToHijriArabic(year: Int, month: Int, day: Int): String {
        val jd = julianDate(year, month, day).roundToInt()
        val l0 = jd - 1948440 + 10632
        val n = (l0 - 1) / 10631
        val l1 = l0 - 10631 * n + 354
        val j = ((10985 - l1) / 5316) * ((50 * l1) / 17719) +
            (l1 / 5670) * ((43 * l1) / 15238)
        val l2 = l1 - ((30 - j) / 15) * ((17719 * j) / 50) -
            (j / 16) * ((15238 * j) / 43) + 29
        val hMonth = (24 * l2) / 709
        val hDay = l2 - (709 * hMonth) / 24
        val hYear = 30 * n + j - 30
        val monthName = hijriMonths.getOrElse(hMonth - 1) { "" }
        return "$hDay $monthName $hYear هـ"
    }

    private fun dSin(d: Double) = sin(d * PI / 180.0)
    private fun dCos(d: Double) = cos(d * PI / 180.0)
    private fun dTan(d: Double) = tan(d * PI / 180.0)
    private fun dAsin(x: Double) = kotlin.math.asin(x.coerceIn(-1.0, 1.0)) * 180.0 / PI
    private fun dAcos(x: Double) = acos(x.coerceIn(-1.0, 1.0)) * 180.0 / PI
    private fun dAtan2(y: Double, x: Double) = atan2(y, x) * 180.0 / PI
    private fun dAcot(x: Double) = atan(1.0 / x) * 180.0 / PI
    private fun fixAngle(a: Double): Double = a - 360.0 * floor(a / 360.0)
    private fun fixHour(h: Double): Double = h - 24.0 * floor(h / 24.0)
}
