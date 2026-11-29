package com.hackyourmates.app.calls

import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.hackyourmates.app.data.ApiClient
import com.hackyourmates.app.data.SessionStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

class CallMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) = PushRegistration.registerToken(this, token)

    override fun onMessageReceived(message: RemoteMessage) {
        if (message.data["type"] != "incoming_call") return
        val callId = message.data["callId"] ?: return
        val session = SessionStore(this)
        if (!session.isSignedIn) return
        runBlocking {
            val api = ApiClient(session, this@CallMessagingService)
            runCatching { api.getPendingCall().call }
                .onSuccess { call ->
                    if (call == null || call.id != callId || call.status != "pending") return@onSuccess
                    // Ring only once the voice and face media are on the phone, so
                    // answering connects without a download gap. FCM gives a
                    // high-priority message roughly 20 s; stay well inside that.
                    val media = withTimeoutOrNull(PREFETCH_BUDGET_MS) {
                        var files = CallMedia.prefetch(api, call)
                        while (files == null) {
                            delay(1000L)
                            files = CallMedia.prefetch(api, call)
                        }
                        files
                    }
                    if (media != null) {
                        IncomingCalls.report(this@CallMessagingService, call)
                    } else {
                        Log.w("CallMessagingService", "Call media not ready in time; not ringing ${call.id}")
                    }
                }.onFailure { Log.w("CallMessagingService", "Could not fetch incoming call", it) }
        }
    }

    private companion object {
        const val PREFETCH_BUDGET_MS = 15_000L
    }
}
