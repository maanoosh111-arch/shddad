package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.PortSaidPrayerCalculator
import com.example.model.ActivePhase
import com.example.model.AlertMode
import com.example.model.IqamahCounterMode
import com.example.model.ShaddadPreferences

object ShaddadNotificationHelper {

    const val CHANNEL_LIVE_BAR = "shaddad_live_bar"
    const val CHANNEL_ADHAN = "shaddad_adhan_alert"
    const val CHANNEL_IQAMAH = "shaddad_iqamah_alert"

    const val NOTIFICATION_ID_LIVE_BAR = 1001
    const val NOTIFICATION_ID_ALERT = 1002

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return

        val liveBarChannel = NotificationChannel(
            CHANNEL_LIVE_BAR,
            context.getString(R.string.channel_live_bar_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.channel_live_bar_desc)
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }

        val adhanChannel = NotificationChannel(
            CHANNEL_ADHAN,
            context.getString(R.string.channel_adhan_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_adhan_desc)
            enableVibration(false)
            setSound(null, null) // Controlled explicitly by AlertMode in AdhanAudioManager
        }

        val iqamahChannel = NotificationChannel(
            CHANNEL_IQAMAH,
            context.getString(R.string.channel_iqamah_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_iqamah_desc)
            enableVibration(false)
            setSound(null, null)
        }

        nm.createNotificationChannels(listOf(liveBarChannel, adhanChannel, iqamahChannel))
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun cancelLiveBar(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID_LIVE_BAR)
    }

    fun buildLiveBarNotification(
        context: Context,
        phase: ActivePhase,
        prefs: ShaddadPreferences,
    ): android.app.Notification {
        ensureChannels(context)

        val remoteViews = RemoteViews(context.packageName, R.layout.notification_live_bar)
        val elapsedRealtime = SystemClock.elapsedRealtime()

        val (titleText, subtitleText, chronoBase, isCountDown) = when (phase) {
            is ActivePhase.WaitingForAdhan -> {
                val timeStr = PortSaidPrayerCalculator.formatClockTime(
                    phase.nextPrayer.timeMillis,
                    prefs.use24HourFormat
                )
                Quadruple(
                    "الأذان القادم • بورسعيد",
                    "${phase.nextPrayer.displayName} • $timeStr",
                    elapsedRealtime + phase.remainingMillis,
                    true
                )
            }
            is ActivePhase.AdhanInProgress -> {
                Quadruple(
                    "حان وقت الأذان الآن",
                    "أذان ${phase.prayer.displayName} • بورسعيد",
                    elapsedRealtime + phase.remainingMillis,
                    true
                )
            }
            is ActivePhase.IqamahWaiting -> {
                val totalMin = (phase.totalDurationMillis / 60_000L).coerceAtLeast(1L)
                if (prefs.iqamahCounterMode == IqamahCounterMode.COUNTDOWN) {
                    Quadruple(
                        "الوقت المتبقي للإقامة",
                        "إقامة ${phase.prayer.displayName} (تنازلي)",
                        elapsedRealtime + phase.remainingMillis,
                        true
                    )
                } else {
                    Quadruple(
                        "العداد التصاعدي للإقامة",
                        "إقامة ${phase.prayer.displayName} • من $totalMin د",
                        elapsedRealtime - phase.elapsedMillis,
                        false
                    )
                }
            }
        }

        remoteViews.setTextViewText(R.id.tv_notif_title, titleText)
        remoteViews.setTextViewText(R.id.tv_notif_subtitle, subtitleText)
        remoteViews.setChronometer(R.id.chrono_notif_timer, chronoBase, null, true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            remoteViews.setChronometerCountDown(R.id.chrono_notif_timer, isCountDown)
        }
        val isAdhanActive = phase is ActivePhase.AdhanInProgress
        val toggleLabel = if (isAdhanActive) {
            context.getString(R.string.action_end_adhan)
        } else if (prefs.iqamahCounterMode == IqamahCounterMode.COUNTDOWN) {
            "تنازلي ⇄"
        } else {
            "تصاعدي ⇄"
        }
        remoteViews.setTextViewText(R.id.btn_notif_toggle_mode, toggleLabel)

        val openAppPending = PendingIntent.getActivity(
            context,
            200,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val actionPending = if (isAdhanActive) {
            PendingIntent.getBroadcast(
                context,
                202,
                Intent(context, EndAdhanReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else {
            PendingIntent.getBroadcast(
                context,
                201,
                Intent(context, ToggleCounterModeReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
        remoteViews.setOnClickPendingIntent(R.id.btn_notif_toggle_mode, actionPending)

        return NotificationCompat.Builder(context, CHANNEL_LIVE_BAR)
            .setSmallIcon(R.drawable.ic_stat_shaddad)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(remoteViews)
            .setCustomBigContentView(remoteViews)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(openAppPending)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
    }

    fun updateLiveBar(
        context: Context,
        phase: ActivePhase,
        prefs: ShaddadPreferences,
    ) {
        if (!prefs.topLiveBarEnabled && !prefs.floatingOverlayEnabled) {
            cancelLiveBar(context)
            return
        }
        if (!hasNotificationPermission(context)) return
        val notification = buildLiveBarNotification(context, phase, prefs)
        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_LIVE_BAR, notification)
        }
    }

    fun showPhaseAlert(
        context: Context,
        isAdhan: Boolean,
        prayerName: String,
        alertMode: AlertMode,
    ) {
        if (alertMode == AlertMode.SILENT) return
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val channelId = if (isAdhan) CHANNEL_ADHAN else CHANNEL_IQAMAH
        val title = if (isAdhan) "حان الآن موعد أذان $prayerName" else "حان وقت إقامة صلاة $prayerName"
        val body = if (isAdhan) {
            "بتوقيت مدينة بورسعيد • ${alertMode.arabicLabel}"
        } else {
            "أقم صلاتك يرحمك الله • ${alertMode.arabicLabel}"
        }

        val openPending = PendingIntent.getActivity(
            context,
            300,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_shaddad)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

        if (alertMode == AlertMode.FULL_AUDIO) {
            val stopPending = PendingIntent.getBroadcast(
                context,
                301,
                Intent(context, StopAudioReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                android.R.drawable.ic_media_pause,
                context.getString(R.string.action_stop_audio),
                stopPending
            )
        }

        if (isAdhan) {
            val endAdhanPending = PendingIntent.getBroadcast(
                context,
                303,
                Intent(context, EndAdhanReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                android.R.drawable.ic_media_next,
                context.getString(R.string.action_end_adhan),
                endAdhanPending
            )
        }

        val togglePending = PendingIntent.getBroadcast(
            context,
            302,
            Intent(context, ToggleCounterModeReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        builder.addAction(
            android.R.drawable.ic_menu_rotate,
            context.getString(R.string.action_toggle_mode),
            togglePending
        )

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_ALERT, builder.build())
        }
    }

    private data class Quadruple<A, B, C, D>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D,
    )
}
