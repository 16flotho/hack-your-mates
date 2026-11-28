package com.hackyourmates.app.calls

import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.hackyourmates.app.data.ApiClient
import com.hackyourmates.app.data.SessionStore
import kotlinx.coroutines.runBlocking

class CallMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) = PushRegistration.registerToken(this, token)

    override fun onMessageReceived(message: RemoteMessage) {
        if (message.data["type"] != "incoming_call") return
        val callId = message.data["callId"] ?: return
        val session = SessionStore(this)
        if (!session.isSignedIn) return
        runBlocking {
            runCatching { ApiClient(session, this@CallMessagingService).getPendingCall().call }
                .onSuccess { call ->
                    if (call != null && call.id == callId && call.status == "pending") IncomingCalls.report(this@CallMessagingService, call)
                }.onFailure { Log.w("CallMessagingService", "Could not fetch incoming call", it) }
        }
    }
}
