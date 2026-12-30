package com.example.data

import com.example.model.AudioKind
import com.example.model.AudioTrack

object AudioCatalog {

    const val CUSTOM_ADHAN_ID = "custom_adhan_local"
    const val CUSTOM_IQAMAH_ID = "custom_iqamah_local"

    val adhanTracks: List<AudioTrack> = listOf(
        AudioTrack(
            id = "adhan_makkah_1",
            title = "أذان الحرم المكي",
            subtitle = "تسجيل خاشع • IslamCan",
            url = "https://www.islamcan.com/audio/adhan/azan1.mp3",
            kind = AudioKind.ADHAN,
            fileName = "adhan_makkah_1.mp3",
        ),
        AudioTrack(
            id = "adhan_classic_2",
            title = "أذان كلاسيكي عذب",
            subtitle = "تسجيل تقليدي • IslamCan",
            url = "https://www.islamcan.com/audio/adhan/azan2.mp3",
            kind = AudioKind.ADHAN,
            fileName = "adhan_classic_2.mp3",
        ),
        AudioTrack(
            id = "adhan_calm_6",
            title = "أذان هادئ مؤثر",
            subtitle = "مقام روحاني • IslamCan",
            url = "https://www.islamcan.com/audio/adhan/azan6.mp3",
            kind = AudioKind.ADHAN,
            fileName = "adhan_calm_6.mp3",
        ),
        AudioTrack(
            id = "adhan_reverent_15",
            title = "أذان بصوت مؤذن خاشع",
            subtitle = "تسجيل صافٍ • IslamCan",
            url = "https://www.islamcan.com/audio/adhan/azan15.mp3",
            kind = AudioKind.ADHAN,
            fileName = "adhan_reverent_15.mp3",
        ),
    )

    val iqamahTracks: List<AudioTrack> = listOf(
        AudioTrack(
            id = "iqamah_makkah_basnawi",
            title = "إقامة الحرم المكي (الفجر)",
            subtitle = "الشيخ أحمد بصنوي • Archive.org",
            url = "https://archive.org/download/IqamaMakkahFajr3111434SheikhAhmadBasnawi/Iqama%20-%20Makkah%20Fajr%20%5B3-11-1434%5D%20Sheikh%20Ahmad%20Basnawi.mp3",
            kind = AudioKind.IQAMAH,
            fileName = "iqamah_makkah_basnawi.mp3",
        ),
        AudioTrack(
            id = "iqamah_makkah_general",
            title = "إقامة مكة المكرمة",
            subtitle = "تسجيل المسجد الحرام • Archive.org",
            url = "https://archive.org/download/Iqamah-makkah/Iqamah-makkah.mp3",
            kind = AudioKind.IQAMAH,
            fileName = "iqamah_makkah_general.mp3",
        ),
        AudioTrack(
            id = "iqamah_mosque_classic",
            title = "إقامة الصلاة (مسجد)",
            subtitle = "تسجيل كلاسيكي • Archive.org",
            url = "https://archive.org/download/IQAMATRAIWINDIJTEMA/IQAMATRAIWINDIJTEMA.mp3",
            kind = AudioKind.IQAMAH,
            fileName = "iqamah_mosque_classic.mp3",
        ),
    )

    fun findTrack(id: String): AudioTrack? =
        (adhanTracks + iqamahTracks).firstOrNull { it.id == id }
}
