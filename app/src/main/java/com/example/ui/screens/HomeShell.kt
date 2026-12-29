package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.UiState
import com.example.ui.auth.ProfileSetupDialog
import com.example.ui.auth.performSignOut
import com.example.ui.theme.AppLanguage
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.appStrings
import com.example.ui.viewmodel.AdminViewModel
import com.example.ui.viewmodel.AymanViewModel
import com.example.ui.viewmodel.ChatViewModel
import com.example.webrtc.CallNotificationHelper

const val ROUTE_HOME = "home"
const val ROUTE_CHAT = "chat"
const val ROUTE_CALL = "call"
const val ROUTE_ADMIN = "admin"

private enum class HomeTab(
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    CHATS(Icons.Filled.ChatBubble, Icons.Outlined.ChatBubbleOutline, "tab_chats"),
    CALLS(Icons.Filled.Call, Icons.Outlined.Call, "tab_calls"),
    CONTACTS(Icons.Filled.People, Icons.Outlined.PeopleOutline, "tab_contacts"),
    SETTINGS(Icons.Filled.Settings, Icons.Outlined.Settings, "tab_settings")
}

private data class ActiveChatRoute(val chatId: String, val peerUid: String, val peerName: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeShell(
    viewModel: AymanViewModel,
    defaultDisplayName: String,
    userEmail: String?,
    themeMode: AppThemeMode,
    language: AppLanguage,
    isOnline: Boolean,
    initialCallIdFromIntent: String?,
    initialChatFromIntent: Triple<String, String, String>?,
    onClearIntentCall: () -> Unit,
    onClearIntentChat: () -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit
) {
    val strings = appStrings
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val profileState by viewModel.myProfile.collectAsStateWithLifecycle()
    val directoryState by viewModel.directory.collectAsStateWithLifecycle()
    val contactsState by viewModel.contacts.collectAsStateWithLifecycle()
    val blockedState by viewModel.blockedUsers.collectAsStateWithLifecycle()
    val chatsState by viewModel.chats.collectAsStateWithLifecycle()
    val callsState by viewModel.calls.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val incomingCall by viewModel.incomingCall.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(HomeTab.CHATS) }
    var activeChat by remember { mutableStateOf<ActiveChatRoute?>(null) }
    var activeCallId by remember { mutableStateOf<String?>(null) }
    var showAdmin by remember { mutableStateOf(false) }
    var showEditProfile by remember { mutableStateOf(false) }

    LaunchedEffect(initialCallIdFromIntent) {
        if (!initialCallIdFromIntent.isNullOrBlank()) {
            activeCallId = initialCallIdFromIntent
            onClearIntentCall()
        }
    }

    LaunchedEffect(initialChatFromIntent) {
        if (initialChatFromIntent != null) {
            activeChat = ActiveChatRoute(
                chatId = initialChatFromIntent.first,
                peerUid = initialChatFromIntent.second,
                peerName = initialChatFromIntent.third
            )
            onClearIntentChat()
        }
    }

    // Refresh presence online whenever network reconnects
    LaunchedEffect(isOnline) {
        if (isOnline) {
            viewModel.refreshPresenceOnline()
        }
    }

    // Request POST_NOTIFICATIONS on Android 13+
    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(Unit) {
        CallNotificationHelper.ensureChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Trigger Android system incoming call notification when ringing call arrives
    LaunchedEffect(incomingCall?.id, activeCallId) {
        val incoming = incomingCall
        if (incoming != null && activeCallId == null) {
            CallNotificationHelper.showIncomingCallNotification(
                context = context,
                callId = incoming.id,
                callerName = incoming.callerName,
                isVideo = incoming.callType == "video"
            )
        } else if (incoming == null) {
            CallNotificationHelper.cancelCallNotification(context)
        }
    }

    LaunchedEffect(statusBanner) {
        if (statusBanner != null) {
            Toast.makeText(context, statusBanner, Toast.LENGTH_LONG).show()
            viewModel.clearBanner()
        }
    }

    val profile = (profileState as? UiState.Success)?.data
    val needsInitialProfile = profileState is UiState.Success && profile == null
    val blockedUsers = (blockedState as? UiState.Success)?.data ?: emptyList()
    val blockedUids = remember(blockedUsers) { blockedUsers.map { it.blockedUid }.toSet() }
    val directory = (directoryState as? UiState.Success)?.data ?: emptyList()

    // Full-screen active WebRTC call
    val callId = activeCallId
    if (callId != null) {
        CallScreen(
            repository = viewModel.repository,
            callId = callId,
            currentUserId = viewModel.currentUserId,
            isOnline = isOnline,
            onCallFinished = {
                CallNotificationHelper.cancelCallNotification(context)
                activeCallId = null
            }
        )
        return
    }

    // Full-screen Admin Dashboard
    if (showAdmin) {
        val adminVm: AdminViewModel = viewModel(
            key = "admin_${viewModel.currentUserId}",
            factory = viewModelFactory {
                initializer { AdminViewModel(viewModel.repository, viewModel.currentUserId) }
            }
        )
        AdminDashboardScreen(
            viewModel = adminVm,
            onBack = { showAdmin = false }
        )
        return
    }

    // Full-screen private chat thread
    val chatRoute = activeChat
    if (chatRoute != null) {
        val chatVm: ChatViewModel = viewModel(
            key = "chat_${chatRoute.chatId}_${viewModel.currentUserId}",
            factory = viewModelFactory {
                initializer {
                    ChatViewModel(
                        repository = viewModel.repository,
                        chatId = chatRoute.chatId,
                        currentUserId = viewModel.currentUserId,
                        myName = viewModel.currentDisplayName(),
                        peerUid = chatRoute.peerUid,
                        peerName = chatRoute.peerName
                    )
                }
            }
        )
        val peerProfile = directory.firstOrNull { it.userId == chatRoute.peerUid }
        val isBlocked = chatRoute.peerUid in blockedUids
        ChatThreadScreen(
            viewModel = chatVm,
            peerProfile = peerProfile,
            isBlocked = isBlocked,
            isOnline = isOnline,
            onBack = { activeChat = null },
            onVoiceCall = {
                viewModel.startCall(chatRoute.peerUid, chatRoute.peerName, "voice") { id ->
                    activeCallId = id
                }
            },
            onVideoCall = {
                viewModel.startCall(chatRoute.peerUid, chatRoute.peerName, "video") { id ->
                    activeCallId = id
                }
            },
            onToggleBlock = {
                if (isBlocked) viewModel.unblockUser(chatRoute.peerUid)
                else viewModel.blockUser(chatRoute.peerUid)
            },
            onReport = { reason, details ->
                viewModel.reportUser(chatRoute.peerUid, reason, details)
            }
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        val tabLabel: (HomeTab) -> String = { tab ->
            when (tab) {
                HomeTab.CHATS -> strings.navChats
                HomeTab.CALLS -> strings.navCalls
                HomeTab.CONTACTS -> strings.navContacts
                HomeTab.SETTINGS -> strings.navSettings
            }
        }

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    title = {
                        Text(
                            text = if (currentTab == HomeTab.CHATS) strings.appName else tabLabel(currentTab),
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 3.dp
                    ) {
                        HomeTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tabLabel(tab)
                                    )
                                },
                                label = { Text(tabLabel(tab)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { padding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                if (useRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        HomeTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tabLabel(tab)
                                    )
                                },
                                label = { Text(tabLabel(tab)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxSize()) {
                    AnimatedVisibility(visible = !isOnline) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = strings.networkOfflineBanner,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (currentTab) {
                        HomeTab.CHATS -> ChatsScreen(
                            currentUserId = viewModel.currentUserId,
                            chatsState = chatsState,
                            directoryState = directoryState,
                            blockedUids = blockedUids,
                            onOpenChat = { chatId, peerUid, peerName ->
                                activeChat = ActiveChatRoute(chatId, peerUid, peerName)
                            },
                            onStartChatWithUser = { peerUid, peerName ->
                                viewModel.openOrCreateChat(peerUid, peerName) { chatId ->
                                    activeChat = ActiveChatRoute(chatId, peerUid, peerName)
                                }
                            },
                            onBrowseContacts = { currentTab = HomeTab.CONTACTS }
                        )

                        HomeTab.CALLS -> CallsScreen(
                            currentUserId = viewModel.currentUserId,
                            callsState = callsState,
                            onPlaceCall = { peerUid, peerName, callType ->
                                viewModel.startCall(peerUid, peerName, callType) { id ->
                                    activeCallId = id
                                }
                            }
                        )

                        HomeTab.CONTACTS -> ContactsScreen(
                            directoryState = directoryState,
                            contactsState = contactsState,
                            blockedUids = blockedUids,
                            onStartChat = { peerUid, peerName ->
                                viewModel.openOrCreateChat(peerUid, peerName) { chatId ->
                                    activeChat = ActiveChatRoute(chatId, peerUid, peerName)
                                }
                            },
                            onPlaceCall = { peerUid, peerName, callType ->
                                viewModel.startCall(peerUid, peerName, callType) { id ->
                                    activeCallId = id
                                }
                            },
                            onSaveContact = viewModel::saveContact,
                            onRemoveContact = viewModel::removeContact,
                            onToggleBlock = { uid ->
                                if (uid in blockedUids) viewModel.unblockUser(uid)
                                else viewModel.blockUser(uid)
                            },
                            onReport = viewModel::reportUser
                        )

                        HomeTab.SETTINGS -> SettingsScreen(
                            profile = profile,
                            fallbackName = defaultDisplayName,
                            fallbackEmail = userEmail,
                            blockedUsers = blockedUsers,
                            isAdmin = isAdmin,
                            themeMode = themeMode,
                            language = language,
                            onEditProfile = { showEditProfile = true },
                            onThemeModeChange = onThemeModeChange,
                            onLanguageChange = onLanguageChange,
                            onUnblockUser = viewModel::unblockUser,
                            onOpenAdmin = { showAdmin = true },
                            onPhoneVerified = { verifiedPhone ->
                                viewModel.updateVerifiedPhone(verifiedPhone)
                            },
                            onDeleteAccount = { onError ->
                                viewModel.deleteAccount(
                                    recentLoginErrorMessage = strings.deleteAccountRecentLoginError,
                                    onSuccess = {
                                        performSignOut(
                                            credentialManager = credentialManager,
                                            scope = scope
                                        )
                                    },
                                    onError = onError
                                )
                            },
                            onSignOut = {
                                performSignOut(
                                    credentialManager = credentialManager,
                                    scope = scope,
                                    beforeSignOut = { viewModel.markOffline() }
                                )
                            }
                        )
                    }

                    // Live Incoming Call Banner
                    androidx.compose.animation.AnimatedVisibility(
                        visible = incomingCall != null,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                    ) {
                        incomingCall?.let { call ->
                            IncomingCallOverlay(
                                call = call,
                                onAccept = {
                                    CallNotificationHelper.cancelCallNotification(context)
                                    activeCallId = call.id
                                },
                                onDecline = {
                                    CallNotificationHelper.cancelCallNotification(context)
                                    viewModel.declineIncomingCall(call.id)
                                }
                            )
                        }
                    }
                }
                }
            }
        }
    }

    if (needsInitialProfile || showEditProfile) {
        val handleSeed = remember(userEmail, viewModel.currentUserId) {
            val base = (userEmail?.substringBefore("@") ?: defaultDisplayName)
                .lowercase()
                .replace(Regex("[^a-z0-9_]"), "")
            if (base.length >= 3) base.take(24)
            else "user_${viewModel.currentUserId.take(6).lowercase()}"
        }
        ProfileSetupDialog(
            existingProfile = profile,
            defaultName = defaultDisplayName,
            defaultHandleSeed = handleSeed,
            dismissable = !needsInitialProfile,
            onDismiss = { showEditProfile = false },
            onSave = { name, handle, country, phone, bio, discoverable ->
                viewModel.saveProfile(name, handle, country, phone, bio, discoverable) { ok ->
                    if (ok) showEditProfile = false
                }
            }
        )
    }
}
