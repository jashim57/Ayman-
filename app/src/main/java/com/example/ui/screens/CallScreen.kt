package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.data.AymanRepository
import com.example.data.CallSession
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatDurationSeconds
import com.example.ui.theme.CallRed
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ObsidianPlum
import com.example.ui.theme.RoyalPurple
import com.example.ui.theme.RoyalPurpleDark
import com.example.ui.theme.appStrings
import com.example.webrtc.WebRtcCallManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import org.webrtc.PeerConnection
import org.webrtc.SurfaceViewRenderer

@Composable
fun CallScreen(
    repository: AymanRepository,
    callId: String,
    currentUserId: String,
    isOnline: Boolean = true,
    onCallFinished: () -> Unit
) {
    val strings = appStrings
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var callSession by remember { mutableStateOf<CallSession?>(null) }
    var connectionLabel by remember { mutableStateOf(strings.connecting) }
    var isConnected by remember { mutableStateOf(false) }
    var durationSeconds by remember { mutableLongStateOf(0L) }
    var isMuted by remember { mutableStateOf(false) }
    var isSpeaker by remember { mutableStateOf(false) }
    var cameraEnabled by remember { mutableStateOf(true) }
    var hasPermissions by remember { mutableStateOf(false) }
    var permissionDenied by remember { mutableStateOf(false) }

    var rtcManager by remember { mutableStateOf<WebRtcCallManager?>(null) }
    var offerSent by remember { mutableStateOf(false) }
    var answerSent by remember { mutableStateOf(false) }
    val seenCandidates = remember { mutableSetOf<String>() }

    // Observe Firestore call document
    LaunchedEffect(callId) {
        repository.observeCallSession(callId, currentUserId)
            .catch { /* Handled gracefully by call end fallback */ }
            .collect { session ->
                callSession = session
                if (session != null && session.status in listOf("ended", "rejected", "missed")) {
                    rtcManager?.release()
                    rtcManager = null
                    onCallFinished()
                }
            }
    }

    val session = callSession
    val isVideo = session?.callType == "video"
    val isCaller = session?.callerUid == currentUserId
    val peerName = if (isCaller) session?.calleeName ?: "Contact" else session?.callerName ?: "Caller"

    val requiredPermissions = remember(isVideo) {
        if (isVideo) arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
        else arrayOf(Manifest.permission.RECORD_AUDIO)
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val allGranted = result.values.all { it }
        hasPermissions = allGranted
        permissionDenied = !allGranted
    }

    LaunchedEffect(session?.callType) {
        if (session == null) return@LaunchedEffect
        val alreadyGranted = requiredPermissions.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
        if (alreadyGranted) {
            hasPermissions = true
            isSpeaker = isVideo
        } else {
            permLauncher.launch(requiredPermissions)
        }
    }

    // Initialize WebRTC PeerConnection when session + permissions are ready
    LaunchedEffect(hasPermissions, session?.id) {
        val current = session ?: return@LaunchedEffect
        if (!hasPermissions || rtcManager != null) return@LaunchedEffect
        val manager = WebRtcCallManager(
            context = context,
            isVideo = current.callType == "video",
            onLocalIceCandidate = { candidate ->
                scope.launch {
                    repository.addIceCandidate(
                        callId = current.id,
                        participantUids = current.participantUids,
                        sdpMid = candidate.sdpMid,
                        sdpMLineIndex = candidate.sdpMLineIndex,
                        sdp = candidate.sdp
                    )
                }
            },
            onConnectionStateChanged = { state ->
                scope.launch {
                    when (state) {
                        PeerConnection.PeerConnectionState.CONNECTED -> {
                            isConnected = true
                            connectionLabel = strings.connected
                        }
                        PeerConnection.PeerConnectionState.CONNECTING -> {
                            connectionLabel = strings.connecting
                        }
                        PeerConnection.PeerConnectionState.FAILED,
                        PeerConnection.PeerConnectionState.DISCONNECTED -> {
                            connectionLabel = strings.callEnded
                        }
                        else -> Unit
                    }
                }
            },
            onRemoteVideoTrack = { /* Bound directly to remote SurfaceViewRenderer */ }
        )
        rtcManager = manager
        if (current.callerUid == currentUserId && !offerSent) {
            offerSent = true
            connectionLabel = strings.ringing
            manager.createOffer { sdp ->
                scope.launch { repository.updateCallOffer(current.id, sdp) }
            }
        }
    }

    // Handle remote SDP offer / answer exchange
    LaunchedEffect(rtcManager, session?.offerSdp, session?.answerSdp) {
        val manager = rtcManager ?: return@LaunchedEffect
        val current = session ?: return@LaunchedEffect
        if (current.callerUid == currentUserId) {
            val answer = current.answerSdp
            if (!answer.isNullOrBlank()) {
                manager.handleRemoteAnswer(answer)
            }
        } else {
            val offer = current.offerSdp
            if (!offer.isNullOrBlank() && !answerSent) {
                answerSent = true
                manager.handleRemoteOfferAndCreateAnswer(offer) { answerSdp ->
                    scope.launch { repository.updateCallAnswer(current.id, answerSdp) }
                }
            }
        }
    }

    // Subscribe to remote ICE candidates
    LaunchedEffect(rtcManager, callId) {
        val manager = rtcManager ?: return@LaunchedEffect
        repository.observeIceCandidates(callId, currentUserId)
            .catch { }
            .collect { candidates ->
                candidates.forEach { rec ->
                    if (rec.senderUid != currentUserId && seenCandidates.add(rec.id)) {
                        manager.addRemoteIceCandidate(
                            rec.sdpMid,
                            rec.sdpMLineIndex.toInt(),
                            rec.sdp
                        )
                    }
                }
            }
    }

    // Live timer while connected
    LaunchedEffect(isConnected) {
        while (isConnected) {
            delay(1000L)
            durationSeconds += 1L
        }
    }

    // 45-second ringing timeout for unanswered outgoing calls
    LaunchedEffect(callId, isCaller, isConnected, session?.status) {
        val current = session ?: return@LaunchedEffect
        if (isCaller && !isConnected && current.status == "ringing") {
            delay(45_000L)
            if (!isConnected && callSession?.status == "ringing") {
                connectionLabel = strings.callTimeoutMissed
                rtcManager?.release()
                rtcManager = null
                repository.updateCallStatus(callId, "missed", 0L)
                onCallFinished()
            }
        }
    }

    val hangUp = {
        scope.launch {
            rtcManager?.release()
            rtcManager = null
            val nextStatus = if (isConnected || session?.status == "accepted") "ended" else "missed"
            repository.updateCallStatus(callId, nextStatus, durationSeconds)
            onCallFinished()
        }
    }

    BackHandler { hangUp() }

    DisposableEffect(Unit) {
        onDispose {
            rtcManager?.release()
            rtcManager = null
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "callPulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.24f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "pulse"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(RoyalPurpleDark, RoyalPurple, ObsidianPlum)
                )
            )
    ) {
        // Video streams layer for video calls
        if (isVideo && rtcManager != null) {
            val manager = rtcManager!!
            AndroidView(
                factory = { ctx ->
                    SurfaceViewRenderer(ctx).apply {
                        init(manager.eglBase.eglBaseContext, null)
                        setEnableHardwareScaler(true)
                        manager.attachRemoteRenderer(this)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
            // Picture-in-picture local camera
            Surface(
                shape = RoundedCornerShape(18.dp),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(16.dp)
                    .size(width = 110.dp, height = 156.dp)
            ) {
                AndroidView(
                    factory = { ctx ->
                        SurfaceViewRenderer(ctx).apply {
                            init(manager.eglBase.eglBaseContext, null)
                            setMirror(true)
                            setZOrderMediaOverlay(true)
                            manager.attachLocalRenderer(this)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (isVideo) strings.videoCalls else strings.voiceCalls,
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.78f)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = peerName,
                    style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = when {
                        !isOnline -> strings.reconnecting
                        isConnected -> formatDurationSeconds(durationSeconds)
                        else -> connectionLabel
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White.copy(alpha = 0.88f)
                )
            }

            if (!isVideo) {
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(168.dp)
                            .scale(pulse)
                            .clip(CircleShape)
                            .background(ElectricViolet.copy(alpha = 0.25f))
                    )
                    UserAvatar(
                        name = peerName,
                        size = 128.dp
                    )
                }
            } else {
                Spacer(modifier = Modifier.height(24.dp))
            }

            if (permissionDenied) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color.Black.copy(alpha = 0.55f)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(strings.permissionRequired, color = Color.White)
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(onClick = { permLauncher.launch(requiredPermissions) }) {
                            Text(strings.retry)
                        }
                    }
                }
            }

            // Control Dock
            Surface(
                shape = RoundedCornerShape(32.dp),
                color = Color.Black.copy(alpha = 0.35f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CallControlButton(
                        icon = if (isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                        label = if (isMuted) strings.unmute else strings.mute,
                        active = isMuted,
                        onClick = {
                            isMuted = !isMuted
                            rtcManager?.setMuted(isMuted)
                        }
                    )
                    CallControlButton(
                        icon = Icons.AutoMirrored.Filled.VolumeUp,
                        label = if (isSpeaker) strings.speaker else strings.earpiece,
                        active = isSpeaker,
                        onClick = {
                            isSpeaker = !isSpeaker
                            rtcManager?.setSpeakerphone(isSpeaker)
                        }
                    )
                    if (isVideo) {
                        CallControlButton(
                            icon = if (cameraEnabled) Icons.Filled.Videocam else Icons.Filled.VideocamOff,
                            label = if (cameraEnabled) strings.cameraOn else strings.cameraOff,
                            active = !cameraEnabled,
                            onClick = {
                                cameraEnabled = !cameraEnabled
                                rtcManager?.setCameraEnabled(cameraEnabled)
                            }
                        )
                        CallControlButton(
                            icon = Icons.Filled.Cameraswitch,
                            label = strings.flipCamera,
                            active = false,
                            onClick = { rtcManager?.switchCamera() }
                        )
                    }
                    Surface(
                        onClick = { hangUp() },
                        shape = CircleShape,
                        color = CallRed,
                        modifier = Modifier
                            .size(60.dp)
                            .testTag("end_call_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Filled.CallEnd,
                                contentDescription = strings.endCall,
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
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
            onClick = onClick,
            shape = CircleShape,
            color = if (active) Color.White else Color.White.copy(alpha = 0.2f),
            modifier = Modifier.size(52.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (active) RoyalPurpleDark else Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.85f)
        )
    }
}
