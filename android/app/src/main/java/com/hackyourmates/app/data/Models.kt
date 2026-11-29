package com.hackyourmates.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class HealthResponse(
    val ok: Boolean = true,
    val service: String = "hackyourmates",
    val demoMode: Boolean = false,
)

@Serializable
data class DemoResetResponse(
    val ok: Boolean = true,
    val message: String = "Demo reset complete.",
    val groupCode: String = "UNICREW",
)

@Serializable
data class InviteInfo(
    val code: String = "",
    val ownerName: String = "",
    val groupName: String = "",
    val groupDescription: String = "",
    val memberCount: Int = 0,
    val valid: Boolean = true,
)

@Serializable
data class JoinRequest(
    val name: String,
    val email: String,
    val phone: String? = null,
    val personalContext: String = "",
)

@Serializable
data class LoginRequest(
    val email: String,
)

@Serializable
data class UserProfile(
    val id: String = "",
    val name: String = "",
    val email: String = "",
    val phone: String? = null,
    val hasVoiceClone: Boolean = false,
    val voiceCloneStatus: String = "none",
    val voiceId: String? = null,
    val hasAvatarClone: Boolean = false,
    val avatarCloneStatus: String = "none",
    val activeGroupId: String? = null,
    val groups: List<GroupSummary> = emptyList(),
)

@Serializable
data class GroupSummary(
    val id: String = "",
    val name: String = "",
    val inviteCode: String = "",
    val ownerId: String = "",
    val ownerName: String = "",
    val videoConsent: Boolean = false,
)

@Serializable
data class AuthResponse(
    val token: String = "",
    val user: UserProfile? = null,
    val account: UserProfile? = null,
    val groupId: String? = null,
    val groupName: String? = null,
    val ownerName: String? = null,
    val error: String? = null,
) {
    fun resolvedUser(): UserProfile? = user ?: account
}

@Serializable
data class ConsentRequest(
    val groupId: String,
    val exerciseConsent: Boolean,
    val voiceConsent: Boolean,
    /** Null leaves face-video consent unchanged; false would revoke it. */
    val videoConsent: Boolean? = null,
    val textVersion: String = "v1-demo-2026-11",
)

@Serializable
data class ConsentResponse(
    val ok: Boolean = true,
    val exerciseConsent: Boolean = false,
    val voiceConsent: Boolean = false,
    val videoConsent: Boolean = false,
    val consentedAt: Long? = null,
    val textVersion: String = "v1-demo-2026-11",
)

@Serializable
data class VideoConsentRequest(
    val groupId: String,
    val videoConsent: Boolean,
    val textVersion: String = "v1-demo-2026-11",
)

@Serializable
data class VideoConsentResponse(
    val ok: Boolean = true,
    val groupId: String = "",
    val videoConsent: Boolean = false,
)

@Serializable
data class AvatarUploadResponse(
    val ok: Boolean = true,
    val avatarId: String = "",
    val avatarCloneStatus: String = "ready",
    val hasAvatarClone: Boolean = true,
    val mimeType: String = "video/mp4",
)

@Serializable
data class DeleteAvatarResponse(
    val ok: Boolean = true,
    val deleted: Boolean = true,
    val message: String = "Face video sample and consent deleted.",
)

@Serializable
data class DeleteVoiceResponse(
    val ok: Boolean = true,
    val deleted: Boolean = true,
    val message: String = "Voice data and clone deleted.",
)

@Serializable
data class InterviewQuestionsResponse(
    val groupId: String? = null,
    val ownerName: String = "",
    val groupName: String? = null,
    val questions: List<InterviewQuestion> = emptyList(),
)

@Serializable
data class InterviewQuestion(
    val id: String = "",
    val index: Int = 0,
    val text: String = "",
    val audioUrl: String? = null,
)

@Serializable
data class InterviewAnswerResponse(
    val ok: Boolean = true,
    val questionIndex: Int = 0,
    val transcript: String = "",
    val nextQuestionIndex: Int? = null,
    val completed: Boolean = false,
    val totalAudioSeconds: Double = 0.0,
)

@Serializable
data class InterviewContext(
    @SerialName("threat_context")
    val threatContext: String = "",
    @SerialName("trusted_senders")
    val trustedSenders: List<String> = emptyList(),
    @SerialName("recommended_scenario")
    val recommendedScenario: String = "university-account-reverification",
    @SerialName("recommended_channels")
    val recommendedChannels: List<String> = listOf("email", "voice_call"),
    val summary: String = "",
)

