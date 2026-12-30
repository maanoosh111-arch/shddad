package com.example.media

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.data.AudioCatalog
import com.example.model.AudioKind
import com.example.model.AudioTrack
import com.example.model.ShaddadPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class PlaybackUiState(
    val activeTrackId: String? = null,
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,
    val downloadingTrackId: String? = null,
    val cachedTrackIds: Set<String> = emptySet(),
    val statusMessage: String? = null,
)

object AdhanAudioManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private var mediaPlayer: MediaPlayer? = null
    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private fun audioDir(context: Context): File =
        File(context.filesDir, "audio").apply { if (!exists()) mkdirs() }

    private fun cacheFile(context: Context, track: AudioTrack): File =
        File(audioDir(context), track.fileName)

    fun refreshCacheState(context: Context) {
        val cached = (AudioCatalog.adhanTracks + AudioCatalog.iqamahTracks)
            .filter { file ->
                val f = cacheFile(context, file)
                f.exists() && f.length() > 10_000L
            }
            .map { it.id }
            .toSet()
        _state.value = _state.value.copy(cachedTrackIds = cached)
    }

    fun isCached(context: Context, track: AudioTrack): Boolean {
        val f = cacheFile(context, track)
        return f.exists() && f.length() > 10_000L
    }

    fun clearStatusMessage() {
        _state.value = _state.value.copy(statusMessage = null)
    }

    fun stop() {
        runCatching {
            mediaPlayer?.stop()
        }
        runCatching {
            mediaPlayer?.release()
        }
        mediaPlayer = null
        _state.value = _state.value.copy(
            activeTrackId = null,
            isPlaying = false,
            isLoading = false,
        )
    }

    fun downloadTrack(context: Context, track: AudioTrack) {
        if (_state.value.downloadingTrackId != null) return
        val appContext = context.applicationContext
        _state.value = _state.value.copy(
            downloadingTrackId = track.id,
            statusMessage = "جارٍ حفظ «${track.title}» للعمل دون إنترنت...",
        )
        scope.launch {
            val success = withContext(Dispatchers.IO) {
                downloadToCache(appContext, track)
            }
            refreshCacheState(appContext)
            _state.value = _state.value.copy(
                downloadingTrackId = null,
                statusMessage = if (success) {
                    "تم حفظ «${track.title}» بنجاح للعمل دون إنترنت"
                } else {
                    "تعذر تحميل الملف حالياً، تحقق من اتصال الإنترنت"
                }
            )
        }
    }

    fun togglePreview(context: Context, track: AudioTrack) {
        if (_state.value.activeTrackId == track.id && (_state.value.isPlaying || _state.value.isLoading)) {
            stop()
            return
        }
        playTrack(
            context = context,
            trackId = track.id,
            customUri = null,
            asAlarm = false,
            allowFallbackTone = true,
        )
    }

    fun togglePreviewCustom(context: Context, kind: AudioKind, uriString: String) {
        val trackId = if (kind == AudioKind.ADHAN) {
            AudioCatalog.CUSTOM_ADHAN_ID
        } else {
            AudioCatalog.CUSTOM_IQAMAH_ID
        }
        if (_state.value.activeTrackId == trackId && (_state.value.isPlaying || _state.value.isLoading)) {
            stop()
            return
        }
        playTrack(
            context = context,
            trackId = trackId,
            customUri = uriString,
            asAlarm = false,
            allowFallbackTone = true,
        )
    }

    fun playConfiguredAudio(
        context: Context,
        kind: AudioKind,
        prefs: ShaddadPreferences,
        asAlarm: Boolean = true,
    ) {
        val trackId = if (kind == AudioKind.ADHAN) prefs.selectedAdhanTrackId else prefs.selectedIqamahTrackId
        val customUri = if (kind == AudioKind.ADHAN) prefs.customAdhanUri else prefs.customIqamahUri
        playTrack(
            context = context,
            trackId = trackId,
            customUri = customUri,
            asAlarm = asAlarm,
            allowFallbackTone = true,
        )
    }

    private fun playTrack(
        context: Context,
        trackId: String,
        customUri: String?,
        asAlarm: Boolean,
        allowFallbackTone: Boolean,
    ) {
        val appContext = context.applicationContext
        stop()

        val usage = if (asAlarm) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_MEDIA
        val attrs = AudioAttributes.Builder()
            .setUsage(usage)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        _state.value = _state.value.copy(
            activeTrackId = trackId,
            isLoading = true,
            isPlaying = false,
            statusMessage = null,
        )

        scope.launch {
            val started = withContext(Dispatchers.Main) {
                try {
                    val mp = MediaPlayer()
                    mp.setAudioAttributes(attrs)
                    mp.setOnPreparedListener { player ->
                        player.start()
                        _state.value = _state.value.copy(
                            isLoading = false,
                            isPlaying = true,
                        )
                    }
                    mp.setOnCompletionListener {
                        stop()
                    }
                    mp.setOnErrorListener { _, _, _ ->
                        stop()
                        if (allowFallbackTone) {
                            playFallbackTone(appContext, attrs, asAlarm)
                        }
                        _state.value = _state.value.copy(
                            statusMessage = "تعذر تشغيل الصوت عبر الإنترنت، تم تشغيل تنبيه النظام"
                        )
                        true
                    }

                    val isCustom = trackId == AudioCatalog.CUSTOM_ADHAN_ID ||
                        trackId == AudioCatalog.CUSTOM_IQAMAH_ID

                    if (isCustom && !customUri.isNullOrBlank()) {
                        mp.setDataSource(appContext, Uri.parse(customUri))
                    } else {
                        val track = AudioCatalog.findTrack(trackId)
                            ?: if (trackId.startsWith("iqamah")) AudioCatalog.iqamahTracks.first()
                            else AudioCatalog.adhanTracks.first()
                        val local = cacheFile(appContext, track)
                        if (local.exists() && local.length() > 10_000L) {
                            mp.setDataSource(local.absolutePath)
                        } else {
                            mp.setDataSource(track.url)
                        }
                    }

                    mediaPlayer = mp
                    mp.prepareAsync()
                    true
                } catch (_: Exception) {
                    false
                }
            }

            if (!started) {
                stop()
                if (allowFallbackTone) {
                    playFallbackTone(appContext, attrs, asAlarm)
                }
                _state.value = _state.value.copy(
                    statusMessage = "لا يوجد اتصال أو الملف غير متاح، تم استخدام تنبيه النظام"
                )
            }
        }
    }

    private fun playFallbackTone(context: Context, attrs: AudioAttributes, asAlarm: Boolean) {
        runCatching {
            val type = if (asAlarm) RingtoneManager.TYPE_ALARM else RingtoneManager.TYPE_NOTIFICATION
            val uri = RingtoneManager.getDefaultUri(type)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: return
            val mp = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(context, uri)
                setOnPreparedListener { it.start() }
                setOnCompletionListener { stop() }
                prepareAsync()
            }
            mediaPlayer = mp
            _state.value = _state.value.copy(isPlaying = true, isLoading = false)
        }
    }

    private fun downloadToCache(context: Context, track: AudioTrack): Boolean {
        return try {
            val target = cacheFile(context, track)
            val tmp = File(audioDir(context), "${track.fileName}.tmp")
            val request = Request.Builder()
                .url(track.url)
                .header("User-Agent", "ShaddadAndroidApp/1.0")
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return false
                val body = response.body ?: return false
                FileOutputStream(tmp).use { out ->
                    body.byteStream().copyTo(out)
                }
            }
            if (tmp.length() < 10_000L) {
                tmp.delete()
                return false
            }
            if (target.exists()) target.delete()
            tmp.renameTo(target)
        } catch (_: Exception) {
            false
        }
    }

    fun vibratePattern(context: Context, isAdhan: Boolean) {
        val pattern = if (isAdhan) {
            longArrayOf(0, 450, 220, 450, 220, 700)
        } else {
            longArrayOf(0, 300, 180, 500)
        }
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(VibratorManager::class.java)
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return
            if (!vibrator.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(pattern, -1)
            }
        }
    }
}
