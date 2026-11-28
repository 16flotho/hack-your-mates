package com.hackyourmates.app.ui

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.hackyourmates.app.data.AppDeepLink
import com.hackyourmates.app.ui.components.ReportedEmailAnimationScreen
import com.hackyourmates.app.ui.screens.AttackScreen
import com.hackyourmates.app.ui.screens.AuthHomeScreen
import com.hackyourmates.app.ui.screens.BitesScreen
import com.hackyourmates.app.ui.screens.ConsentScreen
import com.hackyourmates.app.ui.screens.IncomingCallOverlay
import com.hackyourmates.app.ui.screens.JoinScreen
import com.hackyourmates.app.ui.screens.LessonScreen
import com.hackyourmates.app.ui.screens.MainTabsScreen
import com.hackyourmates.app.ui.screens.PhishedDebriefScreen
import com.hackyourmates.app.ui.screens.PlanScreen
import com.hackyourmates.app.ui.screens.VoiceInterviewScreen

object Routes {
    const val AUTH_HOME = "auth_home"
    const val JOIN = "join/{code}"
    const val CONSENT = "consent/{groupId}?groupName={groupName}"
    const val INTERVIEW = "interview/{groupId}"
    const val PLAN = "plan"
    const val MAIN_TABS = "main_tabs"
    const val LESSON = "lesson/{slug}"
    const val ATTACK = "attack?groupId={groupId}"
    const val BITES = "bites/{exerciseId}?showCast={showCast}"
    const val EXERCISE_DEBRIEF = "exercise/{token}"

    fun join(code: String) = "join/${Uri.encode(code)}"
    fun consent(groupId: String, groupName: String) =
        "consent/${Uri.encode(groupId)}?groupName=${Uri.encode(groupName)}"

    fun interview(groupId: String) = "interview/${Uri.encode(groupId)}"
    fun lesson(slug: String) = "lesson/${Uri.encode(slug)}"
    fun attack(groupId: String) = "attack?groupId=${Uri.encode(groupId)}"
    fun bites(exerciseId: String, showCast: Boolean) =
        "bites/${Uri.encode(exerciseId)}?showCast=$showCast"

    fun exerciseDebrief(token: String) = "exercise/${Uri.encode(token)}"
}

