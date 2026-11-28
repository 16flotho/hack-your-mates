package com.hackyourmates.app.calls

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.hackyourmates.app.data.SessionStore
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException

object PushRegistration {
    private val client = OkHttpClient()
    private const val TAG = "PushRegistration"

    fun register(context: Context) {
        if (FirebaseApp.getApps(context).isEmpty()) return
        FirebaseMessaging.getInstance().token.addOnSuccessListener { registerToken(context, it) }
            .addOnFailureListener { Log.w(TAG, "Could not obtain push token", it) }
    }

    fun registerToken(context: Context, token: String) {
        val session = SessionStore(context)
        if (!session.isSignedIn) return
        send(session.baseUrl, session.token ?: return, token, false)
    }

    fun unregister(context: Context) {
        val session = SessionStore(context)
        val auth = session.token ?: return
        val baseUrl = session.baseUrl
        if (FirebaseApp.getApps(context).isEmpty()) return
        FirebaseMessaging.getInstance().token.addOnSuccessListener { send(baseUrl, auth, it, true) }
    }

    private fun send(baseUrl: String, auth: String, token: String, delete: Boolean) {
        val body = JSONObject().put("token", token).toString().toRequestBody("application/json".toMediaType())
        val request = Request.Builder().url("$baseUrl/api/push-device").header("Authorization", "Bearer $auth")
            .method(if (delete) "DELETE" else "PUT", body).build()
        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { Log.w(TAG, "Push registration failed", e) }
            override fun onResponse(call: Call, response: okhttp3.Response) { response.use { if (!it.isSuccessful) Log.w(TAG, "Push registration failed: ${it.code}") } }
        })
    }
}
