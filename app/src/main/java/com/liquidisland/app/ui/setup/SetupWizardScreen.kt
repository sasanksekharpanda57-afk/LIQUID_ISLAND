package com.liquidisland.app.ui.setup

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liquidisland.app.data.MediaPillState
import com.liquidisland.app.ui.theme.AccentAmber
import com.liquidisland.app.ui.theme.AccentCyan
import com.liquidisland.app.ui.theme.AccentEmerald
import com.liquidisland.app.ui.theme.AccentRose
import com.liquidisland.app.ui.theme.ObsidianBackground
import com.liquidisland.app.ui.theme.SurfaceBorder
import com.liquidisland.app.ui.theme.SurfaceCard
import com.liquidisland.app.ui.theme.SurfaceElevated
import com.liquidisland.app.ui.theme.TextPrimary
import com.liquidisland.app.ui.theme.TextSecondary
import com.liquidisland.app.ui.theme.TextTertiary
import com.liquidisland.app.util.PermissionUtils

@Composable
fun SetupWizardScreen(
    viewModel: SetupViewModel,
    onNavigateToCalibrator: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val permissions by viewModel.permissionStatus.collectAsState()
    val isRunning by viewModel.isServiceRunning.collectAsState()
    val serviceError by viewModel.serviceError.collectAsState()
    val mediaState by viewModel.mediaState.collectAsState()
    val listenerConnected by viewModel.listenerConnected.collectAsState()

    val postNotificationsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissions()
    }

    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBackground)
            .verticalScroll(scrollState)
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
                    text = "Liquid Island",
                    color = TextPrimary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Cutout-aware overlay & persistent media pill",
                    color = TextSecondary,
                    fontSize = 13.sp
                )
            }

            StatusBadge(
                label = if (isRunning) "LIVE" else "OFF",
                color = if (isRunning) AccentEmerald else TextTertiary
            )
        }

        // Primary Service Control Card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = SurfaceElevated,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, SurfaceBorder, RoundedCornerShape(22.dp))
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (isRunning) AccentEmerald else AccentAmber)
                    )
                    Text(
                        text = if (isRunning) "Overlay Service Running" else "Ready to Launch Overlay",
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Text(
                    text = if (permissions.allCoreGranted) {
                        "All core permissions are granted. Tap Start to display your Dynamic Island pill."
                    } else {
                        "Complete the permissions below so the overlay and Brave Browser media fix stay active reliably."
                    },
                    color = TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )

                if (!serviceError.isNullOrBlank()) {
                    Text(
                        text = serviceError!!,
                        color = AccentRose,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(AccentRose.copy(alpha = 0.12f))
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            if (isRunning) {
                                viewModel.stopOverlay(context)
                            } else if (!permissions.overlayGranted) {
                                PermissionUtils.openOverlaySettings(context)
                            } else {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !permissions.postNotificationsGranted
                                ) {
                                    postNotificationsLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                viewModel.startOverlay(context)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isRunning) SurfaceCard else AccentCyan,
                            contentColor = if (isRunning) TextPrimary else Color(0xFF00141F)
                        )
                    ) {
                        Icon(
                            imageVector = if (isRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = when {
                                isRunning -> "Stop Service"
                                !permissions.overlayGranted -> "Grant Overlay"
                                else -> "Start Island"
                            },
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                    }

                    OutlinedButton(
                        onClick = onNavigateToCalibrator,
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            tint = TextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Calibrate", color = TextPrimary, fontSize = 13.sp)
                    }
                }
            }
        }

        // Section: Permissions Checklist
        Text(
            text = "REQUIRED PERMISSIONS",
            color = TextTertiary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.sp,
            modifier = Modifier.padding(start = 4.dp)
        )

        PermissionCard(
            icon = Icons.Rounded.Layers,
            title = "Display Over Other Apps",
            description = "Draws the floating cutout-aware pill via WindowManager with hardware acceleration.",
            granted = permissions.overlayGranted,
            actionLabel = if (permissions.overlayGranted) "Manage" else "Grant",
            onClick = { PermissionUtils.openOverlaySettings(context) }
        )

        PermissionCard(
            icon = Icons.Rounded.NotificationsActive,
            title = "Notification Access",
            description = if (listenerConnected && permissions.notificationAccessGranted) {
                "Connected to MediaSessionManager for live & cached playback."
            } else {
                "Reads active MediaSessions so your music pill tracks Brave & music apps."
            },
            granted = permissions.notificationAccessGranted,
            actionLabel = if (permissions.notificationAccessGranted) "Manage" else "Enable",
            onClick = { PermissionUtils.openNotificationListenerSettings(context) }
        )

        PermissionCard(
            icon = Icons.Rounded.BatteryChargingFull,
            title = "Unrestricted Battery",
            description = "Exempts the specialUse foreground service from aggressive background killing.",
            granted = permissions.batteryOptimizationIgnored,
            actionLabel = if (permissions.batteryOptimizationIgnored) "Enabled" else "Allow",
            onClick = { PermissionUtils.openBatteryOptimizationSettings(context) }
        )

        // Android 13+ Restricted Settings Helper
        if (PermissionUtils.isAndroid13OrHigher() && !permissions.notificationAccessGranted) {
            RestrictedSettingsHelperCard(
                onOpenAppInfo = { PermissionUtils.openAppInfoSettings(context) }
            )
        }

        // Optional Android 13+ POST_NOTIFICATIONS notice
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !permissions.postNotificationsGranted) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = SurfaceElevated,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, SurfaceBorder, RoundedCornerShape(16.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Service Notification (Recommended)",
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Lets Android show the low-priority Stop control.",
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                    TextButton(
                        onClick = { postNotificationsLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                    ) {
                        Text("Allow", color = AccentCyan, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // Live / Cached Media Session Monitor
        Text(
            text = "MEDIA SESSION CACHE",
            color = TextTertiary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.sp,
            modifier = Modifier.padding(start = 4.dp)
        )

        MediaCacheStatusCard(
            mediaState = mediaState,
            onPlayPause = { viewModel.onPlayPause(context) },
            onNext = { viewModel.onNext(context) },
            onPrevious = { viewModel.onPrevious(context) },
            onOpenApp = { viewModel.onOpenMediaApp(context) },
            onUnpin = { viewModel.onUnpinMedia() }
        )

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun PermissionCard(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    actionLabel: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SurfaceElevated,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (granted) AccentEmerald.copy(alpha = 0.35f) else SurfaceBorder,
                shape = RoundedCornerShape(18.dp)
            )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (granted) AccentEmerald.copy(alpha = 0.14f) else SurfaceCard
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (granted) Icons.Rounded.CheckCircle else icon,
                    contentDescription = null,
                    tint = if (granted) AccentEmerald else AccentCyan,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = description,
                    color = TextSecondary,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp
                )
            }

            Surface(
                onClick = onClick,
                shape = RoundedCornerShape(10.dp),
                color = if (granted) SurfaceCard else AccentCyan.copy(alpha = 0.16f)
            ) {
                Text(
                    text = actionLabel,
                    color = if (granted) TextSecondary else AccentCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }
    }
}

@Composable
private fun RestrictedSettingsHelperCard(onOpenAppInfo: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = AccentAmber.copy(alpha = 0.08f),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, AccentAmber.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = AccentAmber,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Android 13+ Sideload Helper",
                    color = AccentAmber,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Text(
                text = "If \"Notification Access\" appears greyed out as a Restricted Setting:\n" +
                    "1. First tap Notification Access once (so Android registers the block).\n" +
                    "2. Tap Open App Info below.\n" +
                    "3. Tap the ⋮ menu (top-right) → Allow restricted settings.\n" +
                    "4. Return here and enable Notification Access.",
                color = TextPrimary.copy(alpha = 0.9f),
                fontSize = 12.sp,
                lineHeight = 17.sp
            )

            OutlinedButton(
                onClick = onOpenAppInfo,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    tint = AccentAmber,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Open App Info",
                    color = AccentAmber,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
            }
        }
    }
}

