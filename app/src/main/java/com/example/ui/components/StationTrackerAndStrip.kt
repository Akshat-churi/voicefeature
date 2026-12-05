package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Train
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AnnouncementCategory
import com.example.data.DoorSide
import com.example.data.LINE_INFO
import com.example.data.MetroStation
import com.example.data.NextStationTrackerState
import com.example.data.TravelDirection
import com.example.ui.theme.LocalPinkLineColors

/**
 * Pinned Next Station tracker banner that updates whenever a next_station, arrival,
 * interchange, or terminal_station announcement is detected.
 */
@Composable
fun NextStationPinnedBanner(
    tracker: NextStationTrackerState?,
    direction: TravelDirection,
    modifier: Modifier = Modifier
) {
    val extraColors = LocalPinkLineColors.current

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("next_station_tracker_banner"),
        shape = RoundedCornerShape(18.dp),
        color = if (tracker != null) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (tracker != null || extraColors.highContrastBorderWidth) 2.dp else 1.dp,
            color = if (tracker != null) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outline
            }
        ),
        tonalElevation = 3.dp
    ) {
        if (tracker == null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Train,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "NEXT STATION TRACKER",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Waiting for next station (${direction.label})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when (tracker.category) {
                                AnnouncementCategory.ARRIVAL -> "ARRIVING NOW"
                                AnnouncementCategory.TERMINAL_STATION -> "TERMINAL STATION"
                                AnnouncementCategory.INTERCHANGE -> "INTERCHANGE STATION"
                                else -> "NEXT STATION"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = tracker.station.name,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${tracker.station.nameMarathi}  •  ${tracker.station.nameHindi}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Clear Left / Right Door Side Arrow Indicator
                    tracker.doorSide?.let { side ->
                        Spacer(modifier = Modifier.width(10.dp))
                        DoorSideIndicatorPill(doorSide = side)
                    }
                }

                if (tracker.isInterchange) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = extraColors.interchangeBg,
                        border = BorderStroke(1.dp, extraColors.line1Purple.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SwapHoriz,
                                contentDescription = null,
                                tint = extraColors.line1Purple,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.district_court_interchange_title),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                if (tracker.isTerminal) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = extraColors.disruptionBg,
                        border = BorderStroke(1.dp, extraColors.disruptionBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Flag,
                                contentDescription = null,
                                tint = extraColors.disruptionFg,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.terminal_station_notice),
                                style = MaterialTheme.typography.labelLarge,
                                color = extraColors.disruptionFg
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DoorSideIndicatorPill(
    doorSide: DoorSide,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.testTag("door_side_${doorSide.schemaValue}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (doorSide == DoorSide.LEFT) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Doors open on left",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "DOORS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                )
                Text(
                    text = if (doorSide == DoorSide.LEFT) "LEFT" else "RIGHT",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            if (doorSide == DoorSide.RIGHT) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Doors open on right",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * Compact horizontal Pink Line route progress strip showing all 23 stations in the active
 * travel direction, auto-scrolling to the highlighted current/next station.
 */
@Composable
fun PinkLineProgressStrip(
    orderedStations: List<MetroStation>,
    activeStationOrder: Int?,
    direction: TravelDirection,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val extraColors = LocalPinkLineColors.current

    val activeIndex = orderedStations.indexOfFirst { it.order == activeStationOrder }

    LaunchedEffect(activeStationOrder, direction) {
        if (activeIndex >= 0) {
            listState.animateScrollToItem((activeIndex - 1).coerceAtLeast(0))
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("line_progress_strip"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (extraColors.highContrastBorderWidth) 2.dp else 1.dp,
            color = MaterialTheme.colorScheme.outline
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "PINK LINE PROGRESS • ${direction.shortLabel.uppercase()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${LINE_INFO.openStations} open • ${LINE_INFO.lengthKm} km",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            LazyRow(
                state = listState,
                contentPadding = PaddingValues(horizontal = 14.dp),
                verticalAlignment = Alignment.Top
            ) {
                itemsIndexed(orderedStations, key = { _, s -> s.order }) { idx, station ->
                    val isCurrent = station.order == activeStationOrder
                    val isPassed = activeIndex >= 0 && idx < activeIndex
                    val dotColor = when {
                        isCurrent -> MaterialTheme.colorScheme.primary
                        isPassed -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                        station.isOpen -> MaterialTheme.colorScheme.outline
                        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.width(84.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            // Left connector segment
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(3.dp)
                                    .background(
                                        if (idx == 0) Color.Transparent
                                        else if (isPassed || isCurrent) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                                    )
                            )

                            // Station node dot
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(if (isCurrent) 20.dp else 13.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                                        else Color.Transparent
                                    )
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(if (isCurrent) 12.dp else if (station.isInterchange) 11.dp else 9.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (station.isInterchange && !isCurrent) extraColors.line1Purple
                                            else dotColor
                                        )
                                )
                            }

                            // Right connector segment
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(3.dp)
                                    .background(
                                        if (idx == orderedStations.lastIndex) Color.Transparent
                                        else if (isPassed) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                                    )
                            )
                        }

                        Spacer(modifier = Modifier.height(5.dp))

                        Text(
                            text = station.name,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                            color = when {
                                isCurrent -> MaterialTheme.colorScheme.primary
                                station.isOpen -> MaterialTheme.colorScheme.onSurface
                                else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 2.dp)
                        )

                        if (station.isInterchange) {
                            Text(
                                text = "L1 • L2",
                                style = MaterialTheme.typography.labelSmall,
                                color = extraColors.line1Purple,
                                fontWeight = FontWeight.Bold
                            )
                        } else if (!station.isOpen) {
                            Text(
                                text = "Soon",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                            )
                        }
                    }
                }
            }
        }
    }
}
