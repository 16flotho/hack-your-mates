package com.hackyourmates.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.hackyourmates.app.ui.AppUiState
import com.hackyourmates.app.ui.components.ArrowRightIcon
import com.hackyourmates.app.ui.components.ConsentToggleCard
import com.hackyourmates.app.ui.components.DotGridBackground
import com.hackyourmates.app.ui.components.SecurityBanner
import com.hackyourmates.app.ui.components.VideoIcon
import com.hackyourmates.app.ui.components.MicIcon
import com.hackyourmates.app.ui.components.OffsetShadowCard
import com.hackyourmates.app.ui.components.SecurityButton
import com.hackyourmates.app.ui.components.OnboardingProgress
import com.hackyourmates.app.ui.components.TargetIcon
import com.hackyourmates.app.ui.components.SecurityButtonVariant
import com.hackyourmates.app.ui.components.ShieldIcon
import com.hackyourmates.app.ui.components.StatusPill
import com.hackyourmates.app.ui.components.StatusPillKind
import com.hackyourmates.app.ui.components.TopSecurityBar
import com.hackyourmates.app.ui.theme.BriefingSubtitle
import com.hackyourmates.app.ui.theme.Coral
import com.hackyourmates.app.ui.theme.Ink
import com.hackyourmates.app.ui.theme.Line
import com.hackyourmates.app.ui.theme.Teal
import com.hackyourmates.app.ui.theme.Mint
import com.hackyourmates.app.ui.theme.MonoTextStyles
import com.hackyourmates.app.ui.theme.Muted
import com.hackyourmates.app.ui.theme.Navy
import com.hackyourmates.app.ui.theme.SunSoft
import com.hackyourmates.app.ui.theme.White
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlanScreen(
    uiState: AppUiState,
    groupId: String,
    onSetVideoConsent: (groupId: String, enabled: Boolean) -> Unit,
    onUploadAvatarVideo: (android.net.Uri) -> Unit,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onLetsGo: () -> Unit,
) {
    val finish = uiState.interviewFinish
    val ctx = finish?.context
    val threatContext = ctx?.threatContext?.ifBlank { "Targeted phishing" } ?: "Targeted phishing"
    val trustedSenders = ctx?.trustedSenders?.takeIf { it.isNotEmpty() }
        ?: listOf("organisations you trust", "friends")
    val summary = ctx?.summary?.ifBlank {
        "Focus on fake account notices and calls in a friend's voice."
    } ?: "Focus on fake account notices and calls in a friend's voice."
    val recommendedChannels = ctx?.recommendedChannels ?: listOf("email")
    val channelLabel = if (recommendedChannels.contains("voice_call") || uiState.voiceConsent) {
        "Phishing emails + voice calls"
    } else {
        "Phishing emails"
    }
    val voiceStatus = finish?.voiceCloneStatus ?: if (uiState.voiceConsent) "cloning" else "none"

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
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 18.dp),
            ) {
                OnboardingProgress(step = 3, complete = true)
                Spacer(Modifier.height(24.dp))

                // Briefing: the one dark hero on this screen
                OffsetShadowCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = Navy,
                    borderColor = Ink,
                    shadowOffset = 4.dp,
                    cornerRadius = 12.dp,
                    contentPadding = PaddingValues(20.dp),
                ) {
                    Text(
                        text = "YOUR PLAN",
                        style = MonoTextStyles.Kicker,
                        color = Mint,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = threatContext,
                        color = White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 26.sp,
                        lineHeight = 30.sp,
                        letterSpacing = (-0.5).sp,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = summary,
                        color = BriefingSubtitle,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                    )
                }

                Spacer(Modifier.height(24.dp))

                PlanRow(label = "Scammers will pretend to be") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        trustedSenders.forEach { sender ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(SunSoft)
                                    .border(1.5.dp, Ink, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    text = sender,
                                    color = Navy,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(color = Line, thickness = 1.5.dp)
                PlanRow(label = "Training focus") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TargetIcon(tint = Coral, size = 18.dp)
                        Text(
                            text = channelLabel,
                            color = Navy,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                        )
                    }
                }
                HorizontalDivider(color = Line, thickness = 1.5.dp)
                PlanRow(label = "Voice sample") {
                    val (label, kind) = when (voiceStatus.lowercase()) {
                        "ready" -> "READY" to StatusPillKind.Spotted
                        "cloning", "pending", "processing" -> "CLONING" to StatusPillKind.Scheduled
                        "failed" -> "UNAVAILABLE" to StatusPillKind.Failed
                        else -> "OFF" to StatusPillKind.Waiting
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MicIcon(tint = Navy, size = 18.dp)
                        StatusPill(label = label, kind = kind)
                    }
                }

                // Face-video consent: separate from voice, off by default, one group only.
                val practice = uiState.practiceData
                val videoOn = if (practice?.activeGroup?.id == groupId) {
                    practice.hasVideoConsent
                } else {
                    uiState.user?.groups?.firstOrNull { it.id == groupId }?.videoConsent == true
                }
                ConsentToggleCard(
                    title = "Use my face for practice video calls to this group",
                    description = "Optional. Your face clip and voice can be used to simulate a video call. Only exercises inside this group can use it. You can turn this off or delete the clip anytime in settings.",
                    checked = videoOn,
                    onCheckedChange = { onSetVideoConsent(groupId, it) },
                    icon = { VideoIcon(tint = if (videoOn) Teal else Ink, size = 22.dp) },
                    enabled = !uiState.isLoading && !uiState.isUploadingAvatar,
                )
                if (!uiState.errorMessage.isNullOrBlank()) {
                    SecurityBanner(text = uiState.errorMessage, isError = true)
                }

                if (videoOn) {
                    val context = LocalContext.current
                    var pendingCaptureUri by remember { mutableStateOf<android.net.Uri?>(null) }
                    val captureVideoLauncher = rememberLauncherForActivityResult(
                        contract = ActivityResultContracts.CaptureVideo(),
                    ) { saved ->
                        val uri = pendingCaptureUri
                        if (saved && uri != null) {
                            onUploadAvatarVideo(uri)
                        }
                    }
                    val pickVideoLauncher = rememberLauncherForActivityResult(
                        contract = ActivityResultContracts.GetContent(),
                    ) { uri ->
                        if (uri != null) {
                            onUploadAvatarVideo(uri)
                        }
                    }
                    val hasAvatar = uiState.user?.hasAvatarClone == true ||
                        uiState.practiceData?.effectiveHasAvatarClone == true

                    OffsetShadowCard(
                        borderColor = Ink,
                        shadowOffset = 3.dp,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "FACE VIDEO SAMPLE",
                                style = MonoTextStyles.Kicker,
                                color = Teal,
                            )
                            StatusPill(
                                label = when {
                                    uiState.isUploadingAvatar -> "UPLOADING"
                                    hasAvatar -> "READY"
                                    else -> "NEEDED"
                                },
                                kind = when {
                                    uiState.isUploadingAvatar -> StatusPillKind.Scheduled
                                    hasAvatar -> StatusPillKind.Spotted
                                    else -> StatusPillKind.Waiting
                                },
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (hasAvatar) {
                                "Your face video is ready for group-only video scam calls."
                            } else {
                                "Record or pick a short 10s front-facing clip so friends can simulate video calls with your face."
                            },
                            color = Muted,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                        )
                        Spacer(Modifier.height(12.dp))
                        SecurityButton(
                            text = if (hasAvatar) "Re-record face video" else "Record face video",
                            onClick = {
                                val file = File(context.cacheDir, "face_capture_${System.currentTimeMillis()}.mp4")
                                val uri = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    file,
                                )
                                pendingCaptureUri = uri
                                captureVideoLauncher.launch(uri)
                            },
                            enabled = !uiState.isUploadingAvatar,
                            variant = SecurityButtonVariant.Primary,
                            compact = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        SecurityButton(
                            text = "Choose video file",
                            onClick = { pickVideoLauncher.launch("video/*") },
                            enabled = !uiState.isUploadingAvatar,
                            variant = SecurityButtonVariant.Secondary,
                            compact = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                Spacer(Modifier.height(24.dp))

                SecurityButton(
                    text = "Start training",
                    onClick = onLetsGo,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { ArrowRightIcon(tint = White, size = 18.dp) },
                )
            }
        }
    }
}

@Composable
private fun PlanRow(label: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp),
    ) {
        Text(
            text = label,
            color = Muted,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
        )
        Spacer(Modifier.height(8.dp))
        content()
    }
}
