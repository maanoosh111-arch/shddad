package com.example.ui.screens

import android.content.Intent
import android.os.Build
import android.provider.Settings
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ShaddadUiState
import com.example.model.IqamahCounterMode
import com.example.model.PrayerType
import com.example.model.ThemeMode

@Composable
fun SettingsScreen(
    state: ShaddadUiState,
    onToggleTopLiveBar: (Boolean) -> Unit,
    onToggleFloatingOverlay: (Boolean) -> Unit,
    onToggleInAppMiniBar: (Boolean) -> Unit,
    onSetCounterMode: (IqamahCounterMode) -> Unit,
    onSetAdhanDuration: (Int) -> Unit,
    onSetIqamahMinutes: (PrayerType, Int) -> Unit,
    onSetMinuteOffset: (Int) -> Unit,
    onSetUse24Hour: (Boolean) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSyncNow: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val prefs = state.preferences

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Column(modifier = Modifier.padding(horizontal = 2.dp)) {
                    Text(
                        text = "الإعدادات",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "ضبط النافذة العلوية، مدد الأذان والإقامة، وتوقيت بورسعيد",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Section 1: Top Live Window & Permissions
            item {
                SettingsGroupCard(title = "النافذة العائمة أعلى الهاتف") {
                    ToggleRow(
                        title = "نافذة شداد أعلى الشاشة",
                        subtitle = "تظهر طوال الوقت أعلى الهاتف فوق التطبيقات مع العداد وزر التبديل (يمكنك سحبها لأعلى أو أسفل)",
                        checked = prefs.floatingOverlayEnabled && state.overlayPermissionGranted,
                        onCheckedChange = onToggleFloatingOverlay,
                        testTag = "switch_floating_overlay",
                    )

                    if (!state.overlayPermissionGranted) {
                        Spacer(Modifier.height(8.dp))
                        FilledTonalButton(
                            onClick = onRequestOverlayPermission,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("grant_overlay_button"),
                        ) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("السماح بالظهور أعلى التطبيقات")
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ToggleRow(
                        title = "شريط الإشعار المباشر",
                        subtitle = "نسخة داخل لوحة الإشعارات تعمل حتى عند إخفاء النافذة العائمة",
                        checked = prefs.topLiveBarEnabled,
                        onCheckedChange = onToggleTopLiveBar,
                        testTag = "switch_top_live_bar",
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ToggleRow(
                        title = "معاينة النافذة داخل التطبيق",
                        subtitle = "شريط مصغّر أعلى الشاشة الرئيسية",
                        checked = prefs.showInAppMiniBar,
                        onCheckedChange = onToggleInAppMiniBar,
                        testTag = "switch_in_app_mini_bar",
                    )

                    if (!state.notificationsGranted) {
                        Spacer(Modifier.height(10.dp))
                        FilledTonalButton(
                            onClick = onRequestNotificationPermission,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("grant_notifications_button"),
                        ) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("تفعيل إذن الإشعارات لإظهار الشريط")
                        }
                    }

                    if (!state.exactAlarmsAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Spacer(Modifier.height(8.dp))
                        FilledTonalButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.Alarm, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("السماح بالتنبيه الدقيق لمواعيد الأذان")
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "نمط عدّاد الإقامة الافتراضي",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(IqamahCounterMode.COUNTDOWN, IqamahCounterMode.COUNT_UP).forEach { mode ->
                            val selected = prefs.iqamahCounterMode == mode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                                    .clickable { onSetCounterMode(mode) }
                                    .testTag("settings_counter_${mode.key}"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = mode.arabicLabel,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    FilledTonalButton(
                        onClick = onSyncNow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("refresh_live_bar_button"),
                    ) {
                        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("تحديث الشريط العلوي الآن")
                    }
                }
            }

            // Section 2: Adhan & Iqamah Durations
            item {
                SettingsGroupCard(title = "مدد الأذان والإقامة") {
                    StepperRow(
                        label = "مدة الأذان (قبل بدء عدّاد الإقامة)",
                        valueText = "${prefs.adhanDurationMinutes} د",
                        onDecrease = { onSetAdhanDuration(prefs.adhanDurationMinutes - 1) },
                        onIncrease = { onSetAdhanDuration(prefs.adhanDurationMinutes + 1) },
                        canDecrease = prefs.adhanDurationMinutes > 1,
                        canIncrease = prefs.adhanDurationMinutes < 10,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    PrayerType.fardPrayers.forEachIndexed { idx, prayer ->
                        val minutes = prefs.iqamahMinutesFor(prayer)
                        StepperRow(
                            label = "إقامة صلاة ${prayer.arabicName}",
                            valueText = "$minutes د",
                            onDecrease = { onSetIqamahMinutes(prayer, minutes - 1) },
                            onIncrease = { onSetIqamahMinutes(prayer, minutes + 1) },
                            canDecrease = minutes > 1,
                            canIncrease = minutes < 60,
                        )
                        if (idx < PrayerType.fardPrayers.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }

            // Section 3: Port Said Calculation & Appearance
            item {
                SettingsGroupCard(title = "التوقيت والمظهر") {
                    StepperRow(
                        label = "تعديل دقائق التوقيت (بورسعيد)",
                        valueText = if (prefs.minuteOffset > 0) "+${prefs.minuteOffset} د" else "${prefs.minuteOffset} د",
                        onDecrease = { onSetMinuteOffset(prefs.minuteOffset - 1) },
                        onIncrease = { onSetMinuteOffset(prefs.minuteOffset + 1) },
                        canDecrease = prefs.minuteOffset > -10,
                        canIncrease = prefs.minuteOffset < 10,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ToggleRow(
                        title = "نظام 24 ساعة",
                        subtitle = "عرض الأوقات بصيغة 17:30 بدلاً من 05:30 م",
                        checked = prefs.use24HourFormat,
                        onCheckedChange = onSetUse24Hour,
                        testTag = "switch_24_hour",
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "مظهر التطبيق",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            val selected = prefs.themeMode == mode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                                    .clickable { onSetThemeMode(mode) }
                                    .testTag("theme_${mode.key}"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = mode.arabicLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            // Section 4: About Port Said Method
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Column {
                            Text(
                                text = "شداد • خفيف ويعمل دون إنترنت",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "مواقيت بورسعيد (31.265° شمالاً، 32.302° شرقاً) تُحسب محلياً وفق الهيئة المصرية العامة للمساحة (الفجر 19.5°، العشاء 17.5°، الشافعي للعصر) مع التوقيت الصيفي لمصر تلقائياً. يمكنك إضافة ودجت شداد للشاشة الرئيسية لمتابعة العداد بنقرة واحدة.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(8.dp)) }
        }
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp))
                .padding(16.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun StepperRow(
    label: String,
    valueText: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    canDecrease: Boolean,
    canIncrease: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onDecrease, enabled = canDecrease) {
            Icon(
                imageVector = Icons.Rounded.Remove,
                contentDescription = stringResource(R.string.cd_decrease),
            )
        }
        Text(
            text = valueText,
            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.primary,
        )
        IconButton(onClick = onIncrease, enabled = canIncrease) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = stringResource(R.string.cd_increase),
            )
        }
    }
}
