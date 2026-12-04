package com.example.notifications

import android.util.Log
import com.example.R
import com.example.data.UserAndChatRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class ConnectNowMessagingService : FirebaseMessagingService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d("ConnectNowFCM", "FCM token refreshed")
        val uid = Firebase.auth.currentUser?.uid ?: return
        serviceScope.launch {
            runCatching {
                val dbId = applicationContext.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                UserAndChatRepository(db).saveFcmToken(uid, token)
            }
        }
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        val title = remoteMessage.notification?.title ?: remoteMessage.data["senderName"] ?: "CONNECT NOW"
        val body = remoteMessage.notification?.body ?: remoteMessage.data["body"] ?: "New message received"
        val callId = remoteMessage.data["callId"]
        if (!callId.isNullOrBlank()) {
            val isVideo = remoteMessage.data["callType"] == "video"
            NotificationHelper.showIncomingCallNotification(applicationContext, callId, title, isVideo)
        } else {
            NotificationHelper.showMessageNotification(
                applicationContext,
                System.currentTimeMillis().toInt(),
                title,
                body
            )
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