@Composable
private fun MediaCacheStatusCard(
    mediaState: MediaPillState,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onOpenApp: () -> Unit,
    onUnpin: () -> Unit
) {
    val glow = remember(mediaState.dominantColorArgb) { Color(mediaState.dominantColorArgb) }
    val safeBitmap = remember(mediaState.albumArt) {
        val bmp = mediaState.albumArt
        if (bmp != null && !runCatching { bmp.isRecycled }.getOrDefault(true)) {
            runCatching { bmp.asImageBitmap() }.getOrNull()
        } else {
            null
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = SurfaceElevated,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (mediaState.hasMedia) glow.copy(alpha = 0.35f) else SurfaceBorder,
                shape = RoundedCornerShape(20.dp)
            )
    ) {
        if (!mediaState.hasMedia) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceCard),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = TextTertiary
                    )
                }
                Column {
                    Text(
                        text = "No cached session yet",
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Start playing audio in Brave or any media app. Pausing keeps controls pinned here.",
                        color = TextSecondary,
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp
                    )
                }
            }
            return@Surface
        }

        Column(
            modifier = Modifier
                .background(
                    Brush.horizontalGradient(
                        listOf(glow.copy(alpha = 0.14f), Color.Transparent)
                    )
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (safeBitmap != null) {
                    Image(
                        bitmap = safeBitmap,
                        contentDescription = "Album art",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(glow.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = glow
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (mediaState.isPinnedFromCache) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = "Pinned",
                                tint = glow,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                        Text(
                            text = mediaState.displayTitle,
                            color = TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = mediaState.displayArtist,
                        color = TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = mediaState.statusHint
                            ?: if (mediaState.isPlaying) "Playing • Live session" else "Paused • Cached",
                        color = if (mediaState.isPinnedFromCache) glow else TextTertiary,
                        fontSize = 10.5.sp
                    )
                }

                IconButton(onClick = onUnpin, modifier = Modifier.size(30.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Unpin",
                        tint = TextTertiary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(onClick = onOpenApp) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Open ${mediaState.appLabel.ifBlank { "App" }}",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onPrevious) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = TextPrimary)
                    }
                    Surface(
                        onClick = onPlayPause,
                        shape = CircleShape,
                        color = Color.White,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (mediaState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (mediaState.isPlaying) "Pause" else "Play",
                                tint = Color.Black,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    IconButton(onClick = onNext) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = TextPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusBadge(label: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.14f),
        modifier = Modifier.border(1.dp, color.copy(alpha = 0.4f), RoundedCornerShape(999.dp))
    ) {
        Text(
            text = label,
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
