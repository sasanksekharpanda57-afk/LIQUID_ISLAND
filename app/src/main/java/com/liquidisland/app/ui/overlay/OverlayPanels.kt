package com.liquidisland.app.ui.overlay

import android.widget.ImageView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.liquidisland.app.data.ModuleSettings
import com.liquidisland.app.data.QuickReminder
import com.liquidisland.app.modules.ClipboardCatcherManager
import com.liquidisland.app.modules.DockAppInfo
import com.liquidisland.app.modules.DownloadProgressState
import com.liquidisland.app.modules.EssentialSpaceHelper
import com.liquidisland.app.modules.FlashlightState
import com.liquidisland.app.modules.PoliteModeMonitor
import com.liquidisland.app.modules.ScreenshotShelfManager
import com.liquidisland.app.modules.ShelfScreenshot
import com.liquidisland.app.modules.TimerState
import com.liquidisland.app.ui.theme.AccentAmber
import com.liquidisland.app.ui.theme.AccentCyan
import com.liquidisland.app.ui.theme.AccentEmerald

@Composable
fun ShelfAndClipboardPanel(
    settings: ModuleSettings,
    screenshots: List<ShelfScreenshot>,
    snippets: List<String>,
    isLocked: Boolean
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (settings.screenshotShelfEnabled) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Drop Shelf (hold to drag)",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "${screenshots.size}/4",
                    color = AccentCyan,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (screenshots.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.06f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Take a screenshot to pin it here",
                        color = Color.White.copy(alpha = 0.5f),
                        fontSize = 11.sp
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    screenshots.take(4).forEach { shot ->
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            DraggableScreenshotThumbnail(
                                item = shot,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.White.copy(alpha = 0.08f))
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    onClick = { ScreenshotShelfManager.copyToClipboard(context, shot) },
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.14f),
                                    modifier = Modifier.size(20.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = "Copy screenshot",
                                            tint = Color.White,
                                            modifier = Modifier.size(11.dp)
                                        )
                                    }
                                }
                                Surface(
                                    onClick = { ScreenshotShelfManager.shareScreenshot(context, shot) },
                                    shape = CircleShape,
                                    color = AccentCyan.copy(alpha = 0.24f),
                                    modifier = Modifier.size(20.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Share,
                                            contentDescription = "Share screenshot",
                                            tint = AccentCyan,
                                            modifier = Modifier.size(11.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (settings.clipboardCatcherEnabled) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Clipboard (last 3)",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium
                )
                Surface(
                    onClick = { ClipboardCatcherManager.captureCurrentClipboard(context) },
                    shape = RoundedCornerShape(8.dp),
                    color = Color.White.copy(alpha = 0.1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentPaste,
                            contentDescription = "Capture clipboard",
                            tint = AccentCyan,
                            modifier = Modifier.size(10.dp)
                        )
                        Text("Catch", color = AccentCyan, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (snippets.isEmpty()) {
                Text(
                    text = "No text copied yet",
                    color = Color.White.copy(alpha = 0.45f),
                    fontSize = 10.sp
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    snippets.take(3).forEach { raw ->
                        val display = if (settings.politeModeEnabled && isLocked) {
                            "••••"
                        } else {
                            raw
                        }
                        Surface(
                            onClick = {
                                if (!(settings.politeModeEnabled && isLocked)) {
                                    ClipboardCatcherManager.copySnippet(context, raw)
                                }
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = Color.White.copy(alpha = 0.09f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = display,
                                color = Color.White.copy(alpha = 0.9f),
                                fontSize = 9.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DraggableScreenshotThumbnail(
    item: ShelfScreenshot,
    modifier: Modifier = Modifier
) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            ImageView(ctx).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                contentDescription = item.displayName
                isLongClickable = true
                setOnLongClickListener { view ->
                    ScreenshotShelfManager.startGlobalDrag(view, item)
                }
                setOnClickListener {
                    ScreenshotShelfManager.shareScreenshot(ctx, item)
                }
            }
        },
        update = { imageView ->
            val bmp = item.thumbnail
            if (bmp != null && !runCatching { bmp.isRecycled }.getOrDefault(true)) {
                imageView.setImageBitmap(bmp)
            } else {
                imageView.setImageDrawable(null)
            }
            imageView.setOnLongClickListener { view ->
                ScreenshotShelfManager.startGlobalDrag(view, item)
            }
        }
    )
}

@Composable
fun EssentialReminderPanel(
    reminders: List<QuickReminder>,
    politeModeEnabled: Boolean,
    isLocked: Boolean,
    onSaveReminder: (String, Boolean) -> Unit,
    onDeleteReminder: (String) -> Unit,
    onInputFocusChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    var draft by remember { mutableStateOf("") }
    val focusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    val essentialInstalled = remember(context) {
        EssentialSpaceHelper.findEssentialSpacePackage(context) != null
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Quick Reminder",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Surface(
                onClick = {
                    onInputFocusChanged(false)
                    EssentialSpaceHelper.launchEssentialSpace(context)
                },
                shape = RoundedCornerShape(8.dp),
                color = AccentCyan.copy(alpha = 0.16f)
            ) {
                Text(
                    text = if (essentialInstalled) "Open Essential" else "Share Sheet",
                    color = AccentCyan,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        if (politeModeEnabled && isLocked) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(16.dp))
                Text("Unlock device to view or add notes", color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
            }
            return@Column
        }

        // Input row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.10f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                    .clickable {
                        // Immediately tell OverlayService to clear FLAG_NOT_FOCUSABLE before requesting focus
                        onInputFocusChanged(true)
                        runCatching { focusRequester.requestFocus() }
                    }
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (draft.isEmpty()) {
                    Text(
                        text = "Note or reminder…",
                        color = Color.White.copy(alpha = 0.42f),
                        fontSize = 11.sp
                    )
                }
                BasicTextField(
                    value = draft,
                    onValueChange = { draft = it.take(240) },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 11.5.sp),
                    cursorBrush = SolidColor(AccentCyan),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onFocusChanged { onInputFocusChanged(it.isFocused) }
                )
            }

            Surface(
                onClick = {
                    if (draft.isNotBlank()) {
                        onSaveReminder(draft, false)
                        draft = ""
                        onInputFocusChanged(false)
                    }
                },
                shape = RoundedCornerShape(10.dp),
                color = Color.White.copy(alpha = 0.16f),
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = "Save locally", tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }

            Surface(
                onClick = {
                    val text = draft.trim()
                    if (text.isNotEmpty()) {
                        onSaveReminder(text, true)
                        onInputFocusChanged(false)
                        EssentialSpaceHelper.shareTextToEssentialSpace(context, text)
                        draft = ""
                    }
                },
                shape = RoundedCornerShape(10.dp),
                color = AccentCyan,
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send to Essential Space", tint = Color(0xFF00141F), modifier = Modifier.size(16.dp))
                }
            }
        }

        // Latest saved reminder preview
        val latest = reminders.firstOrNull()
        if (latest != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.06f))
                    .padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = latest.text,
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = "Share note",
                    tint = AccentCyan,
                    modifier = Modifier
                        .size(14.dp)
                        .clickable {
                            EssentialSpaceHelper.shareTextToEssentialSpace(context, latest.text)
                        }
                )
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Delete note",
                    tint = Color.White.copy(alpha = 0.45f),
                    modifier = Modifier
                        .size(14.dp)
                        .clickable { onDeleteReminder(latest.id) }
                )
            }
        }
    }
}

