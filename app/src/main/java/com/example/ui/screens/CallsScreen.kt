package com.example.ui.screens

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CallSession
import com.example.data.UiState
import com.example.ui.components.EmptyIllustrationState
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatDateOrTime
import com.example.ui.components.formatDurationSeconds
import com.example.ui.theme.CallRed
import com.example.ui.theme.PresenceGreen
import com.example.ui.theme.appStrings

private enum class CallFilter { ALL, MISSED, VOICE, VIDEO }

@Composable
fun CallsScreen(
    currentUserId: String,
    callsState: UiState<List<CallSession>>,
    onPlaceCall: (peerUid: String, peerName: String, callType: String) -> Unit
) {
    val strings = appStrings
    var filter by remember { mutableStateOf(CallFilter.ALL) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .align(Alignment.TopCenter)
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilterChip(
                    selected = filter == CallFilter.ALL,
                    onClick = { filter = CallFilter.ALL },
                    label = { Text(strings.allCalls) },
                    modifier = Modifier.testTag("calls_filter_all")
                )
            }
            item {
                FilterChip(
                    selected = filter == CallFilter.MISSED,
                    onClick = { filter = CallFilter.MISSED },
                    label = { Text(strings.missedCalls) },
                    modifier = Modifier.testTag("calls_filter_missed")
                )
            }
            item {
                FilterChip(
                    selected = filter == CallFilter.VOICE,
                    onClick = { filter = CallFilter.VOICE },
                    label = { Text(strings.voiceCalls) },
                    modifier = Modifier.testTag("calls_filter_voice")
                )
            }
            item {
                FilterChip(
                    selected = filter == CallFilter.VIDEO,
                    onClick = { filter = CallFilter.VIDEO },
                    label = { Text(strings.videoCalls) },
                    modifier = Modifier.testTag("calls_filter_video")
                )
            }
        }

        when (callsState) {
            is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            is UiState.Error -> EmptyIllustrationState(
                title = strings.noCallsTitle,
                subtitle = callsState.message
            )
            is UiState.Success -> {
                val filtered = remember(callsState.data, filter) {
                    callsState.data.filter { call ->
                        when (filter) {
                            CallFilter.ALL -> true
                            CallFilter.MISSED -> call.status == "missed" || call.status == "rejected"
                            CallFilter.VOICE -> call.callType == "voice"
                            CallFilter.VIDEO -> call.callType == "video"
                        }
                    }
                }
                if (filtered.isEmpty()) {
                    EmptyIllustrationState(
                        title = strings.noCallsTitle,
                        subtitle = strings.noCallsSubtitle,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(filtered, key = { it.id }) { call ->
                            val isOutgoing = call.callerUid == currentUserId
                            val peerUid = if (isOutgoing) call.calleeUid else call.callerUid
                            val peerName = if (isOutgoing) call.calleeName else call.callerName
                            val isMissed = call.status == "missed" || call.status == "rejected"

                            val icon = when {
                                isMissed && !isOutgoing -> Icons.AutoMirrored.Filled.CallMissed
                                isOutgoing -> Icons.AutoMirrored.Filled.CallMade
                                else -> Icons.AutoMirrored.Filled.CallReceived
                            }
                            val tint = when {
                                isMissed -> CallRed
                                call.status == "accepted" || call.status == "ended" -> PresenceGreen
                                else -> MaterialTheme.colorScheme.primary
                            }

                            val statusText = when {
                                call.status == "missed" -> strings.missedCallLabel
                                call.status == "rejected" -> strings.rejectedCallLabel
                                isOutgoing -> strings.outgoingCall
                                else -> strings.incomingCall
                            }

                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 1.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    UserAvatar(name = peerName, size = 48.dp)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = peerName,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (isMissed) CallRed else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = statusText,
                                                tint = tint,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            val durationPart = if (call.durationSeconds > 0L) {
                                                " · ${formatDurationSeconds(call.durationSeconds)}"
                                            } else ""
                                            Text(
                                                text = "$statusText$durationPart · ${formatDateOrTime(call.createdAt)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { onPlaceCall(peerUid, peerName, call.callType) },
                                        modifier = Modifier.testTag("redial_${call.id}")
                                    ) {
                                        Icon(
                                            imageVector = if (call.callType == "video") Icons.Filled.Videocam else Icons.Filled.Call,
                                            contentDescription = strings.voiceCalls,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }
}
