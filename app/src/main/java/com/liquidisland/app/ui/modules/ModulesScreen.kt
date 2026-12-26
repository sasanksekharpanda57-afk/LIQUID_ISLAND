package com.liquidisland.app.ui.modules

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Downloading
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.NoteAlt
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Splitscreen
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liquidisland.app.data.AppDockSource
import com.liquidisland.app.data.DoubleTapAction
import com.liquidisland.app.data.EdgeSwipeMode
import com.liquidisland.app.data.VisualMode
import com.liquidisland.app.modules.EssentialSpaceHelper
import com.liquidisland.app.modules.QuickActionsManager
import com.liquidisland.app.ui.theme.AccentAmber
import com.liquidisland.app.ui.theme.AccentCyan
import com.liquidisland.app.ui.theme.AccentEmerald
import com.liquidisland.app.ui.theme.ObsidianBackground
import com.liquidisland.app.ui.theme.SurfaceBorder
import com.liquidisland.app.ui.theme.SurfaceCard
import com.liquidisland.app.ui.theme.SurfaceElevated
import com.liquidisland.app.ui.theme.TextPrimary
import com.liquidisland.app.ui.theme.TextSecondary
import com.liquidisland.app.ui.theme.TextTertiary
import com.liquidisland.app.util.PermissionUtils