@Serializable
data class InterviewFinishResponse(
    val ok: Boolean = true,
    val context: InterviewContext = InterviewContext(),
    val voiceCloneStatus: String = "none",
    val voiceId: String? = null,
    val transcript: String = "",
)

@Serializable
data class LearnResponse(
    val xp: Int = 0,
    val securedCount: Int = 0,
    val totalCount: Int = 0,
    val shieldPercent: Int = 0,
    val nextModuleSlug: String? = null,
    val demoPath: List<LearningModule> = emptyList(),
    val chapters: List<LearningChapter> = emptyList(),
    val activeGroupId: String? = null,
)

@Serializable
data class LearningChapter(
    val number: Int = 1,
    val title: String = "",
    val description: String = "",
    val level: String = "Starter",
    val securedCount: Int = 0,
    val totalCount: Int = 0,
    val modules: List<LearningModule> = emptyList(),
)

@Serializable
data class LearningModule(
    val slug: String = "",
    val code: String = "MOD 01",
    val title: String = "",
    val kind: String = "lesson",
    val icon: String = "mail",
    val status: String = "not_started",
    val locked: Boolean = false,
    val lockReason: String? = null,
    val content: List<String> = emptyList(),
    val questions: List<LessonQuestion> = emptyList(),
    val xpReward: Int = 25,
)

@Serializable
data class LessonQuestion(
    val id: String = "",
    /** "choice" = single choice, "spot" = multiple choice, "text" = free-text field. */
    val kind: String = "choice",
    val prompt: String = "",
    val sceneHeader: String? = null,
    val sceneBody: String? = null,
    val options: List<String> = emptyList(),
    val answers: List<Int> = emptyList(),
    val explanation: String = "",
    val acceptedAnswers: List<String> = emptyList(),
    val placeholder: String? = null,
    val explainer: LessonExplainer? = null,
)

@Serializable
data class LessonExplainerStep(
    val caption: String = "",
    val highlight: String? = null,
)

/** The "learn why" part shown after a wrong answer. */
@Serializable
data class LessonExplainer(
    val title: String = "",
    val steps: List<LessonExplainerStep> = emptyList(),
    val text: List<String> = emptyList(),
    val videoUrl: String? = null,
)

@Serializable
data class CompleteLessonRequest(
    val answers: List<Int> = emptyList(),
    val correctCount: Int = 0,
)

@Serializable
data class CompleteLessonResponse(
    val ok: Boolean = true,
    val slug: String = "",
    val secured: Boolean = true,
    val xpAwarded: Int = 25,
    val totalXp: Int = 25,
    val unlockedModuleSlug: String? = "msn-02-hack-mates",
)

@Serializable
data class PracticeResponse(
    val groups: List<GroupDto> = emptyList(),
    val activeGroup: GroupDto? = null,
    val members: List<GroupMemberDto> = emptyList(),
    val attackLog: List<AttackLogRow> = emptyList(),
    val ranking: List<RankRow> = emptyList(),
    val canReceiveExercises: Boolean = false,
    val hasVoiceConsent: Boolean = false,
    val hasVoiceClone: Boolean = false,
    val canUseVoiceCall: Boolean = false,
    val voiceCloneStatus: String = "none",
    val hasVideoConsent: Boolean = false,
    val hasAvatarClone: Boolean = false,
    val canUseVideoCall: Boolean = false,
    val avatarCloneStatus: String = "none",
    /** Optional Anam avatar readiness ("creating" | "ready" | "failed"); null on older backends. */
    val videoAvatarStatus: String? = null,
    val recommendedScenario: String = "university-account-reverification",
    val recommendedChannels: List<String> = listOf("email", "voice_call"),
) {
    val effectiveCanReceiveExercises: Boolean
        get() = canReceiveExercises || (activeGroup?.exerciseConsent == true)

    val effectiveHasVoiceClone: Boolean
        get() = hasVoiceClone || voiceCloneStatus == "ready"

    val effectiveHasVoiceConsent: Boolean
        get() = hasVoiceConsent || (activeGroup?.voiceConsent == true)

    val effectiveHasAvatarClone: Boolean
        get() = hasAvatarClone || avatarCloneStatus == "ready"

    val effectiveHasVideoConsent: Boolean
        get() = hasVideoConsent || (activeGroup?.videoConsent == true)
}

@Serializable
data class GroupDto(
    val id: String = "",
    val name: String = "",
    val description: String = "",
    val inviteCode: String = "",
    val ownerId: String = "",
    val ownerName: String = "",
    val isOwner: Boolean = false,
    val exerciseConsent: Boolean = false,
    val voiceConsent: Boolean = false,
    val videoConsent: Boolean = false,
    val memberCount: Int = 0,
    val receivingCount: Int = 0,
)

