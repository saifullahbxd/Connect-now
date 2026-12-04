package com.example.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.StatusCallAndAdminRepository
import com.example.model.CallSession
import com.example.model.CallStatus
import com.example.model.CallType
import com.example.model.PublicProfile
import com.example.model.UserPrivate
import com.example.webrtc.WebRtcCallManager
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import org.webrtc.PeerConnection
import org.webrtc.VideoTrack

class CallViewModel(
    private val appContext: Context,
    private val repo: StatusCallAndAdminRepository,
    val currentUserId: String
) : ViewModel() {

    private val _activeCall = MutableStateFlow<CallSession?>(null)
    val activeCall: StateFlow<CallSession?> = _activeCall.asStateFlow()

    private val _connectionLabel = MutableStateFlow("Preparing…")
    val connectionLabel: StateFlow<String> = _connectionLabel.asStateFlow()

    private val _elapsedSeconds = MutableStateFlow(0L)
    val elapsedSeconds: StateFlow<Long> = _elapsedSeconds.asStateFlow()

    private val _micMuted = MutableStateFlow(false)
    val micMuted: StateFlow<Boolean> = _micMuted.asStateFlow()

    private val _speakerOn = MutableStateFlow(false)
    val speakerOn: StateFlow<Boolean> = _speakerOn.asStateFlow()

    private val _cameraEnabled = MutableStateFlow(true)
    val cameraEnabled: StateFlow<Boolean> = _cameraEnabled.asStateFlow()

    private val _localVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val localVideoTrack: StateFlow<VideoTrack?> = _localVideoTrack.asStateFlow()

    private val _remoteVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val remoteVideoTrack: StateFlow<VideoTrack?> = _remoteVideoTrack.asStateFlow()

    private val _callError = MutableStateFlow<String?>(null)
    val callError: StateFlow<String?> = _callError.asStateFlow()

    private var webRtcManager: WebRtcCallManager? = null
    private var callObserverJob: Job? = null
    private var candidatesObserverJob: Job? = null
    private var timerJob: Job? = null
    private var trackForwardJob: Job? = null

    fun getEglContext() = webRtcManager?.eglBase?.eglBaseContext

    fun startOutgoingCall(
        callerProfile: PublicProfile?,
        callerPrivate: UserPrivate?,
        callee: PublicProfile,
        callType: CallType,
        hasAudioPermission: Boolean,
        hasCameraPermission: Boolean
    ) {
        cleanupCallResources()
        _connectionLabel.value = "Creating offer…"
        _speakerOn.value = callType == CallType.VIDEO
        _cameraEnabled.value = callType == CallType.VIDEO && hasCameraPermission

        val participantUids = listOf(currentUserId, callee.uid)
        var createdCallId: String? = null

        val manager = WebRtcCallManager(
            context = appContext,
            onLocalIceCandidate = { candidate ->
                val cid = createdCallId ?: return@WebRtcCallManager
                viewModelScope.launch {
                    repo.addIceCandidate(
                        callId = cid,
                        participantUids = participantUids,
                        sdpMid = candidate.sdpMid ?: "0",
                        sdpMLineIndex = candidate.sdpMLineIndex,
                        candidate = candidate.sdp
                    )
                }
            },
            onConnectionStateChanged = { state ->
                handlePeerState(state)
            }
        )
        webRtcManager = manager
        attachTrackFlows(manager)

        manager.initialize(
            isVideoCall = callType == CallType.VIDEO,
            hasAudioPermission = hasAudioPermission,
            hasCameraPermission = hasCameraPermission,
            turnServerUrl = callerPrivate?.turnServerUrl,
            turnUsername = callerPrivate?.turnUsername,
            turnCredential = callerPrivate?.turnCredential
        )

        viewModelScope.launch {
            val offerSdp = manager.createOffer()
            if (offerSdp == null) {
                _callError.value = "Unable to initialize WebRTC offer"
                cleanupCallResources()
                return@launch
            }
            val callerName = callerProfile?.displayName ?: callerPrivate?.displayName ?: "Connect User"
            repo.createOutgoingCall(
                callerName = callerName,
                callerAvatarBase64 = callerProfile?.avatarBase64,
                callee = callee,
                callType = callType,
                offerSdp = offerSdp
            ).onSuccess { callId ->
                createdCallId = callId
                _connectionLabel.value = "Ringing…"
                observeCallAndCandidates(callId, isCaller = true)
            }.onFailure { err ->
                _callError.value = err.localizedMessage ?: "Failed to start call"
                cleanupCallResources()
            }
        }
    }

    fun acceptIncomingCall(
        call: CallSession,
        userPrivate: UserPrivate?,
        hasAudioPermission: Boolean,
        hasCameraPermission: Boolean
    ) {
        cleanupCallResources()
        val isVideo = CallType.fromWire(call.callType) == CallType.VIDEO
        _connectionLabel.value = "Answering…"
        _speakerOn.value = isVideo
        _cameraEnabled.value = isVideo && hasCameraPermission
        _activeCall.value = call

        val manager = WebRtcCallManager(
            context = appContext,
            onLocalIceCandidate = { candidate ->
                viewModelScope.launch {
                    repo.addIceCandidate(
                        callId = call.id,
                        participantUids = call.participantUids,
                        sdpMid = candidate.sdpMid ?: "0",
                        sdpMLineIndex = candidate.sdpMLineIndex,
                        candidate = candidate.sdp
                    )
                }
            },
            onConnectionStateChanged = { state ->
                handlePeerState(state)
            }
        )
        webRtcManager = manager
        attachTrackFlows(manager)

        manager.initialize(
            isVideoCall = isVideo,
            hasAudioPermission = hasAudioPermission,
            hasCameraPermission = hasCameraPermission,
            turnServerUrl = userPrivate?.turnServerUrl,
            turnUsername = userPrivate?.turnUsername,
            turnCredential = userPrivate?.turnCredential
        )

        viewModelScope.launch {
            val offerSdp = call.offerSdp
            if (offerSdp.isNullOrBlank()) {
                _callError.value = "Call offer missing"
                repo.updateCallSignaling(call.id, CallStatus.DECLINED)
                cleanupCallResources()
                return@launch
            }
            val answerSdp = manager.setRemoteOfferAndCreateAnswer(offerSdp)
            if (answerSdp == null) {
                _callError.value = "Failed to negotiate WebRTC answer"
                repo.updateCallSignaling(call.id, CallStatus.DECLINED)
                cleanupCallResources()
                return@launch
            }
            repo.updateCallSignaling(
                callId = call.id,
                status = CallStatus.ACCEPTED,
                answerSdp = answerSdp
            ).onSuccess {
                _connectionLabel.value = "Connecting…"
                startTimerIfNeeded()
                observeCallAndCandidates(call.id, isCaller = false)
            }.onFailure { err ->
                _callError.value = err.localizedMessage ?: "Failed to accept call"
                cleanupCallResources()
            }
        }
    }

    private fun observeCallAndCandidates(callId: String, isCaller: Boolean) {
        callObserverJob?.cancel()
        callObserverJob = viewModelScope.launch {
            repo.observeCall(callId, currentUserId)
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    Log.w("CallVM", "Call stream error", fsErr ?: error)
                }
                .collect { session ->
                    _activeCall.value = session
                    if (session == null) return@collect
                    val status = CallStatus.fromWire(session.status)
                    if (isCaller && status == CallStatus.ACCEPTED && !session.answerSdp.isNullOrBlank()) {
                        webRtcManager?.setRemoteAnswer(session.answerSdp)
                        _connectionLabel.value = "Connecting…"
                        startTimerIfNeeded()
                    } else if (status.isTerminal) {
                        _connectionLabel.value = when (status) {
                            CallStatus.DECLINED -> "Declined"
                            CallStatus.MISSED -> "No answer"
                            else -> "Call ended"
                        }
                        delay(800)
                        cleanupCallResources()
                    }
                }
        }

        candidatesObserverJob?.cancel()
        candidatesObserverJob = viewModelScope.launch {
            repo.observeIceCandidates(callId, currentUserId)
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    Log.w("CallVM", "Candidate stream error", fsErr ?: error)
                }
                .collect { list ->
                    list.filter { it.senderId != currentUserId }.forEach { cand ->
                        webRtcManager?.addRemoteIceCandidate(
                            idKey = cand.id,
                            sdpMid = cand.sdpMid,
                            sdpMLineIndex = cand.sdpMLineIndex.toInt(),
                            candidate = cand.candidate
                        )
                    }
                }
        }
    }

    private fun attachTrackFlows(manager: WebRtcCallManager) {
        trackForwardJob?.cancel()
        trackForwardJob = viewModelScope.launch {
            launch { manager.localVideoTrackFlow.collect { _localVideoTrack.value = it } }
            launch { manager.remoteVideoTrackFlow.collect { _remoteVideoTrack.value = it } }
        }
    }

    private fun handlePeerState(state: PeerConnection.PeerConnectionState) {
        when (state) {
            PeerConnection.PeerConnectionState.CONNECTED -> {
                _connectionLabel.value = "Connected"
                startTimerIfNeeded()
            }
            PeerConnection.PeerConnectionState.CONNECTING -> {
                _connectionLabel.value = "Connecting…"
            }
            PeerConnection.PeerConnectionState.FAILED -> {
                _connectionLabel.value = "Connection failed (NAT/TURN may be required)"
            }
            PeerConnection.PeerConnectionState.DISCONNECTED -> {
                _connectionLabel.value = "Reconnecting…"
            }
            else -> Unit
        }
    }

    private fun startTimerIfNeeded() {
        if (timerJob?.isActive == true) return
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                _elapsedSeconds.value += 1L
            }
        }
    }

    fun toggleMic() {
        val next = !_micMuted.value
        _micMuted.value = next
        webRtcManager?.setMicMuted(next)
    }

    fun toggleSpeaker() {
        val next = !_speakerOn.value
        _speakerOn.value = next
        webRtcManager?.setSpeakerphoneEnabled(next)
    }

    fun toggleCamera() {
        val next = !_cameraEnabled.value
        _cameraEnabled.value = next
        webRtcManager?.setCameraEnabled(next)
    }

    fun switchCamera() {
        webRtcManager?.switchCamera()
    }

    fun endActiveCall() {
        val call = _activeCall.value
        val duration = _elapsedSeconds.value
        viewModelScope.launch {
            if (call != null && !CallStatus.fromWire(call.status).isTerminal) {
                val targetStatus = if (call.status == CallStatus.RINGING.wire && call.callerId == currentUserId) {
                    CallStatus.MISSED
                } else {
                    CallStatus.ENDED
                }
                repo.updateCallSignaling(call.id, targetStatus, durationSeconds = duration)
            }
            cleanupCallResources()
        }
    }

    fun clearError() {
        _callError.value = null
    }

    fun cleanupCallResources() {
        callObserverJob?.cancel()
        candidatesObserverJob?.cancel()
        timerJob?.cancel()
        trackForwardJob?.cancel()
        webRtcManager?.dispose()
        webRtcManager = null
        _localVideoTrack.value = null
        _remoteVideoTrack.value = null
        _activeCall.value = null
        _elapsedSeconds.value = 0L
        _micMuted.value = false
    }

    override fun onCleared() {
        cleanupCallResources()
        super.onCleared()
    }
}
