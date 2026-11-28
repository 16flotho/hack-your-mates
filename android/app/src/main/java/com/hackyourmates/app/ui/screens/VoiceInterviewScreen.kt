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
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.hackyourmates.app.ui.AppUiState
import com.hackyourmates.app.ui.components.ArrowRightIcon
import com.hackyourmates.app.ui.components.DotGridBackground
import com.hackyourmates.app.ui.components.ConsentSwitchRow
import com.hackyourmates.app.ui.components.OnboardingProgress
import com.hackyourmates.app.ui.components.drawHardOffsetShadow
import com.hackyourmates.app.ui.components.MicIcon
import com.hackyourmates.app.ui.components.OffsetShadowCard
import com.hackyourmates.app.ui.components.SecurityBanner
import com.hackyourmates.app.ui.components.SecurityButton
import com.hackyourmates.app.ui.components.SecurityTextField
import com.hackyourmates.app.ui.components.TopSecurityBar
import com.hackyourmates.app.ui.components.VolumeIcon
import com.hackyourmates.app.ui.theme.Coral
import com.hackyourmates.app.ui.theme.DisabledText
import com.hackyourmates.app.ui.theme.CoralSoft
import com.hackyourmates.app.ui.theme.Ink
import com.hackyourmates.app.ui.theme.Line
import com.hackyourmates.app.ui.theme.Mint
import com.hackyourmates.app.ui.theme.MonoTextStyles
import com.hackyourmates.app.ui.theme.Muted
import com.hackyourmates.app.ui.theme.Navy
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

    val voiceOn = uiState.voiceConsent || uiState.practiceData?.effectiveHasVoiceConsent == true
    val busy = uiState.isRecordingAnswer || uiState.isUploadingAnswer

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
                    .padding(horizontal = 20.dp, vertical = 18.dp),
            ) {
                OnboardingProgress(step = 2)
                Spacer(Modifier.height(24.dp))

                Text(
                    text = "Tell us about you",
                    color = Navy,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 28.sp,
                    lineHeight = 32.sp,
                    letterSpacing = (-0.6).sp,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "$totalQ quick questions. Your answers decide which scams you train against.",
                    color = Muted,
                    fontSize = 15.sp,
                    lineHeight = 21.sp,
                )
                Spacer(Modifier.height(18.dp))

                if (!uiState.errorMessage.isNullOrBlank()) {
                    SecurityBanner(text = uiState.errorMessage, isError = true)
                    Spacer(Modifier.height(12.dp))
                }
                if (micDeniedNote) {
                    SecurityBanner(
                        text = "No microphone access. Type your answer instead.",
                        isAlert = true,
                    )
                    Spacer(Modifier.height(12.dp))
                }

                // Voice-for-attacks opt-in (off by default, switch on before recording)
                OffsetShadowCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = if (voiceOn) Ink else Line,
                    containerColor = if (voiceOn) TealSoft else White,
                    cornerRadius = 12.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    ConsentSwitchRow(
                        title = "Clone my voice for group calls",
                        description = "Lets your mates send practice calls in your voice, only inside this group. Delete it anytime.",
                        checked = voiceOn,
                        onCheckedChange = { onSetVoiceConsent(groupId, it) },
                        icon = { MicIcon(tint = if (voiceOn) Teal else Muted, size = 22.dp) },
                        enabled = !uiState.isLoading && !busy,
                    )
                }

                Spacer(Modifier.height(18.dp))

                // Question card
                OffsetShadowCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = Navy,
                    borderColor = Ink,
                    shadowOffset = 4.dp,
                    cornerRadius = 12.dp,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Q$displayQNum / $totalQ",
                            style = MonoTextStyles.Kicker,
                            color = Mint,
                            modifier = Modifier.weight(1f),
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(White.copy(alpha = 0.12f))
                                .clickable { onReplayQuestionTts() }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            VolumeIcon(tint = Mint, size = 15.dp)
                            Text(
                                text = if (uiState.isPlayingQuestionTts) "Playing" else "Listen",
                                style = MonoTextStyles.Pill,
                                color = Mint,
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = currentQuestion?.text ?: "Loading question...",
                        color = White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 21.sp,
                        lineHeight = 27.sp,
                    )
                }

                Spacer(Modifier.height(24.dp))

                if (!showTypedFallback) {
                    // Mic: a big tactile button with a hard shadow
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(140.dp),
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
                                    .drawHardOffsetShadow(offset = 4.dp, cornerRadius = 48.dp, shadowColor = Ink)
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
                                    }
                                    .semantics {
                                        contentDescription = if (uiState.isRecordingAnswer) "Stop recording" else "Record answer"
                                        role = Role.Button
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

                        Spacer(Modifier.height(10.dp))
                        when {
                            uiState.isUploadingAnswer -> Text(
                                text = "Transcribing...",
                                color = Muted,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                            )
                            uiState.isRecordingAnswer -> Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(Coral),
                                )
                                Text(
                                    text = formatSeconds(uiState.recordingSeconds),
                                    style = MonoTextStyles.Code,
                                    color = Coral,
                                )
                                Text(
                                    text = "Tap to finish",
                                    color = Muted,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                )
                            }
                            else -> Text(
                                text = "Tap and talk naturally",
                                color = Muted,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                            )
                        }

                        if (voiceOn) {
                            Spacer(Modifier.height(18.dp))
                            VoiceSampleMeter(seconds = uiState.totalInterviewSeconds)
                        }
                    }
                } else {
                    OffsetShadowCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = Ink,
                        shadowOffset = 4.dp,
                        cornerRadius = 12.dp,
                    ) {
                        SecurityTextField(
                            value = typedAnswer,
                            onValueChange = { typedAnswer = it },
                            label = "Your answer",
                            placeholder = "Our university had a data leak and I want my friends prepared...",
                            singleLine = false,
                        )
                        Spacer(Modifier.height(14.dp))
                        val canSubmit = typedAnswer.isNotBlank() && !uiState.isUploadingAnswer
                        SecurityButton(
                            text = if (uiState.isUploadingAnswer) "Submitting..." else "Submit answer",
                            onClick = {
                                val submitted = typedAnswer
                                typedAnswer = ""
                                onSubmitTypedAnswer(submitted)
                            },
                            enabled = canSubmit,
                            modifier = Modifier.fillMaxWidth(),
                            trailingIcon = {
                                ArrowRightIcon(tint = if (canSubmit) White else DisabledText, size = 18.dp)
                            },
                        )
                    }
                }

                if (!uiState.lastTranscript.isNullOrBlank()) {
                    Spacer(Modifier.height(22.dp))
                    Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                        Box(
                            Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .background(Teal),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "You said",
                                color = Muted,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "\u201C${uiState.lastTranscript}\u201D",
                                color = Navy,
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                TextButton(
                    onClick = { showTypedFallback = !showTypedFallback },
                    enabled = !busy,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Text(
                        text = if (showTypedFallback) "Use microphone instead" else "Type instead",
                        color = Teal,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

private fun formatSeconds(total: Int): String = "%d:%02d".format(total / 60, total % 60)

/** Gamified fill bar toward the ~30 s of audio a voice clone needs. */
@Composable
private fun VoiceSampleMeter(seconds: Int, targetSeconds: Int = 30) {
    val fraction = (seconds.toFloat() / targetSeconds).coerceIn(0f, 1f)
    val done = seconds >= targetSeconds
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = if (done) "Voice sample ready" else "Voice sample",
                color = if (done) Teal else Navy,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${seconds.coerceAtMost(targetSeconds)} / ${targetSeconds}s",
                style = MonoTextStyles.Timestamp,
                color = Muted,
            )
        }
        Spacer(Modifier.height(6.dp))
        val shape = RoundedCornerShape(4.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(shape)
                .background(White)
                .border(2.dp, Ink, shape),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .background(if (done) Teal else Sun),
            )
        }
    }
}
