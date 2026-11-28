package com.hackyourmates.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.hackyourmates.app.ui.AppUiState
import com.hackyourmates.app.ui.components.ArrowRightIcon
import com.hackyourmates.app.ui.components.DotGridBackground
import com.hackyourmates.app.ui.components.ConsentToggleCard
import com.hackyourmates.app.ui.components.MicIcon
import com.hackyourmates.app.ui.components.OffsetShadowCard
import com.hackyourmates.app.ui.components.SecurityBanner
import com.hackyourmates.app.ui.components.SecurityButton
import com.hackyourmates.app.ui.components.SecurityButtonVariant
import com.hackyourmates.app.ui.components.SecurityTextField
import com.hackyourmates.app.ui.components.TopSecurityBar
import com.hackyourmates.app.ui.components.VolumeIcon
import com.hackyourmates.app.ui.theme.Coral
import com.hackyourmates.app.ui.theme.CoralSoft
import com.hackyourmates.app.ui.theme.Ink
import com.hackyourmates.app.ui.theme.Line
import com.hackyourmates.app.ui.theme.Mint
import com.hackyourmates.app.ui.theme.MonoTextStyles
import com.hackyourmates.app.ui.theme.Muted
import com.hackyourmates.app.ui.theme.Navy
import com.hackyourmates.app.ui.theme.Stone
import com.hackyourmates.app.ui.theme.Sun
import com.hackyourmates.app.ui.theme.Teal
import com.hackyourmates.app.ui.theme.TealSoft
import com.hackyourmates.app.ui.theme.White

