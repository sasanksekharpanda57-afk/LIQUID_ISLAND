package com.liquidisland.app.ui.overlay

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liquidisland.app.data.MediaPillState
import com.liquidisland.app.data.PillConfig

/**
 * Interactive expansion mode for the Dynamic Island pill.
 */
enum class IslandMode {
    COMPACT,
    EXPANDED,
    EXTENDED
}

/**
 * Cutout-aware Dynamic Island composable with Jetpack Compose spring physics,
 * tap-to-expand, long-press-to-extend, album art Palette glow, and persistent
 * cached media controls (Brave Browser fix).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DynamicIslandOverlay(
    config: PillConfig,
    mediaState: MediaPillState,
    mode: IslandMode,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onOpenApp: () -> Unit,
    onUnpin: () -> Unit,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val glowColor = remember(mediaState.dominantColorArgb) {
        Color(mediaState.dominantColorArgb)
    }

    val targetWidth = when (mode) {
        IslandMode.COMPACT -> config.widthDp.dp
        IslandMode.EXPANDED -> 320.dp
        IslandMode.EXTENDED -> 332.dp
    }
    val targetHeight = when (mode) {
        IslandMode.COMPACT -> config.heightDp.dp
        IslandMode.EXPANDED -> 132.dp
        IslandMode.EXTENDED -> 182.dp
    }
    val targetCorner = when (mode) {
        IslandMode.COMPACT -> config.cornerRadiusDp.dp
        IslandMode.EXPANDED -> 30.dp
        IslandMode.EXTENDED -> 34.dp
    }

    val springSpecDp = spring<androidx.compose.ui.unit.Dp>(
        dampingRatio = 0.68f,
        stiffness = Spring.StiffnessMediumLow
    )
    val animatedWidth by animateDpAsState(targetValue = targetWidth, animationSpec = springSpecDp, label = "islandW")
    val animatedHeight by animateDpAsState(targetValue = targetHeight, animationSpec = springSpecDp, label = "islandH")
    val animatedCorner by animateDpAsState(targetValue = targetCorner, animationSpec = springSpecDp, label = "islandR")

    val glowAlpha by animateFloatAsState(
        targetValue = when {
            !mediaState.hasMedia -> 0f
            mode == IslandMode.COMPACT && mediaState.isPlaying -> 0.48f
            mode == IslandMode.COMPACT && mediaState.isPinnedFromCache -> 0.25f
            mode != IslandMode.COMPACT -> 0.55f
            else -> 0.16f
        },
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "glowAlpha"
    )

    val shape = RoundedCornerShape(animatedCorner)
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .shadow(
                elevation = if (mode == IslandMode.COMPACT) 4.dp else 18.dp,
                shape = shape,
                ambientColor = glowColor.copy(alpha = glowAlpha),
                spotColor = glowColor.copy(alpha = glowAlpha)
            )
            .size(width = animatedWidth, height = animatedHeight)
            .clip(shape)
            .background(Color.Black)
            .border(
                width = if (mode == IslandMode.COMPACT && !mediaState.hasMedia) 0.5.dp else 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        glowColor.copy(alpha = if (mediaState.hasMedia) glowAlpha * 0.9f else 0.12f),
                        Color.White.copy(alpha = if (mode == IslandMode.COMPACT) 0.08f else 0.14f),
                        glowColor.copy(alpha = if (mediaState.hasMedia) glowAlpha * 0.45f else 0.08f)
                    )
                ),
                shape = shape
            )
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onTap,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongPress()
                }
            )
    ) {
        // Subtle radial ambient glow behind the pure black pill surface
        if (mediaState.hasMedia && glowAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                glowColor.copy(alpha = if (mode == IslandMode.COMPACT) glowAlpha * 0.30f else glowAlpha * 0.24f),
                                Color.Transparent
                            )
                        )
                    )
            )
        }

        AnimatedContent(
            targetState = mode,
            transitionSpec = {
                fadeIn(animationSpec = tween(180)) togetherWith fadeOut(animationSpec = tween(120))
            },
            label = "islandContent"
        ) { activeMode ->
            when (activeMode) {
                IslandMode.COMPACT -> CompactPillContent(
                    mediaState = mediaState,
                    glowColor = glowColor
                )

                IslandMode.EXPANDED -> ExpandedMediaContent(
                    mediaState = mediaState,
                    glowColor = glowColor,
                    extended = false,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onOpenApp = onOpenApp,
                    onUnpin = onUnpin,
                    onCollapse = onCollapse
                )

                IslandMode.EXTENDED -> ExpandedMediaContent(
                    mediaState = mediaState,
                    glowColor = glowColor,
                    extended = true,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onOpenApp = onOpenApp,
                    onUnpin = onUnpin,
                    onCollapse = onCollapse
                )
            }
        }
    }
}

@Composable
private fun CompactPillContent(
    mediaState: MediaPillState,
    glowColor: Color
) {
    if (!mediaState.hasMedia) {
        Box(modifier = Modifier.fillMaxSize())
        return
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        AlbumArtThumbnail(
            mediaState = mediaState,
            sizeDp = 20,
            cornerDp = 6,
            glowColor = glowColor
        )

        Spacer(modifier = Modifier.width(6.dp))

        if (mediaState.isPlaying) {
            MiniEqualizerBars(color = glowColor)
        } else if (mediaState.isPinnedFromCache) {
            Icon(
                imageVector = Icons.Rounded.PushPin,
                contentDescription = "Pinned media",
                tint = glowColor.copy(alpha = 0.85f),
                modifier = Modifier.size(12.dp)
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = "Paused media",
                tint = Color.White.copy(alpha = 0.55f),
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

@Composable
private fun ExpandedMediaContent(
    mediaState: MediaPillState,
    glowColor: Color,
    extended: Boolean,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onOpenApp: () -> Unit,
    onUnpin: () -> Unit,
    onCollapse: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        if (!mediaState.hasMedia) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.08f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.65f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Liquid Island Ready",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Play media to pin controls here",
                            color = Color.White.copy(alpha = 0.55f),
                            fontSize = 11.sp
                        )
                    }
                }
                IconButton(
                    onClick = onCollapse,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Collapse",
                        tint = Color.White.copy(alpha = 0.7f)
                    )
                }
            }
            return@Column
        }

        // Top metadata row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AlbumArtThumbnail(
                mediaState = mediaState,
                sizeDp = 46,
                cornerDp = 12,
                glowColor = glowColor
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = mediaState.displayTitle,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = mediaState.displayArtist,
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (mediaState.isPinnedFromCache || !mediaState.statusHint.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = mediaState.statusHint ?: "Pinned • Cached session",
                        color = glowColor.copy(alpha = 0.9f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (mediaState.isPlaying) {
                MiniEqualizerBars(color = glowColor, barHeightMax = 16)
            } else {
                IconButton(
                    onClick = onCollapse,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Collapse",
                        tint = Color.White.copy(alpha = 0.55f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Transport controls row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onPrevious, modifier = Modifier.size(40.dp)) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = "Previous",
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }

            Surface(
                onClick = onPlayPause,
                shape = CircleShape,
                color = if (mediaState.isPlaying) glowColor.copy(alpha = 0.24f) else Color.White,
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (mediaState.isResuming) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = if (mediaState.isPlaying) Color.White else Color.Black
                        )
                    } else {
                        Icon(
                            imageVector = if (mediaState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (mediaState.isPlaying) "Pause" else "Play",
                            tint = if (mediaState.isPlaying) Color.White else Color.Black,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            IconButton(onClick = onNext, modifier = Modifier.size(40.dp)) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next",
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        // Extended actions row (shown on long-press)
        if (extended) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onOpenApp,
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.10f),
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Open ${mediaState.appLabel.ifBlank { "App" }}",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    onClick = onUnpin,
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.08f),
                    modifier = Modifier.height(34.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Unpin",
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Unpin",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumArtThumbnail(
    mediaState: MediaPillState,
    sizeDp: Int,
    cornerDp: Int,
    glowColor: Color
) {
    val safeImageBitmap = remember(mediaState.albumArt) {
        val bmp = mediaState.albumArt
        if (bmp != null && !runCatching { bmp.isRecycled }.getOrDefault(true)) {
            runCatching { bmp.asImageBitmap() }.getOrNull()
        } else {
            null
        }
    }

    val shape = RoundedCornerShape(cornerDp.dp)
    if (safeImageBitmap != null) {
        Image(
            bitmap = safeImageBitmap,
            contentDescription = "Album art",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(shape)
        )
    } else {
        Box(
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(shape)
                .background(glowColor.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = glowColor,
                modifier = Modifier.size((sizeDp * 0.55f).dp)
            )
        }
    }
}

@Composable
private fun MiniEqualizerBars(
    color: Color,
    barHeightMax: Int = 12
) {
    val infinite = rememberInfiniteTransition(label = "eq")
    val b1 by infinite.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq1"
    )
    val b2 by infinite.animateFloat(
        initialValue = 0.85f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(tween(340, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq2"
    )
    val b3 by infinite.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(500, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq3"
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(barHeightMax.dp)
    ) {
        listOf(b1, b2, b3).forEach { fraction ->
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height((barHeightMax * fraction).dp.coerceAtLeast(3.dp))
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}
