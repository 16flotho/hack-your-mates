package com.hackyourmates.app.data

import android.content.Context
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody

class ApiException(
    val statusCode: Int,
    override val message: String,
) : IOException(message)

@Serializable
private data class ErrorBody(
    val error: String? = null,
    val message: String? = null,
)

class ApiClient(
    private val sessionStore: SessionStore,
    private val context: Context,
) {
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
        coerceInputValues = true
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun buildUrl(path: String): String {
        if (path.startsWith("http://") || path.startsWith("https://")) return path
        val normalized = if (path.startsWith("/")) path else "/$path"
        return "${sessionStore.baseUrl}$normalized"
    }

    private fun Request.Builder.withAuth(): Request.Builder {
        val token = sessionStore.token
        if (!token.isNullOrBlank()) {
            header("Authorization", "Bearer $token")
        }
        return this
    }

    private suspend inline fun <reified T> executeJson(request: Request): T = withContext(Dispatchers.IO) {
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val parsedMsg = runCatching {
                    val err = json.decodeFromString<ErrorBody>(raw)
                    err.error ?: err.message
                }.getOrNull()
                throw ApiException(
                    statusCode = response.code,
                    message = parsedMsg ?: "Request failed (${response.code})",
                )
            }
            if (raw.isBlank()) {
                return@use json.decodeFromString<T>("{}")
            }
            json.decodeFromString<T>(raw)
        }
    }

    private inline fun <reified B> postJsonRequest(
        path: String,
        body: B,
        extraHeaders: Map<String, String> = emptyMap(),
    ): Request {
        val payload = json.encodeToString(body).toRequestBody(jsonMediaType)
        val builder = Request.Builder()
            .url(buildUrl(path))
            .withAuth()
            .post(payload)
        extraHeaders.forEach { (k, v) -> builder.header(k, v) }
        return builder.build()
    }

    private fun emptyPostRequest(
        path: String,
        extraHeaders: Map<String, String> = emptyMap(),
    ): Request {
        val payload = "{}".toRequestBody(jsonMediaType)
        val builder = Request.Builder()
            .url(buildUrl(path))
            .withAuth()
            .post(payload)
        extraHeaders.forEach { (k, v) -> builder.header(k, v) }
        return builder.build()
    }

    private fun getRequest(path: String): Request =
        Request.Builder()
            .url(buildUrl(path))
            .withAuth()
            .get()
            .build()

    suspend fun checkHealth(): HealthResponse =
        executeJson(getRequest("/api/health"))

    suspend fun demoReset(secret: String): DemoResetResponse =
        executeJson(
            emptyPostRequest(
                path = "/api/demo/reset",
                extraHeaders = if (secret.isNotBlank()) mapOf("X-Demo-Reset-Secret" to secret) else emptyMap(),
            ),
        )

    suspend fun getInvite(code: String): InviteInfo =
        executeJson(getRequest("/api/invites/${code.trim()}"))

    suspend fun joinWithInvite(code: String, request: JoinRequest): AuthResponse =
        executeJson(postJsonRequest("/api/join/${code.trim()}", request))

    suspend fun login(email: String, password: String): AuthResponse =
        executeJson(postJsonRequest("/api/auth/login", LoginRequest(email.trim(), password)))

    suspend fun getMe(): UserProfile =
        executeJson(getRequest("/api/me"))

    suspend fun submitConsent(request: ConsentRequest): ConsentResponse =
        executeJson(postJsonRequest("/api/onboarding/consent", request))

    suspend fun setVideoConsent(request: VideoConsentRequest): VideoConsentResponse =
        executeJson(postJsonRequest("/api/consent/video", request))

    suspend fun deleteVoice(): DeleteVoiceResponse =
        executeJson(
            Request.Builder()
                .url(buildUrl("/api/voice"))
                .withAuth()
                .delete()
                .build(),
        )

    suspend fun uploadAvatarVideo(videoFile: File): AvatarUploadResponse = withContext(Dispatchers.IO) {
        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "video",
                videoFile.name,
                videoFile.asRequestBody("video/mp4".toMediaType()),
            )
            .build()
        val request = Request.Builder()
            .url(buildUrl("/api/onboarding/avatar"))
            .withAuth()
            .post(multipart)
            .build()
        executeJson(request)
    }

    suspend fun deleteAvatar(): DeleteAvatarResponse =
        executeJson(
            Request.Builder()
                .url(buildUrl("/api/avatar"))
                .withAuth()
                .delete()
                .build(),
        )

    suspend fun getInterviewQuestions(groupId: String? = null): InterviewQuestionsResponse {
        val query = if (!groupId.isNullOrBlank()) "?groupId=$groupId" else ""
        return executeJson(getRequest("/api/onboarding/interview/questions$query"))
    }

    suspend fun submitInterviewAnswer(
        groupId: String,
        questionIndex: Int,
        audioFile: File?,
        textAnswer: String?,
    ): InterviewAnswerResponse = withContext(Dispatchers.IO) {
        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("groupId", groupId)
            .addFormDataPart("questionIndex", questionIndex.toString())

        if (!textAnswer.isNullOrBlank()) {
            multipart.addFormDataPart("textAnswer", textAnswer.trim())
        }
        if (audioFile != null && audioFile.exists()) {
            val mediaType = "audio/mp4".toMediaType()
            multipart.addFormDataPart(
                "audio",
                audioFile.name,
                audioFile.asRequestBody(mediaType),
            )
        }

        val request = Request.Builder()
            .url(buildUrl("/api/onboarding/interview/answer"))
            .withAuth()
            .post(multipart.build())
            .build()
        executeJson(request)
    }

    suspend fun finishInterview(groupId: String): InterviewFinishResponse {
        @Serializable
        data class FinishBody(val groupId: String)
        return executeJson(postJsonRequest("/api/onboarding/interview/finish", FinishBody(groupId)))
    }

    suspend fun getLearn(groupId: String? = null): LearnResponse {
        val query = if (!groupId.isNullOrBlank()) "?groupId=$groupId" else ""
        return executeJson(getRequest("/api/learn$query"))
    }

    suspend fun completeLesson(slug: String, answers: List<Int>, correctCount: Int): CompleteLessonResponse =
        executeJson(postJsonRequest("/api/learn/$slug/complete", CompleteLessonRequest(answers, correctCount)))

    suspend fun getPractice(groupId: String? = null): PracticeResponse {
        val query = if (!groupId.isNullOrBlank()) "?groupId=$groupId" else ""
        return executeJson(getRequest("/api/practice$query"))
    }

    suspend fun createGroup(name: String, description: String = ""): GroupDto =
        executeJson<GroupEnvelope>(postJsonRequest("/api/groups", CreateGroupRequest(name, description))).group

    suspend fun joinGroupByCode(inviteCode: String): GroupDto =
        executeJson<GroupEnvelope>(postJsonRequest("/api/groups/join", JoinGroupCodeRequest(inviteCode.trim()))).group

    suspend fun createExercise(request: CreateExerciseRequest): CreateExerciseResponse {
        val normalized = if (request.recipientIds.isEmpty() && request.targetIds.isNotEmpty()) {
            request.copy(recipientIds = request.targetIds)
        } else {
            request
        }
        return executeJson(postJsonRequest("/api/exercises", normalized))
    }

    suspend fun getLiveResults(exerciseId: String): LiveResultsResponse =
        executeJson(getRequest("/api/results/$exerciseId/live"))

    suspend fun getPendingCall(): PendingCallResponse =
        executeJson(getRequest("/api/calls/pending"))

    suspend fun answerCall(callId: String): CallActionResponse =
        executeJson(emptyPostRequest("/api/calls/$callId/answer"))

    suspend fun declineCall(callId: String): CallActionResponse =
        executeJson(emptyPostRequest("/api/calls/$callId/decline"))

    suspend fun getExerciseDetail(token: String): ExerciseDetailResponse =
        executeJson(getRequest("/api/exercise/${token.trim()}"))

    suspend fun revealExercise(token: String): RevealResponse =
        executeJson(emptyPostRequest("/api/exercise/${token.trim()}/reveal"))

    suspend fun tapExerciseFlag(token: String, regionId: String): FlagTapResponse =
        executeJson(postJsonRequest("/api/exercise/${token.trim()}/flag", FlagTapRequest(region = regionId)))

    suspend fun submitReportCode(code: String): ReportResponse =
        executeJson(postJsonRequest("/api/reports", ReportRequest(reportCode = code.trim())))

    suspend fun downloadAuthorizedAudio(audioPathOrUrl: String, filePrefix: String): File =
        downloadAuthorizedMedia(audioPathOrUrl, filePrefix, "mp3")

    suspend fun downloadAuthorizedVideo(videoPathOrUrl: String, filePrefix: String): File =
        downloadAuthorizedMedia(videoPathOrUrl, filePrefix, "mp4")

    private suspend fun downloadAuthorizedMedia(
        pathOrUrl: String,
        filePrefix: String,
        ext: String,
    ): File = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(buildUrl(pathOrUrl))
            .withAuth()
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw ApiException(response.code, "Media download failed (${response.code})")
            }
            val bytes = response.body?.bytes()
            if (response.code == 204 || bytes == null || bytes.isEmpty()) {
                throw ApiException(204, "No media returned")
            }
            val outFile = File(context.cacheDir, "${filePrefix}_${System.currentTimeMillis()}.$ext")
            outFile.writeBytes(bytes)
            outFile
        }
    }
}
