package com.example.ui.screens

import android.Manifest
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RotateLeft
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.qibla.CompassAccuracy
import com.example.qibla.CompassReading
import com.example.qibla.QiblaCalculator
import com.example.qibla.QiblaLocationHelper
import com.example.qibla.QiblaLocationState
import com.example.qibla.QiblaSensorController
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun QiblaScreen(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var locationState by remember { mutableStateOf(QiblaLocationState()) }
    var isFetchingLocation by remember { mutableStateOf(false) }
    var locationMessage by remember { mutableStateOf<String?>(null) }
    var showCalibrationDialog by remember { mutableStateOf(false) }
    var compassReading by remember { mutableStateOf(CompassReading()) }
    var wasAlignedHaptic by remember { mutableStateOf(false) }

    val qiblaBearing = remember(locationState.latitude, locationState.longitude) {
        QiblaCalculator.bearingToKaabaDegrees(locationState.latitude, locationState.longitude)
    }
    val distanceKm = remember(locationState.latitude, locationState.longitude) {
        QiblaCalculator.distanceToKaabaKm(locationState.latitude, locationState.longitude)
    }
    val declinationDeg = remember(
        locationState.latitude,
        locationState.longitude,
        locationState.altitudeMeters,
    ) {
        QiblaCalculator.magneticDeclinationDegrees(
            latitude = locationState.latitude,
            longitude = locationState.longitude,
            altitudeMeters = locationState.altitudeMeters,
        )
    }

    val sensorController = remember(context) {
        QiblaSensorController(context) { reading ->
            compassReading = reading
        }
    }

    LaunchedEffect(declinationDeg) {
        sensorController.updateDeclination(declinationDeg)
    }

    // Start hardware compass sensors strictly while Qibla tab is visible & resumed (zero idle drain)
    DisposableEffect(lifecycleOwner, sensorController) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> sensorController.start()
                Lifecycle.Event.ON_PAUSE -> sensorController.stop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            sensorController.start()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            sensorController.stop()
        }
    }

    val angleDiff = QiblaCalculator.signedAngleDiffDegrees(
        targetDeg = qiblaBearing.toFloat(),
        currentDeg = compassReading.trueAzimuthDeg,
    )
    val isAligned = compassReading.hasSensor &&
        !compassReading.isTiltedTooMuch &&
        QiblaCalculator.isAligned(angleDiff, thresholdDeg = 3.0f)

    // Single gentle haptic tick upon entering the ±3° Qibla alignment zone
    LaunchedEffect(isAligned, abs(angleDiff)) {
        if (isAligned && !wasAlignedHaptic) {
            wasAlignedHaptic = true
            triggerAlignmentHaptic(context)
        } else if (abs(angleDiff) > 7.0f) {
            wasAlignedHaptic = false
        }
    }

    val fetchGpsLocation: () -> Unit = {
        scope.launch {
            isFetchingLocation = true
            locationMessage = null
            val loc = QiblaLocationHelper.fetchCurrentLocation(context)
            isFetchingLocation = false
            if (loc != null) {
                locationState = QiblaLocationState(
                    latitude = loc.latitude,
                    longitude = loc.longitude,
                    altitudeMeters = loc.altitude,
                    isGpsLocation = true,
                    label = "موقعي الحالي (GPS)",
                )
                locationMessage = "تم تحديث زاوية القبلة لموقعك الحالي بدقة"
            } else {
                locationMessage = "تعذّر الحصول على إشارة GPS — تأكد من تفعيل الموقع، وتم الإبقاء على بورسعيد"
            }
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            fetchGpsLocation()
        } else {
            locationMessage = "يمكنك استخدام القبلة لإحداثيات بورسعيد مباشرة بدون إذن الموقع"
        }
    }

    if (showCalibrationDialog) {
        AlertDialog(
            onDismissRequest = { showCalibrationDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Explore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            },
            title = {
                Text(
                    text = "معايرة البوصلة لدقة حقيقية",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "1. حرّك الهاتف في الهواء على شكل رقم (∞) ثلاث مرات متتالية.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "2. أبعد الهاتف عن الجراب المغناطيسي والسماعات والأجهزة الكهربائية أو المعادن.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "3. ضع الهاتف مستوياً أفقياً، وتأكد من توجيه أعلى الهاتف نحو الجهة التي تقف مواجهاً لها.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "4. يعتمد شداد على تصحيح الشمال الحقيقي (الانحراف المغناطيسي) لحساب أدق اتجاه للكعبة المشرفة.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showCalibrationDialog = false }) {
                    Text("حسناً")
                }
            },
        )
    }

    val isDarkSurface = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val accentColor by animateColorAsState(
        targetValue = if (isAligned) {
            MaterialTheme.colorScheme.secondary
        } else {
            MaterialTheme.colorScheme.primary
        },
        label = "qiblaAccent",
    )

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
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "اتجاه القبلة",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = FontFamily.Default,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = if (isDarkSurface) Color.White else MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "الشمال الحقيقي • الكعبة المشرفة",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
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
                            imageVector = if (locationState.isGpsLocation) {
                                Icons.Rounded.GpsFixed
                            } else {
                                Icons.Rounded.LocationOn
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (locationState.isGpsLocation) "GPS" else "بورسعيد",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }

            // Main Compass Card
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("qibla_compass_card"),
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    shadowElevation = 3.dp,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                width = if (isAligned) 1.5.dp else 1.dp,
                                color = if (isAligned) {
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.75f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                                shape = RoundedCornerShape(28.dp),
                            )
                            .padding(horizontal = 18.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // Dynamic guidance badge
                        val statusIcon = when {
                            !compassReading.hasSensor -> Icons.Rounded.Info
                            isAligned -> Icons.Rounded.CheckCircle
                            angleDiff > 0f -> Icons.Rounded.RotateRight
                            else -> Icons.Rounded.RotateLeft
                        }
                        val statusText = when {
                            !compassReading.hasSensor ->
                                "زاوية القبلة ${String.format(Locale.US, "%.1f°", qiblaBearing)} (${QiblaCalculator.cardinalDirectionArabic(qiblaBearing)})"
                            isAligned -> "أنت الآن باتجاه القبلة"
                            angleDiff > 0f -> "اتجه يميناً ${abs(angleDiff).roundToInt()}°"
                            else -> "اتجه يساراً ${abs(angleDiff).roundToInt()}°"
                        }
                        val badgeBg = if (isAligned) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        }
                        val badgeContent = if (isAligned) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        }

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(badgeBg)
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                .testTag("qibla_status_badge"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = statusIcon,
                                contentDescription = null,
                                tint = badgeContent,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = badgeContent,
                            )
                        }

                        Spacer(Modifier.height(14.dp))

                        // Luxury Islamic Compass Dial
                        QiblaCompassDial(
                            trueAzimuthDeg = if (compassReading.hasSensor) {
                                compassReading.trueAzimuthDeg
                            } else {
                                0f
                            },
                            qiblaBearingDeg = qiblaBearing.toFloat(),
                            isAligned = isAligned,
                            hasSensor = compassReading.hasSensor,
                            modifier = Modifier
                                .fillMaxWidth(0.86f)
                                .widthIn(max = 310.dp)
                                .aspectRatio(1f),
                        )

                        Spacer(Modifier.height(12.dp))

                        // Subtitle note
                        Text(
                            text = if (compassReading.hasSensor) {
                                "وجّه أعلى الهاتف نحو أيقونة الكعبة المشرفة أعلى الدائرة"
                            } else {
                                "جهازك لا يحتوي على مستشعر بوصلة — استخدم الزاوية الموضّحة من الشمال الحقيقي"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )

                        // Tilt warning
                        AnimatedVisibility(visible = compassReading.hasSensor && compassReading.isTiltedTooMuch) {
                            Row(
                                modifier = Modifier
                                    .padding(top = 10.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f))
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ScreenRotation,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "ضع الهاتف مستوياً أفقياً لدقة أكبر",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                        }

                        // Calibration warning
                        AnimatedVisibility(
                            visible = compassReading.hasSensor && compassReading.accuracy.needsCalibration
                        ) {
                            Row(
                                modifier = Modifier
                                    .padding(top = 8.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.12f))
                                    .clickable { showCalibrationDialog = true }
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "دقة البوصلة منخفضة — اضغط لطريقة المعايرة (∞)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }

            // Metrics grid (Real Bearing, Distance, Declination, Accuracy)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        QiblaMetricTile(
                            label = "زاوية القبلة",
                            value = "${String.format(Locale.US, "%.1f°", qiblaBearing)}",
                            subValue = QiblaCalculator.cardinalDirectionArabic(qiblaBearing),
                            modifier = Modifier.weight(1f),
                        )
                        QiblaMetricTile(
                            label = "المسافة للكعبة",
                            value = "${String.format(Locale.US, "%,d", distanceKm.roundToInt())} كم",
                            subValue = "مسار جوي مباشر",
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val declSign = if (declinationDeg >= 0f) "+" else ""
                        QiblaMetricTile(
                            label = "الانحراف المغناطيسي",
                            value = "$declSign${String.format(Locale.US, "%.1f°", declinationDeg)}",
                            subValue = "تصحيح الشمال الحقيقي",
                            modifier = Modifier.weight(1f),
                        )
                        QiblaMetricTile(
                            label = "دقة البوصلة",
                            value = compassReading.accuracy.arabicLabel,
                            subValue = "اضغط لنصائح المعايرة",
                            onClick = { showCalibrationDialog = true },
                            highlightColor = accentColor,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("qibla_calibration_tile"),
                        )
                    }
                }
            }

            // Location Controls Card
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "الموقع المستخدم للحساب",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "${locationState.label} • ${
                                        String.format(Locale.US, "%.4f°, %.4f°", locationState.latitude, locationState.longitude)
                                    }",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = {
                                    if (QiblaLocationHelper.hasLocationPermission(context)) {
                                        fetchGpsLocation()
                                    } else {
                                        locationPermissionLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.ACCESS_FINE_LOCATION,
                                                Manifest.permission.ACCESS_COARSE_LOCATION,
                                            )
                                        )
                                    }
                                },
                                enabled = !isFetchingLocation,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("qibla_gps_button"),
                            ) {
                                if (isFetchingLocation) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("جارٍ تحديد الموقع...")
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.GpsFixed,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("تحديث موقعي بـ GPS", maxLines = 1)
                                }
                            }

                            if (locationState.isGpsLocation) {
                                OutlinedButton(
                                    onClick = {
                                        locationState = QiblaLocationState()
                                        locationMessage = "تمت العودة لإحداثيات بورسعيد"
                                    },
                                    modifier = Modifier.testTag("qibla_reset_port_said_button"),
                                ) {
                                    Text("بورسعيد", maxLines = 1)
                                }
                            } else {
                                FilledTonalButton(
                                    onClick = { showCalibrationDialog = true },
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                    modifier = Modifier.testTag("qibla_help_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "معايرة البوصلة",
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("معايرة", maxLines = 1)
                                }
                            }
                        }

                        if (!locationMessage.isNullOrBlank()) {
                            Text(
                                text = locationMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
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
private fun QiblaCompassDial(
    trueAzimuthDeg: Float,
    qiblaBearingDeg: Float,
    isAligned: Boolean,
    hasSensor: Boolean,
    modifier: Modifier = Modifier,
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val goldColor = MaterialTheme.colorScheme.secondary
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val outlineColor = MaterialTheme.colorScheme.outline
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val northColor = MaterialTheme.colorScheme.error

    val ringHighlight by animateColorAsState(
        targetValue = if (isAligned) goldColor else primaryColor,
        label = "ringHighlight",
    )

    val dialSurfaceBrush = remember(surfaceVariant, primaryColor) {
        Brush.radialGradient(
            colors = listOf(
                primaryColor.copy(alpha = 0.08f),
                surfaceVariant.copy(alpha = 0.45f),
            )
        )
    }

    val cardinalLabels = remember {
        listOf(
            0f to "ش",
            90f to "ق",
            180f to "ج",
            270f to "غ",
        )
    }

    val textPaint = remember(onSurface, northColor) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val outerRadius = size.minDimension / 2f - 10.dp.toPx()
            val tickOuterR = outerRadius - 6.dp.toPx()
            val cardinalR = outerRadius - 32.dp.toPx()
            val kaabaR = outerRadius - 6.dp.toPx()

            // Fixed golden glow ring when aligned
            if (isAligned) {
                drawCircle(
                    color = goldColor.copy(alpha = 0.16f),
                    radius = outerRadius + 8.dp.toPx(),
                    center = Offset(cx, cy),
                )
            }

            // Dial base circle
            drawCircle(
                brush = dialSurfaceBrush,
                radius = outerRadius,
                center = Offset(cx, cy),
            )
            drawCircle(
                color = ringHighlight.copy(alpha = if (isAligned) 0.9f else 0.35f),
                radius = outerRadius,
                center = Offset(cx, cy),
                style = Stroke(width = if (isAligned) 4.dp.toPx() else 2.dp.toPx()),
            )

            // Inner decorative ring
            drawCircle(
                color = outlineColor.copy(alpha = 0.35f),
                radius = outerRadius * 0.62f,
                center = Offset(cx, cy),
                style = Stroke(width = 1.dp.toPx()),
            )

            // Subtle Islamic 8-point star motif (Rub el Hizb) in center
            val starSide = outerRadius * 0.68f
            val starOffset = Offset(cx - starSide / 2f, cy - starSide / 2f)
            drawRect(
                color = goldColor.copy(alpha = 0.16f),
                topLeft = starOffset,
                size = Size(starSide, starSide),
                style = Stroke(width = 1.dp.toPx()),
            )
            rotate(degrees = 45f, pivot = Offset(cx, cy)) {
                drawRect(
                    color = goldColor.copy(alpha = 0.16f),
                    topLeft = starOffset,
                    size = Size(starSide, starSide),
                    style = Stroke(width = 1.dp.toPx()),
                )
            }

            // Rotate the entire dial by -trueAzimuth so North & Kaaba reflect physical directions
            rotate(degrees = -trueAzimuthDeg, pivot = Offset(cx, cy)) {
                // Degree ticks every 5°
                for (deg in 0 until 360 step 5) {
                    val isMajor = deg % 30 == 0
                    val isMid = deg % 15 == 0
                    val len = when {
                        isMajor -> 11.dp.toPx()
                        isMid -> 7.dp.toPx()
                        else -> 4.dp.toPx()
                    }
                    val rad = (deg - 90.0) * PI / 180.0
                    val startX = cx + (tickOuterR * cos(rad)).toFloat()
                    val startY = cy + (tickOuterR * sin(rad)).toFloat()
                    val endX = cx + ((tickOuterR - len) * cos(rad)).toFloat()
                    val endY = cy + ((tickOuterR - len) * sin(rad)).toFloat()
                    val tickColor = when {
                        deg == 0 -> northColor
                        isMajor -> onSurface.copy(alpha = 0.72f)
                        else -> onSurfaceVariant.copy(alpha = 0.35f)
                    }
                    drawLine(
                        color = tickColor,
                        start = Offset(startX, startY),
                        end = Offset(endX, endY),
                        strokeWidth = if (isMajor) 2.2.dp.toPx() else 1.1.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }

                // Cardinal labels (kept upright)
                textPaint.textSize = 16.dp.toPx()
                for ((deg, label) in cardinalLabels) {
                    val rad = (deg - 90.0) * PI / 180.0
                    val lx = cx + (cardinalR * cos(rad)).toFloat()
                    val ly = cy + (cardinalR * sin(rad)).toFloat()
                    textPaint.color = (if (deg == 0f) northColor else onSurface).toArgb()
                    rotate(degrees = trueAzimuthDeg, pivot = Offset(lx, ly)) {
                        drawContext.canvas.nativeCanvas.drawText(
                            label,
                            lx,
                            ly + textPaint.textSize * 0.34f,
                            textPaint,
                        )
                    }
                }

                // Qibla guiding ray from center straight to Kaaba marker
                val qiblaRad = (qiblaBearingDeg - 90.0) * PI / 180.0
                val kaabaX = cx + (kaabaR * cos(qiblaRad)).toFloat()
                val kaabaY = cy + (kaabaR * sin(qiblaRad)).toFloat()

                drawLine(
                    color = goldColor.copy(alpha = if (isAligned) 0.95f else 0.7f),
                    start = Offset(cx, cy),
                    end = Offset(kaabaX, kaabaY),
                    strokeWidth = if (isAligned) 4.dp.toPx() else 2.5.dp.toPx(),
                    cap = StrokeCap.Round,
                )

                // Qibla arrowhead halfway down the ray
                rotate(degrees = qiblaBearingDeg, pivot = Offset(cx, cy)) {
                    val arrowTipY = cy - kaabaR + 22.dp.toPx()
                    val arrowPath = Path().apply {
                        moveTo(cx, arrowTipY)
                        lineTo(cx - 8.dp.toPx(), arrowTipY + 14.dp.toPx())
                        lineTo(cx + 8.dp.toPx(), arrowTipY + 14.dp.toPx())
                        close()
                    }
                    drawPath(arrowPath, color = goldColor)
                }

                // Miniature Kaaba icon marker right at the true bearing on the rim
                drawCircle(
                    color = if (isAligned) goldColor else goldColor.copy(alpha = 0.28f),
                    radius = 16.dp.toPx(),
                    center = Offset(kaabaX, kaabaY),
                )
                rotate(degrees = trueAzimuthDeg, pivot = Offset(kaabaX, kaabaY)) {
                    val cubeSize = 18.dp.toPx()
                    val cubeTopLeft = Offset(kaabaX - cubeSize / 2f, kaabaY - cubeSize / 2f)
                    drawRoundRect(
                        color = Color(0xFF171A19),
                        topLeft = cubeTopLeft,
                        size = Size(cubeSize, cubeSize),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                    )
                    drawRoundRect(
                        color = Color(0xFFD9BA78),
                        topLeft = cubeTopLeft,
                        size = Size(cubeSize, cubeSize),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                        style = Stroke(width = 1.4.dp.toPx()),
                    )
                    // Gold Kiswah band
                    drawLine(
                        color = Color(0xFFD9BA78),
                        start = Offset(cubeTopLeft.x + 1.5.dp.toPx(), cubeTopLeft.y + cubeSize * 0.34f),
                        end = Offset(cubeTopLeft.x + cubeSize - 1.5.dp.toPx(), cubeTopLeft.y + cubeSize * 0.34f),
                        strokeWidth = 2.dp.toPx(),
                    )
                }
            }

            // Fixed top pointer (shows direction the top of the phone faces)
            val pointerPath = Path().apply {
                moveTo(cx, 18.dp.toPx())
                lineTo(cx - 8.dp.toPx(), 2.dp.toPx())
                lineTo(cx + 8.dp.toPx(), 2.dp.toPx())
                close()
            }
            drawPath(pointerPath, color = if (isAligned) goldColor else primaryColor)

            // Center pivot disc
            drawCircle(
                color = ringHighlight,
                radius = 7.dp.toPx(),
                center = Offset(cx, cy),
            )
            drawCircle(
                color = Color.White,
                radius = 2.8.dp.toPx(),
                center = Offset(cx, cy),
            )
        }

        // Small live heading pill tucked just below center hub
        Column(
            modifier = Modifier
                .padding(top = 84.dp)
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.88f))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(50))
                .padding(horizontal = 10.dp, vertical = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = if (hasSensor) {
                    "${trueAzimuthDeg.roundToInt()}°"
                } else {
                    "${qiblaBearingDeg.roundToInt()}°"
                },
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                color = ringHighlight,
            )
        }
    }
}

@Composable
private fun QiblaMetricTile(
    label: String,
    value: String,
    subValue: String,
    modifier: Modifier = Modifier,
    highlightColor: Color? = null,
    onClick: (() -> Unit)? = null,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                color = highlightColor ?: MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = subValue,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

private fun triggerAlignmentHaptic(context: android.content.Context) {
    runCatching {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        } ?: return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(45L, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(45L)
        }
    }
}