@Composable
fun ModulesScreen(
    viewModel: ModulesViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    val permissions by viewModel.permissions.collectAsState()
    val reminders by viewModel.reminders.collectAsState()
    val installedApps by viewModel.installedApps.collectAsState()

    var showUpiPicker by remember { mutableStateOf(false) }
    var showPinnedPicker by remember { mutableStateOf(false) }

    val mediaPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { viewModel.refreshPermissions() }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { viewModel.refreshPermissions() }

    LaunchedEffect(Unit) {
        viewModel.refreshPermissions()
    }

    val upiPresets = remember(context) { QuickActionsManager.getInstalledUpiPresets(context) }
    val resolvedUpiLabel = remember(settings.upiPackageName, installedApps, upiPresets) {
        val pkg = settings.upiPackageName
        when {
            pkg.isBlank() -> upiPresets.firstOrNull()?.label?.let { "Auto ($it)" } ?: "Auto-detect"
            else -> upiPresets.firstOrNull { it.packageName == pkg }?.label
                ?: installedApps.firstOrNull { it.packageName == pkg }?.label
                ?: pkg.substringAfterLast('.')
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBackground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column {
            Text(
                text = "Modules & Settings",
                color = TextPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Toggle any feature ON/OFF independently • 100% offline",
                color = TextSecondary,
                fontSize = 12.sp
            )
        }

        // Section 0: Visual Mode (Liquid Glass / Frosted Lite / Solid AMOLED)
        SectionLabel("VISUAL MODE")
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = SurfaceElevated,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, AccentCyan.copy(alpha = 0.25f), RoundedCornerShape(18.dp))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = AccentCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Island Surface Style",
                        color = TextPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                VisualMode.entries.forEach { modeOption ->
                    val selected = settings.visualMode == modeOption
                    Surface(
                        onClick = { viewModel.setVisualMode(modeOption) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) AccentCyan.copy(alpha = 0.16f) else SurfaceCard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                width = 1.dp,
                                color = if (selected) AccentCyan.copy(alpha = 0.65f) else SurfaceBorder,
                                shape = RoundedCornerShape(12.dp)
                            )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = modeOption.label,
                                    color = if (selected) AccentCyan else TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = modeOption.subtitle,
                                    color = TextSecondary,
                                    fontSize = 10.5.sp,
                                    lineHeight = 14.sp
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    tint = AccentCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Section 1: Drop Shelf & Clipboard
        SectionLabel("SHELF & CLIPBOARD")
        ModuleToggleCard(
            icon = Icons.Rounded.PhotoLibrary,
            title = "Screenshot Drop Shelf",
            subtitle = "Caches last 4 screenshots with drag-and-drop, Copy & Share.",
            checked = settings.screenshotShelfEnabled,
            accent = AccentCyan,
            onCheckedChange = { enabled ->
                viewModel.updateSettings { it.copy(screenshotShelfEnabled = enabled) }
                if (enabled && !permissions.mediaImagesGranted) {
                    mediaPermissionLauncher.launch(PermissionUtils.mediaImagesPermissionName())
                }
            },
            actionLabel = if (!permissions.mediaImagesGranted) "Grant Photos" else null,
            onActionClick = { mediaPermissionLauncher.launch(PermissionUtils.mediaImagesPermissionName()) }
        )
        ModuleToggleCard(
            icon = Icons.Rounded.ContentPaste,
            title = "Clipboard Catcher",
            subtitle = "Keeps the last 3 copied text snippets for 1-tap re-copying.",
            checked = settings.clipboardCatcherEnabled,
            accent = AccentCyan,
            onCheckedChange = { enabled ->
                viewModel.updateSettings { it.copy(clipboardCatcherEnabled = enabled) }
            }
        )

        // Section 2: Essential Space Bridge
        SectionLabel("ESSENTIAL SPACE BRIDGE")
        ModuleToggleCard(
            icon = Icons.Rounded.NoteAlt,
            title = "Quick-Reminder Bridge",
            subtitle = "Local note input inside the island + 1-tap Share to Essential Space.",
            checked = settings.essentialBridgeEnabled,
            accent = AccentCyan,
            onCheckedChange = { enabled ->
                viewModel.updateSettings { it.copy(essentialBridgeEnabled = enabled) }
            },
            actionLabel = "Open Essential",
            onActionClick = { EssentialSpaceHelper.launchEssentialSpace(context) }
        )

        if (reminders.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = SurfaceElevated,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, SurfaceBorder, RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Saved Reminders (${reminders.size})",
                        color = TextPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    reminders.take(5).forEach { note ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(SurfaceCard)
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = note.text,
                                color = TextPrimary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { EssentialSpaceHelper.shareTextToEssentialSpace(context, note.text) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = "Share", tint = AccentCyan, modifier = Modifier.size(15.dp))
                            }
                            IconButton(
                                onClick = { viewModel.deleteReminder(note.id) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = TextTertiary, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }
        }

        // Section 3: App Dock & Quick Actions
        SectionLabel("APP DOCK & QUICK ACTIONS")
        ModuleToggleCard(
            icon = Icons.Rounded.Apps,
            title = "Swipe App Dock",
            subtitle = "Horizontal swipe tab showing pinned favorites or recent apps.",
            checked = settings.appDockEnabled,
            accent = AccentCyan,
            onCheckedChange = { enabled ->
                viewModel.updateSettings { it.copy(appDockEnabled = enabled) }
            }
        )
        if (settings.appDockEnabled) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = SurfaceElevated,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, SurfaceBorder, RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppDockSource.entries.forEach { src ->
                            val selected = settings.appDockSource == src
                            ChipOption(
                                label = src.label,
                                selected = selected,
                                onClick = { viewModel.setAppDockSource(src) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                viewModel.loadInstalledAppsIfNeeded()
                                showPinnedPicker = true
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Pinned (${settings.pinnedPackages.size})", color = TextPrimary, fontSize = 12.sp)
                        }
                        if (settings.appDockSource == AppDockSource.RECENT && !permissions.usageStatsGranted) {
                            OutlinedButton(
                                onClick = { PermissionUtils.openUsageAccessSettings(context) },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Usage Access", color = AccentAmber, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        ModuleToggleCard(
            icon = Icons.Rounded.Gesture,
            title = "Edge-Swipe Scrub",
            subtitle = "Slide along the collapsed pill to scrub Brightness or Volume.",
            checked = settings.edgeSwipeScrubEnabled,
            accent = AccentAmber,
            onCheckedChange = { enabled ->
                viewModel.updateSettings { it.copy(edgeSwipeScrubEnabled = enabled) }
            },
            actionLabel = if (!permissions.writeSettingsGranted) "Allow Brightness" else null,
            onActionClick = { PermissionUtils.openWriteSettings(context) }
        )
        if (settings.edgeSwipeScrubEnabled) {
            GestureConfigCard(
                leftMode = settings.edgeSwipeLeftMode,
                rightMode = settings.edgeSwipeRightMode,
                doubleTapAction = settings.doubleTapAction,
                onLeftMode = viewModel::setEdgeSwipeLeft,
                onRightMode = viewModel::setEdgeSwipeRight,
                onDoubleTap = viewModel::setDoubleTapAction
            )
        }

        ModuleToggleCard(
            icon = Icons.Rounded.QrCodeScanner,
            title = "Instant UPI / QR Launcher",
            subtitle = "Target: $resolvedUpiLabel (GPay, PhonePe, Paytm, BHIM, or any app).",
            checked = settings.upiLauncherEnabled,
            accent = AccentEmerald,
            onCheckedChange = { enabled ->
                viewModel.updateSettings { it.copy(upiLauncherEnabled = enabled) }
            },
            actionLabel = "Choose App",
            onActionClick = {
                viewModel.loadInstalledAppsIfNeeded()
                showUpiPicker = true
            }
        )

        ModuleToggleCard(
            icon = Icons.Rounded.FlashlightOn,
            title = "Flashlight Beam Card",
            subtitle = "Tap-to-toggle torch with Android 13+ brightness slider when supported.",
            checked = settings.flashlightCardEnabled,
            accent = AccentAmber,
            onCheckedChange = { enabled ->
                viewModel.updateSettings { it.copy(flashlightCardEnabled = enabled) }
            }
        )

        // Section 4: Live System Animations & Smart Utilities
        SectionLabel("SYSTEM ANIMATIONS & UTILITIES")
        ModuleToggleCard(
            icon = Icons.Rounded.BluetoothConnected,
            title = "Bluetooth Connect Animation",
            subtitle = "Expanding pill with device name & battery ring when available.",
            checked = settings.bluetoothAnimEnabled,
            accent = AccentCyan,
            onCheckedChange = { enabled ->
                viewModel.updateSettings { it.copy(bluetoothAnimEnabled = enabled) }
                if (enabled && !permissions.bluetoothConnectGranted) {
                    btPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                }
            },
            actionLabel = if (!permissions.bluetoothConnectGranted) "Grant BT" else null,
            onActionClick = { btPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT) }
        )

        ModuleToggleCard(
            icon = Icons.Rounded.WifiTethering,
            title = "Hotspot Pulse Animation",
            subtitle = "Brief glowing pulse when Wi-Fi Hotspot turns on.",
            checked = settings.hotspotAnimEnabled,
            accent = AccentAmber,
            onCheckedChange = { enabled ->
                viewModel.updateSettings { it.copy(hotspotAnimEnabled = enabled) }
            }
        )

        ModuleToggleCard(
            icon = Icons.Rounded.BatteryChargingFull,
            title = "Charging Battery Ring",
            subtitle = "Live glowing battery ring when plugged in.",
            checked = settings.chargingAnimEnabled,
            accent = AccentEmerald,
            onCheckedChange = { enabled ->
                viewModel.updateSettings { it.copy(chargingAnimEnabled = enabled) }
            }
        )

        ModuleToggleCard(
            icon = Icons.Rounded.Password,
            title = "Offline OTP Catcher",
            subtitle = "100% local regex parser (zero INTERNET permission). 1-tap Copy auto-dismisses.",
            checked = settings.otpCatcherEnabled,
            accent = AccentEmerald,
            onCheckedChange = { enabled ->
                viewModel.updateSettings { it.copy(otpCatcherEnabled = enabled) }
            }
        )

        ModuleToggleCard(
            icon = Icons.Rounded.Downloading,
            title = "Live Download Progress Ring",
            subtitle = "Mirrors ongoing Brave, Play Store & Telegram notification progress bars.",
            checked = settings.downloadProgressEnabled,
            accent = AccentCyan,
            onCheckedChange = { enabled ->
                viewModel.updateSettings { it.copy(downloadProgressEnabled = enabled) }
            }
        )

        ModuleToggleCard(
            icon = Icons.Rounded.Timer,
            title = "Mini Pomodoro / Timer",
            subtitle = "Countdown presets (1m, 5m, 15m, 25m Focus) inside Quick tab.",
            checked = settings.timerEnabled,
            accent = AccentAmber,
            onCheckedChange = { enabled ->
                viewModel.updateSettings { it.copy(timerEnabled = enabled) }
            }
        )

        ModuleToggleCard(
            icon = Icons.Rounded.Splitscreen,
            title = "Split-Pill Multitasking",
            subtitle = "Shows a floating side bubble when 2+ activities run; tap bubble to swap.",
            checked = settings.splitPillEnabled,
            accent = AccentCyan,
            onCheckedChange = { enabled ->
                viewModel.updateSettings { it.copy(splitPillEnabled = enabled) }
            }
        )

        ModuleToggleCard(
            icon = Icons.Rounded.VisibilityOff,
            title = "Polite Mode",
            subtitle = "Auto-hides in landscape videos/games & masks private text while locked.",
            checked = settings.politeModeEnabled,
            accent = AccentAmber,
            onCheckedChange = { enabled ->
                viewModel.updateSettings { it.copy(politeModeEnabled = enabled) }
            }
        )

        Spacer(modifier = Modifier.height(12.dp))
    }

    if (showUpiPicker) {
        AppPickerDialog(
            title = "Choose UPI / QR Scanner App",
            subtitle = "Pick GPay, PhonePe, Paytm, BHIM, or any installed app.",
            apps = installedApps,
            selectedPackages = if (settings.upiPackageName.isNotBlank()) setOf(settings.upiPackageName) else emptySet(),
            multiSelect = false,
            onToggle = { pkg ->
                viewModel.setUpiPackage(pkg)
                showUpiPicker = false
            },
            onDismiss = { showUpiPicker = false },
            onAuto = {
                viewModel.setUpiPackage("")
                showUpiPicker = false
            }
        )
    }

    if (showPinnedPicker) {
        AppPickerDialog(
            title = "Pin Favorite Apps (max 6)",
            subtitle = "Shown when you horizontally swipe to the App Dock tab.",
            apps = installedApps,
            selectedPackages = settings.pinnedPackages.toSet(),
            multiSelect = true,
            onToggle = viewModel::togglePinnedPackage,
            onDismiss = { showPinnedPicker = false },
            onAuto = null
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        color = TextTertiary,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.sp,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp)
    )
}

@Composable
private fun ModuleToggleCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    accent: Color,
    onCheckedChange: (Boolean) -> Unit,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SurfaceElevated,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (checked) accent.copy(alpha = 0.25f) else SurfaceBorder,
                shape = RoundedCornerShape(18.dp)
            )
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(if (checked) accent.copy(alpha = 0.14f) else SurfaceCard),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (checked) accent else TextTertiary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = TextPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = subtitle,
                        color = TextSecondary,
                        fontSize = 11.sp,
                        lineHeight = 14.5.sp
                    )
                }
                Switch(
                    checked = checked,
                    onCheckedChange = onCheckedChange,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFF00141F),
                        checkedTrackColor = accent
                    )
                )
            }
            if (!actionLabel.isNullOrBlank() && onActionClick != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onActionClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(actionLabel, color = accent, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun GestureConfigCard(
    leftMode: EdgeSwipeMode,
    rightMode: EdgeSwipeMode,
    doubleTapAction: DoubleTapAction,
    onLeftMode: (EdgeSwipeMode) -> Unit,
    onRightMode: (EdgeSwipeMode) -> Unit,
    onDoubleTap: (DoubleTapAction) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SurfaceElevated,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, SurfaceBorder, RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Swipe Left", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                EdgeSwipeMode.entries.forEach { mode ->
                    ChipOption(label = mode.label, selected = leftMode == mode) { onLeftMode(mode) }
                }
            }
            Text("Swipe Right", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                EdgeSwipeMode.entries.forEach { mode ->
                    ChipOption(label = mode.label, selected = rightMode == mode) { onRightMode(mode) }
                }
            }
            Text("Double-Tap Pill", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DoubleTapAction.entries.forEach { action ->
                    ChipOption(label = action.label, selected = doubleTapAction == action) { onDoubleTap(action) }
                }
            }
        }
    }
}

