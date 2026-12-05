package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.AnnouncementFeedCard
import com.example.ui.components.ListeningControlDeck
import com.example.ui.components.NextStationPinnedBanner
import com.example.ui.components.PinkLineEmptyFeedState
import com.example.ui.components.PinkLineHeaderBanner
import com.example.ui.components.PinkLineProgressStrip
import com.example.viewmodel.PinkLineViewModel

/**
 * Single-page, mobile-first Pink Line Announcements Live screen with responsive tablet width constraint,
 * decoupled audio-meter updates for smooth scrolling/taps, and a sticky Next Station banner.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PinkLineLiveScreen(
    viewModel: PinkLineViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startListening()
        } else {
            viewModel.onMicrophonePermissionDenied()
        }
    }

    val requestMicAndStartListening = remember(context, viewModel, micPermissionLauncher) {
        {
            val hasPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPermission) {
                viewModel.startListening()
            } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
                    .testTag("pink_line_main_feed"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Header Banner with Pune Metro Pink Line art & accessibility controls
                item(key = "header_banner", contentType = "header") {
                    PinkLineHeaderBanner(
                        textScale = uiState.textScale,
                        highContrast = uiState.highContrast,
                        darkTheme = uiState.darkTheme,
                        onCycleTextScale = viewModel::cycleTextScale,
                        onToggleHighContrast = viewModel::toggleHighContrast,
                        onToggleDarkTheme = viewModel::toggleDarkTheme
                    )
                }

                // 2. Compact Controls: Language, Direction, Start/Stop, Demo Mode, Isolated Live Meter
                item(key = "control_deck", contentType = "controls") {
                    ListeningControlDeck(
                        selectedLanguage = uiState.selectedLanguage,
                        direction = uiState.direction,
                        isListening = uiState.isListening,
                        isDemoRunning = uiState.isDemoRunning,
                        isProcessingChunk = uiState.isProcessingChunk,
                        queuedChunkCount = uiState.queuedChunkCount,
                        offlineBufferedCount = uiState.offlineBufferedCount,
                        isOnline = uiState.isOnline,
                        isRetranslating = uiState.isRetranslating,
                        isFirebaseAiConnected = uiState.isFirebaseAiConnected,
                        audioMeterFlow = viewModel.audioMeter,
                        permissionDeniedMessage = uiState.permissionDeniedMessage,
                        connectionIssueMessage = uiState.connectionIssueMessage,
                        statusBannerMessage = uiState.statusBannerMessage,
                        onSelectLanguage = viewModel::selectLanguage,
                        onSelectDirection = viewModel::selectDirection,
                        onStartListeningClick = requestMicAndStartListening,
                        onStopListeningClick = viewModel::stopListening,
                        onToggleDemoMode = viewModel::toggleDemoMode
                    )
                }

                // 3. Sticky Pinned Next Station Tracker + Door Side Arrow
                stickyHeader(key = "next_station_tracker", contentType = "tracker") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.background)
                            .padding(vertical = 2.dp)
                    ) {
                        NextStationPinnedBanner(
                            tracker = uiState.nextStationTracker,
                            direction = uiState.direction
                        )
                    }
                }

                // 4. Horizontal Line Progress Strip (all 23 stations in travel direction order)
                item(key = "line_progress_strip", contentType = "strip") {
                    PinkLineProgressStrip(
                        orderedStations = uiState.orderedStations,
                        activeStationOrder = uiState.activeStationOrder,
                        direction = uiState.direction
                    )
                }

                // 5. Announcement Feed Section Header
                item(key = "feed_header", contentType = "section_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (uiState.announcements.isEmpty()) {
                                "LIVE ANNOUNCEMENTS"
                            } else {
                                "LIVE ANNOUNCEMENTS (${uiState.announcements.size})"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        if (uiState.announcements.isNotEmpty()) {
                            TextButton(
                                onClick = viewModel::clearFeed,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("clear_feed_button")
                            ) {
                                Text(
                                    text = "Clear",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // 6. Announcement Cards (newest on top) or Friendly Empty State
                if (uiState.announcements.isEmpty()) {
                    item(key = "empty_state", contentType = "empty") {
                        PinkLineEmptyFeedState(
                            isListening = uiState.isListening,
                            onTryDemoClick = viewModel::toggleDemoMode
                        )
                    }
                } else {
                    items(
                        items = uiState.announcements,
                        key = { it.id },
                        contentType = { "announcement_card" }
                    ) { card ->
                        AnnouncementFeedCard(
                            item = card,
                            isSpeaking = uiState.speakingCardId == card.id,
                            onToggleReadAloud = { viewModel.toggleReadAloud(card) }
                        )
                    }
                }
            }
        }
    }
}
