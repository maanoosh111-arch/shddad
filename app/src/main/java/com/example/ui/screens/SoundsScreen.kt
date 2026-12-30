package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ShaddadUiState
import com.example.data.AudioCatalog
import com.example.model.AlertMode
import com.example.model.AudioKind
import com.example.model.AudioTrack

@Composable
fun SoundsScreen(
    state: ShaddadUiState,
    onSetAdhanAlertMode: (AlertMode) -> Unit,
    onSetIqamahAlertMode: (AlertMode) -> Unit,
    onSelectAdhanTrack: (String) -> Unit,
    onSelectIqamahTrack: (String) -> Unit,
    onCustomAudioSelected: (AudioKind, android.net.Uri) -> Unit,
    onPreviewTrack: (AudioTrack) -> Unit,
    onPreviewCustom: (AudioKind, String) -> Unit,
    onDownloadTrack: (AudioTrack) -> Unit,
    onTestVibration: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val prefs = state.preferences
    val playback = state.playback

    val pickAdhanLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onCustomAudioSelected(AudioKind.ADHAN, uri)
    }

    val pickIqamahLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onCustomAudioSelected(AudioKind.IQAMAH, uri)
    }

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
                        text = "الأصوات والتنبيهات",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "تحكم كامل في صوت الأذان والإقامة أو اختيار الاهتزاز أو الإشعار الصامت",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Section 1: Adhan Alert Mode & Reciter Selection
            item {
                SectionCard(title = "تنبيه الأذان") {
                    AlertModeGrid(
                        selected = prefs.adhanAlertMode,
                        onSelect = onSetAdhanAlertMode,
                        tagPrefix = "adhan_mode",
                    )

                    if (prefs.adhanAlertMode == AlertMode.VIBRATION_ONLY) {
                        Spacer(Modifier.height(10.dp))
                        FilledTonalButton(
                            onClick = { onTestVibration(true) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("test_adhan_vibration_button"),
                        ) {
                            Icon(Icons.Rounded.Vibration, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("تجربة اهتزاز الأذان")
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(10.dp))

                    Text(
                        text = "صوت الأذان المختار",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "اضغط على أي تسجيل لاختياره، ويمكنك حفظه على جهازك ليعمل دون إنترنت أو اختيار صوت شيخك المفضل من ملفاتك.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))

                    AudioCatalog.adhanTracks.forEach { track ->
                        AudioTrackRow(
                            track = track,
                            isSelected = prefs.selectedAdhanTrackId == track.id,
                            isCached = playback.cachedTrackIds.contains(track.id),
                            isPlaying = playback.activeTrackId == track.id && playback.isPlaying,
                            isLoading = playback.activeTrackId == track.id && playback.isLoading,
                            isDownloading = playback.downloadingTrackId == track.id,
                            onSelect = { onSelectAdhanTrack(track.id) },
                            onPreview = { onPreviewTrack(track) },
                            onDownload = { onDownloadTrack(track) },
                        )
                    }

                    Spacer(Modifier.height(6.dp))
                    CustomAudioPickerRow(
                        label = "اختيار صوت أذان من جهازك (مثل محمد رفعت، عبد الباسط، العفاسي...)",
                        customName = prefs.customAdhanName,
                        isSelected = prefs.selectedAdhanTrackId == AudioCatalog.CUSTOM_ADHAN_ID,
                        isPlaying = playback.activeTrackId == AudioCatalog.CUSTOM_ADHAN_ID && playback.isPlaying,
                        onPick = { pickAdhanLauncher.launch(arrayOf("audio/*")) },
                        onSelect = { onSelectAdhanTrack(AudioCatalog.CUSTOM_ADHAN_ID) },
                        onPreview = prefs.customAdhanUri?.let { uri ->
                            { onPreviewCustom(AudioKind.ADHAN, uri) }
                        },
                        testTag = "pick_custom_adhan_button",
                    )
                }
            }

            // Section 2: Iqamah Alert Mode & Audio Selection
            item {
                SectionCard(title = "تنبيه الإقامة") {
                    AlertModeGrid(
                        selected = prefs.iqamahAlertMode,
                        onSelect = onSetIqamahAlertMode,
                        tagPrefix = "iqamah_mode",
                    )

                    if (prefs.iqamahAlertMode == AlertMode.VIBRATION_ONLY) {
                        Spacer(Modifier.height(10.dp))
                        FilledTonalButton(
                            onClick = { onTestVibration(false) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("test_iqamah_vibration_button"),
                        ) {
                            Icon(Icons.Rounded.Vibration, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("تجربة اهتزاز الإقامة")
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(10.dp))

                    Text(
                        text = "صوت الإقامة المختار",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(8.dp))

                    AudioCatalog.iqamahTracks.forEach { track ->
                        AudioTrackRow(
                            track = track,
                            isSelected = prefs.selectedIqamahTrackId == track.id,
                            isCached = playback.cachedTrackIds.contains(track.id),
                            isPlaying = playback.activeTrackId == track.id && playback.isPlaying,
                            isLoading = playback.activeTrackId == track.id && playback.isLoading,
                            isDownloading = playback.downloadingTrackId == track.id,
                            onSelect = { onSelectIqamahTrack(track.id) },
                            onPreview = { onPreviewTrack(track) },
                            onDownload = { onDownloadTrack(track) },
                        )
                    }

                    Spacer(Modifier.height(6.dp))
                    CustomAudioPickerRow(
                        label = "اختيار صوت إقامة من جهازك",
                        customName = prefs.customIqamahName,
                        isSelected = prefs.selectedIqamahTrackId == AudioCatalog.CUSTOM_IQAMAH_ID,
                        isPlaying = playback.activeTrackId == AudioCatalog.CUSTOM_IQAMAH_ID && playback.isPlaying,
                        onPick = { pickIqamahLauncher.launch(arrayOf("audio/*")) },
                        onSelect = { onSelectIqamahTrack(AudioCatalog.CUSTOM_IQAMAH_ID) },
                        onPreview = prefs.customIqamahUri?.let { uri ->
                            { onPreviewCustom(AudioKind.IQAMAH, uri) }
                        },
                        testTag = "pick_custom_iqamah_button",
                    )
                }
            }

            item { Spacer(Modifier.height(8.dp)) }
        }
    }
}

@Composable
private fun SectionCard(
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
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun AlertModeGrid(
    selected: AlertMode,
    onSelect: (AlertMode) -> Unit,
    tagPrefix: String,
) {
    val items = listOf(
        AlertMode.FULL_AUDIO to Icons.Rounded.VolumeUp,
        AlertMode.VIBRATION_ONLY to Icons.Rounded.Vibration,
        AlertMode.NOTIFICATION_ONLY to Icons.Rounded.NotificationsActive,
        AlertMode.SILENT to Icons.Rounded.VolumeOff,
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (rowItems in items.chunked(2)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowItems.forEach { (mode, icon) ->
                    val isSelected = selected == mode
                    AlertModeChip(
                        label = mode.arabicLabel,
                        icon = icon,
                        isSelected = isSelected,
                        onClick = { onSelect(mode) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("${tagPrefix}_${mode.key}"),
                    )
                }
            }
        }
    }
}

@Composable
private fun AlertModeChip(
    label: String,
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
            ),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AudioTrackRow(
    track: AudioTrack,
    isSelected: Boolean,
    isCached: Boolean,
    isPlaying: Boolean,
    isLoading: Boolean,
    isDownloading: Boolean,
    onSelect: () -> Unit,
    onPreview: () -> Unit,
    onDownload: () -> Unit,
) {
    val bg = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    val border = if (isSelected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(16.dp))
            .clickable(onClick = onSelect)
            .padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (isCached) "${track.subtitle} • محفوظ" else track.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = if (isCached) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Download / Cached button (48dp touch target preserved by unsized IconButton)
        IconButton(
            onClick = { if (!isCached && !isDownloading) onDownload() },
            enabled = !isDownloading,
        ) {
            when {
                isDownloading -> CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                )
                isCached -> Icon(
                    imageVector = Icons.Rounded.OfflinePin,
                    contentDescription = stringResource(R.string.cd_audio_cached),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(21.dp),
                )
                else -> Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = stringResource(R.string.cd_download_audio),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(21.dp),
                )
            }
        }

        // Play / Stop preview button
        IconButton(
            onClick = onPreview,
            modifier = Modifier.testTag("preview_${track.id}"),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(
                        if (isPlaying || isLoading) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.primaryContainer
                    ),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    isLoading -> CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    isPlaying -> Icon(
                        imageVector = Icons.Rounded.Stop,
                        contentDescription = stringResource(R.string.cd_stop_preview),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(18.dp),
                    )
                    else -> Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.cd_play_preview),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CustomAudioPickerRow(
    label: String,
    customName: String?,
    isSelected: Boolean,
    isPlaying: Boolean,
    onPick: () -> Unit,
    onSelect: () -> Unit,
    onPreview: (() -> Unit)?,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (isSelected) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            )
            .border(
                1.dp,
                if (isSelected) MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
                else MaterialTheme.colorScheme.outlineVariant,
                RoundedCornerShape(16.dp),
            )
            .clickable {
                if (customName != null && !isSelected) onSelect() else onPick()
            }
            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.AudioFile,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = customName ?: "ملف صوتي من الجهاز",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (customName != null) "اضغط لاختيار ملف آخر" else label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onPreview != null) {
            IconButton(onClick = onPreview) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) stringResource(R.string.cd_stop_preview)
                    else stringResource(R.string.cd_play_preview),
                    tint = MaterialTheme.colorScheme.secondary,
                )
            }
        }
    }
}