@Composable
fun AppDockPanel(
    apps: List<DockAppInfo>,
    onLaunchApp: (String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "App Dock",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Swipe for more",
                color = Color.White.copy(alpha = 0.42f),
                fontSize = 9.5.sp
            )
        }

        if (apps.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(62.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.06f)),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.Apps, contentDescription = null, tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(16.dp))
                    Text("Pin apps in Modules tab", color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp)
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                apps.take(5).forEach { app ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(54.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onLaunchApp(app.packageName) }
                            .padding(vertical = 4.dp)
                    ) {
                        val iconBmp = remember(app.icon) {
                            app.icon?.takeIf { !runCatching { it.isRecycled }.getOrDefault(true) }
                                ?.let { runCatching { it.asImageBitmap() }.getOrNull() }
                        }
                        if (iconBmp != null) {
                            Image(
                                bitmap = iconBmp,
                                contentDescription = app.label,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(11.dp))
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(AccentCyan.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = app.label.take(1).uppercase(),
                                    color = AccentCyan,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = app.label,
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 9.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun QuickActionsPanel(
    settings: ModuleSettings,
    flashlight: FlashlightState,
    timerState: TimerState,
    onToggleTorch: () -> Unit,
    onTorchLevel: (Int) -> Unit,
    onLaunchUpi: () -> Unit,
    onStartTimer: (Int, String) -> Unit,
    onToggleTimer: () -> Unit,
    onResetTimer: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Row 1: Torch + UPI Quick Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (settings.flashlightCardEnabled) {
                Surface(
                    onClick = onToggleTorch,
                    shape = RoundedCornerShape(12.dp),
                    color = if (flashlight.isOn) AccentAmber.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.09f),
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (flashlight.isOn) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                            contentDescription = "Torch",
                            tint = if (flashlight.isOn) AccentAmber else Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (flashlight.isOn) "Torch ON" else "Torch",
                            color = if (flashlight.isOn) AccentAmber else Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (settings.upiLauncherEnabled) {
                Surface(
                    onClick = onLaunchUpi,
                    shape = RoundedCornerShape(12.dp),
                    color = AccentEmerald.copy(alpha = 0.18f),
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCodeScanner,
                            contentDescription = "UPI / QR",
                            tint = AccentEmerald,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "UPI / QR",
                            color = AccentEmerald,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Optional Android 13+ variable torch brightness slider (only shown if hardware supports maxLevel > 1)
        if (settings.flashlightCardEnabled && flashlight.supportsStrengthSlider) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Beam ${flashlight.currentLevel}/${flashlight.maxLevel}",
                    color = AccentAmber.copy(alpha = 0.9f),
                    fontSize = 10.sp,
                    modifier = Modifier.width(62.dp)
                )
                Slider(
                    value = flashlight.currentLevel.toFloat(),
                    onValueChange = { onTorchLevel(it.toInt()) },
                    valueRange = 1f..flashlight.maxLevel.toFloat(),
                    steps = (flashlight.maxLevel - 2).coerceAtLeast(0),
                    colors = SliderDefaults.colors(
                        thumbColor = AccentAmber,
                        activeTrackColor = AccentAmber,
                        inactiveTrackColor = Color.White.copy(alpha = 0.14f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(22.dp)
                )
            }
        }

        // Row 2: Mini Pomodoro / Countdown Timer
        if (settings.timerEnabled) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (timerState.isActive) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Timer, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(15.dp))
                        Text(
                            text = if (timerState.isFinished) "Done!" else "${timerState.label} • ${timerState.formattedTime}",
                            color = if (timerState.isFinished) AccentEmerald else Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onToggleTimer, modifier = Modifier.size(28.dp)) {
                            Icon(
                                imageVector = if (timerState.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = "Toggle timer",
                                tint = AccentCyan,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = onResetTimer, modifier = Modifier.size(28.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Reset timer",
                                tint = Color.White.copy(alpha = 0.7f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Timer",
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TimerPresetChip("1m") { onStartTimer(60, "Timer") }
                        TimerPresetChip("5m") { onStartTimer(300, "Break") }
                        TimerPresetChip("15m") { onStartTimer(900, "Timer") }
                        TimerPresetChip("25m") { onStartTimer(1500, "Focus") }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimerPresetChip(label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = Color.White.copy(alpha = 0.11f)
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun DownloadProgressStrip(progress: DownloadProgressState) {
    if (!progress.isActive) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(AccentCyan.copy(alpha = 0.10f))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = progress.title,
                color = Color.White,
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = if (progress.indeterminate) "…" else "${progress.percent}%",
                color = AccentCyan,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold
            )
        }
        if (progress.indeterminate) {
            LinearProgressIndicator(
                color = AccentCyan,
                trackColor = Color.White.copy(alpha = 0.14f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(CircleShape)
            )
        } else {
            LinearProgressIndicator(
                progress = { progress.fraction },
                color = AccentCyan,
                trackColor = Color.White.copy(alpha = 0.14f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(CircleShape)
            )
        }
    }
}

@Composable
fun OtpBannerContent(
    code: String,
    sourceLabel: String,
    politeModeEnabled: Boolean,
    isLocked: Boolean,
    onCopyAndDismiss: () -> Unit,
    onDismiss: () -> Unit
) {
    val displayCode = PoliteModeMonitor.maskIfLocked(
        raw = code,
        politeModeEnabled = politeModeEnabled,
        lockedPlaceholder = "••••••"
    )

    Row(
        modifier = Modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (politeModeEnabled && isLocked) "OTP Detected (Locked)" else "OTP • $sourceLabel",
                color = AccentEmerald,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = displayCode,
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp
            )
        }

        if (!(politeModeEnabled && isLocked)) {
            Surface(
                onClick = onCopyAndDismiss,
                shape = RoundedCornerShape(10.dp),
                color = AccentEmerald
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Copy OTP",
                        tint = Color(0xFF002116),
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Copy",
                        color = Color(0xFF002116),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        } else {
            Surface(
                onClick = onDismiss,
                shape = RoundedCornerShape(10.dp),
                color = Color.White.copy(alpha = 0.14f)
            ) {
                Text(
                    text = "Hide",
                    color = Color.White,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}
