package com.liquidisland.app.ui.calibrator

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liquidisland.app.data.MediaPillState
import com.liquidisland.app.data.MediaSessionRepository
import com.liquidisland.app.data.PillConfig
import com.liquidisland.app.ui.overlay.DynamicIslandOverlay
import com.liquidisland.app.ui.overlay.IslandMode
import com.liquidisland.app.ui.theme.AccentCyan
import com.liquidisland.app.ui.theme.ObsidianBackground
import com.liquidisland.app.ui.theme.SurfaceBorder
import com.liquidisland.app.ui.theme.SurfaceCard
import com.liquidisland.app.ui.theme.SurfaceElevated
import com.liquidisland.app.ui.theme.TextPrimary
import com.liquidisland.app.ui.theme.TextSecondary
import com.liquidisland.app.ui.theme.TextTertiary
import java.util.Locale

@Composable
fun CutoutCalibratorScreen(
    viewModel: CalibratorViewModel,
    modifier: Modifier = Modifier
) {
    val config by viewModel.pillConfig.collectAsState()
    val isServiceRunning by viewModel.isServiceRunning.collectAsState()
    val mediaState by MediaSessionRepository.mediaState.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    val moduleSettings by remember(context) {
        (context.applicationContext as com.liquidisland.app.LiquidIslandApp)
            .moduleSettingsRepository.settingsFlow
    }.collectAsState(initial = com.liquidisland.app.data.ModuleSettings())

    var previewMode by remember { mutableStateOf(IslandMode.COMPACT) }

    // Detect optional hardware DisplayCutout hint in dp for easier manual alignment.
    val view = LocalView.current
    val density = LocalDensity.current.density
    val cutoutHint = remember(view, density) {
        try {
            val rect = view.rootWindowInsets?.displayCutout?.boundingRects?.firstOrNull()
            if (rect != null && density > 0f) {
                val wDp = rect.width() / density
                val hDp = rect.height() / density
                val topDp = rect.top / density
                String.format(Locale.US, "Detected cutout: %.1f × %.1f dp (top %.1f dp)", wDp, hDp, topDp)
            } else {
                "No hardware display cutout reported in this window"
            }
        } catch (_: Throwable) {
            "Cutout info unavailable"
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBackground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Cutout Calibrator",
                    color = TextPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "0.1 dp precision • Auto-saved via DataStore",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
            }
            OutlinedButton(
                onClick = viewModel::resetToDefaults,
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Reset",
                    tint = TextPrimary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text("Reset", color = TextPrimary, fontSize = 12.sp)
            }
        }

        // Live Interactive Preview Box
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF141720),
            modifier = Modifier
                .fillMaxWidth()
                .height(if (previewMode == IslandMode.COMPACT) 118.dp else 210.dp)
                .border(1.dp, SurfaceBorder, RoundedCornerShape(22.dp))
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Subtle center guide crosshair
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxSize()
                        .align(Alignment.TopCenter)
                        .background(Color.White.copy(alpha = 0.06f))
                )

                // Simulated punch-hole camera marker
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = 14.dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .border(1.dp, AccentCyan.copy(alpha = 0.45f), CircleShape)
                        .background(Color(0xFF0A0D14))
                )

                // Live spring-animated pill preview
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(x = config.xOffsetDp.dp, y = config.yOffsetDp.dp)
                ) {
                    DynamicIslandOverlay(
                        config = config,
                        mediaState = if (mediaState.hasMedia) mediaState else MediaPillState(
                            hasMedia = true,
                            title = "Preview Track",
                            artist = "Tap or Long-Press",
                            appLabel = "Liquid Island",
                            isPlaying = false,
                            isPinnedFromCache = true,
                            statusHint = "Tap to expand • Long-press to extend"
                        ),
                        mode = previewMode,
                        settings = moduleSettings,
                        onTap = {
                            previewMode = when (previewMode) {
                                IslandMode.COMPACT -> IslandMode.EXPANDED
                                IslandMode.EXPANDED, IslandMode.EXTENDED -> IslandMode.COMPACT
                            }
                        },
                        onLongPress = {
                            previewMode = when (previewMode) {
                                IslandMode.COMPACT, IslandMode.EXPANDED -> IslandMode.EXTENDED
                                IslandMode.EXTENDED -> IslandMode.COMPACT
                            }
                        },
                        onPlayPause = {},
                        onNext = {},
                        onPrevious = {},
                        onOpenApp = {},
                        onUnpin = { previewMode = IslandMode.COMPACT },
                        onCollapse = { previewMode = IslandMode.COMPACT }
                    )
                }

                Text(
                    text = if (previewMode == IslandMode.COMPACT) {
                        "Tap preview to test spring • Long-press for extended"
                    } else {
                        "Tap pill to collapse"
                    },
                    color = TextTertiary,
                    fontSize = 10.5.sp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp)
                )
            }
        }

        // Overlay Visibility Toggle & Cutout Info
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = SurfaceElevated,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, SurfaceBorder, RoundedCornerShape(18.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isServiceRunning) "Live Overlay Visible" else "Overlay Enabled (Start service in Setup)",
                        color = TextPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = cutoutHint,
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                }
                Switch(
                    checked = config.overlayEnabled,
                    onCheckedChange = viewModel::setOverlayEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFF00141F),
                        checkedTrackColor = AccentCyan
                    )
                )
            }
        }

        // 0.1 dp Precision Sliders
        PrecisionSliderCard(
            label = "X-Offset",
            value = config.xOffsetDp,
            min = PillConfig.MIN_X_OFFSET_DP,
            max = PillConfig.MAX_X_OFFSET_DP,
            onValueChange = viewModel::setXOffset
        )

        PrecisionSliderCard(
            label = "Y-Offset",
            value = config.yOffsetDp,
            min = PillConfig.MIN_Y_OFFSET_DP,
            max = PillConfig.MAX_Y_OFFSET_DP,
            onValueChange = viewModel::setYOffset
        )

        PrecisionSliderCard(
            label = "Width",
            value = config.widthDp,
            min = PillConfig.MIN_WIDTH_DP,
            max = PillConfig.MAX_WIDTH_DP,
            onValueChange = viewModel::setWidth
        )

        PrecisionSliderCard(
            label = "Height",
            value = config.heightDp,
            min = PillConfig.MIN_HEIGHT_DP,
            max = PillConfig.MAX_HEIGHT_DP,
            onValueChange = viewModel::setHeight
        )

        PrecisionSliderCard(
            label = "Corner Radius",
            value = config.cornerRadiusDp,
            min = PillConfig.MIN_CORNER_RADIUS_DP,
            max = PillConfig.MAX_CORNER_RADIUS_DP,
            onValueChange = viewModel::setCornerRadius
        )

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun PrecisionSliderCard(
    label: String,
    value: Float,
    min: Float,
    max: Float,
    onValueChange: (Float) -> Unit
) {
    val formatted = remember(value) {
        String.format(Locale.US, "%.1f dp", value)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SurfaceElevated,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, SurfaceBorder, RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = label,
                    color = TextPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NudgeButton(
                        icon = Icons.Rounded.Remove,
                        contentDescription = "Decrease $label by 0.1 dp",
                        onClick = { onValueChange(PillConfig.roundToTenth((value - 0.1f).coerceIn(min, max))) }
                    )

                    Text(
                        text = formatted,
                        color = AccentCyan,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.width(74.dp),
                        maxLines = 1
                    )

                    NudgeButton(
                        icon = Icons.Rounded.Add,
                        contentDescription = "Increase $label by 0.1 dp",
                        onClick = { onValueChange(PillConfig.roundToTenth((value + 0.1f).coerceIn(min, max))) }
                    )
                }
            }

            Slider(
                value = value.coerceIn(min, max),
                onValueChange = { raw ->
                    onValueChange(PillConfig.roundToTenth(raw.coerceIn(min, max)))
                },
                valueRange = min..max,
                colors = SliderDefaults.colors(
                    thumbColor = AccentCyan,
                    activeTrackColor = AccentCyan,
                    inactiveTrackColor = SurfaceCard
                )
            )
        }
    }
}

@Composable
private fun NudgeButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = SurfaceCard,
        modifier = Modifier
            .size(28.dp)
            .border(1.dp, SurfaceBorder, RoundedCornerShape(8.dp))
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = TextPrimary,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}