@Serializable
data class GroupEnvelope(
    val ok: Boolean = true,
    val group: GroupDto = GroupDto(),
)

@Serializable
data class GroupMemberDto(
    val id: String = "",
    val name: String = "",
    val email: String = "",
    val isOwner: Boolean = false,
    val isSimulated: Boolean = false,
    val exerciseConsented: Boolean = false,
    val exerciseConsent: Boolean = false,
    val voiceConsented: Boolean = false,
    val voiceConsent: Boolean = false,
    val isSelf: Boolean = false,
) {
    val isReceivingExercises: Boolean get() = exerciseConsented || exerciseConsent
}

@Serializable
data class AttackLogRow(
    val id: String = "",
    val messageId: String = "",
    val exerciseId: String = "",
    val launcherId: String = "",
    val launcherName: String = "",
    val recipientId: String = "",
    val recipientName: String = "",
    val outcome: String = "pending",
    val outcomeLabel: String = "Waiting",
    val deliveryStatus: String = "sent",
    val callStatus: String? = null,
    val isTestRun: Boolean = false,
    val isLauncher: Boolean = false,
    val createdAt: Long = 0L,
    val timeAgo: String = "",
    val scenario: String = "",
)

@Serializable
data class RankRow(
    val accountId: String = "",
    val name: String = "",
    val xp: Int = 0,
    val totalPoints: Int = 0,
    val spottedCount: Int = 0,
    val spottingPoints: Int = 0,
    val launcherPoints: Int = 0,
    val isMe: Boolean = false,
) {
    val displayPoints: Int get() = if (totalPoints > 0) totalPoints else xp / 10
    val displaySpotted: Int get() = if (spottedCount > 0) spottedCount else spottingPoints
}

@Serializable
data class CreateGroupRequest(
    val name: String,
    val description: String = "",
    val personalContext: String = "",
)

@Serializable
data class JoinGroupCodeRequest(
    val inviteCode: String,
    val personalContext: String = "",
)

@Serializable
data class CreateExerciseRequest(
    val groupId: String,
    val scenario: String = "university-account-reverification",
    val channels: List<String> = listOf("email", "voice_call"),
    val recipientIds: List<String> = emptyList(),
    val targetIds: List<String> = emptyList(),
    val deliveryMode: String = "now",
    val scheduledFor: String? = null,
    val isTestRun: Boolean = false,
)

@Serializable
data class ExerciseSummaryDto(
    val id: String = "",
    val groupId: String = "",
    val scenario: String = "",
    val channels: String = "email",
    val isTestRun: Boolean = false,
)

@Serializable
data class ExerciseRecipientResult(
    val messageId: String = "",
    val recipientId: String = "",
    val name: String = "",
    val token: String = "",
    val reportCode: String = "",
    val deliveryStatus: String = "sent",
    val callStatus: String? = null,
)

@Serializable
data class CreateExerciseResponse(
    val ok: Boolean = true,
    val exerciseId: String = "",
    val exercise: ExerciseSummaryDto? = null,
    val isTestRun: Boolean = false,
    val deliveryStatus: String = "sent",
    val recipientCount: Int = 0,
    val testToken: String? = null,
    val callCreatedCount: Int = 0,
    val recipients: List<ExerciseRecipientResult> = emptyList(),
    val message: String? = null,
) {
    val resolvedExerciseId: String
        get() = exerciseId.ifBlank { exercise?.id.orEmpty() }

    val resolvedTestToken: String?
        get() = testToken ?: recipients.firstOrNull()?.token?.takeIf { it.isNotBlank() }
}

@Serializable
data class LiveResultsResponse(
    val exerciseId: String = "",
    val groupName: String = "",
    val scenario: String = "",
    val hookedCount: Int = 0,
    val fellCount: Int = 0,
    val spottedCount: Int = 0,
    val totalCount: Int = 5,
    val allFinal: Boolean = false,
    val recipients: List<LiveRecipientStatus> = emptyList(),
) {
    val effectiveHookedCount: Int get() = maxOf(hookedCount, fellCount)
}

@Serializable
data class LiveRecipientStatus(
    val accountId: String = "",
    val recipientId: String = "",
    val name: String = "",
    val outcome: String = "pending",
    val statusText: String = "",
    val deliveryStatus: String = "sent",
    val callStatus: String? = null,
    val isSimulated: Boolean = false,
) {
    fun displayStatusText(): String {
        if (statusText.isNotBlank()) return statusText
        return when (outcome) {
            "clicked" -> "took the bait"
            "reported" -> "spotted it"
            else -> "waiting..."
        }
    }
}

