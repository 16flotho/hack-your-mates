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
import com.hackyourmates.app.data.SessionStore
import com.hackyourmates.app.data.UserProfile
import com.hackyourmates.app.data.VideoConsentRequest
import kotlinx.coroutines.async
import com.hackyourmates.app.calls.PushRegistration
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
                            InterviewQuestion(
                                id = "q2",
                                index = 1,
                                text = "Who contacts you that you'd trust without thinking twice?",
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
                    finishInterview(groupId, onAllFinished)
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

    fun createGroup(name: String, description: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching { apiClient.createGroup(name.trim(), description.trim()) }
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

    fun joinGroupByCode(code: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching { apiClient.joinGroupByCode(code) }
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
                    it.copy(isLoading = false, errorMessage = err.message ?: "Could not save face video choice.")
                }
            }
        }
    }

    fun uploadAvatarVideo(uri: android.net.Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isUploadingAvatar = true, errorMessage = null, bannerMessage = null) }
            runCatching {
                val app = getApplication<Application>()
                val tempFile = java.io.File(app.cacheDir, "avatar_upload_${System.currentTimeMillis()}.mp4")
                app.contentResolver.openInputStream(uri)?.use { input ->
                    tempFile.outputStream().use { output -> input.copyTo(output) }
                } ?: error("Could not read selected video file.")
                apiClient.uploadAvatarVideo(tempFile)
                tempFile.delete()
            }.onSuccess {
                _uiState.update {
                    it.copy(
                        isUploadingAvatar = false,
                        bannerMessage = "Face video saved for group-only video calls.",
                    )
                }
                refreshSessionAndTabs()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isUploadingAvatar = false,
                        errorMessage = err.message ?: "Unable to upload face video.",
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
                        it.copy(isLoading = false, errorMessage = err.message ?: "Unable to delete face video.")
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

    fun acceptIncomingCall() {
        val current = _uiState.value.incomingCall ?: return
        IncomingCalls.answer(getApplication(), current.call.id)
        audioHelper.stopIncomingRingtone()
        _uiState.update {
            it.copy(incomingCall = current.copy(phase = IncomingCallUiPhase.PLAYING, error = null))
        }
        viewModelScope.launch {
            val answer = runCatching { apiClient.answerCall(current.call.id) }
            if (answer.isFailure) {
                IncomingCalls.finish(getApplication(), current.call.id)
                _uiState.update { state ->
                    val callState = state.incomingCall ?: return@update state
                    state.copy(incomingCall = callState.copy(phase = IncomingCallUiPhase.ENDED, error = "This call is no longer available."))
                }
                return@launch
            }
            // Fetch the (muted) face video and the cloned voice in parallel so the
            // voice is not delayed by the larger video download.
            val videoUrl = current.call.videoUrl
            val videoDownload = if (current.call.callType == "video" && !videoUrl.isNullOrBlank()) {
                async {
                    runCatching {
                        apiClient.downloadAuthorizedVideo(videoUrl, "call_video_${current.call.id}")
                    }.getOrNull()
                }
            } else {
                null
            }
            val audioUrl = current.call.audioUrl ?: "/api/calls/${current.call.id}/audio"
            val audioDownload = async {
                runCatching { apiClient.downloadAuthorizedAudio(audioUrl, "call_${current.call.id}") }
            }
            val videoFile = videoDownload?.await()
            if (videoFile != null) {
                _uiState.update { state ->
                    val callState = state.incomingCall?.takeIf { it.call.id == current.call.id }
                        ?: return@update state
                    state.copy(incomingCall = callState.copy(videoFilePath = videoFile.absolutePath))
                }
            }
            val audioResult = audioDownload.await()
            // The user may have hung up while the media was downloading.
            if (_uiState.value.incomingCall?.call?.id != current.call.id) return@launch
            audioResult.onSuccess { file ->
                audioHelper.playAudioFile(
                    file = file,
                    scope = viewModelScope,
                    onAmplitude = { level ->
                        _uiState.update { state ->
                            val callState = state.incomingCall ?: return@update state
                            state.copy(incomingCall = callState.copy(waveformLevel = level))
                        }
                    },
                    onCompleted = {
                        IncomingCalls.finish(getApplication(), current.call.id)
                        viewModelScope.launch {
                        // A short silence before the line drops, like a real caller hanging up.
                        delay(1200L)
                        _uiState.update { state ->
                            val callState = state.incomingCall ?: return@update state
                            state.copy(
                                incomingCall = callState.copy(
                                    phase = IncomingCallUiPhase.ENDED,
                                    waveformLevel = 0f,
                                ),
                            )
                        }
                        }
                    },
                    onError = { msg ->
                        IncomingCalls.finish(getApplication(), current.call.id)
                        _uiState.update { state ->
                            val callState = state.incomingCall ?: return@update state
                            state.copy(
                                incomingCall = callState.copy(
                                    phase = IncomingCallUiPhase.ENDED,
                                    error = msg,
                                ),
                            )
                        }
                    },
                )
            }.onFailure { err ->
                IncomingCalls.finish(getApplication(), current.call.id)
                // Keep the call "connected" briefly, then end it if audio could not be loaded
                _uiState.update { state ->
                    val callState = state.incomingCall ?: return@update state
                    state.copy(
                        incomingCall = callState.copy(
                            phase = IncomingCallUiPhase.PLAYING,
                            error = err.message,
                        ),
                    )
                }
                delay(4500L)
                _uiState.update { state ->
                    val callState = state.incomingCall ?: return@update state
                    state.copy(incomingCall = callState.copy(phase = IncomingCallUiPhase.ENDED))
                }
            }
        }
    }

    fun declineIncomingCall() {
        val current = _uiState.value.incomingCall ?: return
        IncomingCalls.finish(getApplication(), current.call.id)
        audioHelper.stopIncomingRingtone()
        audioHelper.stopPlayback()
        _uiState.update { it.copy(incomingCall = null) }
        viewModelScope.launch {
            runCatching { apiClient.declineCall(current.call.id) }
        }
    }

    fun dismissEndedCall() {
        _uiState.value.incomingCall?.let { IncomingCalls.finish(getApplication(), it.call.id) }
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
    }
}
