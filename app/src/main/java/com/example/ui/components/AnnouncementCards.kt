package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.DirectionsTransit
import androidx.compose.material.icons.filled.DoorSliding
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Train
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AnnouncementCardItem
import com.example.data.AnnouncementCategory
import com.example.data.LINE_INFO
import com.example.ui.theme.LocalPinkLineColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Single Pink Line announcement card with timestamp, category badge, large translated text,
 * optional District Court interchange & terminal notices, Read Aloud TTS action,
 * and collapsible "Show original" panel showing all merged Marathi/Hindi/English versions.
 */
@Composable
fun AnnouncementFeedCard(
    item: AnnouncementCardItem,
    isSpeaking: Boolean,
    onToggleReadAloud: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extraColors = LocalPinkLineColors.current
    var showOriginal by rememberSaveable(item.id) { mutableStateOf(false) }

    val formattedTime = remember(item.timestampMillis) {
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(item.timestampMillis))
    }

    val (cardBg, borderColor, accentColor) = when (item.category) {
        AnnouncementCategory.SAFETY -> Triple(
            extraColors.safetyBg,
            extraColors.safetyBorder,
            extraColors.safetyFg
        )
        AnnouncementCategory.DELAY_OR_DISRUPTION -> Triple(
            extraColors.disruptionBg,
            extraColors.disruptionBorder,
            extraColors.disruptionFg
        )
        else -> Triple(
            MaterialTheme.colorScheme.surface,
            MaterialTheme.colorScheme.outline,
            MaterialTheme.colorScheme.primary
        )
    }

    val borderWidth = when {
        item.category.isAlertCategory -> 2.dp
        extraColors.highContrastBorderWidth -> 2.dp
        else -> 1.dp
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("announcement_card_${item.id}"),
        shape = RoundedCornerShape(18.dp),
        color = cardBg,
        border = BorderStroke(borderWidth, borderColor),
        tonalElevation = if (item.category.isAlertCategory) 3.dp else 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top metadata row: Category pill + Demo/Sample tag + Timestamp
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (item.category.isAlertCategory) {
                            borderColor.copy(alpha = 0.18f)
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = categoryIcon(item.category),
                                contentDescription = item.category.displayLabel,
                                tint = accentColor,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = item.category.displayLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = accentColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (item.isDemo) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = "DEMO",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    } else if (item.isPlaceholderSample) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = "SAMPLE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                Text(
                    text = formattedTime,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (item.category.isAlertCategory) {
                        accentColor
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            // Large readable translated announcement body
            Text(
                text = item.translatedText,
                style = MaterialTheme.typography.bodyLarge,
                color = if (item.category.isAlertCategory) {
                    accentColor
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                fontWeight = FontWeight.SemiBold
            )

            // Station + Door Side inline pills if detected
            if (item.stationMentioned != null || item.doorSide != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item.stationMentioned?.let { station ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Train,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = station,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                    item.doorSide?.let { side ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = side.displayLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            // Pink Line Extra (b): District Court Interchange callout card
            if (item.isDistrictCourtInterchange) {
                DistrictCourtInterchangeSubCard()
            }

            // Pink Line Extra (c): Terminal station exit notice
            if (item.isTerminalAnnouncement) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = extraColors.disruptionBg,
                    border = BorderStroke(1.5.dp, extraColors.disruptionBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("terminal_notice_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Flag,
                            contentDescription = null,
                            tint = extraColors.disruptionFg,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.terminal_station_notice),
                            style = MaterialTheme.typography.titleSmall,
                            color = extraColors.disruptionFg,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            HorizontalDivider(color = borderColor.copy(alpha = 0.35f))

            // Action row: Read Aloud (TTS) + Collapsible Show Original
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onToggleReadAloud,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("read_aloud_button_${item.id}")
                ) {
                    Icon(
                        imageVector = if (isSpeaking) Icons.Filled.StopCircle else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = null,
                        tint = if (isSpeaking) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(
                            if (isSpeaking) R.string.stop_reading else R.string.read_aloud
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isSpeaking) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                }

                val versionCount = item.originalVersions.size
                TextButton(
                    onClick = { showOriginal = !showOriginal },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("toggle_original_button_${item.id}")
                ) {
                    Text(
                        text = if (showOriginal) {
                            stringResource(R.string.hide_original)
                        } else if (versionCount > 1) {
                            "${stringResource(R.string.show_original)} ($versionCount)"
                        } else {
                            stringResource(R.string.show_original)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = if (showOriginal) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Collapsible Original-Language Versions (Marathi / Hindi / English merged back-to-back)
            AnimatedVisibility(visible = showOriginal) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("original_transcripts_panel_${item.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item.originalVersions.forEachIndexed { idx, version ->
                            if (idx > 0) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = version.language.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = version.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DistrictCourtInterchangeSubCard() {
    val extraColors = LocalPinkLineColors.current

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = extraColors.interchangeBg,
        border = BorderStroke(1.5.dp, extraColors.line1Purple),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("district_court_interchange_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.SwapHoriz,
                    contentDescription = "Metro interchange",
                    tint = extraColors.line1Purple,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.district_court_interchange_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LineTransferPill(
                    label = "Line 1 • Purple (PCMC–Swargate)",
                    accentColor = extraColors.line1Purple
                )
                LineTransferPill(
                    label = "Line 2 • Aqua (Vanaz–Ramwadi)",
                    accentColor = extraColors.line2Aqua
                )
            }
        }
    }
}

@Composable
private fun LineTransferPill(label: String, accentColor: Color) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = accentColor.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.6f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

/**
 * Friendly, informative empty state shown before the first PA announcement is captured.
 */
@Composable
fun PinkLineEmptyFeedState(
    isListening: Boolean,
    onTryDemoClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extraColors = LocalPinkLineColors.current

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("empty_feed_state"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (extraColors.highContrastBorderWidth) 2.dp else 1.dp,
            color = MaterialTheme.colorScheme.outline
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(56.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Campaign,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(14.dp)
                )
            }

            Text(
                text = if (isListening) {
                    "Listening for official PA announcements"
                } else {
                    "Ready for your Pink Line ride"
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = if (isListening) {
                    "Ignoring chatter, music, and train rumble. Marathi, Hindi, and English PA repeats will merge automatically into one card."
                } else {
                    "Tap Start listening inside any Line 3 train or station (Maan–Hinjewadi to District Court), or run Demo mode to preview live multilingual cards."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(2.dp))

            // Quick Pink Line commuter facts strip
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "${LINE_INFO.name} • ${LINE_INFO.lengthKm} km elevated",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Peak ~${LINE_INFO.peakHeadwayMinutes} min • Off-peak ~${LINE_INFO.offPeakHeadwayMinutes} min • Operated by women train operators • Interchange at District Court (Lines 1 & 2)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!isListening) {
                TextButton(
                    onClick = onTryDemoClick,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("empty_state_try_demo_button")
                ) {
                    Text(
                        text = "Preview with Demo mode →",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

private fun categoryIcon(category: AnnouncementCategory): ImageVector = when (category) {
    AnnouncementCategory.NEXT_STATION -> Icons.Filled.DirectionsTransit
    AnnouncementCategory.ARRIVAL -> Icons.Filled.Train
    AnnouncementCategory.DOOR_SIDE -> Icons.Filled.DoorSliding
    AnnouncementCategory.SAFETY -> Icons.Filled.HealthAndSafety
    AnnouncementCategory.DELAY_OR_DISRUPTION -> Icons.Filled.Schedule
    AnnouncementCategory.INTERCHANGE -> Icons.Filled.SwapHoriz
    AnnouncementCategory.TERMINAL_STATION -> Icons.Filled.Flag
    AnnouncementCategory.OTHER -> Icons.Filled.Campaign
}
