package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Train
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.AudioMeterState
import com.example.data.LINE_INFO
import com.example.data.OutputLanguage
import com.example.data.TextScalePreset
import com.example.data.TravelDirection
import com.example.ui.theme.LocalPinkLineColors
import kotlinx.coroutines.flow.StateFlow

/**
 * Top Pune Metro Line 3 (Pink Line) header banner featuring custom viaduct artwork
 * and quick-access accessibility controls (Text Size, High Contrast, Dark Mode).
 */
@Composable
fun PinkLineHeaderBanner(
    textScale: TextScalePreset,
    highContrast: Boolean,
    darkTheme: Boolean,
    onCycleTextScale: () -> Unit,
    onToggleHighContrast: () -> Unit,
    onToggleDarkTheme: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extraColors = LocalPinkLineColors.current

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp)),
        shape = RoundedCornerShape(22.dp),
        border = if (extraColors.highContrastBorderWidth) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.outline)
        } else {
            null
        },
        tonalElevation = 4.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(152.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_pink_line_banner_1796451260486),
                contentDescription = "Pune Metro Pink Line elevated viaduct artwork",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                extraColors.headerScrimTop,
                                extraColors.headerScrimBottom
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.testTag("line_badge_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Train,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "LINE 3 • ${LINE_INFO.openStations}/${LINE_INFO.totalStations} OPEN",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                maxLines = 1
                            )
                        }
                    }

                    // Compact Accessibility Controls (Text Size, High Contrast, Dark Mode)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HeaderAccessibilityButton(
                            label = textScale.label,
                            icon = Icons.Filled.FormatSize,
                            contentDescription = "Change text size, current ${textScale.label}",
                            active = textScale != TextScalePreset.STANDARD,
                            testTag = "text_size_toggle_button",
                            onClick = onCycleTextScale
                        )
                        HeaderAccessibilityButton(
                            label = null,
                            icon = Icons.Filled.Contrast,
                            contentDescription = if (highContrast) "Disable high contrast mode" else "Enable high contrast mode",
                            active = highContrast,
                            testTag = "high_contrast_toggle_button",
                            onClick = onToggleHighContrast
                        )
                        HeaderAccessibilityButton(
                            label = null,
                            icon = if (darkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                            contentDescription = if (darkTheme) "Switch to light mode" else "Switch to dark mode",
                            active = darkTheme,
                            testTag = "dark_mode_toggle_button",
                            onClick = onToggleDarkTheme
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = stringResource(R.string.header_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.header_tagline),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.9f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun HeaderAccessibilityButton(
    label: String?,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (active) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.42f),
        border = BorderStroke(
            width = 1.dp,
            color = if (active) Color.White else Color.White.copy(alpha = 0.35f)
        ),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
            if (label != null) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White
                )
            }
        }
    }
}

/**
 * Compact control deck for language selection, direction selection, Start/Stop listening,
 * Demo mode, live audio meter, and privacy + status notices.
 */
