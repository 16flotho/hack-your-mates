package com.hackyourmates.app.ui

import android.app.Activity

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
import androidx.compose.ui.platform.LocalContext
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
import com.hackyourmates.app.ui.screens.AvatarPhotoScreen
import com.hackyourmates.app.ui.screens.AuthHomeScreen
import com.hackyourmates.app.ui.screens.BitesScreen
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
    const val INTERVIEW = "interview/{groupId}"
    const val PLAN = "plan"
    const val AVATAR_PHOTO = "avatar_photo/{groupId}"
    const val MAIN_TABS = "main_tabs"
    const val LESSON = "lesson/{slug}"
    const val ATTACK = "attack?groupId={groupId}"
    const val BITES = "bites/{exerciseId}?showCast={showCast}"
    const val EXERCISE_DEBRIEF = "exercise/{token}"

    fun join(code: String) = "join/${Uri.encode(code)}"

    fun interview(groupId: String) = "interview/${Uri.encode(groupId)}"
    fun avatarPhoto(groupId: String) = "avatar_photo/${Uri.encode(groupId)}"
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

    val navigateHome = {
        val homeRoute = if (uiState.isSignedIn) Routes.MAIN_TABS else Routes.AUTH_HOME
        navController.navigate(homeRoute) {
            popUpTo(0) { inclusive = true }
            launchSingleTop = true
        }
    }
    val navigateBackOrHome = {
        if (!navController.popBackStack()) navigateHome()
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
                    onSignIn = { email ->
                        viewModel.signIn(email) {
                            navController.navigate(Routes.MAIN_TABS) {
                                popUpTo(Routes.AUTH_HOME) { inclusive = true }
                            }
                        }
                    },
                    onUpdateBaseUrl = viewModel::updateBaseUrl,
                    onCheckHealth = viewModel::checkServerHealth,
                    onDemoReset = { viewModel.triggerDemoReset() },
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
                    onBack = navigateBackOrHome,
                    onHome = navigateHome,
                    onSubmitJoin = { name, email, phone, attackOptIn, context ->
                        if (uiState.isSignedIn) {
                            viewModel.joinGroupByCode(code, context) {
                                val groupId = viewModel.uiState.value.activeGroupId.orEmpty()
                                viewModel.submitConsent(groupId, attackOptIn, false) { navigateHome() }
                            }
                        } else viewModel.submitJoin(code, name, email, phone, context) { groupId, _, _ ->
                            // Save the attack opt-in from the data form, then go to the voice interview.
                            viewModel.submitConsent(groupId, attackOptIn, false) {
                                navController.navigate(Routes.interview(groupId)) {
                                    popUpTo(Routes.AUTH_HOME) { inclusive = true }
                                }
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
                // After the voice sample, ask for a face photo (avatar) unless the
                // person already has one, e.g. when re-recording from Profile.
                val finishOnboarding = {
                    if (uiState.user?.hasAvatarClone == true) {
                        viewModel.refreshSessionAndTabs()
                        viewModel.setTab(MainTab.LEARN)
                        navController.navigate(Routes.MAIN_TABS) {
                            popUpTo(0) { inclusive = true }
                        }
                    } else {
                        navController.navigate(Routes.avatarPhoto(groupId)) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                }
                VoiceInterviewScreen(
                    groupId = groupId,
                    uiState = uiState,
                    onBack = navigateBackOrHome,
                    onHome = navigateHome,
                    onLoadQuestions = viewModel::loadInterviewQuestions,
                    onReplayQuestionTts = viewModel::playCurrentQuestionTts,
                    onStartRecording = viewModel::startRecordingAnswer,
                    onStopAndUploadRecording = {
                        viewModel.stopAndSubmitAudioAnswer(groupId) {
                            finishOnboarding()
                        }
                    },
                    onSubmitTypedAnswer = { answerText ->
                        viewModel.submitTypedAnswer(groupId, answerText) {
                            finishOnboarding()
                        }
                    },
                    onSetVoiceConsent = viewModel::setVoiceConsent,
                    onFinishInterview = {
                        viewModel.finishInterview(groupId) { finishOnboarding() }
                    },
                    onStopAudio = viewModel::stopInterviewAudio,
                )
            }

            composable(
                route = Routes.AVATAR_PHOTO,
                arguments = listOf(navArgument("groupId") { type = NavType.StringType }),
            ) { entry ->
                val groupId = entry.arguments?.getString("groupId").orEmpty()
                val startTraining = {
                    viewModel.refreshSessionAndTabs()
                    viewModel.setTab(MainTab.LEARN)
                    navController.navigate(Routes.MAIN_TABS) {
                        popUpTo(0) { inclusive = true }
                    }
                }
                AvatarPhotoScreen(
                    uiState = uiState,
                    groupId = groupId,
                    onSetVideoConsent = viewModel::setVideoConsent,
                    onUploadAvatarPhoto = viewModel::uploadAvatarPhoto,
                    onBack = startTraining,
                    onHome = startTraining,
                    onContinue = startTraining,
                )
            }

            composable(Routes.PLAN) {
                PlanScreen(
                    uiState = uiState,
                    groupId = uiState.onboardingGroupId.ifBlank {
                        uiState.activeGroupId ?: uiState.practiceData?.activeGroup?.id.orEmpty()
                    },
                    onSetVideoConsent = viewModel::setVideoConsent,
                    onUploadAvatarPhoto = viewModel::uploadAvatarPhoto,
                    onBack = navigateBackOrHome,
                    onHome = navigateHome,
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
                        navController.navigate(Routes.interview(groupId))
                    },
                    onDeleteVoice = viewModel::deleteVoiceClone,
                    onSetVideoConsent = viewModel::setVideoConsent,
                    onUploadAvatarPhoto = viewModel::uploadAvatarPhoto,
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
                    onDemoReset = {
                        viewModel.triggerDemoReset {
                            viewModel.signOut {
                                navController.navigate(Routes.AUTH_HOME) {
                                    popUpTo(0) { inclusive = true }
                                }
                            }
                        }
                    },
                )
            }

            composable(
                route = Routes.LESSON,
                arguments = listOf(navArgument("slug") { type = NavType.StringType }),
            ) { entry ->
                val slug = entry.arguments?.getString("slug").orEmpty()
                LessonScreen(
                    onHome = navigateHome,
                    slug = slug,
                    uiState = uiState,
                    onBack = navigateBackOrHome,
                    onCompleteLesson = { lessonSlug, answers, correctCount ->
                        viewModel.completeLesson(lessonSlug, answers, correctCount) {
                            navigateBackOrHome()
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
                    onBack = navigateBackOrHome,
                    onHome = navigateHome,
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
                    onHome = navigateHome,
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
                    onBack = navigateBackOrHome,
                    onHome = navigateHome,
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
            // Ending the call in any way closes the app, like a normal call screen would.
            val callActivity = LocalContext.current as? Activity
            IncomingCallOverlay(
                callState = activeCall,
                onAccept = viewModel::acceptIncomingCall,
                onDecline = {
                    viewModel.declineIncomingCall()
                    callActivity?.finishAndRemoveTask()
                },
                onHangUp = {
                    viewModel.dismissEndedCall()
                    callActivity?.finishAndRemoveTask()
                },
                onCallClosed = {
                    viewModel.dismissEndedCall()
                    callActivity?.finishAndRemoveTask()
                },
                onRealtimeVideoStarted = viewModel::onRealtimeVideoStarted,
                onRealtimeSpeechComplete = viewModel::onRealtimeSpeechComplete,
                onRealtimeError = viewModel::onRealtimeStreamError,
            )
        }

        // Full-screen fish-jump celebration appears when a suspicious email report code succeeds
        val reportedMsg = uiState.reportedAnimationMessage
        if (reportedMsg != null) {
            ReportedEmailAnimationScreen(
                message = reportedMsg,
                onContinue = viewModel::dismissReportedAnimation,
                onBack = viewModel::dismissReportedAnimation,
                onHome = {
                    viewModel.dismissReportedAnimation()
                    viewModel.setTab(MainTab.LEARN)
                    navigateHome()
                },
            )
        }
    }
}
