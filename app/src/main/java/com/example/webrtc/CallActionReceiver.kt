package com.example.webrtc

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.AymanRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val callId = intent.getStringExtra(CallNotificationHelper.EXTRA_CALL_ID) ?: return

        if (action == ACTION_DECLINE_CALL) {
            val pending = goAsync()
            CallNotificationHelper.cancelCallNotification(context)
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    AymanRepository(context.applicationContext)
                        .updateCallStatus(callId, "rejected", 0L)
                } finally {
                    pending.finish()
                }
            }
        }
    }

    companion object {
        const val ACTION_DECLINE_CALL = "com.aymancall.app.ACTION_DECLINE_CALL"
    }
}
