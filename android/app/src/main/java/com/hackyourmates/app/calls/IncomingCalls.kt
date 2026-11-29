package com.hackyourmates.app.calls

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.telecom.Connection
import android.telecom.ConnectionRequest
import android.telecom.ConnectionService
import android.telecom.DisconnectCause
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import com.hackyourmates.app.MainActivity
import com.hackyourmates.app.R
import com.hackyourmates.app.data.ApiClient
import com.hackyourmates.app.data.PendingCallDto
import com.hackyourmates.app.data.SessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

object IncomingCalls {
    const val EXTRA_ID = "incoming_call_id"
    const val EXTRA_ANSWER = "answer_incoming_call"
    private const val CHANNEL = "incoming_calls"
    private val connections = ConcurrentHashMap<String, Connection>()
    @Volatile var appVisible = false
    private fun handle(context: Context) = PhoneAccountHandle(ComponentName(context, IncomingConnectionService::class.java), "hackyourmates_calls")

    fun report(context: Context, call: PendingCallDto) {
        if (appVisible || connections.containsKey(call.id) || call.expiresAt <= System.currentTimeMillis()) return
        val telecom = context.getSystemService(TelecomManager::class.java)
        try {
            telecom.registerPhoneAccount(PhoneAccount.builder(handle(context), "Video call")
                .setIcon(Icon.createWithResource(context, R.drawable.ic_call_generic))
                .setCapabilities(PhoneAccount.CAPABILITY_SELF_MANAGED).build())
            val extras = Bundle().apply {
                putString(EXTRA_ID, call.id)
                putString("caller_name", call.callerName)
                putLong("expires_at", call.expiresAt)
                putParcelable(TelecomManager.EXTRA_INCOMING_CALL_ADDRESS, Uri.fromParts("sip", call.id, null))
            }
            telecom.addNewIncomingCall(handle(context), extras)
        } catch (error: Exception) {
            Log.w("IncomingCalls", "Could not report incoming call", error)
        }
    }

    fun show(context: Context, id: String, caller: String, expiresAt: Long) {
        if (expiresAt <= System.currentTimeMillis()) { finish(context, id); return }
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Incoming calls", NotificationManager.IMPORTANCE_HIGH))
        fun activity(answer: Boolean): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).putExtra(EXTRA_ID, id).putExtra(EXTRA_ANSWER, answer)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            return PendingIntent.getActivity(context, if (answer) 2 else 1, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
        val decline = PendingIntent.getBroadcast(context, 3, Intent(context, DeclineCallReceiver::class.java).putExtra(EXTRA_ID, id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val person = Person.Builder().setName(caller).setImportant(true).build()
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_call_generic)
            .setCategory(NotificationCompat.CATEGORY_CALL).setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true).setTimeoutAfter(expiresAt - System.currentTimeMillis())
            .setStyle(NotificationCompat.CallStyle.forIncomingCall(person, decline, activity(true)))
            .setFullScreenIntent(activity(false), true).setContentIntent(activity(false)).build()
        manager.notify(id.hashCode(), notification)
        Handler(Looper.getMainLooper()).postDelayed({
            if (connections[id]?.state == Connection.STATE_RINGING) finish(context, id)
        }, expiresAt - System.currentTimeMillis())
    }

    fun remember(id: String, connection: Connection) { connections[id] = connection }
    fun showInApp(context: Context, id: String) {
        context.getSystemService(NotificationManager::class.java).cancel(id.hashCode())
    }
    fun answer(context: Context, id: String) {
        // Release the Telecom Connection once the in-app call screen takes over. Keeping it
        // ACTIVE holds Telecom's locked VoIP audio focus, which causes Android WebView's
        // AudioFocusDelegate (USAGE_MEDIA) to be denied and freezes WebRTC <video> playback.
        finish(context, id)
    }
    fun finish(context: Context, id: String) {
        context.getSystemService(NotificationManager::class.java).cancel(id.hashCode())
        connections.remove(id)?.apply { setDisconnected(DisconnectCause(DisconnectCause.LOCAL)); destroy() }
    }

    fun decline(context: Context, id: String, done: (() -> Unit)? = null) {
        finish(context, id)
        val session = SessionStore(context)
        CoroutineScope(Dispatchers.IO).launch {
            try { runCatching { ApiClient(session, context).declineCall(id) } } finally { done?.invoke() }
        }
    }
}

class IncomingConnectionService : ConnectionService() {
    override fun onCreateIncomingConnection(handle: PhoneAccountHandle?, request: ConnectionRequest): Connection {
        val extras = request.extras
        val id = extras.getString(IncomingCalls.EXTRA_ID).orEmpty()
        val caller = extras.getString("caller_name").orEmpty()
        val expiresAt = extras.getLong("expires_at")
        return object : Connection() {
            init {
                connectionProperties = PROPERTY_SELF_MANAGED
                setCallerDisplayName(caller, TelecomManager.PRESENTATION_ALLOWED)
                setRinging()
                IncomingCalls.remember(id, this)
            }
            override fun onShowIncomingCallUi() = IncomingCalls.show(this@IncomingConnectionService, id, caller, expiresAt)
            override fun onReject() = IncomingCalls.decline(this@IncomingConnectionService, id)
            override fun onDisconnect() = IncomingCalls.decline(this@IncomingConnectionService, id)
            override fun onAnswer() {
                val intent = Intent(this@IncomingConnectionService, MainActivity::class.java)
                    .putExtra(IncomingCalls.EXTRA_ID, id).putExtra(IncomingCalls.EXTRA_ANSWER, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                startActivity(intent)
            }
        }
    }
}

class DeclineCallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(IncomingCalls.EXTRA_ID) ?: return
        val pending = goAsync()
        IncomingCalls.decline(context, id) { pending.finish() }
    }
}
