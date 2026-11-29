package com.hackyourmates.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import kotlinx.coroutines.delay
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hackyourmates.app.data.CreateExerciseRequest
import com.hackyourmates.app.ui.AppUiState
import com.hackyourmates.app.ui.components.ArrowRightIcon
import com.hackyourmates.app.ui.components.CheckIcon
import com.hackyourmates.app.ui.components.DotGridBackground
import com.hackyourmates.app.ui.components.MailIcon
import com.hackyourmates.app.ui.components.MemberAvatar
import com.hackyourmates.app.ui.components.PhoneIcon
import com.hackyourmates.app.ui.components.SecurityBanner
import com.hackyourmates.app.ui.components.SecurityButton
import com.hackyourmates.app.ui.components.SecurityButtonVariant
import com.hackyourmates.app.ui.components.SecurityTextField
import com.hackyourmates.app.ui.components.TargetIcon
import com.hackyourmates.app.ui.components.VideoIcon
import com.hackyourmates.app.ui.components.TopSecurityBar
import com.hackyourmates.app.ui.theme.Coral
import com.hackyourmates.app.ui.theme.Ink
import com.hackyourmates.app.ui.theme.CoralSoft
import com.hackyourmates.app.ui.theme.Line
import com.hackyourmates.app.ui.theme.MonoTextStyles
import com.hackyourmates.app.ui.theme.Muted
import com.hackyourmates.app.ui.theme.Navy
import com.hackyourmates.app.ui.theme.Stone
import com.hackyourmates.app.ui.theme.SunSoft
import com.hackyourmates.app.ui.theme.Teal
import com.hackyourmates.app.ui.theme.White