@Composable
fun ListeningControlDeck(
    selectedLanguage: OutputLanguage,
    direction: TravelDirection,
    isListening: Boolean,
    isDemoRunning: Boolean,
    isProcessingChunk: Boolean,
    queuedChunkCount: Int,
    offlineBufferedCount: Int,
    isOnline: Boolean,
    isRetranslating: Boolean,
    isFirebaseAiConnected: Boolean,
    audioMeterFlow: kotlinx.coroutines.flow.StateFlow<AudioMeterState>,
    permissionDeniedMessage: String?,
    connectionIssueMessage: String?,
    statusBannerMessage: String?,
    onSelectLanguage: (OutputLanguage) -> Unit,
    onSelectDirection: (TravelDirection) -> Unit,
    onStartListeningClick: () -> Unit,
    onStopListeningClick: () -> Unit,
    onToggleDemoMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extraColors = LocalPinkLineColors.current

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (extraColors.highContrastBorderWidth) 2.dp else 1.dp,
            color = MaterialTheme.colorScheme.outline
        ),
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Output Language Selector (8 languages, remembers selection)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "TRANSLATE TO",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isRetranslating) {
                        Text(
                            text = "Translating feed...",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(end = 4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("language_selector_row")
                ) {
                    items(OutputLanguage.entries, key = { it.code }) { language ->
                        val selected = language == selectedLanguage
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectLanguage(language) },
                            label = {
                                Text(
                                    text = language.nativeLabel,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = MaterialTheme.colorScheme.outline,
                                selectedBorderColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("language_chip_${language.code}")
                        )
                    }
                }
            }

            // 2. Travel Direction Selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "DIRECTION",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TravelDirection.entries.forEach { dir ->
                        val selected = dir == direction
                        Surface(
                            onClick = { onSelectDirection(dir) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            },
                            border = BorderStroke(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outline
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("direction_${dir.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    tint = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = dir.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // 3. Large Primary Start Listening / Stop + Demo Mode buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = if (isListening) onStopListeningClick else onStartListeningClick,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isListening) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        contentColor = if (isListening) {
                            MaterialTheme.colorScheme.onError
                        } else {
                            MaterialTheme.colorScheme.onPrimary
                        }
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    modifier = Modifier
                        .weight(1.45f)
                        .height(56.dp)
                        .testTag(if (isListening) "stop_listening_button" else "start_listening_button")
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Filled.Stop else Icons.Filled.Mic,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            if (isListening) R.string.stop_listening else R.string.start_listening
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = onToggleDemoMode,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        width = if (isDemoRunning) 2.dp else 1.dp,
                        color = MaterialTheme.colorScheme.primary
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isDemoRunning) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            Color.Transparent
                        },
                        contentColor = MaterialTheme.colorScheme.primary
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                        .testTag("demo_mode_button")
                ) {
                    Icon(
                        imageVector = if (isDemoRunning) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = stringResource(
                            if (isDemoRunning) R.string.stop_demo else R.string.demo_mode
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // 4. Isolated Live Audio Level Meter (collects its own flow so parent never recomposes)
            AnimatedVisibility(visible = isListening || isDemoRunning) {
                LiveAudioMeterRow(
                    audioMeterFlow = audioMeterFlow,
                    isDemo = isDemoRunning,
                    isProcessing = isProcessingChunk,
                    queuedCount = queuedChunkCount
                )
            }

            // 5. Permission denied friendly notice
            AnimatedVisibility(visible = permissionDeniedMessage != null) {
                permissionDeniedMessage?.let { msg ->
                    StatusNoticeStrip(
                        icon = Icons.Filled.MicOff,
                        text = msg,
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        borderColor = MaterialTheme.colorScheme.error,
                        testTag = "permission_denied_banner"
                    )
                }
            }

            // 6. Non-blocking connection issue or offline buffer indicator
            AnimatedVisibility(visible = connectionIssueMessage != null || !isOnline || offlineBufferedCount > 0) {
                val msg = when {
                    !isOnline && offlineBufferedCount > 0 ->
                        "Offline — $offlineBufferedCount audio chunk(s) buffered for auto-sync"
                    !isOnline ->
                        "Offline — keeping recent audio chunks until mobile signal returns"
                    else -> connectionIssueMessage.orEmpty()
                }
                StatusNoticeStrip(
                    icon = if (!isOnline) Icons.Filled.CloudOff else Icons.Filled.Warning,
                    text = msg,
                    containerColor = extraColors.safetyBg,
                    contentColor = extraColors.safetyFg,
                    borderColor = extraColors.safetyBorder,
                    testTag = "connection_issue_banner"
                )
            }

            // 7. Short in-app notice when Firebase AI Logic is not yet connected
            if (!isFirebaseAiConnected) {
                StatusNoticeStrip(
                    icon = Icons.Filled.Info,
                    text = stringResource(R.string.firebase_sample_notice),
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    borderColor = MaterialTheme.colorScheme.outline,
                    testTag = "firebase_placeholder_notice"
                )
            }

            // 8. Status & Privacy notice
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.PrivacyTip,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = statusBannerMessage ?: stringResource(R.string.privacy_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun LiveAudioMeterRow(
    audioMeterFlow: StateFlow<AudioMeterState>,
    isDemo: Boolean,
    isProcessing: Boolean,
    queuedCount: Int
) {
    val meter by audioMeterFlow.collectAsStateWithLifecycle()
    val extraColors = LocalPinkLineColors.current
    val animatedLevel by animateFloatAsState(
        targetValue = meter.normalizedLevel,
        animationSpec = tween(durationMillis = 90),
        label = "audio_level"
    )
    val barActiveColor = if (meter.isVoiceActive) extraColors.voiceActive else MaterialTheme.colorScheme.primary
    val barInactiveColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("live_audio_meter")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(if (meter.isVoiceActive) extraColors.voiceActive else MaterialTheme.colorScheme.primary)
                    )
                    Text(
                        text = when {
                            isDemo -> "DEMO AUDIO STREAM"
                            meter.isVoiceActive -> "HEARING SPEECH / PA"
                            else -> "LISTENING • NOISE FILTER ON"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isProcessing || queuedCount > 0) {
                        Icon(
                            imageVector = Icons.Filled.GraphicEq,
                            contentDescription = "Analyzing audio",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (queuedCount > 0) "Analyzing (+$queuedCount)" else "Analyzing...",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Text(
                            text = "16kHz • NS${if (meter.noiseSuppressionActive) "✓" else ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Responsive 24-bar Canvas Audio Level Meter
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
            ) {
                val barCount = 24
                val gap = 4.dp.toPx()
                val totalGap = gap * (barCount - 1)
                val barWidth = ((size.width - totalGap) / barCount).coerceAtLeast(2f)
                val activeBars = (animatedLevel * barCount).toInt().coerceIn(0, barCount)

                for (i in 0 until barCount) {
                    val fraction = (i + 1).toFloat() / barCount
                    val waveWeight = 0.45f + 0.55f * kotlin.math.sin(fraction * kotlin.math.PI).toFloat()
                    val isLit = i < activeBars
                    val barHeight = if (isLit) {
                        (size.height * (0.35f + 0.65f * waveWeight)).coerceAtMost(size.height)
                    } else {
                        size.height * 0.25f
                    }
                    val left = i * (barWidth + gap)
                    val top = (size.height - barHeight) / 2f
                    drawRoundRect(
                        color = if (isLit) barActiveColor else barInactiveColor,
                        topLeft = Offset(left, top),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                    )
                }
            }

            if (meter.livePartialCaption.isNotBlank()) {
                Text(
                    text = "Hearing: \"${meter.livePartialCaption}\"",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("live_partial_caption")
                )
            }
        }
    }
}

@Composable
private fun StatusNoticeStrip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.7f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
