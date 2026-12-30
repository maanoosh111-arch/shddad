package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ShaddadUiState
import com.example.model.AlertMode
import com.example.model.IqamahCounterMode
import com.example.ui.components.PrayerScheduleList
import com.example.ui.components.PrayerTimerHeroCard
import com.example.ui.components.ShaddadTopMiniBar

@Composable
fun HomeScreen(
    state: ShaddadUiState,
    onSelectCounterMode: (IqamahCounterMode) -> Unit,
    onToggleCounterMode: () -> Unit,
    onToggleFloatingOverlay: () -> Unit,
    onOpenSoundsTab: () -> Unit,
    onStartSimulation: () -> Unit,
    onEndAdhanNow: () -> Unit,
    onStopSimulation: () -> Unit,
    onStopAudio: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val prefs = state.preferences
    val schedule = state.todaySchedule
    val phase = state.activePhase

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Serene Header: Brand + Port Said Badge + Hijri Date
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val isDarkSurface = MaterialTheme.colorScheme.background.luminance() < 0.5f
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = FontFamily.Default,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = if (isDarkSurface) Color.White else MaterialTheme.colorScheme.primary,
                        )
                        if (schedule != null) {
                            Text(
                                text = schedule.hijriDateArabic,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f))
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                                RoundedCornerShape(50)
                            )
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(R.string.city_port_said),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }

            // In-App Floating Top Mini Bar Preview
            if (phase != null) {
                item {
                    AnimatedVisibility(visible = prefs.showInAppMiniBar) {
                        ShaddadTopMiniBar(
                            phase = phase,
                            counterMode = prefs.iqamahCounterMode,
                            use24Hour = prefs.use24HourFormat,
                            isLiveBarActive = prefs.topLiveBarEnabled && state.notificationsGranted,
                            onToggleCounterMode = onToggleCounterMode,
                        )
                    }
                }
            }

            // Hero Circular Timer Card + Explicit Two Mode Buttons
            if (phase != null) {
                item {
                    PrayerTimerHeroCard(
                        phase = phase,
                        counterMode = prefs.iqamahCounterMode,
                        use24Hour = prefs.use24HourFormat,
                        isAudioPlaying = state.playback.isPlaying || state.playback.isLoading,
                        onSelectCounterMode = onSelectCounterMode,
                        onStopAudio = onStopAudio,
                        onEndAdhanNow = onEndAdhanNow,
                        onStopSimulation = onStopSimulation,
                    )
                }
            }

            // Compact Quick Action Strip (Live Bar | Alert Mode | Preview Simulation)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val overlayActive = prefs.floatingOverlayEnabled && state.overlayPermissionGranted
                    QuickActionTile(
                        title = "نافذة أعلى الشاشة",
                        subtitle = when {
                            overlayActive -> "مفعّلة الآن"
                            !state.overlayPermissionGranted -> "فعّل الظهور"
                            else -> "متوقفة"
                        },
                        icon = if (overlayActive) {
                            Icons.Rounded.NotificationsActive
                        } else {
                            Icons.Rounded.NotificationsOff
                        },
                        highlighted = overlayActive,
                        onClick = onToggleFloatingOverlay,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_live_bar_button"),
                    )

                    QuickActionTile(
                        title = "تنبيه الأذان",
                        subtitle = prefs.adhanAlertMode.arabicLabel,
                        icon = alertModeIcon(prefs.adhanAlertMode),
                        highlighted = prefs.adhanAlertMode == AlertMode.FULL_AUDIO,
                        onClick = onOpenSoundsTab,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_alert_mode_button"),
                    )

                    QuickActionTile(
                        title = "تجربة العداد",
                        subtitle = if (state.isSimulating) "قيد التشغيل" else "أذان ثم إقامة",
                        icon = Icons.Rounded.PlayArrow,
                        highlighted = state.isSimulating,
                        onClick = {
                            if (state.isSimulating) onStopSimulation() else onStartSimulation()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_preview_simulation_button"),
                    )
                }
            }

            // Port Said Daily Schedule List
            if (schedule != null && phase != null) {
                item {
                    PrayerScheduleList(
                        schedule = schedule,
                        activePhase = phase,
                        prefs = prefs,
                    )
                }
            }

            item { Spacer(Modifier.height(8.dp)) }
        }
    }
}

@Composable
private fun QuickActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bgColor = if (highlighted) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    val borderColor = if (highlighted) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val accent = if (highlighted) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = bgColor,
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier
                .border(1.dp, borderColor, RoundedCornerShape(18.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun alertModeIcon(mode: AlertMode): ImageVector = when (mode) {
    AlertMode.FULL_AUDIO -> Icons.Rounded.VolumeUp
    AlertMode.VIBRATION_ONLY -> Icons.Rounded.Vibration
    AlertMode.NOTIFICATION_ONLY -> Icons.Rounded.NotificationsActive
    AlertMode.SILENT -> Icons.Rounded.VolumeOff
}
