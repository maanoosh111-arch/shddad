package com.example.notifications

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Chronometer
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.PortSaidPrayerCalculator
import com.example.data.ShaddadPreferencesRepository
import com.example.media.AdhanAudioManager
import com.example.model.ActivePhase
import com.example.model.IqamahCounterMode
import com.example.model.ShaddadPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Lightweight floating window anchored at the top of the phone screen showing the next Adhan
 * or Iqamah countdown/count-up timer with a quick mode toggle button and drag support.
 */
class FloatingTopBarService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var windowManager: WindowManager
    private lateinit var prefsRepo: ShaddadPreferencesRepository

    private var overlayView: View? = null
    private var titleView: TextView? = null
    private var subtitleView: TextView? = null
    private var chronoView: Chronometer? = null
    private var toggleButtonView: TextView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var latestPhase: ActivePhase? = null
    private var latestPrefs: ShaddadPreferences? = null
    private var isForegroundStarted: Boolean = false
    private var lastChronoBase: Long = -1L
    private var lastIsCountDown: Boolean? = null
    private var isAdhanActive: Boolean = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WindowManager::class.java)
        prefsRepo = ShaddadPreferencesRepository(applicationContext)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                removeOverlay()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_SET_APP_VISIBILITY -> {
                val appVisible = intent.getBooleanExtra(EXTRA_APP_VISIBLE, false)
                isAppInForeground = appVisible
                if (!canDrawOverlays(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundSafe()
                serviceScope.launch {
                    val prefs = prefsRepo.currentPreferences()
                    if (!prefs.floatingOverlayEnabled) {
                        removeOverlay()
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        return@launch
                    }
                    latestPrefs = prefs
                    if (appVisible) {
                        applyVisibility(show = false)
                    } else {
                        ensureOverlayAttached()
                        val now = System.currentTimeMillis()
                        val y = PortSaidPrayerCalculator.calculateScheduleForOffsetDays(-1, prefs.minuteOffset, now)
                        val t = PortSaidPrayerCalculator.calculateScheduleForOffsetDays(0, prefs.minuteOffset, now)
                        val m = PortSaidPrayerCalculator.calculateScheduleForOffsetDays(1, prefs.minuteOffset, now)
                        val phase = PortSaidPrayerCalculator.resolveActivePhase(now, y, t, m, prefs)
                        latestPhase = phase
                        bindPhase(phase, prefs)
                        applyVisibility(show = true)
                    }
                }
            }
            else -> {
                if (!canDrawOverlays(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundSafe()
                serviceScope.launch {
                    val prefs = prefsRepo.currentPreferences()
                    if (!prefs.floatingOverlayEnabled) {
                        removeOverlay()
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        return@launch
                    }
                    latestPrefs = prefs
                    val title = intent?.getStringExtra(EXTRA_TITLE)
                    val subtitle = intent?.getStringExtra(EXTRA_SUBTITLE)
                    val chronoBase = intent?.getLongExtra(EXTRA_CHRONO_BASE, -1L) ?: -1L
                    val isCountDown = intent?.getBooleanExtra(EXTRA_IS_COUNTDOWN, true) ?: true
                    val isAdhan = intent?.getBooleanExtra(EXTRA_IS_ADHAN_ACTIVE, false) ?: false

                    ensureOverlayAttached()
                    if (!title.isNullOrBlank() && chronoBase > 0L) {
                        applyStateToView(
                            title = title,
                            subtitle = subtitle.orEmpty(),
                            chronoBase = chronoBase,
                            isCountDown = isCountDown,
                            counterMode = prefs.iqamahCounterMode,
                            adhanActive = isAdhan,
                        )
                    } else {
                        val now = System.currentTimeMillis()
                        val y = PortSaidPrayerCalculator.calculateScheduleForOffsetDays(-1, prefs.minuteOffset, now)
                        val t = PortSaidPrayerCalculator.calculateScheduleForOffsetDays(0, prefs.minuteOffset, now)
                        val m = PortSaidPrayerCalculator.calculateScheduleForOffsetDays(1, prefs.minuteOffset, now)
                        val phase = PortSaidPrayerCalculator.resolveActivePhase(now, y, t, m, prefs)
                        latestPhase = phase
                        bindPhase(phase, prefs)
                    }
                    applyVisibility(show = !isAppInForeground)
                }
            }
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // User swiped Shaddad away from recents -> make sure the floating bar reappears
        isAppInForeground = false
        serviceScope.launch {
            val prefs = prefsRepo.currentPreferences()
            if (prefs.floatingOverlayEnabled && canDrawOverlays(this@FloatingTopBarService)) {
                ensureOverlayAttached()
                val now = System.currentTimeMillis()
                val y = PortSaidPrayerCalculator.calculateScheduleForOffsetDays(-1, prefs.minuteOffset, now)
                val t = PortSaidPrayerCalculator.calculateScheduleForOffsetDays(0, prefs.minuteOffset, now)
                val m = PortSaidPrayerCalculator.calculateScheduleForOffsetDays(1, prefs.minuteOffset, now)
                val phase = PortSaidPrayerCalculator.resolveActivePhase(now, y, t, m, prefs)
                latestPhase = phase
                bindPhase(phase, prefs)
                applyVisibility(show = true)
            }
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        removeOverlay()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startForegroundSafe() {
        if (isForegroundStarted) return
        val prefs = latestPrefs ?: ShaddadPreferences()
        val now = System.currentTimeMillis()
        val y = PortSaidPrayerCalculator.calculateScheduleForOffsetDays(-1, prefs.minuteOffset, now)
        val t = PortSaidPrayerCalculator.calculateScheduleForOffsetDays(0, prefs.minuteOffset, now)
        val m = PortSaidPrayerCalculator.calculateScheduleForOffsetDays(1, prefs.minuteOffset, now)
        val phase = latestPhase ?: PortSaidPrayerCalculator.resolveActivePhase(now, y, t, m, prefs)
        val notification = ShaddadNotificationHelper.buildLiveBarNotification(this, phase, prefs)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    ShaddadNotificationHelper.NOTIFICATION_ID_LIVE_BAR,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(ShaddadNotificationHelper.NOTIFICATION_ID_LIVE_BAR, notification)
            }
            isForegroundStarted = true
        }
    }

    @SuppressLint("InflateParams", "ClickableViewAccessibility")
    private fun ensureOverlayAttached() {
        if (overlayView != null) return

        val view = LayoutInflater.from(this).inflate(R.layout.overlay_top_bar, null)
        val density = resources.displayMetrics.density
        val horizontalMargin = (12 * density).toInt()
        val screenWidth = resources.displayMetrics.widthPixels
        val barWidth = (screenWidth - horizontalMargin * 2).coerceAtMost((440 * density).toInt())
        val statusBarHeight = getStatusBarHeightPx()

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            barWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = 0
            y = statusBarHeight + (6 * density).toInt()
        }

        // End Adhan immediately during active Adhan, otherwise toggle countdown/count-up
        view.findViewById<View>(R.id.btn_overlay_toggle_mode).setOnClickListener {
            if (isAdhanActive) {
                AdhanAudioManager.stop()
                ShaddadActionBus.endAdhanRequests.tryEmit(Unit)
                serviceScope.launch {
                    val prefs = prefsRepo.currentPreferences()
                    val now = System.currentTimeMillis()
                    val y = PortSaidPrayerCalculator.calculateScheduleForOffsetDays(-1, prefs.minuteOffset, now)
                    val t = PortSaidPrayerCalculator.calculateScheduleForOffsetDays(0, prefs.minuteOffset, now)
                    val m = PortSaidPrayerCalculator.calculateScheduleForOffsetDays(1, prefs.minuteOffset, now)
                    val currentPhase = PortSaidPrayerCalculator.resolveActivePhase(now, y, t, m, prefs)
                    if (currentPhase is ActivePhase.AdhanInProgress && !currentPhase.isSimulation) {
                        prefsRepo.setManualAdhanEnd(
                            prayerKey = currentPhase.prayer.type.key,
                            originalStartMillis = currentPhase.prayer.timeMillis,
                            endedAtMillis = now,
                        )
                        val updatedPrefs = prefsRepo.currentPreferences()
                        latestPrefs = updatedPrefs
                        val updatedPhase = PortSaidPrayerCalculator.resolveActivePhase(now, y, t, m, updatedPrefs)
                        latestPhase = updatedPhase
                        bindPhase(updatedPhase, updatedPrefs)
                        ShaddadNotificationHelper.updateLiveBar(this@FloatingTopBarService, updatedPhase, updatedPrefs)
                        ShaddadWidgetProvider.refreshAllWidgets(this@FloatingTopBarService, updatedPhase, updatedPrefs)
                        ShaddadAlarmScheduler.scheduleNextTransition(this@FloatingTopBarService, updatedPrefs, now)
                    }
                }
                return@setOnClickListener
            }

            serviceScope.launch {
                val newMode = prefsRepo.toggleIqamahCounterMode()
                val prefs = prefsRepo.currentPreferences()
                latestPrefs = prefs
                val now = System.currentTimeMillis()
                val phase = latestPhase ?: run {
                    val y = PortSaidPrayerCalculator.calculateScheduleForOffsetDays(-1, prefs.minuteOffset, now)
                    val t = PortSaidPrayerCalculator.calculateScheduleForOffsetDays(0, prefs.minuteOffset, now)
                    val m = PortSaidPrayerCalculator.calculateScheduleForOffsetDays(1, prefs.minuteOffset, now)
                    PortSaidPrayerCalculator.resolveActivePhase(now, y, t, m, prefs)
                }
                bindPhase(phase, prefs.copy(iqamahCounterMode = newMode))
                ShaddadNotificationHelper.updateLiveBar(this@FloatingTopBarService, phase, prefs)
                ShaddadWidgetProvider.refreshAllWidgets(this@FloatingTopBarService, phase, prefs)
            }
        }

        // Dismiss overlay immediately with the small close icon
        view.findViewById<ImageView>(R.id.btn_overlay_close).setOnClickListener {
            serviceScope.launch {
                prefsRepo.setFloatingOverlayEnabled(false)
                removeOverlay()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }

        // Drag smoothly to adjust top position OR tap to open Shaddad app
        var initialY = 0
        var initialTouchY = 0f
        var moved = false
        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialY = params.y
                    initialTouchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val deltaY = event.rawY - initialTouchY
                    if (abs(deltaY) > 10f) moved = true
                    if (moved) {
                        val maxTop = (resources.displayMetrics.heightPixels / 2)
                        params.y = (initialY + deltaY.toInt()).coerceIn(statusBarHeight / 2, maxTop)
                        runCatching { windowManager.updateViewLayout(view, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        val launch = Intent(this, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        }
                        runCatching { startActivity(launch) }
                    }
                    true
                }
                else -> false
            }
        }

        runCatching {
            view.visibility = if (isAppInForeground) View.GONE else View.VISIBLE
            windowManager.addView(view, params)
            overlayView = view
            titleView = view.findViewById(R.id.tv_overlay_title)
            subtitleView = view.findViewById(R.id.tv_overlay_subtitle)
            chronoView = view.findViewById(R.id.chrono_overlay_timer)
            toggleButtonView = view.findViewById(R.id.btn_overlay_toggle_mode)
            layoutParams = params
        }
    }

    private fun applyVisibility(show: Boolean) {
        val view = overlayView ?: return
        if (show) {
            if (view.visibility != View.VISIBLE) {
                view.visibility = View.VISIBLE
            }
            chronoView?.start()
        } else {
            chronoView?.stop()
            if (view.visibility != View.GONE) {
                view.visibility = View.GONE
            }
        }
    }

    private fun bindPhase(phase: ActivePhase, prefs: ShaddadPreferences) {
        val elapsed = SystemClock.elapsedRealtime()
        when (phase) {
            is ActivePhase.WaitingForAdhan -> {
                val timeStr = PortSaidPrayerCalculator.formatClockTime(
                    phase.nextPrayer.timeMillis,
                    prefs.use24HourFormat
                )
                applyStateToView(
                    title = "الأذان القادم • بورسعيد",
                    subtitle = "${phase.nextPrayer.displayName} • $timeStr",
                    chronoBase = elapsed + phase.remainingMillis,
                    isCountDown = true,
                    counterMode = prefs.iqamahCounterMode,
                    adhanActive = false,
                )
            }
            is ActivePhase.AdhanInProgress -> {
                applyStateToView(
                    title = "حان وقت الأذان الآن",
                    subtitle = "أذان ${phase.prayer.displayName} • بورسعيد",
                    chronoBase = elapsed + phase.remainingMillis,
                    isCountDown = true,
                    counterMode = prefs.iqamahCounterMode,
                    adhanActive = true,
                )
            }
            is ActivePhase.IqamahWaiting -> {
                val isDown = prefs.iqamahCounterMode == IqamahCounterMode.COUNTDOWN
                val totalMin = (phase.totalDurationMillis / 60_000L).coerceAtLeast(1L)
                applyStateToView(
                    title = if (isDown) "الوقت المتبقي للإقامة" else "العد التصاعدي للإقامة",
                    subtitle = "إقامة ${phase.prayer.displayName} • من $totalMin د",
                    chronoBase = if (isDown) elapsed + phase.remainingMillis else elapsed - phase.elapsedMillis,
                    isCountDown = isDown,
                    counterMode = prefs.iqamahCounterMode,
                    adhanActive = false,
                )
            }
        }
    }

    private fun applyStateToView(
        title: String,
        subtitle: String,
        chronoBase: Long,
        isCountDown: Boolean,
        counterMode: IqamahCounterMode,
        adhanActive: Boolean,
    ) {
        if (overlayView == null) return
        isAdhanActive = adhanActive
        if (titleView?.text?.toString() != title) {
            titleView?.text = title
        }
        if (subtitleView?.text?.toString() != subtitle) {
            subtitleView?.text = subtitle
        }
        val shouldResetChrono = lastIsCountDown != isCountDown ||
            lastChronoBase < 0L ||
            abs(chronoBase - lastChronoBase) > 1_500L
        if (shouldResetChrono) {
            chronoView?.apply {
                stop()
                base = chronoBase
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    setCountDown(isCountDown)
                }
                if (!isAppInForeground) {
                    start()
                }
            }
            lastChronoBase = chronoBase
            lastIsCountDown = isCountDown
        }
        val targetToggleText = if (adhanActive) {
            getString(R.string.action_end_adhan)
        } else if (counterMode == IqamahCounterMode.COUNTDOWN) {
            "تنازلي ⇄"
        } else {
            "تصاعدي ⇄"
        }
        if (toggleButtonView?.text?.toString() != targetToggleText) {
            toggleButtonView?.text = targetToggleText
        }
    }

    private fun removeOverlay() {
        chronoView?.stop()
        overlayView?.let { v ->
            runCatching { windowManager.removeView(v) }
        }
        overlayView = null
        titleView = null
        subtitleView = null
        chronoView = null
        toggleButtonView = null
        layoutParams = null
        lastChronoBase = -1L
        lastIsCountDown = null
        isForegroundStarted = false
    }

    private fun getStatusBarHeightPx(): Int {
        val resId = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (resId > 0) resources.getDimensionPixelSize(resId) else (28 * resources.displayMetrics.density).toInt()
    }

    companion object {
        const val ACTION_UPDATE = "com.example.action.OVERLAY_UPDATE"
        const val ACTION_STOP = "com.example.action.OVERLAY_STOP"
        const val ACTION_SET_APP_VISIBILITY = "com.example.action.OVERLAY_SET_APP_VISIBILITY"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_SUBTITLE = "extra_subtitle"
        private const val EXTRA_CHRONO_BASE = "extra_chrono_base"
        private const val EXTRA_IS_COUNTDOWN = "extra_is_countdown"
        private const val EXTRA_IS_ADHAN_ACTIVE = "extra_is_adhan_active"
        private const val EXTRA_APP_VISIBLE = "extra_app_visible"

        @Volatile
        var isAppInForeground: Boolean = false

        fun canDrawOverlays(context: Context): Boolean =
            Settings.canDrawOverlays(context)

        fun setAppInForeground(context: Context, appVisible: Boolean, prefs: ShaddadPreferences) {
            isAppInForeground = appVisible
            if (!prefs.floatingOverlayEnabled || !canDrawOverlays(context)) {
                return
            }
            val intent = Intent(context, FloatingTopBarService::class.java).apply {
                action = ACTION_SET_APP_VISIBILITY
                putExtra(EXTRA_APP_VISIBLE, appVisible)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun sync(context: Context, phase: ActivePhase, prefs: ShaddadPreferences) {
            if (!prefs.floatingOverlayEnabled || !canDrawOverlays(context)) {
                stop(context)
                return
            }

            val elapsed = SystemClock.elapsedRealtime()
            val intent = Intent(context, FloatingTopBarService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_IS_ADHAN_ACTIVE, phase is ActivePhase.AdhanInProgress)
                when (phase) {
                    is ActivePhase.WaitingForAdhan -> {
                        val timeStr = PortSaidPrayerCalculator.formatClockTime(
                            phase.nextPrayer.timeMillis,
                            prefs.use24HourFormat
                        )
                        putExtra(EXTRA_TITLE, "الأذان القادم • بورسعيد")
                        putExtra(EXTRA_SUBTITLE, "${phase.nextPrayer.displayName} • $timeStr")
                        putExtra(EXTRA_CHRONO_BASE, elapsed + phase.remainingMillis)
                        putExtra(EXTRA_IS_COUNTDOWN, true)
                    }
                    is ActivePhase.AdhanInProgress -> {
                        putExtra(EXTRA_TITLE, "حان وقت الأذان الآن")
                        putExtra(EXTRA_SUBTITLE, "أذان ${phase.prayer.displayName} • بورسعيد")
                        putExtra(EXTRA_CHRONO_BASE, elapsed + phase.remainingMillis)
                        putExtra(EXTRA_IS_COUNTDOWN, true)
                    }
                    is ActivePhase.IqamahWaiting -> {
                        val isDown = prefs.iqamahCounterMode == IqamahCounterMode.COUNTDOWN
                        val totalMin = (phase.totalDurationMillis / 60_000L).coerceAtLeast(1L)
                        putExtra(
                            EXTRA_TITLE,
                            if (isDown) "الوقت المتبقي للإقامة" else "العد التصاعدي للإقامة"
                        )
                        putExtra(EXTRA_SUBTITLE, "إقامة ${phase.prayer.displayName} • من $totalMin د")
                        putExtra(
                            EXTRA_CHRONO_BASE,
                            if (isDown) elapsed + phase.remainingMillis else elapsed - phase.elapsedMillis
                        )
                        putExtra(EXTRA_IS_COUNTDOWN, isDown)
                    }
                }
            }

            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, FloatingTopBarService::class.java))
            }
        }
    }
}
