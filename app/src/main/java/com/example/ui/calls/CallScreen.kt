package com.example.ui.calls

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.model.CallSession
import com.example.model.CallType
import com.example.ui.components.UserAvatar
import com.example.ui.theme.BrandCobalt
import com.example.ui.theme.BrandCyan
import com.example.ui.theme.DangerRed
import com.example.ui.theme.MidnightBase
import com.example.ui.theme.OnlineGreen
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

@Composable
fun IncomingCallOverlayScreen(
    call: CallSession,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    BackHandler { onDecline() }
    val isVideo = CallType.fromWire(call.callType) == CallType.VIDEO

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(MidnightBase, Color(0xFF13223D))))
            .safeDrawingPadding()
            .padding(28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(top = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = if (isVideo) "INCOMING VIDEO CALL" else "INCOMING VOICE CALL",
                style = MaterialTheme.typography.labelMedium,
                color = BrandCyan
            )
            Spacer(modifier = Modifier.height(28.dp))
            UserAvatar(
                name = call.callerName,
                avatarBase64 = call.callerAvatarBase64,
                size = 116.dp
            )
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = call.callerName,
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "CONNECT NOW WebRTC",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.72f)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(bottom = 36.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                FloatingActionButton(
                    onClick = onDecline,
                    containerColor = DangerRed,
                    contentColor = Color.White,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(72.dp)
                        .testTag("decline_call_button")
                ) {
                    Icon(Icons.Filled.CallEnd, contentDescription = "Decline call", modifier = Modifier.size(30.dp))
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("Decline", color = Color.White)
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                FloatingActionButton(
                    onClick = onAccept,
                    containerColor = OnlineGreen,
                    contentColor = Color.White,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(72.dp)
                        .testTag("accept_call_button")
                ) {
                    Icon(
                        imageVector = if (isVideo) Icons.Filled.Videocam else Icons.Filled.Call,
                        contentDescription = "Accept call",
                        modifier = Modifier.size(30.dp)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("Accept", color = Color.White)
            }
        }
    }
}

@Composable
fun ActiveCallScreen(
    call: CallSession,
    currentUserId: String,
    connectionLabel: String,
    elapsedSeconds: Long,
    micMuted: Boolean,
    speakerOn: Boolean,
    cameraEnabled: Boolean,
    eglContext: EglBase.Context?,
    localVideoTrack: VideoTrack?,
    remoteVideoTrack: VideoTrack?,
    onToggleMic: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleCamera: () -> Unit,
    onSwitchCamera: () -> Unit,
    onEndCall: () -> Unit
) {
    BackHandler { onEndCall() }
    val isVideo = CallType.fromWire(call.callType) == CallType.VIDEO
    val isOutgoing = call.callerId == currentUserId
    val peerName = if (isOutgoing) call.calleeName else call.callerName
    val peerAvatar = if (isOutgoing) call.calleeAvatarBase64 else call.callerAvatarBase64

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(MidnightBase, Color(0xFF101F3B))))
    ) {
        if (isVideo && remoteVideoTrack != null && eglContext != null) {
            WebRtcVideoSurface(
                track = remoteVideoTrack,
                eglContext = eglContext,
                mirror = false,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = 80.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                UserAvatar(
                    name = peerName,
                    avatarBase64 = peerAvatar,
                    size = 118.dp
                )
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = peerName,
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (elapsedSeconds > 0) "$connectionLabel • ${formatDuration(elapsedSeconds)}" else connectionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = BrandCyan
                )
            }
        }

        if (isVideo && localVideoTrack != null && eglContext != null && cameraEnabled) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .safeDrawingPadding()
                    .padding(16.dp)
                    .size(width = 112.dp, height = 160.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black)
            ) {
                WebRtcVideoSurface(
                    track = localVideoTrack,
                    eglContext = eglContext,
                    mirror = true,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Surface(
            color = Color(0xCC090E1A),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .safeDrawingPadding()
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (isVideo && remoteVideoTrack != null) {
                    Text(
                        text = "$peerName • ${if (elapsedSeconds > 0) formatDuration(elapsedSeconds) else connectionLabel}",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        modifier = Modifier.padding(bottom = 14.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CallControlButton(
                        icon = if (micMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                        label = if (micMuted) "Unmute" else "Mute",
                        active = micMuted,
                        onClick = onToggleMic
                    )
                    CallControlButton(
                        icon = Icons.Filled.VolumeUp,
                        label = "Speaker",
                        active = speakerOn,
                        onClick = onToggleSpeaker
                    )
                    if (isVideo) {
                        CallControlButton(
                            icon = if (cameraEnabled) Icons.Filled.Videocam else Icons.Filled.VideocamOff,
                            label = "Camera",
                            active = !cameraEnabled,
                            onClick = onToggleCamera
                        )
                        CallControlButton(
                            icon = Icons.Filled.Cameraswitch,
                            label = "Flip",
                            active = false,
                            onClick = onSwitchCamera
                        )
                    }
                    FloatingActionButton(
                        onClick = onEndCall,
                        containerColor = DangerRed,
                        contentColor = Color.White,
                        shape = CircleShape,
                        modifier = Modifier
                            .size(60.dp)
                            .testTag("end_call_button")
                    ) {
                        Icon(Icons.Filled.CallEnd, contentDescription = "End call")
                    }
                }
            }
        }
    }
}

@Composable
private fun CallControlButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            shape = CircleShape,
            color = if (active) BrandCobalt else Color.White.copy(alpha = 0.16f),
            modifier = Modifier.size(52.dp)
        ) {
            IconButton(onClick = onClick) {
                Icon(icon, contentDescription = label, tint = Color.White)
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
    }
}

@Composable
private fun WebRtcVideoSurface(
    track: VideoTrack,
    eglContext: EglBase.Context,
    mirror: Boolean,
    modifier: Modifier = Modifier
) {
    DisposableEffect(track) {
        onDispose { }
    }
    AndroidView(
        factory = { context ->
            SurfaceViewRenderer(context).apply {
                init(eglContext, null)
                setMirror(mirror)
                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                setEnableHardwareScaler(true)
                track.addSink(this)
            }
        },
        update = { renderer ->
            renderer.setMirror(mirror)
        },
        onRelease = { renderer ->
            runCatching {
                track.removeSink(renderer)
                renderer.release()
            }
        },
        modifier = modifier
    )
}