@Composable
fun VoiceInterviewScreen(
    groupId: String,
    uiState: AppUiState,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onLoadQuestions: (String) -> Unit,
    onReplayQuestionTts: () -> Unit,
    onStartRecording: () -> Unit,
    onStopAndUploadRecording: () -> Unit,
    onSubmitTypedAnswer: (String) -> Unit,
    onSetVoiceConsent: (groupId: String, enabled: Boolean) -> Unit = { _, _ -> },
    onStopAudio: () -> Unit = {},
) {
    val context = LocalContext.current
    var showTypedFallback by remember { mutableStateOf(false) }
    var typedAnswer by remember { mutableStateOf("") }
    var micDeniedNote by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            micDeniedNote = false
            onStartRecording()
        } else {
            micDeniedNote = true
            showTypedFallback = true
        }
    }

    LaunchedEffect(groupId) {
        onLoadQuestions(groupId)
    }

    DisposableEffect(groupId) {
        onDispose {
            onStopAudio()
        }
    }

    val questions = uiState.interviewQuestions
    val currentQuestion = questions.getOrNull(uiState.currentQuestionIndex)
    val totalQ = questions.size.coerceAtLeast(2)
    val displayQNum = (uiState.currentQuestionIndex + 1).coerceAtMost(totalQ)

    val pulseScale by animateFloatAsState(
        targetValue = if (uiState.isRecordingAnswer) 1f + (uiState.micAmplitude * 0.28f) else 1f,
        animationSpec = tween(durationMillis = 90),
        label = "micPulse",
    )

    DotGridBackground {
        Column(modifier = Modifier.fillMaxSize()) {
            TopSecurityBar(
                accountName = uiState.user?.name,
                onBackClick = onBack,
                onHomeClick = onHome,
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Header + question progress dots
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "VOICE INTERVIEW · $displayQNum / $totalQ",
                        style = MonoTextStyles.Kicker,
                        color = Teal,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(totalQ) { idx ->
                            val active = idx == uiState.currentQuestionIndex
                            val done = idx < uiState.currentQuestionIndex
                            Box(
                                modifier = Modifier
                                    .size(11.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            done -> Teal
                                            active -> Sun
                                            else -> White
                                        },
                                    )
                                    .border(2.dp, Ink, CircleShape),
                            )
                        }
                    }
                }

                if (!uiState.errorMessage.isNullOrBlank()) {
                    SecurityBanner(text = uiState.errorMessage, isError = true)
                }
                if (micDeniedNote) {
                    SecurityBanner(
                        text = "Microphone permission was declined. You can type your answer below instead.",
                        isAlert = true,
                    )
                }

                // Voice-for-attacks opt-in (off by default, must be switched on before recording)
                val voiceOn = uiState.voiceConsent || uiState.practiceData?.effectiveHasVoiceConsent == true
                ConsentToggleCard(
                    title = "Use my voice for practice calls to this group",
                    description = "We record your answers and create a voice clone with ElevenLabs. Only exercises inside this group can use it, never external callers. Optional: leave this off to use a default voice, or delete your voice anytime.",
                    checked = voiceOn,
                    onCheckedChange = { onSetVoiceConsent(groupId, it) },
                    icon = { MicIcon(tint = if (voiceOn) Teal else Ink, size = 22.dp) },
                    enabled = !uiState.isLoading && !uiState.isRecordingAnswer && !uiState.isUploadingAnswer,
                )

                // Question prompt card
                OffsetShadowCard(
                    containerColor = Navy,
                    borderColor = Ink,
                    shadowOffset = 4.dp,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (uiState.isPlayingQuestionTts) "SPEAKING QUESTION..." else "INTERVIEW PROMPT",
                            style = MonoTextStyles.Kicker,
                            color = Mint,
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(White.copy(alpha = 0.12f))
                                .clickable { onReplayQuestionTts() }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                VolumeIcon(tint = Mint, size = 15.dp)
                                Text(
                                    text = "Play",
                                    style = MonoTextStyles.Pill,
                                    color = Mint,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = currentQuestion?.text ?: "Loading question...",
                        color = White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 21.sp,
                        lineHeight = 27.sp,
                    )
                }

                // Pulsing Mic card
                if (!showTypedFallback) {
                    OffsetShadowCard(
                        borderColor = Ink,
                        shadowOffset = 3.dp,
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            val totalSec = uiState.totalInterviewSeconds
                            val statusText = when {
                                uiState.isUploadingAnswer -> "Transcribing your answer..."
                                uiState.isRecordingAnswer -> "Recording · ${uiState.recordingSeconds}s (target 30s total: ${totalSec}s)"
                                else -> "Tap the mic and talk naturally"
                            }
                            Text(
                                text = statusText,
                                color = if (uiState.isRecordingAnswer) Coral else Muted,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center,
                            )

                            Spacer(Modifier.height(18.dp))

                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(136.dp),
                            ) {
                                if (uiState.isRecordingAnswer) {
                                    Box(
                                        modifier = Modifier
                                            .size(124.dp)
                                            .scale(pulseScale)
                                            .clip(CircleShape)
                                            .background(CoralSoft)
                                            .border(2.dp, Coral, CircleShape),
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(96.dp)
                                        .clip(CircleShape)
                                        .background(if (uiState.isRecordingAnswer) Coral else Teal)
                                        .border(2.5.dp, Ink, CircleShape)
                                        .clickable(enabled = !uiState.isUploadingAnswer) {
                                            if (uiState.isRecordingAnswer) {
                                                onStopAndUploadRecording()
                                            } else {
                                                val granted = ContextCompat.checkSelfPermission(
                                                    context,
                                                    Manifest.permission.RECORD_AUDIO,
                                                ) == PackageManager.PERMISSION_GRANTED
                                                if (granted) {
                                                    onStartRecording()
                                                } else {
                                                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (uiState.isUploadingAnswer) {
                                        CircularProgressIndicator(
                                            color = White,
                                            strokeWidth = 3.dp,
                                            modifier = Modifier.size(34.dp),
                                        )
                                    } else {
                                        MicIcon(tint = White, size = 38.dp)
                                    }
                                }
                            }

                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = if (uiState.isRecordingAnswer) {
                                    "Tap again when you finish answering"
                                } else if (voiceOn) {
                                    "Your answers tailor your plan and create your group voice sample."
                                } else {
                                    "Your answers tailor your training plan (voice cloning is off)."
                                },
                                color = Muted,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                            )

                            if (uiState.isRecordingAnswer) {
                                Spacer(Modifier.height(14.dp))
                                SecurityButton(
                                    text = "Stop & submit answer",
                                    onClick = onStopAndUploadRecording,
                                    variant = SecurityButtonVariant.Attack,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                } else {
                    OffsetShadowCard(borderColor = Ink, shadowOffset = 3.dp) {
                        SecurityTextField(
                            value = typedAnswer,
                            onValueChange = { typedAnswer = it },
                            label = "Your answer",
                            placeholder = "Our university had a big data leak and I want to prepare my friends...",
                            singleLine = false,
                        )
                        Spacer(Modifier.height(14.dp))
                        SecurityButton(
                            text = if (uiState.isUploadingAnswer) "Submitting..." else "Submit answer",
                            onClick = {
                                val submitted = typedAnswer
                                typedAnswer = ""
                                onSubmitTypedAnswer(submitted)
                            },
                            enabled = typedAnswer.isNotBlank() && !uiState.isUploadingAnswer,
                            modifier = Modifier.fillMaxWidth(),
                            trailingIcon = { ArrowRightIcon(tint = White, size = 18.dp) },
                        )
                    }
                }

                if (!uiState.lastTranscript.isNullOrBlank()) {
                    OffsetShadowCard(
                        containerColor = TealSoft,
                        borderColor = Teal,
                    ) {
                        Text(
                            text = "PREVIOUS TRANSCRIPT",
                            style = MonoTextStyles.Kicker,
                            color = Teal,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "\"${uiState.lastTranscript}\"",
                            color = Navy,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    TextButton(
                        onClick = { showTypedFallback = !showTypedFallback },
                        enabled = !uiState.isRecordingAnswer && !uiState.isUploadingAnswer,
                    ) {
                        Text(
                            text = if (showTypedFallback) "Use microphone instead" else "Type answer instead",
                            color = Teal,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}