@Composable
fun HackYourMatesAppRoot(
    viewModel: AppViewModel,
    pendingDeepLink: AppDeepLink?,
    onDeepLinkHandled: () -> Unit,
    navController: NavHostController = rememberNavController(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    val startDestination = remember {
        if (uiState.isSignedIn) Routes.MAIN_TABS else Routes.AUTH_HOME
    }

    DisposableEffect(lifecycleOwner, uiState.isSignedIn) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> if (uiState.isSignedIn) viewModel.startCallPolling()
                Lifecycle.Event.ON_STOP -> viewModel.stopCallPolling()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(pendingDeepLink) {
        when (pendingDeepLink) {
            is AppDeepLink.Join -> {
                navController.navigate(Routes.join(pendingDeepLink.code)) {
                    launchSingleTop = true
                }
                onDeepLinkHandled()
            }
            is AppDeepLink.Exercise -> {
                navController.navigate(Routes.exerciseDebrief(pendingDeepLink.token)) {
                    launchSingleTop = true
                }
                onDeepLinkHandled()
            }
            null -> Unit
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = startDestination,
        ) {
            composable(Routes.AUTH_HOME) {
                AuthHomeScreen(
                    uiState = uiState,
                    onOpenInvite = { code ->
                        viewModel.clearNotices()
                        navController.navigate(Routes.join(code))
                    },
                    onSignIn = { email, password ->
                        viewModel.signIn(email, password) {
                            navController.navigate(Routes.MAIN_TABS) {
                                popUpTo(Routes.AUTH_HOME) { inclusive = true }
                            }
                        }
                    },
                    onUpdateBaseUrl = viewModel::updateBaseUrl,
                    onCheckHealth = viewModel::checkServerHealth,
                    onDemoReset = { secret -> viewModel.triggerDemoReset(secret) },
                )
            }

            composable(
                route = Routes.JOIN,
                arguments = listOf(navArgument("code") { type = NavType.StringType }),
            ) { entry ->
                val code = entry.arguments?.getString("code").orEmpty()
                JoinScreen(
                    inviteCode = code,
                    uiState = uiState,
                    onLoadInvite = viewModel::loadInvite,
                    onBack = { navController.popBackStack() },
                    onSubmitJoin = { name, email, phone ->
                        viewModel.submitJoin(code, name, email, phone) { groupId, _, groupName ->
                            navController.navigate(Routes.consent(groupId, groupName)) {
                                popUpTo(Routes.AUTH_HOME) { inclusive = true }
                            }
                        }
                    },
                )
            }

            composable(
                route = Routes.CONSENT,
                arguments = listOf(
                    navArgument("groupId") { type = NavType.StringType },
                    navArgument("groupName") {
                        type = NavType.StringType
                        defaultValue = "Uni crew"
                    },
                ),
            ) { entry ->
                val groupId = entry.arguments?.getString("groupId").orEmpty()
                val groupName = entry.arguments?.getString("groupName").orEmpty().ifBlank { "Uni crew" }
                ConsentScreen(
                    groupName = groupName,
                    uiState = uiState,
                    onContinue = { exerciseConsent, voiceConsent, videoConsent ->
                        viewModel.submitConsent(groupId, exerciseConsent, voiceConsent, videoConsent) {
                            navController.navigate(Routes.interview(groupId)) {
                                popUpTo(Routes.CONSENT) { inclusive = true }
                            }
                        }
                    },
                )
            }

            composable(
                route = Routes.INTERVIEW,
                arguments = listOf(navArgument("groupId") { type = NavType.StringType }),
            ) { entry ->
                val groupId = entry.arguments?.getString("groupId").orEmpty()
                VoiceInterviewScreen(
                    groupId = groupId,
                    uiState = uiState,
                    onLoadQuestions = viewModel::loadInterviewQuestions,
                    onReplayQuestionTts = viewModel::playCurrentQuestionTts,
                    onStartRecording = viewModel::startRecordingAnswer,
                    onStopAndUploadRecording = {
                        viewModel.stopAndSubmitAudioAnswer(groupId) {
                            navController.navigate(Routes.PLAN) {
                                popUpTo(Routes.INTERVIEW) { inclusive = true }
                            }
                        }
                    },
                    onSubmitTypedAnswer = { answerText ->
                        viewModel.submitTypedAnswer(groupId, answerText) {
                            navController.navigate(Routes.PLAN) {
                                popUpTo(Routes.INTERVIEW) { inclusive = true }
                            }
                        }
                    },
                    onStopAudio = viewModel::stopInterviewAudio,
                )
            }

            composable(Routes.PLAN) {
                PlanScreen(
                    uiState = uiState,
                    onUploadAvatarVideo = viewModel::uploadAvatarVideo,
                    onLetsGo = {
                        viewModel.refreshSessionAndTabs()
                        viewModel.setTab(MainTab.LEARN)
                        navController.navigate(Routes.MAIN_TABS) {
                            popUpTo(0) { inclusive = true }
                        }
                    },
                )
            }

            composable(Routes.MAIN_TABS) {
                MainTabsScreen(
                    uiState = uiState,
                    onSelectTab = viewModel::setTab,
                    onOpenLesson = { slug ->
                        viewModel.openLesson(slug)
                        navController.navigate(Routes.lesson(slug))
                    },
                    onOpenAttack = { gid ->
                        navController.navigate(Routes.attack(gid))
                    },
                    onSwitchGroup = viewModel::switchGroup,
                    onCreateGroup = viewModel::createGroup,
                    onJoinGroupByCode = viewModel::joinGroupByCode,
                    onOptInExercises = viewModel::optInToExercises,
                    onOpenBites = { exerciseId ->
                        navController.navigate(Routes.bites(exerciseId, showCast = false))
                    },
                    onSubmitReportCode = viewModel::submitReportCode,
                    onRecordVoice = {
                        val groupId = uiState.activeGroupId
                            ?: uiState.practiceData?.activeGroup?.id
                            ?: uiState.user?.groups?.firstOrNull()?.id
                            ?: "grp-unicrew"
                        val groupName = uiState.practiceData?.activeGroup?.name ?: "Uni crew"
                        val hasVoiceConsent = uiState.practiceData?.effectiveHasVoiceConsent == true ||
                            uiState.voiceConsent
                        if (hasVoiceConsent) {
                            navController.navigate(Routes.interview(groupId))
                        } else {
                            navController.navigate(Routes.consent(groupId, groupName))
                        }
                    },
                    onDeleteVoice = viewModel::deleteVoiceClone,
                    onUploadAvatarVideo = viewModel::uploadAvatarVideo,
                    onDeleteAvatar = viewModel::deleteAvatarClone,
                    onSignOut = {
                        viewModel.signOut {
                            navController.navigate(Routes.AUTH_HOME) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    },
                    onClearUnlockBanner = viewModel::clearUnlockedBanner,
                    onUpdateBaseUrl = viewModel::updateBaseUrl,
                    onCheckHealth = viewModel::checkServerHealth,
                    onDemoReset = { secret -> viewModel.triggerDemoReset(secret) },
                )
            }

            composable(
                route = Routes.LESSON,
                arguments = listOf(navArgument("slug") { type = NavType.StringType }),
            ) { entry ->
                val slug = entry.arguments?.getString("slug").orEmpty()
                LessonScreen(
                    slug = slug,
                    uiState = uiState,
                    onBack = { navController.popBackStack() },
                    onCompleteLesson = { lessonSlug, answers, correctCount ->
                        viewModel.completeLesson(lessonSlug, answers, correctCount) {
                            navController.popBackStack()
                        }
                    },
                )
            }

            composable(
                route = Routes.ATTACK,
                arguments = listOf(
                    navArgument("groupId") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
            ) { entry ->
                val groupId = entry.arguments?.getString("groupId").orEmpty()
                AttackScreen(
                    groupId = groupId,
                    uiState = uiState,
                    onRefreshPractice = { gid -> viewModel.refreshPractice(gid.ifBlank { null }) },
                    onBack = { navController.popBackStack() },
                    onLaunchExercise = { request ->
                        if (request.isTestRun) {
                            viewModel.launchExercise(request) { _, testToken ->
                                if (!testToken.isNullOrBlank()) {
                                    navController.navigate(Routes.exerciseDebrief(testToken))
                                }
                            }
                        } else {
                            // Navigate immediately so CastingAnimationScreen covers LLM + TTS latency
                            navController.navigate(Routes.bites("launching", showCast = true)) {
                                popUpTo(Routes.MAIN_TABS)
                            }
                            viewModel.launchExercise(request) { _, _ -> }
                        }
                    },
                )
            }

            composable(
                route = Routes.BITES,
                arguments = listOf(
                    navArgument("exerciseId") { type = NavType.StringType },
                    navArgument("showCast") {
                        type = NavType.BoolType
                        defaultValue = true
                    },
                ),
            ) { entry ->
                val exerciseId = entry.arguments?.getString("exerciseId").orEmpty()
                val showCast = entry.arguments?.getBoolean("showCast") ?: true
                BitesScreen(
                    exerciseId = exerciseId,
                    showCastAnimation = showCast,
                    uiState = uiState,
                    onStartPolling = viewModel::startBitesPolling,
                    onStopPolling = viewModel::stopBitesPolling,
                    onBackToPractice = {
                        viewModel.setTab(MainTab.PRACTICE)
                        navController.navigate(Routes.MAIN_TABS) {
                            popUpTo(Routes.MAIN_TABS) { inclusive = true }
                        }
                    },
                )
            }

            composable(
                route = Routes.EXERCISE_DEBRIEF,
                arguments = listOf(navArgument("token") { type = NavType.StringType }),
            ) { entry ->
                val token = entry.arguments?.getString("token").orEmpty()
                PhishedDebriefScreen(
                    token = token,
                    uiState = uiState,
                    onLoadExercise = viewModel::loadExerciseDetail,
                    onRevealAndStartDebrief = viewModel::revealExerciseAndStartDebrief,
                    onTapRegion = { regionId, isFlag, reason ->
                        viewModel.tapDebriefRegion(token, regionId, isFlag, reason)
                    },
                    onSetStep = viewModel::setDebriefStep,
                    onSetWhyCard = viewModel::setWhyCardIndex,
                    onAnswerNextTime = viewModel::answerNextTimeQuestion,
                    onGoToPlan = {
                        if (uiState.isSignedIn) {
                            viewModel.refreshLearn()
                            viewModel.refreshPractice()
                            viewModel.setTab(MainTab.LEARN)
                            navController.navigate(Routes.MAIN_TABS) {
                                popUpTo(0) { inclusive = true }
                            }
                        } else {
                            navController.navigate(Routes.AUTH_HOME) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    },
                )
            }
        }

        // Full-screen incoming call overlay appears above any active screen when ringing
        val activeCall = uiState.incomingCall
        if (activeCall != null) {
            IncomingCallOverlay(
                callState = activeCall,
                onAccept = viewModel::acceptIncomingCall,
                onDecline = viewModel::declineIncomingCall,
                onDismissEnded = viewModel::dismissEndedCall,
            )
        }

        // Full-screen fish-jump celebration appears when a suspicious email report code succeeds
        val reportedMsg = uiState.reportedAnimationMessage
        if (reportedMsg != null) {
            ReportedEmailAnimationScreen(
                message = reportedMsg,
                onContinue = viewModel::dismissReportedAnimation,
            )
        }
    }
}
