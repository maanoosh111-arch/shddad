package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PortSaidPrayerCalculator
import com.example.model.ActivePhase
import com.example.model.IqamahCounterMode

/**
 * Compact floating mini-window banner echoing Shaddad's top-of-phone persistent bar.
 * Shows the upcoming Adhan or live Iqamah timer with a quick countdown/count-up toggle chip.
 */
@Composable
fun ShaddadTopMiniBar(
    phase: ActivePhase,
    counterMode: IqamahCounterMode,
    use24Hour: Boolean,
    isLiveBarActive: Boolean,
    onToggleCounterMode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accentColor by animateColorAsState(
        targetValue = when (phase) {
            is ActivePhase.AdhanInProgress -> MaterialTheme.colorScheme.secondary
            is ActivePhase.IqamahWaiting -> MaterialTheme.colorScheme.primary
            is ActivePhase.WaitingForAdhan -> MaterialTheme.colorScheme.primary
        },
        label = "miniBarAccent"
    )

    val label: String
    val timerText: String
    when (phase) {
        is ActivePhase.WaitingForAdhan -> {
            val clock = PortSaidPrayerCalculator.formatClockTime(phase.nextPrayer.timeMillis, use24Hour)
            label = "القادم: ${phase.nextPrayer.displayName} • $clock"
            timerText = PortSaidPrayerCalculator.formatDurationHms(phase.remainingMillis)
        }
        is ActivePhase.AdhanInProgress -> {
            label = "الأذان الآن: ${phase.prayer.displayName}"
            timerText = PortSaidPrayerCalculator.formatDurationHms(phase.remainingMillis)
        }
        is ActivePhase.IqamahWaiting -> {
            label = if (counterMode == IqamahCounterMode.COUNTDOWN) {
                "متبقي لإقامة ${phase.prayer.displayName}"
            } else {
                "منقضٍ لإقامة ${phase.prayer.displayName}"
            }
            val displayMs = if (counterMode == IqamahCounterMode.COUNTDOWN) {
                phase.remainingMillis
            } else {
                phase.elapsedMillis
            }
            timerText = PortSaidPrayerCalculator.formatDurationHms(displayMs)
        }
    }

    val toggleCd = stringResource(R.string.cd_toggle_counter_mode)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("top_mini_bar"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp),
                )
            }

            Spacer(Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isLiveBarActive) "النافذة العلوية نشطة" else "معاينة النافذة العلوية",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Text(
                text = timerText,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                color = accentColor,
            )

            Spacer(Modifier.width(4.dp))

            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .background(accentColor.copy(alpha = 0.12f))
                    .clickable(onClick = onToggleCounterMode)
                    .semantics { contentDescription = toggleCd }
                    .testTag("mini_bar_toggle_mode_button")
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.SwapHoriz,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = counterMode.arabicLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = accentColor,
                )
            }
        }
    }
}
