package com.example.ui.screens

import android.Manifest
import android.media.MediaPlayer
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.ChatMessage
import com.example.data.DirectoryProfile
import com.example.data.UiState
import com.example.ui.components.ReportUserDialog
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatDateOrTime
import com.example.ui.components.formatDurationSeconds
import com.example.ui.components.formatShortTime
import com.example.ui.theme.CallRed
import com.example.ui.theme.PresenceGreen
import com.example.ui.theme.RoyalPurple
import com.example.ui.theme.appStrings
import com.example.ui.viewmodel.ChatViewModel
import com.example.webrtc.VoiceRecorder

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatThreadScreen(
    viewModel: ChatViewModel,
    peerProfile: DirectoryProfile?,
    isBlocked: Boolean,
    isOnline: Boolean = true,
    onBack: () -> Unit,
    onVoiceCall: () -> Unit,
    onVideoCall: () -> Unit,
    onToggleBlock: () -> Unit,
    onReport: (reason: String, details: String?) -> Unit
) {
    BackHandler(onBack = onBack)

    val strings = appStrings
    val context = LocalContext.current
    val messagesState by viewModel.messages.collectAsStateWithLifecycle()
    val isUploading by viewModel.isUploading.collectAsStateWithLifecycle()
    val errorText by viewModel.errorText.collectAsStateWithLifecycle()

    var draft by remember { mutableStateOf("") }
    var menuOpen by remember { mutableStateOf(false) }
    var showReport by remember { mutableStateOf(false) }
    var isRecording by remember { mutableStateOf(false) }
    val recorder = remember(context) { VoiceRecorder(context) }

    var playingMessageId by remember { mutableStateOf<String?>(null) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            recorder.cancelRecording()
            mediaPlayer?.release()
            mediaPlayer = null
        }
    }

    LaunchedEffect(errorText) {
        if (errorText != null) {
            Toast.makeText(context, errorText, Toast.LENGTH_LONG).show()
            viewModel.clearError()
        }
    }

    // Zero-permission Android Photo Picker (Google Play policy compliant)
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.sendImage(uri, strings.storageUnavailable)
        }
    }

    // Audio record permission launcher
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (recorder.startRecording() != null) {
                isRecording = true
            }
        } else {
            Toast.makeText(context, strings.permissionRequired, Toast.LENGTH_SHORT).show()
        }
    }

    val listState = rememberLazyListState()
    val messages = (messagesState as? UiState.Success)?.data ?: emptyList()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("chat_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        UserAvatar(
                            name = peerProfile?.displayName ?: viewModel.peerName,
                            avatarUrl = peerProfile?.avatarUrl,
                            size = 40.dp,
                            showOnlineIndicator = true,
                            online = peerProfile?.online == true
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = peerProfile?.displayName ?: viewModel.peerName,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val presenceText = when {
                                isBlocked -> strings.blockedBadge
                                peerProfile?.online == true -> strings.online
                                peerProfile?.lastSeen != null ->
                                    "${strings.lastSeenLabel} ${formatDateOrTime(peerProfile.lastSeen)}"
                                else -> strings.offline
                            }
                            Text(
                                text = presenceText,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (peerProfile?.online == true && !isBlocked) PresenceGreen
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = onVoiceCall,
                        enabled = !isBlocked,
                        modifier = Modifier.testTag("chat_voice_call_button")
                    ) {
                        Icon(
                            Icons.Filled.Call,
                            contentDescription = strings.voiceCalls,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = onVideoCall,
                        enabled = !isBlocked,
                        modifier = Modifier.testTag("chat_video_call_button")
                    ) {
                        Icon(
                            Icons.Filled.Videocam,
                            contentDescription = strings.videoCalls,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More")
                        }
                        DropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false }
                        ) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Filled.Block, contentDescription = null) },
                                text = { Text(if (isBlocked) strings.unblockUser else strings.blockUser) },
                                onClick = {
                                    menuOpen = false
                                    onToggleBlock()
                                }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Filled.Flag, contentDescription = null) },
                                text = { Text(strings.reportUser) },
                                onClick = {
                                    menuOpen = false
                                    showReport = true
                                }
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
                .imePadding()
        ) {
            if (!isOnline) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = strings.networkOfflineBanner,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }
            if (isBlocked) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = strings.blockedBadge,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }
            if (isUploading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            when (messagesState) {
                is UiState.Loading -> {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text((messagesState as UiState.Error).message, color = MaterialTheme.colorScheme.error)
                    }
                }
                is UiState.Success -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(messages, key = { it.id }) { msg ->
                            MessageBubble(
                                message = msg,
                                isMine = msg.senderUid == viewModel.currentUserId,
                                isPlaying = playingMessageId == msg.id,
                                onToggleVoicePlayback = { url ->
                                    if (playingMessageId == msg.id) {
                                        mediaPlayer?.release()
                                        mediaPlayer = null
                                        playingMessageId = null
                                    } else {
                                        mediaPlayer?.release()
                                        try {
                                            mediaPlayer = MediaPlayer().apply {
                                                setDataSource(url)
                                                setOnPreparedListener { it.start() }
                                                setOnCompletionListener {
                                                    playingMessageId = null
                                                    it.release()
                                                    mediaPlayer = null
                                                }
                                                prepareAsync()
                                            }
                                            playingMessageId = msg.id
                                        } catch (e: Exception) {
                                            Toast.makeText(context, e.message ?: "Playback failed", Toast.LENGTH_SHORT).show()
                                            playingMessageId = null
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // Input bar
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isRecording) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(CallRed)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                strings.recordingVoice,
                                style = MaterialTheme.typography.bodyMedium,
                                color = CallRed
                            )
                        }
                        IconButton(
                            onClick = {
                                val res = recorder.stopRecording()
                                isRecording = false
                                if (res != null) {
                                    viewModel.sendVoiceNote(res.first, res.second, strings.storageUnavailable)
                                }
                            },
                            modifier = Modifier.testTag("stop_voice_record_button")
                        ) {
                            Icon(Icons.Filled.Stop, contentDescription = "Stop", tint = CallRed)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        IconButton(
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !isBlocked,
                            modifier = Modifier.testTag("pick_image_button")
                        ) {
                            Icon(
                                Icons.Filled.Photo,
                                contentDescription = strings.imageMessage,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }

                        OutlinedTextField(
                            value = draft,
                            onValueChange = { draft = it.take(2000) },
                            placeholder = { Text(strings.typeMessage) },
                            enabled = !isBlocked,
                            maxLines = 4,
                            shape = RoundedCornerShape(22.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = Color.Transparent
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("chat_message_input")
                        )

                        Spacer(modifier = Modifier.width(6.dp))

                        if (draft.isNotBlank()) {
                            Surface(
                                onClick = {
                                    val text = draft
                                    draft = ""
                                    viewModel.sendText(text)
                                },
                                shape = CircleShape,
                                color = RoyalPurple,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("chat_send_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.Send,
                                        contentDescription = "Send",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        } else {
                            Surface(
                                onClick = {
                                    if (isBlocked) return@Surface
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        if (recorder.startRecording() != null) {
                                            isRecording = true
                                        }
                                    } else {
                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("chat_voice_record_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Filled.Mic,
                                        contentDescription = strings.voiceMessage,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showReport) {
        ReportUserDialog(
            targetName = viewModel.peerName,
            onDismiss = { showReport = false },
            onSubmit = { reason, details ->
                showReport = false
                onReport(reason, details)
            }
        )
    }
}

@Composable
private fun MessageBubble(
    message: ChatMessage,
    isMine: Boolean,
    isPlaying: Boolean,
    onToggleVoicePlayback: (String) -> Unit
) {
    val strings = appStrings
    val bubbleColor = if (isMine) RoyalPurple else MaterialTheme.colorScheme.surface
    val contentColor = if (isMine) Color.White else MaterialTheme.colorScheme.onSurface
    val shape = RoundedCornerShape(
        topStart = 20.dp,
        topEnd = 20.dp,
        bottomStart = if (isMine) 20.dp else 6.dp,
        bottomEnd = if (isMine) 6.dp else 20.dp
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = bubbleColor,
            contentColor = contentColor,
            shape = shape,
            tonalElevation = if (isMine) 0.dp else 2.dp,
            modifier = Modifier.widthIn(max = 290.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                when (message.type) {
                    "image" -> {
                        if (!message.mediaUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = message.mediaUrl,
                                contentDescription = strings.imageMessage,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(210.dp)
                                    .clip(RoundedCornerShape(14.dp))
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                        } else {
                            Text(strings.imageMessage, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    "voice" -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(
                                onClick = { message.mediaUrl?.let(onToggleVoicePlayback) },
                                enabled = !message.mediaUrl.isNullOrBlank()
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = strings.voiceMessage,
                                    tint = contentColor
                                )
                            }
                            Column {
                                Text(
                                    text = strings.voiceMessage,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = contentColor
                                )
                                val secs = ((message.durationMs ?: 0L) / 1000L)
                                Text(
                                    text = formatDurationSeconds(secs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = contentColor.copy(alpha = 0.78f)
                                )
                            }
                        }
                    }
                    else -> {
                        Text(
                            text = message.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = contentColor
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = formatShortTime(message.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor.copy(alpha = 0.72f),
                    modifier = Modifier.align(Alignment.End)
                )
            }
        }
    }
}