@Composable
private fun ChipOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (selected) AccentCyan.copy(alpha = 0.2f) else SurfaceCard,
        modifier = Modifier.border(
            1.dp,
            if (selected) AccentCyan.copy(alpha = 0.6f) else SurfaceBorder,
            RoundedCornerShape(999.dp)
        )
    ) {
        Text(
            text = label,
            color = if (selected) AccentCyan else TextSecondary,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun AppPickerDialog(
    title: String,
    subtitle: String,
    apps: List<com.liquidisland.app.modules.DockAppInfo>,
    selectedPackages: Set<String>,
    multiSelect: Boolean,
    onToggle: (String) -> Unit,
    onDismiss: () -> Unit,
    onAuto: (() -> Unit)?
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevated,
        title = {
            Column {
                Text(title, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(subtitle, color = TextSecondary, fontSize = 11.5.sp)
            }
        },
        text = {
            if (apps.isEmpty()) {
                Text("Loading installed apps…", color = TextSecondary, fontSize = 13.sp)
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(apps, key = { it.packageName }) { app ->
                        val selected = app.packageName in selectedPackages
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) AccentCyan.copy(alpha = 0.14f) else SurfaceCard)
                                .clickable { onToggle(app.packageName) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(app.label, color = TextPrimary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(app.packageName, color = TextTertiary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (selected) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            if (onAuto != null) {
                TextButton(onClick = onAuto) {
                    Text("Auto-detect", color = AccentCyan)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(if (multiSelect) "Done" else "Close", color = TextPrimary)
            }
        }
    )
}