@Serializable
data class PendingCallResponse(
    val call: PendingCallDto? = null,
)

@Serializable
data class PendingCallDto(
    val id: String = "",
    val exerciseId: String = "",
    val callerName: String = "Sam",
    val callerInitial: String = "S",
    val groupName: String = "Uni crew",
    val script: String = "",
    val callType: String = "audio",
    val deliveryMode: String = "audio",
    val audioUrl: String? = null,
    val hasVideo: Boolean = false,
    val videoUrl: String? = null,
    val videoStatus: String = "none",
    /** The video is a lip-synced render with the caller's speech: play its own audio. */
    val videoHasVoice: Boolean = false,
    val status: String = "pending",
    val expiresAt: Long = 0,
)

@Serializable
data class RealtimeCallSessionDto(
    val provider: String = "anam",
    val sessionToken: String = "",
    val maxDurationSec: Int = 45,
)

@Serializable
data class AnsweredCallDto(
    val id: String = "",
    val status: String = "",
    val callerName: String = "",
    val script: String = "",
    val hasAudio: Boolean = false,
    val audioUrl: String? = null,
    val realtime: RealtimeCallSessionDto? = null,
)

@Serializable
data class CallActionResponse(
    val ok: Boolean = true,
    val id: String = "",
    val status: String = "",
    val call: AnsweredCallDto? = null,
)

@Serializable
data class DebriefPayloadDto(
    val cards: List<WhyItWorkedCard> = emptyList(),
    val question: NextTimeQuestion? = null,
)

@Serializable
data class ExerciseDetailResponse(
    val token: String = "",
    val exerciseId: String = "",
    val launcherName: String = "Sam",
    val recipientName: String = "Jonas",
    val groupName: String = "Uni crew",
    val channels: List<String> = listOf("email", "call"),
    val channelsRaw: String = "",
    val outcome: String = "pending",
    val alreadyRevealed: Boolean = false,
    val revealedAt: Long? = null,
    val email: DebriefEmailDto = DebriefEmailDto(),
    val redFlags: List<RedFlagDto> = emptyList(),
    val foundFlagIds: List<String> = emptyList(),
    val foundFlags: List<String> = emptyList(),
    val debrief: DebriefPayloadDto? = null,
    val whyItWorked: List<WhyItWorkedCard> = emptyList(),
    val nextTimeQuestion: NextTimeQuestion? = null,
    val wrapUpMessage: String? = null,
) {
    val isAlreadyRevealed: Boolean get() = alreadyRevealed || revealedAt != null
    val resolvedFoundFlags: List<String> get() = (foundFlagIds + foundFlags).distinct()
    val resolvedWhyItWorked: List<WhyItWorkedCard>
        get() = debrief?.cards?.takeIf { it.isNotEmpty() }
            ?: whyItWorked.takeIf { it.isNotEmpty() }
            ?: defaultWhyItWorkedCards(launcherName)

    val resolvedNextTimeQuestion: NextTimeQuestion
        get() = debrief?.question ?: nextTimeQuestion ?: defaultNextTimeQuestion()

    fun hasVoiceChannel(): Boolean =
        channels.any { it.contains("call", ignoreCase = true) } ||
            channelsRaw.contains("call", ignoreCase = true)
}

@Serializable
data class DebriefEmailDto(
    val fromName: String = "Northbridge University IT Services",
    val fromAddress: String = "it-support@northbridge-univ-verify.com",
    val subject: String = "Action required: re-verify your student account",
    val greeting: String = "Dear Student,",
    val paragraphs: List<String> = listOf(
        "Following the recent student directory security incident, all active student accounts must complete a mandatory verification check.",
    ),
    val urgencyText: String = "Your account will be suspended within 24 hours if you do not confirm your details.",
    val ctaLabel: String = "Log in to re-verify",
    val ctaTargetUrl: String = "https://northbridge-univ-verify.com/portal/login",
    val reportCode: String = "",
    val regions: List<EmailRegionDto> = emptyList(),
)

@Serializable
data class EmailRegionDto(
    val id: String = "",
    val label: String = "",
    val text: String = "",
    val kind: String = "body",
    val isRedFlag: Boolean = false,
    val targetUrl: String? = null,
)

@Serializable
data class RedFlagDto(
    val region: String = "",
    val text: String = "",
    val reason: String = "",
)

@Serializable
data class WhyItWorkedCard(
    val title: String = "",
    val trick: String = "",
    val description: String = "",
)

@Serializable
data class NextTimeQuestion(
    val prompt: String = "",
    val options: List<String> = emptyList(),
    val correctIndex: Int = 1,
    val wrongExplanation: String = "",
    val correctExplanation: String = "",
)

