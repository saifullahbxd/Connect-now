package com.example.ui.calls

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CallSession
import com.example.model.CallStatus
import com.example.model.CallType
import com.example.model.PublicProfile
import com.example.model.UiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatTimestampShort
import com.example.ui.theme.LocalConnectNowColors

@Composable
fun CallsTabScreen(
    currentUserId: String,
    callsState: UiState<List<CallSession>>,
    contactsById: Map<String, PublicProfile>,
    hasCustomTurn: Boolean,
    onRedial: (PublicProfile, CallType) -> Unit,
    onDiscoverContacts: () -> Unit
) {
    val extended = LocalConnectNowColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(8.dp))
        Surface(
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.Sensors,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (hasCustomTurn) {
                        "WebRTC ICE: Google STUN + Custom TURN relay active"
                    } else {
                        "WebRTC ICE: Google STUN active (add optional TURN in Settings for strict NATs)"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))

        when (callsState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> {
                EmptyStatePanel(title = "Unable to load calls", subtitle = callsState.message)
            }
            is UiState.Success -> {
                if (callsState.data.isEmpty()) {
                    EmptyStatePanel(
                        title = stringResource(R.string.calls_empty_title),
                        subtitle = stringResource(R.string.calls_empty_subtitle),
                        actionLabel = "Find Contact to Call",
                        onAction = onDiscoverContacts
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(callsState.data, key = { it.id }) { call ->
                            val isOutgoing = call.callerId == currentUserId
                            val peerUid = if (isOutgoing) call.calleeId else call.callerId
                            val peerName = if (isOutgoing) call.calleeName else call.callerName
                            val peerAvatar = if (isOutgoing) call.calleeAvatarBase64 else call.callerAvatarBase64
                            val peerProfile = contactsById[peerUid] ?: PublicProfile(
                                uid = peerUid,
                                displayName = peerName,
                                avatarBase64 = peerAvatar
                            )
                            val callStatus = CallStatus.fromWire(call.status)
                            val callType = CallType.fromWire(call.callType)
                            val isMissed = !isOutgoing && (callStatus == CallStatus.MISSED || callStatus == CallStatus.DECLINED)

                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { onRedial(peerProfile, callType) }
                                    .testTag("call_history_item_${call.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    UserAvatar(
                                        name = peerName,
                                        avatarBase64 = peerProfile.avatarBase64 ?: peerAvatar,
                                        size = 48.dp,
                                        online = peerProfile.online && peerProfile.showOnlineStatus
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = peerName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isMissed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = when {
                                                    isMissed -> Icons.AutoMirrored.Filled.CallMissed
                                                    isOutgoing -> Icons.AutoMirrored.Filled.CallMade
                                                    else -> Icons.AutoMirrored.Filled.CallReceived
                                                },
                                                contentDescription = null,
                                                tint = if (isMissed) MaterialTheme.colorScheme.error else extended.online,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            val durationText = if (call.durationSeconds > 0) " • ${formatDuration(call.durationSeconds)}" else ""
                                            Text(
                                                text = "${formatTimestampShort(call.createdAt)} • ${callStatus.wire.replaceFirstChar { it.uppercase() }}$durationText",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    IconButton(onClick = { onRedial(peerProfile, callType) }) {
                                        Icon(
                                            imageVector = if (callType == CallType.VIDEO) Icons.Filled.Videocam else Icons.Filled.Call,
                                            contentDescription = "Redial $peerName",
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

fun formatDuration(seconds: Long): String {
    val mins = seconds / 60
    val secs = seconds % 60
    return String.format("%02d:%02d", mins, secs)
}
