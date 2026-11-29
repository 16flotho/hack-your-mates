package com.hackyourmates.app.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hackyourmates.app.data.ApiClient
import com.hackyourmates.app.data.ApiException
import com.hackyourmates.app.data.AudioHelper
import com.hackyourmates.app.data.BitesFormatter
import com.hackyourmates.app.data.ConsentRequest
import com.hackyourmates.app.data.CreateExerciseRequest
import com.hackyourmates.app.data.DebriefState
import com.hackyourmates.app.data.ExerciseDetailResponse
import com.hackyourmates.app.data.InterviewContext
import com.hackyourmates.app.data.InterviewFinishResponse
import com.hackyourmates.app.data.InterviewQuestion
import com.hackyourmates.app.data.InviteInfo
import com.hackyourmates.app.data.JoinRequest
import com.hackyourmates.app.data.LearnResponse
import com.hackyourmates.app.data.LearningModule
import com.hackyourmates.app.data.LiveResultsResponse
import com.hackyourmates.app.data.PendingCallDto
import com.hackyourmates.app.data.PracticeResponse
import com.hackyourmates.app.data.RealtimeCallSessionDto
import com.hackyourmates.app.data.SessionStore
import com.hackyourmates.app.data.UserProfile
import com.hackyourmates.app.data.VideoConsentRequest
import kotlinx.coroutines.async
import com.hackyourmates.app.calls.PushRegistration
import com.hackyourmates.app.calls.CallMedia
import com.hackyourmates.app.calls.IncomingCalls
import java.io.File
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class MainTab {
    LEARN,
    PRACTICE,
}

enum class IncomingCallUiPhase {
    RINGING,
    PLAYING,
    ENDED,
}

data class IncomingCallUiState(
    val call: PendingCallDto,
    val phase: IncomingCallUiPhase = IncomingCallUiPhase.RINGING,
    val waveformLevel: Float = 0f,
    val videoFilePath: String? = null,
    /** Non-null while an Anam real-time WebRTC video call is connecting or streaming. */
    val realtimeSession: RealtimeCallSessionDto? = null,
    /**
     * True once a realtime call is known to play as cloned audio instead (no session token,
     * or WebRTC failed to connect). Until then the overlay keeps the preloaded player alive.
     */
    val realtimeFallback: Boolean = false,
    /** False while the answered call is still "connecting"; the timer starts once true. */
    val connected: Boolean = false,
    val error: String? = null,
)

data class AppUiState(
    val isSignedIn: Boolean = false,
    val baseUrl: String = SessionStore.DEFAULT_BASE_URL,
    val user: UserProfile? = null,
    val activeGroupId: String? = null,
    val activeTab: MainTab = MainTab.LEARN,
    val isLoading: Boolean = false,
    val bannerMessage: String? = null,
    val errorMessage: String? = null,

    // Server & Demo tools
    val healthStatus: String? = null,
    val isCheckingHealth: Boolean = false,
    val isResettingDemo: Boolean = false,

    // Invite & Join
    val inviteInfo: InviteInfo? = null,
    val inviteLoading: Boolean = false,
    val inviteError: String? = null,

    // Consent & Interview
    val onboardingGroupId: String = "",
    val onboardingOwnerName: String = "",
    val onboardingGroupName: String = "",
    val exerciseConsent: Boolean = false,
    val voiceConsent: Boolean = false,
    val videoConsent: Boolean = false,
    val isUploadingAvatar: Boolean = false,
    val interviewQuestions: List<InterviewQuestion> = emptyList(),
    val currentQuestionIndex: Int = 0,
    /** All interview questions answered; the voice-clone consent step comes next. */
    val interviewAnswersDone: Boolean = false,
    val isRecordingAnswer: Boolean = false,
    val recordingSeconds: Int = 0,
    val totalInterviewSeconds: Int = 0,
    val micAmplitude: Float = 0f,
    val isPlayingQuestionTts: Boolean = false,
    val isUploadingAnswer: Boolean = false,
    val lastTranscript: String? = null,
    val interviewFinish: InterviewFinishResponse? = null,

    // Learn & Lesson
    val learnData: LearnResponse? = null,
    val isLoadingLearn: Boolean = true,
    val learnLoadError: Boolean = false,
    val justUnlockedMission: Boolean = false,
    val activeLesson: LearningModule? = null,

    // Practice & Attack
    val practiceData: PracticeResponse? = null,
    val liveResults: LiveResultsResponse? = null,
    val pendingLaunchExerciseId: String? = null,
    val isLaunchingExercise: Boolean = false,

    // Incoming Call
    val incomingCall: IncomingCallUiState? = null,

    // Phished & Debrief
    val exerciseDetail: ExerciseDetailResponse? = null,
    val debriefState: DebriefState = DebriefState(),
    val isLoadingExercise: Boolean = false,
    val isRevealingExercise: Boolean = false,

    // Suspicious email reported animation
    val reportedAnimationMessage: String? = null,
)

class AppViewModel(application: Application) : AndroidViewModel(application) {

    val sessionStore = SessionStore(application)
    val apiClient = ApiClient(sessionStore, application)
    val audioHelper = AudioHelper(application)

