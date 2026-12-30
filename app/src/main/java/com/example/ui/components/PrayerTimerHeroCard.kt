package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.PortSaidPrayerCalculator
import com.example.model.ActivePhase
import com.example.model.IqamahCounterMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun PrayerTimerHeroCard(
    phase: ActivePhase,
    counterMode: IqamahCounterMode,
    use24Hour: Boolean,
    isAudioPlaying: Boolean,
    onSelectCounterMode: (IqamahCounterMode) -> Unit,
    onStopAudio: () -> Unit,
    onEndAdhanNow: () -> Unit,
    onStopSimulation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val goldColor = MaterialTheme.colorScheme.secondary
    val surfaceColor = MaterialTheme.colorScheme.surface
    val outlineColor = MaterialTheme.colorScheme.outlineVariant

    val rawProgress = when (phase) {
        is ActivePhase.WaitingForAdhan -> phase.progress
        is ActivePhase.AdhanInProgress -> phase.progress
        is ActivePhase.IqamahWaiting -> phase.progress
    }.coerceIn(0f, 1f)

    val ringAccent by animateColorAsState(
        targetValue = when (phase) {
            is ActivePhase.WaitingForAdhan -> primaryColor
            is ActivePhase.AdhanInProgress -> goldColor
            is ActivePhase.IqamahWaiting -> primaryColor
        },
        label = "ringAccent"
    )

    val phaseTitle: String
    val prayerName: String
    val bigTimer: String
    val subtitle: String
    val isSimulation: Boolean

    when (phase) {
        is ActivePhase.WaitingForAdhan -> {
            phaseTitle = stringResource(R.string.phase_next_adhan)
            prayerName = phase.nextPrayer.displayName
            bigTimer = PortSaidPrayerCalculator.formatDurationHms(phase.remainingMillis)
            val clock = PortSaidPrayerCalculator.formatClockTime(phase.nextPrayer.timeMillis, use24Hour)
            subtitle = "موعد الأذان الساعة $clock"
            isSimulation = false
        }
        is ActivePhase.AdhanInProgress -> {
            phaseTitle = stringResource(R.string.phase_adhan_now)
            prayerName = phase.prayer.displayName
            bigTimer = PortSaidPrayerCalculator.formatDurationHms(phase.remainingMillis)
            subtitle = "يبدأ عدّاد الإقامة فور انتهاء الأذان"
            isSimulation = phase.isSimulation
        }
        is ActivePhase.IqamahWaiting -> {
            phaseTitle = stringResource(R.string.phase_iqamah_wait)
            prayerName = phase.prayer.displayName
            val totalMin = (phase.totalDurationMillis / 60_000L).coerceAtLeast(1L)
            if (counterMode == IqamahCounterMode.COUNTDOWN) {
                bigTimer = PortSaidPrayerCalculator.formatDurationHms(phase.remainingMillis)
                subtitle = "عدّ تنازلي للإقامة • المدة $totalMin د"
            } else {
                bigTimer = PortSaidPrayerCalculator.formatDurationHms(phase.elapsedMillis)
                val targetClock = PortSaidPrayerCalculator.formatDurationHms(phase.totalDurationMillis)
                subtitle = "عدّ تصاعدي منذ انتهاء الأذان • من $targetClock"
            }
            isSimulation = phase.isSimulation
        }
    }

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_port_said_dawn_1798627529655)
    } else {
        null
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("prayer_hero_card"),
        shape = RoundedCornerShape(28.dp),
        color = surfaceColor,
        tonalElevation = 1.dp,
        shadowElevation = 3.dp,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, outlineColor, RoundedCornerShape(28.dp))
                .clip(RoundedCornerShape(28.dp)),
        ) {
            // Subtle coastal Port Said dawn illustration fading softly behind the timer
            AsyncImage(
                model = R.drawable.img_port_said_dawn_1798627529655,
                contentDescription = stringResource(R.string.cd_hero_dawn),
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(175.dp)
                    .align(Alignment.TopCenter),
                alpha = 0.28f,
            )

            val scrimBrush = remember(surfaceColor) {
                Brush.verticalGradient(
                    colors = listOf(
                        surfaceColor.copy(alpha = 0.10f),
                        surfaceColor.copy(alpha = 0.85f),
                        surfaceColor,
                    )
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .background(scrimBrush)
                    .align(Alignment.TopCenter)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Phase badge pill
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(ringAccent.copy(alpha = 0.13f))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mosque,
                        contentDescription = null,
                        tint = ringAccent,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = if (isSimulation) "$phaseTitle • تجربة" else phaseTitle,
                        style = MaterialTheme.typography.labelLarge,
                        color = ringAccent,
                    )
                }

                Spacer(Modifier.height(18.dp))

                // Serene Circular Progress Ring Timer
                val trackColor = MaterialTheme.colorScheme.outlineVariant
                val arcBrush = remember(ringAccent, goldColor) {
                    Brush.sweepGradient(colors = listOf(ringAccent, goldColor, ringAccent))
                }
                Box(
                    modifier = Modifier.size(226.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokePx = 11.dp.toPx()
                        val inset = strokePx / 2f + 6.dp.toPx()
                        val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                        val startAngle = 140f
                        val fullSweep = 260f

                        // Background subtle track
                        drawArc(
                            color = trackColor,
                            startAngle = startAngle,
                            sweepAngle = fullSweep,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round),
                        )

                        // Active progress sweep
                        val sweep = fullSweep * rawProgress
                        if (sweep > 1f) {
                            drawArc(
                                brush = arcBrush,
                                startAngle = startAngle,
                                sweepAngle = sweep,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round),
                            )

                            // Luminous gold marker dot at tip
                            val tipAngleRad = ((startAngle + sweep) * PI / 180.0)
                            val radius = arcSize.width / 2f
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val tipX = cx + (radius * cos(tipAngleRad)).toFloat()
                            val tipY = cy + (radius * sin(tipAngleRad)).toFloat()
                            drawCircle(
                                color = Color.White,
                                radius = 7.dp.toPx(),
                                center = Offset(tipX, tipY),
                            )
                            drawCircle(
                                color = goldColor,
                                radius = 4.5.dp.toPx(),
                                center = Offset(tipX, tipY),
                            )
                        }
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = prayerName,
                            style = MaterialTheme.typography.displayMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = bigTimer,
                            style = MaterialTheme.typography.displayLarge.copy(
                                fontFeatureSettings = "tnum"
                            ),
                            color = ringAccent,
                            modifier = Modifier.testTag("hero_countdown_text"),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // Active audio / Adhan end / simulation controls
                AnimatedVisibility(visible = isAudioPlaying || isSimulation || phase is ActivePhase.AdhanInProgress) {
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (isAudioPlaying) {
                            FilledTonalButton(
                                onClick = onStopAudio,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                ),
                                modifier = Modifier.testTag("stop_active_audio_button"),
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("إيقاف الصوت", maxLines = 1)
                            }
                        }
                        if (phase is ActivePhase.AdhanInProgress) {
                            FilledTonalButton(
                                onClick = onEndAdhanNow,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("end_adhan_button"),
                            ) {
                                Icon(Icons.Rounded.FastForward, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.action_end_adhan), maxLines = 1)
                            }
                        }
                        if (isSimulation) {
                            FilledTonalButton(
                                onClick = onStopSimulation,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.testTag("exit_simulation_button"),
                            ) {
                                Text("إنهاء التجربة", maxLines = 1)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Explicit Two Buttons for Iqamah Counter Mode (تنازلي | تصاعدي)
                Text(
                    text = "نمط عدّاد الإقامة",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CounterModeButton(
                        title = stringResource(R.string.mode_countdown),
                        isSelected = counterMode == IqamahCounterMode.COUNTDOWN,
                        icon = Icons.Rounded.ArrowDownward,
                        onClick = { onSelectCounterMode(IqamahCounterMode.COUNTDOWN) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mode_countdown_button"),
                    )
                    CounterModeButton(
                        title = stringResource(R.string.mode_count_up),
                        isSelected = counterMode == IqamahCounterMode.COUNT_UP,
                        icon = Icons.Rounded.ArrowUpward,
                        onClick = { onSelectCounterMode(IqamahCounterMode.COUNT_UP) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mode_count_up_button"),
                    )
                }
            }
        }
    }
}

@Composable
private fun CounterModeButton(
    title: String,
    isSelected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
        label = "counterModeBg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "counterModeContent"
    )

    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(48.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
            ),
            color = contentColor,
        )
    }
}
