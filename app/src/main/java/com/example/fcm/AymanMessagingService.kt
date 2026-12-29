package com.example.fcm

import android.util.Log
import com.example.data.AymanRepository
import com.example.webrtc.CallNotificationHelper
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AymanMessagingService : FirebaseMessagingService() {

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d("AymanFCM", "FCM token refreshed")
        val repo = AymanRepository(applicationContext)
        CoroutineScope(Dispatchers.IO).launch {
            repo.updateFcmToken(token)
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        when (data["type"]) {
            "incoming_call" -> {
                val callId = data["callId"] ?: return
                val callerName = data["callerName"] ?: "Ayman Call"
                val isVideo = data["callType"] == "video"
                CallNotificationHelper.showIncomingCallNotification(
                    applicationContext,
                    callId,
                    callerName,
                    isVideo
                )
            }
            "chat_message" -> {
                val chatId = data["chatId"] ?: return
                val peerUid = data["peerUid"] ?: return
                val peerName = data["peerName"] ?: "Ayman Call"
                val preview = data["preview"] ?: message.notification?.body ?: "New message"
                CallNotificationHelper.showMessageNotification(
                    applicationContext,
                    chatId,
                    peerUid,
                    peerName,
                    preview
                )
            }
        }
    }
}
