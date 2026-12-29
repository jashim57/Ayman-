package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AymanRepository
import com.example.data.NetworkMonitor
import com.example.data.PreferencesManager
import com.example.ui.auth.AuthScreen
import com.example.ui.screens.HomeShell
import com.example.ui.theme.AppLanguage
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.AymanCallTheme
import com.example.ui.viewmodel.AymanViewModel
import com.example.webrtc.CallNotificationHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var pendingCallId by mutableStateOf<String?>(null)
    private var pendingChatRoute by mutableStateOf<Triple<String, String, String>?>(null)
    private lateinit var repository: AymanRepository
    private lateinit var networkMonitor: NetworkMonitor

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val dbId = getString(R.string.firestore_database_id)
        repository = AymanRepository(FirebaseFirestore.getInstance(dbId))
        networkMonitor = NetworkMonitor(applicationContext)
        parseIntentExtras(intent)

        val prefs = PreferencesManager(applicationContext)

        setContent {
            val themeMode by prefs.themeMode.collectAsStateWithLifecycle(initialValue = AppThemeMode.SYSTEM)
            val language by prefs.language.collectAsStateWithLifecycle(initialValue = AppLanguage.EN)
            val isOnline by networkMonitor.isOnline.collectAsStateWithLifecycle()
            val scope = rememberCoroutineScope()

            AymanCallTheme(themeMode = themeMode, language = language) {
                AymanCallAppRoot(
                    themeMode = themeMode,
                    language = language,
                    isOnline = isOnline,
                    initialCallIdFromIntent = pendingCallId,
                    initialChatFromIntent = pendingChatRoute,
                    onClearIntentCall = { pendingCallId = null },
                    onClearIntentChat = { pendingChatRoute = null },
                    onThemeModeChange = { mode -> scope.launch { prefs.setThemeMode(mode) } },
                    onLanguageChange = { lang -> scope.launch { prefs.setLanguage(lang) } }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        parseIntentExtras(intent)
    }

    private fun parseIntentExtras(intent: Intent?) {
        if (intent == null) return
        val callId = intent.getStringExtra(CallNotificationHelper.EXTRA_CALL_ID)
        if (!callId.isNullOrBlank()) {
            pendingCallId = callId
            return
        }
        val chatId = intent.getStringExtra(CallNotificationHelper.EXTRA_CHAT_ID)
        val peerUid = intent.getStringExtra(CallNotificationHelper.EXTRA_PEER_UID)
        val peerName = intent.getStringExtra(CallNotificationHelper.EXTRA_PEER_NAME)
        if (!chatId.isNullOrBlank() && !peerUid.isNullOrBlank()) {
            pendingChatRoute = Triple(chatId, peerUid, peerName ?: "Contact")
        }
    }

    override fun onStart() {
        super.onStart()
        networkMonitor.start()
        if (Firebase.auth.currentUser != null) {
            lifecycleScope.launch { repository.setPresence(true) }
        }
    }

    override fun onStop() {
        super.onStop()
        networkMonitor.stop()
        if (Firebase.auth.currentUser != null) {
            lifecycleScope.launch { repository.setPresence(false) }
        }
    }
}

@Composable
private fun AymanCallAppRoot(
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
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            language = language,
            onLanguageChange = onLanguageChange,
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
    } else {
        key(user.uid) {
            val vm: AymanViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY])
                        val dbId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(dbId)
                        AymanViewModel(
                            repository = AymanRepository(db),
                            currentUserId = user.uid,
                            userEmail = user.email,
                            userEmailVerified = user.isEmailVerified,
                            defaultDisplayName = user.displayName,
                            defaultPhotoUrl = user.photoUrl?.toString()
                        )
                    }
                }
            )

            // Sync FCM registration token once user enables Cloud Messaging
            LaunchedEffect(user.uid) {
                try {
                    @Suppress("DEPRECATION")
                    FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                        if (!token.isNullOrBlank()) vm.syncFcmToken(token)
                    }
                } catch (_: Exception) {
                    // FCM not yet configured in console
                }
            }

            HomeShell(
                viewModel = vm,
                defaultDisplayName = user.displayName ?: "Ayman User",
                userEmail = user.email,
                themeMode = themeMode,
                language = language,
                isOnline = isOnline,
                initialCallIdFromIntent = initialCallIdFromIntent,
                initialChatFromIntent = initialChatFromIntent,
                onClearIntentCall = onClearIntentCall,
                onClearIntentChat = onClearIntentChat,
                onThemeModeChange = onThemeModeChange,
                onLanguageChange = onLanguageChange
            )
        }
    }
}