@Composable
fun AttackScreen(
    groupId: String,
    uiState: AppUiState,
    onRefreshPractice: (String) -> Unit,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onLaunchExercise: (CreateExerciseRequest) -> Unit,
) {
    LaunchedEffect(groupId) {
        onRefreshPractice(groupId)
    }

    val practice = uiState.practiceData
    val activeGroup = practice?.activeGroup
    val effectiveGroupId = activeGroup?.id ?: groupId
    val consentingTargets = remember(practice?.members) {
        practice?.members?.filter { it.isReceivingExercises && !it.isSelf }.orEmpty()
    }

    val hasVoiceClone = practice?.effectiveHasVoiceConsent == true &&
        (practice.effectiveHasVoiceClone || uiState.user?.hasVoiceClone == true)
    val canUseVoiceCall = practice?.canUseVoiceCall == true
    val rawCanUseVideoCall = practice?.canUseVideoCall == true
    val videoAvatarStatus = practice?.videoAvatarStatus
    val videoAvatarCreating = rawCanUseVideoCall && videoAvatarStatus == "creating"
    val videoAvatarFailed = rawCanUseVideoCall && videoAvatarStatus == "failed"
    val canUseVideoCall = rawCanUseVideoCall && !videoAvatarCreating && !videoAvatarFailed

    // Poll practice readiness every 4s while Anam is still building the avatar.
    LaunchedEffect(videoAvatarCreating, groupId) {
        while (videoAvatarCreating) {
            delay(4_000L)
            onRefreshPractice(groupId)
        }
    }

    var selectedScenario by remember(practice?.recommendedScenario) {
        mutableStateOf(
            practice?.recommendedScenario?.ifBlank { "university-account-reverification" }
                ?: "university-account-reverification",
        )
    }
    var selectedChannel by remember(canUseVideoCall, canUseVoiceCall) {
        mutableStateOf(
            when {
                canUseVideoCall -> "video_call"
                canUseVoiceCall -> "voice_call"
                else -> "email"
            },
        )
    }
    val selectedTargetIds = remember { mutableStateListOf<String>() }
    LaunchedEffect(consentingTargets) {
        selectedTargetIds.clear()
        selectedTargetIds.addAll(consentingTargets.map { it.id })
    }

    var deliveryMode by remember { mutableStateOf("now") } // "now" | "later"
    var scheduledFor by remember { mutableStateOf("") }

    val allSelected = consentingTargets.isNotEmpty() &&
        selectedTargetIds.size == consentingTargets.size
    val channels = when {
        selectedChannel == "video_call" && canUseVideoCall -> listOf("email", "video_call")
        selectedChannel == "voice_call" && canUseVoiceCall -> listOf("email", "voice_call")
        else -> listOf("email")
    }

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
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                Column {
                    if (activeGroup?.name != null) {
                        Text(
                            text = activeGroup.name.uppercase(),
                            style = MonoTextStyles.Kicker,
                            color = Coral,
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                    Text(
                        text = "Launch an attack",
                        color = Navy,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 30.sp,
                    )
                }

                if (!uiState.errorMessage.isNullOrBlank()) {
                    SecurityBanner(text = uiState.errorMessage, isError = true)
                }

                // 1. Targets
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(
                        title = "Targets",
                        action = if (consentingTargets.isEmpty()) null else if (allSelected) "Clear" else "All",
                        onAction = {
                            selectedTargetIds.clear()
                            if (!allSelected) selectedTargetIds.addAll(consentingTargets.map { it.id })
                        },
                    )
                    if (consentingTargets.isEmpty()) {
                        Text("No one has opted in yet.", color = Muted, fontSize = 17.sp)
                    } else {
                        consentingTargets.chunked(2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                pair.forEach { member ->
                                    val checked = selectedTargetIds.contains(member.id)
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (checked) CoralSoft else White)
                                            .border(2.dp, if (checked) Ink else Line, RoundedCornerShape(10.dp))
                                            .clickable {
                                                if (checked) selectedTargetIds.remove(member.id)
                                                else selectedTargetIds.add(member.id)
                                            }
                                            .padding(horizontal = 10.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        MemberAvatar(name = member.name, size = 36.dp)
                                        Text(
                                            text = member.name,
                                            color = Navy,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 17.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (checked) CheckIcon(tint = Coral, size = 18.dp)
                                    }
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }

                // 2. Scenario
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(title = "Bait")
                    Text(
                        text = "The bait will be generated using the context of TUM.",
                        color = Muted,
                        fontSize = 15.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(
                            "university-account-reverification" to "Account re-verify",
                            "tuition-credit" to "Refund notice",
                        ).forEach { (id, title) ->
                            ChoiceTile(
                                title = title,
                                selected = selectedScenario == id,
                                enabled = true,
                                onClick = { selectedScenario = id },
                                icon = { tint -> MailIcon(tint = tint, size = 22.dp) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // 3. Channel
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(title = "Channel")
                    Row(modifier = Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ChoiceTile(
                            title = "Email",
                            selected = selectedChannel == "email" ||
                                (selectedChannel == "video_call" && !canUseVideoCall) ||
                                (selectedChannel == "voice_call" && !canUseVoiceCall),
                            enabled = true,
                            onClick = { selectedChannel = "email" },
                            icon = { tint -> MailIcon(tint = tint, size = 22.dp) },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                        ChoiceTile(
                            title = if (hasVoiceClone) "Email + your voice" else "Email + call",
                            selected = selectedChannel == "voice_call" && canUseVoiceCall,
                            enabled = canUseVoiceCall,
                            onClick = { if (canUseVoiceCall) selectedChannel = "voice_call" },
                            icon = { tint -> PhoneIcon(tint = tint, size = 22.dp) },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                    Row(modifier = Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ChoiceTile(
                            title = "Email + video",
                            subtitle = when {
                                videoAvatarCreating -> "Building avatar…"
                                videoAvatarFailed -> "Avatar failed · retake photo"
                                else -> null
                            },
                            selected = selectedChannel == "video_call" && canUseVideoCall,
                            enabled = canUseVideoCall,
                            isError = videoAvatarFailed,
                            onClick = { if (canUseVideoCall) selectedChannel = "video_call" },
                            icon = { tint ->
                                if (videoAvatarCreating) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = Muted,
                                    )
                                } else {
                                    VideoIcon(tint = tint, size = 22.dp)
                                }
                            },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                        ChoiceTile(
                            title = "SMS",
                            subtitle = "Coming soon",
                            selected = false,
                            enabled = false,
                            onClick = {},
                            icon = { tint -> PhoneIcon(tint = tint, size = 22.dp) },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }

                // Launch
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (deliveryMode == "later") {
                        SecurityTextField(
                            value = scheduledFor,
                            onValueChange = { scheduledFor = it },
                            label = "Send at",
                            placeholder = "2026-11-28T16:00:00Z",
                            monospace = true,
                        )
                    }
                    SecurityButton(
                        text = when {
                            uiState.isLoading -> "Launching..."
                            deliveryMode == "later" -> "Schedule attack"
                            else -> "Launch attack"
                        },
                        onClick = {
                            onLaunchExercise(
                                CreateExerciseRequest(
                                    groupId = effectiveGroupId,
                                    scenario = selectedScenario,
                                    channels = channels,
                                    recipientIds = selectedTargetIds.toList(),
                                    targetIds = selectedTargetIds.toList(),
                                    deliveryMode = deliveryMode,
                                    scheduledFor = scheduledFor.takeIf { deliveryMode == "later" && it.isNotBlank() },
                                    isTestRun = false,
                                ),
                            )
                        },
                        enabled = selectedTargetIds.isNotEmpty() && !uiState.isLoading,
                        variant = SecurityButtonVariant.Attack,
                        modifier = Modifier.fillMaxWidth(),
                        leadingIcon = { TargetIcon(tint = White, size = 20.dp) },
                        trailingIcon = { ArrowRightIcon(tint = White, size = 20.dp) },
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        TextButton(
                            onClick = {
                                onLaunchExercise(
                                    CreateExerciseRequest(
                                        groupId = effectiveGroupId,
                                        scenario = selectedScenario,
                                        channels = listOf("email"),
                                        targetIds = emptyList(),
                                        deliveryMode = "now",
                                        isTestRun = true,
                                    ),
                                )
                            },
                            enabled = !uiState.isLoading,
                        ) {
                            Text("Test on me", color = Teal, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                        TextButton(onClick = { deliveryMode = if (deliveryMode == "now") "later" else "now" }) {
                            Text(
                                text = if (deliveryMode == "now") "Schedule later" else "Send now instead",
                                color = Muted,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = title, color = Navy, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
        if (action != null) {
            Text(
                text = action,
                color = Teal,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun ChoiceTile(
    title: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    isError: Boolean = false,
) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(
                when {
                    isError -> CoralSoft
                    !enabled -> Stone
                    selected -> SunSoft
                    else -> White
                },
            )
            .border(
                2.dp,
                when {
                    isError -> Coral
                    selected && enabled -> Ink
                    else -> Line
                },
                shape,
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        icon(
            when {
                isError -> Coral
                enabled -> Ink
                else -> Muted
            },
        )
        Text(
            text = title,
            color = when {
                isError -> Coral
                enabled -> Navy
                else -> Muted
            },
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                color = if (isError) Coral else Muted,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}
