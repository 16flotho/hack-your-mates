package com.hackyourmates.app.calls

import android.util.Log
import com.hackyourmates.app.data.ApiClient
import com.hackyourmates.app.data.PendingCallDto
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Voice (and, for video calls, face media) of one call, already on disk. */
data class CallMediaFiles(val audio: File, val video: File?)

/**
 * Downloads a call's media before the phone rings, so answering plays at once.
 *
 * Both the in-app poller and the push service ask for the same call; concurrent
 * requests for one call share a single download.
 */
object CallMedia {
    private const val TAG = "CallMedia"
    private val ready = ConcurrentHashMap<String, CallMediaFiles>()
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<CallMediaFiles?>>()

    fun cached(callId: String): CallMediaFiles? =
        ready[callId]?.takeIf { it.audio.exists() && (it.video?.exists() ?: true) }

    /** Returns the call's media once fully downloaded, or null if any part failed. */
    suspend fun prefetch(api: ApiClient, call: PendingCallDto): CallMediaFiles? {
        cached(call.id)?.let { return it }
        val mine = CompletableDeferred<CallMediaFiles?>()
        val existing = inFlight.putIfAbsent(call.id, mine)
        if (existing != null) return existing.await()
        val result = runCatching { download(api, call) }
            .onFailure { Log.w(TAG, "Prefetch failed for call ${call.id}", it) }
            .getOrNull()
        if (result != null) ready[call.id] = result
        inFlight.remove(call.id)
        mine.complete(result)
        return result
    }

    fun release(callId: String) {
        ready.remove(callId)?.let { files ->
            files.audio.delete()
            files.video?.delete()
        }
    }

    private suspend fun download(api: ApiClient, call: PendingCallDto): CallMediaFiles = coroutineScope {
        val videoUrl = call.videoUrl
        val video = if (call.callType == "video" && !videoUrl.isNullOrBlank()) {
            async { api.downloadAuthorizedVideo(videoUrl, "call_video_${call.id}") }
        } else {
            null
        }
        if (video != null && call.videoHasVoice) {
            // The render carries the speech; its own track keeps lips and voice in sync.
            val file = video.await()
            return@coroutineScope CallMediaFiles(audio = file, video = file)
        }
        val audio = async {
            api.downloadAuthorizedAudio(call.audioUrl ?: "/api/calls/${call.id}/audio", "call_${call.id}")
        }
        CallMediaFiles(audio = audio.await(), video = video?.await())
    }
}