    private val _uiState = MutableStateFlow(
        AppUiState(
            isSignedIn = sessionStore.isSignedIn,
            baseUrl = sessionStore.baseUrl,
            activeGroupId = sessionStore.activeGroupId,
        ),
    )
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    private var callPollingJob: Job? = null
    private var bitesPollingJob: Job? = null
    private var recordingTimerJob: Job? = null
    private var questionTtsJob: Job? = null
    private var realtimeConnectTimeoutJob: Job? = null
    private var realtimeWatchdogJob: Job? = null
    private var lastHandledCallId: String? = null

    init {
        if (sessionStore.isSignedIn) {
            refreshSessionAndTabs()
        }
    }

    fun clearNotices() {
        _uiState.update { it.copy(bannerMessage = null, errorMessage = null) }
    }

    fun setTab(tab: MainTab) {
        _uiState.update { it.copy(activeTab = tab) }
        if (tab == MainTab.LEARN) refreshLearn() else refreshPractice()
    }

    fun updateBaseUrl(newUrl: String) {
        sessionStore.baseUrl = newUrl
        _uiState.update { it.copy(baseUrl = sessionStore.baseUrl, healthStatus = null) }
    }

    fun checkServerHealth() {
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingHealth = true, healthStatus = null) }
            runCatching { apiClient.checkHealth() }
                .onSuccess { res ->
                    _uiState.update {
                        it.copy(
                            isCheckingHealth = false,
                            healthStatus = "Connected (${res.service}, demoMode=${res.demoMode})",
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isCheckingHealth = false,
                            healthStatus = "Error: ${err.message ?: "Unable to reach server"}",
                        )
                    }
                }
        }
    }

    fun triggerDemoReset(onDone: (String) -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(isResettingDemo = true, errorMessage = null) }
            runCatching { apiClient.demoReset() }
                .onSuccess { res ->
                    _uiState.update {
                        it.copy(
                            isResettingDemo = false,
                            healthStatus = res.message,
                            bannerMessage = res.message,
                        )
                    }
                    onDone(res.message)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isResettingDemo = false,
                            healthStatus = "Reset failed: ${err.message}",
                        )
                    }
                }
        }
    }

    fun signIn(email: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                val auth = apiClient.login(email)
                sessionStore.saveSession(auth)
                val me = runCatching { apiClient.getMe() }.getOrNull() ?: auth.resolvedUser()
                me?.let { sessionStore.saveUser(it) }
                me
            }.onSuccess { user ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isSignedIn = true,
                        user = user,
                        activeGroupId = sessionStore.activeGroupId ?: user?.groups?.firstOrNull()?.id,
                    )
                }
                refreshLearn()
                refreshPractice()
                startCallPolling()
                PushRegistration.register(getApplication())
                onSuccess()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "Sign in failed.",
                    )
                }
            }
        }
    }

    fun signOut(onSignedOut: () -> Unit = {}) {
        PushRegistration.unregister(getApplication())
        stopCallPolling()
        stopBitesPolling()
        audioHelper.release()
        lastHandledCallId = null
        sessionStore.clearSession()
        _uiState.update {
            AppUiState(
                isSignedIn = false,
                baseUrl = sessionStore.baseUrl,
            )
        }
        onSignedOut()
    }

    fun loadInvite(code: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(inviteLoading = true, inviteError = null, inviteInfo = null) }
            runCatching { apiClient.getInvite(code) }
                .onSuccess { info ->
                    _uiState.update {
                        it.copy(
                            inviteLoading = false,
                            inviteInfo = info,
                            inviteError = if (!info.valid) "This invite has expired or is invalid." else null,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            inviteLoading = false,
                            inviteError = err.message ?: "This invite has expired.",
                        )
                    }
                }
        }
    }

    fun submitJoin(
        code: String,
        name: String,
        email: String,
        phone: String?,
        personalContext: String,
        onJoined: (groupId: String, ownerName: String, groupName: String) -> Unit,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                val res = apiClient.joinWithInvite(
                    code = code,
                    request = JoinRequest(
                        name = name.trim(),
                        email = email.trim(),
                        phone = phone?.trim()?.takeIf { it.isNotEmpty() },
                        personalContext = personalContext.trim(),
                    ),
                )
                sessionStore.saveSession(res)
                PushRegistration.register(getApplication())
                res
            }.onSuccess { res ->
                val info = _uiState.value.inviteInfo
                val gid = res.groupId ?: sessionStore.activeGroupId ?: ""
                val ownerName = res.ownerName ?: info?.ownerName ?: "Jonas"
                val groupName = res.groupName ?: info?.groupName ?: "Uni crew"
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isSignedIn = true,
                        user = res.resolvedUser(),
                        activeGroupId = gid.ifBlank { null },
                        onboardingGroupId = gid,
                        onboardingOwnerName = ownerName,
                        onboardingGroupName = groupName,
                        exerciseConsent = false,
                        voiceConsent = false,
                    )
                }
                onJoined(gid, ownerName, groupName)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "Unable to join group.",
                    )
                }
            }
        }
    }

    fun submitConsent(
        groupId: String,
        exerciseConsent: Boolean,
        voiceConsent: Boolean,
        videoConsent: Boolean? = null,
        onContinue: () -> Unit,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                apiClient.submitConsent(
                    ConsentRequest(
                        groupId = groupId,
                        exerciseConsent = exerciseConsent,
                        voiceConsent = voiceConsent,
                        videoConsent = videoConsent,
                    ),
                )
            }.onSuccess {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        onboardingGroupId = groupId,
                        exerciseConsent = exerciseConsent,
                        voiceConsent = voiceConsent,
                        videoConsent = videoConsent ?: it.videoConsent,
                    )
                }
                onContinue()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "Could not save consent.",
                    )
                }
            }
        }
    }

    /** Toggles voice consent from the voice interview page, keeping the attack opt-in unchanged. */
    fun setVoiceConsent(groupId: String, enabled: Boolean) {
        val state = _uiState.value
        val exercise = state.exerciseConsent || state.practiceData?.canReceiveExercises == true
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                apiClient.submitConsent(
                    ConsentRequest(groupId = groupId, exerciseConsent = exercise, voiceConsent = enabled),
                )
            }.onSuccess {
                _uiState.update {
                    // The switch also reads practiceData, so keep it in step.
                    val practice = it.practiceData?.takeIf { p -> p.activeGroup?.id == groupId }
                    it.copy(
                        isLoading = false,
                        voiceConsent = enabled,
                        practiceData = practice?.copy(
                            hasVoiceConsent = enabled,
                            activeGroup = practice.activeGroup?.copy(voiceConsent = enabled),
                        ) ?: it.practiceData,
                    )
                }
                refreshPractice(groupId)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = err.message ?: "Could not save voice choice.")
                }
            }
        }
    }

    fun loadInterviewQuestions(groupId: String) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    onboardingGroupId = groupId,
                    isLoading = true,
                    errorMessage = null,
                    currentQuestionIndex = 0,
                    interviewAnswersDone = false,
                    lastTranscript = null,
                    totalInterviewSeconds = 0,
                )
            }
            runCatching { apiClient.getInterviewQuestions(groupId) }
                .onSuccess { res ->
                    val fallbackQuestions = if (res.questions.isNotEmpty()) {
                        res.questions
                    } else {
                        val owner = res.ownerName.ifBlank { _uiState.value.onboardingOwnerName.ifBlank { "Jonas" } }
                        listOf(
                            InterviewQuestion(
                                id = "q1",
                                index = 0,
                                text = "Hey! Why do you want to join $owner's group?",
                            ),
                        )
                    }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            interviewQuestions = fallbackQuestions,
                            onboardingOwnerName = res.ownerName.ifBlank { it.onboardingOwnerName },
                            onboardingGroupName = res.groupName.orEmpty().ifBlank { it.onboardingGroupName },
                        )
                    }
                    playCurrentQuestionTts()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.message ?: "Unable to load interview questions.",
                        )
                    }
                }
        }
    }

    fun playCurrentQuestionTts() {
        val state = _uiState.value
        val question = state.interviewQuestions.getOrNull(state.currentQuestionIndex) ?: return
        val audioUrl = question.audioUrl ?: return
        questionTtsJob?.cancel()
        questionTtsJob = viewModelScope.launch {
            _uiState.update { it.copy(isPlayingQuestionTts = true) }
            runCatching {
                apiClient.downloadAuthorizedAudio(audioUrl, "q_${question.index}")
            }.onSuccess { file ->
                if (_uiState.value.isRecordingAnswer) {
                    file.delete()
                    _uiState.update { it.copy(isPlayingQuestionTts = false) }
                    return@onSuccess
                }
                audioHelper.playAudioFile(
                    file = file,
                    onCompleted = {
                        _uiState.update { it.copy(isPlayingQuestionTts = false) }
                    },
                    onError = {
                        _uiState.update { it.copy(isPlayingQuestionTts = false) }
                    },
                )
            }.onFailure {
                _uiState.update { it.copy(isPlayingQuestionTts = false) }
            }
        }
    }

    fun stopInterviewAudio() {
        questionTtsJob?.cancel()
        questionTtsJob = null
        recordingTimerJob?.cancel()
        recordingTimerJob = null
        if (_uiState.value.isRecordingAnswer) {
            audioHelper.stopRecording()?.delete()
        }
        audioHelper.stopPlayback()
        _uiState.update { it.copy(isPlayingQuestionTts = false, isRecordingAnswer = false) }
    }

    fun startRecordingAnswer() {
        questionTtsJob?.cancel()
        questionTtsJob = null
        audioHelper.stopPlayback()
        _uiState.update { it.copy(isPlayingQuestionTts = false, errorMessage = null) }
        val started = audioHelper.startRecording(
            scope = viewModelScope,
            onAmplitude = { amp ->
                _uiState.update { it.copy(micAmplitude = amp) }
            },
            onError = { msg ->
                _uiState.update { it.copy(isRecordingAnswer = false, errorMessage = msg) }
            },
        )
        if (started) {
            _uiState.update { it.copy(isRecordingAnswer = true, recordingSeconds = 0) }
            recordingTimerJob?.cancel()
            recordingTimerJob = viewModelScope.launch {
                while (isActive) {
                    delay(1000L)
                    _uiState.update {
                        it.copy(
                            recordingSeconds = it.recordingSeconds + 1,
                            totalInterviewSeconds = it.totalInterviewSeconds + 1,
                        )
                    }
                }
            }
        }
    }

    fun stopAndSubmitAudioAnswer(groupId: String, onAllFinished: () -> Unit) {
        recordingTimerJob?.cancel()
        recordingTimerJob = null
        val file: File? = audioHelper.stopRecording()
        _uiState.update { it.copy(isRecordingAnswer = false, micAmplitude = 0f) }
        if (file == null) {
            _uiState.update { it.copy(errorMessage = "No audio captured. Hold or tap to speak, or type your answer below.") }
            return
        }
        submitInterviewAnswer(groupId = groupId, audioFile = file, textAnswer = null, onAllFinished = onAllFinished)
    }

    fun submitTypedAnswer(groupId: String, text: String, onAllFinished: () -> Unit) {
        if (text.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Please enter a brief answer first.") }
            return
        }
        submitInterviewAnswer(groupId = groupId, audioFile = null, textAnswer = text, onAllFinished = onAllFinished)
    }

    private fun submitInterviewAnswer(
        groupId: String,
        audioFile: File?,
        textAnswer: String?,
        onAllFinished: () -> Unit,
    ) {
        val state = _uiState.value
        val qIdx = state.currentQuestionIndex
        viewModelScope.launch {
            _uiState.update { it.copy(isUploadingAnswer = true, errorMessage = null) }
            runCatching {
                apiClient.submitInterviewAnswer(
                    groupId = groupId,
                    questionIndex = qIdx,
                    audioFile = audioFile,
                    textAnswer = textAnswer,
                )
            }.onSuccess { res ->
                audioFile?.delete()
                val nextIndex = res.nextQuestionIndex ?: (qIdx + 1)
                val isDone = res.completed || nextIndex >= state.interviewQuestions.size
                _uiState.update {
                    it.copy(
                        isUploadingAnswer = false,
                        lastTranscript = res.transcript.ifBlank { textAnswer },
                    )
                }
                if (isDone) {
                    // Voice-clone consent is asked on its own step; it then finishes the interview.
                    _uiState.update { it.copy(interviewAnswersDone = true) }
                } else {
                    _uiState.update { it.copy(currentQuestionIndex = nextIndex) }
                    playCurrentQuestionTts()
                }
            }.onFailure { err ->
                audioFile?.delete()
                _uiState.update {
                    it.copy(
                        isUploadingAnswer = false,
                        errorMessage = err.message ?: "Failed to upload answer.",
                    )
                }
            }
        }
    }

    fun finishInterview(groupId: String, onFinished: () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isUploadingAnswer = true, errorMessage = null) }
            runCatching { apiClient.finishInterview(groupId) }
                .onSuccess { res ->
                    _uiState.update {
                        it.copy(
                            isUploadingAnswer = false,
                            interviewFinish = res,
                        )
                    }
                    onFinished()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isUploadingAnswer = false,
                            interviewFinish = InterviewFinishResponse(
                                context = InterviewContext(
                                    threatContext = "university data leak",
                                    trustedSenders = listOf("university", "student office", "friends"),
                                    recommendedScenario = "university-account-reverification",
                                    recommendedChannels = if (_uiState.value.voiceConsent) listOf("email", "voice_call") else listOf("email"),
                                    summary = "Personalized plan ready for your group.",
                                ),
                                voiceCloneStatus = if (_uiState.value.voiceConsent) "cloning" else "none",
                            ),
                            errorMessage = err.message,
                        )
                    }
                    onFinished()
                }
        }
    }

    fun refreshSessionAndTabs() {
        viewModelScope.launch {
            val meResult = runCatching { apiClient.getMe() }
            meResult.onSuccess { me ->
                sessionStore.saveUser(me)
                _uiState.update {
                    it.copy(
                        isSignedIn = true,
                        user = me,
                        activeGroupId = sessionStore.activeGroupId ?: me.groups.firstOrNull()?.id,
                    )
                }
                refreshLearn()
                refreshPractice()
                startCallPolling()
            }.onFailure { err ->
                if (err is ApiException && err.statusCode == 401) {
                    signOut()
                } else {
                    refreshLearn()
                    refreshPractice()
                    startCallPolling()
                }
            }
        }
    }

    fun refreshLearn() {
        _uiState.update { it.copy(isLoadingLearn = true, learnLoadError = false) }
        viewModelScope.launch {
            val gid = _uiState.value.activeGroupId ?: sessionStore.activeGroupId
            runCatching { apiClient.getLearn(gid) }
                .onSuccess { learn ->
                    _uiState.update { it.copy(learnData = learn, isLoadingLearn = false, learnLoadError = false) }
                }
                .onFailure { err ->
                    Log.w(TAG, "refreshLearn failed", err)
                    _uiState.update { it.copy(isLoadingLearn = false, learnLoadError = true) }
                }
        }
    }

    fun openLesson(slug: String): LearningModule? {
        val learn = _uiState.value.learnData ?: return null
        val found = learn.demoPath.firstOrNull { it.slug == slug }
            ?: learn.chapters.flatMap { it.modules }.firstOrNull { it.slug == slug }
        _uiState.update { it.copy(activeLesson = found) }
        return found
    }

    fun completeLesson(
        slug: String,
        answers: List<Int>,
        correctCount: Int,
        onCompleted: () -> Unit,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching { apiClient.completeLesson(slug, answers, correctCount) }
                .onSuccess { res ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            justUnlockedMission = !res.unlockedModuleSlug.isNullOrBlank(),
                        )
                    }
                    refreshLearn()
                    onCompleted()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.message ?: "Could not save lesson completion.",
                        )
                    }
                }
        }
    }

    fun clearUnlockedBanner() {
        _uiState.update { it.copy(justUnlockedMission = false) }
    }

    fun refreshPractice(groupId: String? = null) {
        viewModelScope.launch {
            val targetGid = groupId ?: _uiState.value.activeGroupId ?: sessionStore.activeGroupId
            runCatching { apiClient.getPractice(targetGid) }
                .onSuccess { practice ->
                    val resolvedGid = practice.activeGroup?.id ?: targetGid
                    if (!resolvedGid.isNullOrBlank()) {
                        sessionStore.activeGroupId = resolvedGid
                    }
                    _uiState.update {
                        it.copy(
                            practiceData = practice,
                            activeGroupId = resolvedGid,
                        )
                    }
                }
                .onFailure { err ->
                    Log.w(TAG, "refreshPractice failed", err)
                }
        }
    }

    fun switchGroup(groupId: String) {
        sessionStore.activeGroupId = groupId
        _uiState.update { it.copy(activeGroupId = groupId) }
        refreshPractice(groupId)
    }

    fun createGroup(name: String, description: String, personalContext: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching { apiClient.createGroup(name.trim(), description.trim(), personalContext.trim()) }
                .onSuccess { group ->
                    sessionStore.activeGroupId = group.id
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            activeGroupId = group.id,
                            bannerMessage = "Created group ${group.name}.",
                        )
                    }
                    refreshPractice(group.id)
                    onSuccess()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = err.message ?: "Failed to create group.")
                    }
                }
        }
    }

    fun joinGroupByCode(code: String, personalContext: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching { apiClient.joinGroupByCode(code, personalContext.trim()) }
                .onSuccess { group ->
                    sessionStore.activeGroupId = group.id
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            activeGroupId = group.id,
                            bannerMessage = "Joined ${group.name}.",
                        )
                    }
                    refreshPractice(group.id)
                    onSuccess()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = err.message ?: "Invalid group invite code.")
                    }
                }
        }
    }

    fun optInToExercises(groupId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                apiClient.submitConsent(
                    ConsentRequest(
                        groupId = groupId,
                        exerciseConsent = true,
                        voiceConsent = _uiState.value.practiceData?.hasVoiceConsent == true,
                    ),
                )
            }.onSuccess {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        bannerMessage = "You are now opted in to receive practice attacks in this group.",
                    )
                }
                refreshPractice(groupId)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = err.message ?: "Unable to update consent.")
                }
            }
        }
    }

    fun deleteVoiceClone() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching { apiClient.deleteVoice() }
                .onSuccess { res ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            voiceConsent = false,
                            bannerMessage = res.message,
                        )
                    }
                    refreshSessionAndTabs()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = err.message ?: "Unable to delete voice.")
                    }
                }
        }
    }

    /** Grants or revokes only face-video consent for one group. */
    fun setVideoConsent(groupId: String, enabled: Boolean) {
        if (groupId.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                apiClient.setVideoConsent(VideoConsentRequest(groupId = groupId, videoConsent = enabled))
            }.onSuccess {
                _uiState.update { it.copy(isLoading = false, videoConsent = enabled) }
                refreshPractice(groupId)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = err.message ?: "Could not save face photo choice.")
                }
            }
        }
    }

    fun uploadAvatarPhoto(uri: android.net.Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isUploadingAvatar = true, errorMessage = null, bannerMessage = null) }
            runCatching {
                val app = getApplication<Application>()
                val tempFile = java.io.File(app.cacheDir, "avatar_upload_${System.currentTimeMillis()}.jpg")
                app.contentResolver.openInputStream(uri)?.use { input ->
                    tempFile.outputStream().use { output -> input.copyTo(output) }
                } ?: error("Could not read selected photo.")
                apiClient.uploadAvatarPhoto(tempFile)
                tempFile.delete()
            }.onSuccess {
                _uiState.update {
                    it.copy(
                        isUploadingAvatar = false,
                        bannerMessage = "Face photo saved for group-only video calls.",
                    )
                }
                refreshSessionAndTabs()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isUploadingAvatar = false,
                        errorMessage = err.message ?: "Unable to upload face photo.",
                    )
                }
            }
        }
    }

    fun deleteAvatarClone() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching { apiClient.deleteAvatar() }
                .onSuccess { res ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            videoConsent = false,
                            bannerMessage = res.message,
                        )
                    }
                    refreshSessionAndTabs()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = err.message ?: "Unable to delete face photo.")
                    }
                }
        }
    }

    fun submitReportCode(code: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, bannerMessage = null) }
            runCatching { apiClient.submitReportCode(code) }
                .onSuccess { res ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            bannerMessage = res.message,
                            reportedAnimationMessage = res.message.ifBlank {
                                "Nice catch! You spotted the simulated phishing email."
                            },
                        )
                    }
                    refreshPractice()
                    refreshLearn()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = err.message ?: "Report code not recognized.")
                    }
                }
        }
    }

    fun dismissReportedAnimation() {
        _uiState.update { it.copy(reportedAnimationMessage = null) }
    }

    fun launchExercise(
        request: CreateExerciseRequest,
        onLaunched: (exerciseId: String, testToken: String?) -> Unit,
    ) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    isLaunchingExercise = true,
                    pendingLaunchExerciseId = null,
                    liveResults = null,
                    errorMessage = null,
                )
            }
            runCatching { apiClient.createExercise(request) }
                .onSuccess { res ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isLaunchingExercise = false,
                            pendingLaunchExerciseId = res.resolvedExerciseId,
                        )
                    }
                    if (!request.isTestRun) refreshLearn()
                    onLaunched(res.resolvedExerciseId, res.resolvedTestToken)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isLaunchingExercise = false,
                            errorMessage = err.message ?: "Failed to launch exercise.",
                        )
                    }
                }
        }
    }

    fun startBitesPolling(exerciseId: String) {
        stopBitesPolling()
        bitesPollingJob = viewModelScope.launch {
            while (isActive) {
                runCatching { apiClient.getLiveResults(exerciseId) }
                    .onSuccess { live ->
                        _uiState.update { it.copy(liveResults = live) }
                        if (!BitesFormatter.shouldContinuePolling(live)) {
                            bitesPollingJob?.cancel()
                            return@launch
                        }
                    }
                    .onFailure { err ->
                        Log.w(TAG, "Bites polling error", err)
                    }
                delay(2000L)
            }
        }
    }

    fun stopBitesPolling() {
        bitesPollingJob?.cancel()
        bitesPollingJob = null
    }

    fun startCallPolling() {
        if (!sessionStore.isSignedIn) return
        PushRegistration.register(getApplication())
        if (callPollingJob?.isActive == true) return
        callPollingJob = viewModelScope.launch {
            while (isActive) {
                if (sessionStore.isSignedIn && _uiState.value.incomingCall == null) {
                    runCatching { apiClient.getPendingCall() }
                        .onSuccess { res ->
                            val call = res.call
                            if (call != null && call.status == "pending" && call.id != lastHandledCallId) {
                                // Ring only once voice and face media are downloaded, so
                                // answering plays instantly. A failed fetch retries next poll.
                                CallMedia.prefetch(apiClient, call) ?: return@onSuccess
                                if (call.expiresAt <= System.currentTimeMillis()) return@onSuccess
                                if (_uiState.value.incomingCall != null) return@onSuccess
                                lastHandledCallId = call.id
                                _uiState.update {
                                    it.copy(
                                        incomingCall = IncomingCallUiState(
                                            call = call,
                                            phase = IncomingCallUiPhase.RINGING,
                                        ),
                                    )
                                }
                                audioHelper.startIncomingRingtone(viewModelScope)
                            }
                        }
                        .onFailure { err ->
                            if (err is ApiException && err.statusCode == 401) {
                                signOut()
                            }
                        }
                }
                delay(2000L)
            }
        }
    }

    fun stopCallPolling() {
        callPollingJob?.cancel()
        callPollingJob = null
    }

    fun openPushedCall(id: String, answer: Boolean) {
        viewModelScope.launch {
            val existing = _uiState.value.incomingCall
            val call = if (existing?.call?.id == id) existing.call else
                runCatching { apiClient.getPendingCall().call }.getOrNull()?.takeIf { it.id == id }
            if (call != null) {
                if (existing?.call?.id != id) {
                    lastHandledCallId = id
                    _uiState.update { it.copy(incomingCall = IncomingCallUiState(call)) }
                    if (!answer) audioHelper.startIncomingRingtone(viewModelScope)
                }
                IncomingCalls.showInApp(getApplication(), id)
                if (answer && _uiState.value.incomingCall?.phase == IncomingCallUiPhase.RINGING) acceptIncomingCall()
            } else {
                IncomingCalls.finish(getApplication(), id)
            }
        }
    }

    private fun cancelRealtimeJobs() {
        realtimeConnectTimeoutJob?.cancel()
        realtimeConnectTimeoutJob = null
        realtimeWatchdogJob?.cancel()
        realtimeWatchdogJob = null
    }

    private fun finishIncomingCall(callId: String, error: String? = null) {
        cancelRealtimeJobs()
        IncomingCalls.finish(getApplication(), callId)
        _uiState.update { state ->
            val callState = state.incomingCall?.takeIf { it.call.id == callId } ?: return@update state
            state.copy(
                incomingCall = callState.copy(
                    phase = IncomingCallUiPhase.ENDED,
                    realtimeSession = null,
                    waveformLevel = 0f,
                    error = error,
                ),
            )
        }
    }

    private fun startAudioPlaybackFallback(callId: String) {
        cancelRealtimeJobs()
        val current = _uiState.value.incomingCall?.takeIf { it.call.id == callId } ?: return
        _uiState.update { state ->
            val callState = state.incomingCall?.takeIf { it.call.id == callId } ?: return@update state
            state.copy(incomingCall = callState.copy(realtimeSession = null, realtimeFallback = true))
        }
        viewModelScope.launch {
            val media = CallMedia.cached(callId) ?: CallMedia.prefetch(apiClient, current.call)
            if (_uiState.value.incomingCall?.call?.id != callId) return@launch
            if (media == null) {
                finishIncomingCall(callId, "The call could not connect.")
                return@launch
            }
            _uiState.update { state ->
                val callState = state.incomingCall?.takeIf { it.call.id == callId } ?: return@update state
                state.copy(
                    incomingCall = callState.copy(
                        connected = true,
                        realtimeSession = null,
                        videoFilePath = media.video?.absolutePath,
                    ),
                )
            }
            audioHelper.playAudioFile(
                file = media.audio,
                scope = viewModelScope,
                onAmplitude = { level ->
                    _uiState.update { state ->
                        val callState = state.incomingCall ?: return@update state
                        state.copy(incomingCall = callState.copy(waveformLevel = level))
                    }
                },
                onCompleted = {
                    IncomingCalls.finish(getApplication(), callId)
                    viewModelScope.launch {
                        delay(1200L)
                        finishIncomingCall(callId)
                    }
                },
                onError = { msg -> finishIncomingCall(callId, msg) },
            )
        }
    }

    /**
     * The call currently streaming over Anam WebRTC, or null. Bridge callbacks from a
     * WebView that is already being torn down (e.g. after the audio fallback took over)
     * still arrive for a moment and must not touch the call.
     */
    private fun activeRealtimeCall(): IncomingCallUiState? =
        _uiState.value.incomingCall?.takeIf {
            it.phase == IncomingCallUiPhase.PLAYING && it.realtimeSession != null
        }

    fun onRealtimeVideoStarted() {
        val current = activeRealtimeCall() ?: return
        val callId = current.call.id
        realtimeConnectTimeoutJob?.cancel()
        realtimeConnectTimeoutJob = null
        _uiState.update { state ->
            val callState = state.incomingCall?.takeIf { it.call.id == callId } ?: return@update state
            state.copy(incomingCall = callState.copy(connected = true))
        }
    }

    fun onRealtimeSpeechComplete() {
        val current = activeRealtimeCall() ?: return
        val callId = current.call.id
        cancelRealtimeJobs()
        IncomingCalls.finish(getApplication(), callId)
        viewModelScope.launch {
            delay(1200L)
            finishIncomingCall(callId)
        }
    }

    fun onRealtimeStreamError(reason: String) {
        val current = activeRealtimeCall() ?: return
        val callId = current.call.id
        Log.w("AppViewModel", "Anam realtime stream issue ($callId): $reason")
        if (!current.connected) {
            startAudioPlaybackFallback(callId)
        } else {
            finishIncomingCall(callId)
        }
    }

    fun acceptIncomingCall() {
        val current = _uiState.value.incomingCall ?: return
        val callId = current.call.id
        cancelRealtimeJobs()
        IncomingCalls.answer(getApplication(), callId)
        audioHelper.stopIncomingRingtone()
        _uiState.update {
            it.copy(
                incomingCall = current.copy(
                    phase = IncomingCallUiPhase.PLAYING,
                    connected = false,
                    realtimeSession = null,
                    error = null,
                ),
            )
        }
        fun stillOnCall() = _uiState.value.incomingCall?.call?.id == callId
        viewModelScope.launch {
            // Media was normally fetched before ringing; only a call answered straight
            // from a push notification may still need it (and for realtime calls this
            // prefetches the instant cloned-audio fallback).
            val mediaJob = async { CallMedia.cached(callId) ?: CallMedia.prefetch(apiClient, current.call) }
            val answer = runCatching { apiClient.answerCall(callId) }
            if (answer.isFailure) {
                mediaJob.cancel()
                finishIncomingCall(callId, "This call is no longer available.")
                return@launch
            }
            if (!stillOnCall()) return@launch

            val realtime = answer.getOrNull()?.call?.realtime
                ?.takeIf { it.provider == "anam" && it.sessionToken.isNotBlank() }

            if (realtime != null) {
                _uiState.update { state ->
                    val callState = state.incomingCall?.takeIf { it.call.id == callId } ?: return@update state
                    state.copy(
                        incomingCall = callState.copy(
                            connected = false,
                            realtimeSession = realtime,
                            videoFilePath = null,
                        ),
                    )
                }
                // 8s TTFF fallback: if WebRTC hasn't rendered a speaking frame (e.g. eduroam
                // firewall or concurrency cap), seamlessly switch to cloned-voice audio.
                realtimeConnectTimeoutJob = viewModelScope.launch {
                    delay(8_000L)
                    val latest = _uiState.value.incomingCall
                    if (latest?.call?.id == callId && !latest.connected && latest.realtimeSession != null) {
                        Log.w("AppViewModel", "Anam WebRTC connect timed out after 8s; falling back to audio")
                        startAudioPlaybackFallback(callId)
                    }
                }
                // Hard safety watchdog so an active Anam WebRTC session can never leak minutes.
                val maxSec = realtime.maxDurationSec.coerceIn(15, 90)
                realtimeWatchdogJob = viewModelScope.launch {
                    delay((maxSec + 5) * 1000L)
                    if (stillOnCall()) {
                        finishIncomingCall(callId)
                    }
                }
                return@launch
            }

            // No realtime session (audio/MP4 call, or the token mint failed): release a
            // player the overlay may have preloaded while ringing.
            _uiState.update { state ->
                val callState = state.incomingCall?.takeIf { it.call.id == callId } ?: return@update state
                state.copy(incomingCall = callState.copy(realtimeFallback = true))
            }
            val media = mediaJob.await()
            if (!stillOnCall()) return@launch
            if (media == null) {
                // Keep the call "connected" briefly, then drop it like a failed line.
                delay(4500L)
                finishIncomingCall(callId, "The call could not connect.")
                return@launch
            }
            // A real call takes a moment to connect before the caller is heard.
            delay(CONNECT_DELAY_MS)
            if (!stillOnCall()) return@launch
            _uiState.update { state ->
                val callState = state.incomingCall?.takeIf { it.call.id == callId } ?: return@update state
                state.copy(
                    incomingCall = callState.copy(connected = true, videoFilePath = media.video?.absolutePath),
                )
            }
            audioHelper.playAudioFile(
                file = media.audio,
                scope = viewModelScope,
                onAmplitude = { level ->
                    _uiState.update { state ->
                        val callState = state.incomingCall ?: return@update state
                        state.copy(incomingCall = callState.copy(waveformLevel = level))
                    }
                },
                onCompleted = {
                    IncomingCalls.finish(getApplication(), callId)
                    viewModelScope.launch {
                        // A short silence before the line drops, like a real caller hanging up.
                        delay(1200L)
                        finishIncomingCall(callId)
                    }
                },
                onError = { msg -> finishIncomingCall(callId, msg) },
            )
        }
    }

    fun declineIncomingCall() {
        val current = _uiState.value.incomingCall ?: return
        cancelRealtimeJobs()
        CallMedia.release(current.call.id)
        IncomingCalls.finish(getApplication(), current.call.id)
        audioHelper.stopIncomingRingtone()
        audioHelper.stopPlayback()
        _uiState.update { it.copy(incomingCall = null) }
        viewModelScope.launch {
            runCatching { apiClient.declineCall(current.call.id) }
        }
    }

    fun dismissEndedCall() {
        cancelRealtimeJobs()
        _uiState.value.incomingCall?.let {
            IncomingCalls.finish(getApplication(), it.call.id)
            CallMedia.release(it.call.id)
        }
        audioHelper.stopIncomingRingtone()
        audioHelper.stopPlayback()
        _uiState.update { it.copy(incomingCall = null) }
    }

    fun loadExerciseDetail(token: String) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingExercise = true,
                    errorMessage = null,
                    debriefState = DebriefState(),
                )
            }
            runCatching { apiClient.getExerciseDetail(token) }
                .onSuccess { detail ->
                    val total = detail.redFlags.size.takeIf { it > 0 } ?: 3
                    _uiState.update {
                        it.copy(
                            isLoadingExercise = false,
                            exerciseDetail = detail,
                            debriefState = DebriefState(
                                step = if (detail.isAlreadyRevealed) 1 else 0,
                                foundFlagIds = detail.resolvedFoundFlags.toSet(),
                                totalFlags = total,
                            ),
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingExercise = false,
                            errorMessage = err.message ?: "Unable to load exercise debrief.",
                        )
                    }
                }
        }
    }

    fun revealExerciseAndStartDebrief(token: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isRevealingExercise = true) }
            runCatching { apiClient.revealExercise(token) }
            _uiState.update {
                it.copy(
                    isRevealingExercise = false,
                    debriefState = it.debriefState.copy(step = 1),
                )
            }
        }
    }

    fun tapDebriefRegion(token: String, regionId: String, localIsFlag: Boolean, localReason: String) {
        viewModelScope.launch {
            runCatching { apiClient.tapExerciseFlag(token, regionId) }
                .onSuccess { res ->
                    _uiState.update {
                        it.copy(
                            debriefState = it.debriefState.applyFlagTap(
                                regionId = regionId,
                                isRedFlag = res.isRedFlag,
                                reason = res.reason,
                                serverFoundIds = res.resolvedFoundFlags,
                            ).copy(totalFlags = res.totalFlags.coerceAtLeast(1)),
                        )
                    }
                }
                .onFailure {
                    _uiState.update {
                        it.copy(
                            debriefState = it.debriefState.applyFlagTap(
                                regionId = regionId,
                                isRedFlag = localIsFlag,
                                reason = localReason,
                            ),
                        )
                    }
                }
        }
    }

    fun setDebriefStep(step: Int) {
        _uiState.update { it.copy(debriefState = it.debriefState.copy(step = step)) }
    }

    fun setWhyCardIndex(index: Int) {
        _uiState.update { it.copy(debriefState = it.debriefState.copy(activeWhyCardIndex = index)) }
    }

    fun answerNextTimeQuestion(optionIndex: Int) {
        val question = _uiState.value.exerciseDetail?.resolvedNextTimeQuestion ?: return
        _uiState.update {
            it.copy(debriefState = it.debriefState.submitNextTimeAnswer(optionIndex, question))
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopCallPolling()
        stopBitesPolling()
        recordingTimerJob?.cancel()
        audioHelper.release()
    }

    companion object {
        private const val TAG = "AppViewModel"
        /** Silence between answering and the caller being heard, like a real line connecting. */
        private const val CONNECT_DELAY_MS = 1200L
    }
}