@Serializable
data class RevealResponse(
    val ok: Boolean = true,
    val outcome: String = "clicked",
    val launcherPointAwarded: Boolean = true,
    val unlockedLessonSlug: String = "calls-from-friends",
)

@Serializable
data class FlagTapRequest(
    val region: String,
)

@Serializable
data class FlagTapResponse(
    val ok: Boolean = true,
    val region: String = "",
    val isRedFlag: Boolean = false,
    val reason: String = "",
    val foundFlags: List<String> = emptyList(),
    val foundFlagIds: List<String> = emptyList(),
    val foundCount: Int = 0,
    val totalFlags: Int = 3,
    val canAdvance: Boolean = false,
) {
    val resolvedFoundFlags: List<String> get() = (foundFlags + foundFlagIds).distinct()
}

@Serializable
data class ReportRequest(
    val reportCode: String,
)

@Serializable
data class ReportResponse(
    val ok: Boolean = true,
    val outcome: String = "reported",
    val message: String = "Nice catch! +1 spotting point.",
    val spottingPointAwarded: Boolean = true,
)

object BitesFormatter {
    fun headline(hookedCount: Int, totalCount: Int): String {
        val noun = if (totalCount == 1) "friend" else "friends"
        return "$hookedCount of $totalCount $noun fell for it"
    }

    fun spottedSubtitle(spottedCount: Int): String? {
        if (spottedCount <= 0) return null
        return "$spottedCount spotted it"
    }

    fun shouldContinuePolling(response: LiveResultsResponse): Boolean {
        if (response.allFinal) return false
        return response.recipients.any { it.outcome == "pending" }
    }
}

data class DebriefState(
    val step: Int = 0,
    val foundFlagIds: Set<String> = emptySet(),
    val totalFlags: Int = 3,
    val lastFeedback: String? = null,
    val lastFeedbackIsFlag: Boolean = false,
    val activeWhyCardIndex: Int = 0,
    val selectedNextTimeOption: Int? = null,
    val nextTimeSolved: Boolean = false,
    val nextTimeFeedback: String? = null,
) {
    val canAdvanceFromFlags: Boolean
        get() = foundFlagIds.size >= minOf(2, totalFlags.coerceAtLeast(1))

    fun applyFlagTap(
        regionId: String,
        isRedFlag: Boolean,
        reason: String,
        serverFoundIds: List<String>? = null,
    ): DebriefState {
        val mergedFlags = if (serverFoundIds != null && serverFoundIds.isNotEmpty()) {
            foundFlagIds + serverFoundIds
        } else if (isRedFlag) {
            foundFlagIds + regionId
        } else {
            foundFlagIds
        }
        val feedback = if (isRedFlag) {
            reason.ifBlank { "Good catch — that is a clear red flag." }
        } else {
            reason.ifBlank { "That one is normal. Keep looking." }
        }
        return copy(
            foundFlagIds = mergedFlags,
            lastFeedback = feedback,
            lastFeedbackIsFlag = isRedFlag,
        )
    }

    fun submitNextTimeAnswer(selectedIndex: Int, question: NextTimeQuestion): DebriefState {
        val isCorrect = selectedIndex == question.correctIndex
        return copy(
            selectedNextTimeOption = selectedIndex,
            nextTimeSolved = isCorrect,
            nextTimeFeedback = if (isCorrect) question.correctExplanation else question.wrongExplanation,
        )
    }
}

fun defaultWhyItWorkedCards(launcherName: String = "Sam"): List<WhyItWorkedCard> = listOf(
    WhyItWorkedCard(
        title = "Your university's name and a real incident",
        trick = "Authority",
        description = "It used the leak everyone knows about so the warning felt official and believable.",
    ),
    WhyItWorkedCard(
        title = "$launcherName's voice, a message from your friend",
        trick = "Trust",
        description = "A friend asking is much harder to doubt than an email from a stranger.",
    ),
    WhyItWorkedCard(
        title = "\"Within 24 hours\"",
        trick = "Urgency",
        description = "Tight deadlines push you to act before you inspect the sender address or link.",
    ),
)

fun defaultNextTimeQuestion(): NextTimeQuestion = NextTimeQuestion(
    prompt = "A friend calls about an email from the university. What now?",
    options = listOf(
        "Open the link",
        "Visit the university site yourself and ask your friend on a number you know",
    ),
    correctIndex = 1,
    wrongExplanation = "Even when a friend mentions it, never log in through an email link under pressure.",
    correctExplanation = "Exactly right. Verify on the official site yourself and double-check with your friend directly.",
)
