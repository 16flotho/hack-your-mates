package com.hackyourmates.app.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hackyourmates.app.data.CreateExerciseRequest
import com.hackyourmates.app.ui.AppUiState
import com.hackyourmates.app.ui.components.ArrowRightIcon
import com.hackyourmates.app.ui.components.CheckIcon
import com.hackyourmates.app.ui.components.DotGridBackground
import com.hackyourmates.app.ui.components.MailIcon
import com.hackyourmates.app.ui.components.MemberAvatar
import com.hackyourmates.app.ui.components.OffsetShadowCard
import com.hackyourmates.app.ui.components.PhoneIcon
import com.hackyourmates.app.ui.components.SecurityBanner
import com.hackyourmates.app.ui.components.SecurityButton
import com.hackyourmates.app.ui.components.SecurityButtonVariant
import com.hackyourmates.app.ui.components.VideoIcon
import com.hackyourmates.app.ui.components.SecurityTextField
import com.hackyourmates.app.ui.components.ShieldIcon
import com.hackyourmates.app.ui.components.TargetIcon
import com.hackyourmates.app.ui.components.TopSecurityBar
import com.hackyourmates.app.ui.theme.Coral
import com.hackyourmates.app.ui.theme.CoralSoft
import com.hackyourmates.app.ui.theme.Ink
import com.hackyourmates.app.ui.theme.Line
import com.hackyourmates.app.ui.theme.MonoTextStyles
import com.hackyourmates.app.ui.theme.Muted
import com.hackyourmates.app.ui.theme.Navy
import com.hackyourmates.app.ui.theme.Stone
import com.hackyourmates.app.ui.theme.Sun
import com.hackyourmates.app.ui.theme.SunSoft
import com.hackyourmates.app.ui.theme.Teal
import com.hackyourmates.app.ui.theme.TealSoft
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
    val canUseVideoCall = practice?.canUseVideoCall == true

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
                Column {
                    Text(
                        text = "MSN 02 · ${activeGroup?.name?.uppercase() ?: "GROUP EXERCISE"}",
                        style = MonoTextStyles.Kicker,
                        color = Coral,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Launch an attack",
                        color = Navy,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 26.sp,
                    )
                    Text(
                        text = "Only consenting members in your group can be targeted.",
                        color = Muted,
                        fontSize = 14.sp,
                    )
                }

                if (!uiState.errorMessage.isNullOrBlank()) {
                    SecurityBanner(text = uiState.errorMessage, isError = true)
                }

                // Step 1: Pick the bait + channel
                OffsetShadowCard(borderColor = Ink, shadowOffset = 3.dp) {
                    StepHeader(num = 1, title = "Pick the bait & channel")
                    Spacer(Modifier.height(12.dp))

                    val scenarios = listOf(
                        "university-account-reverification" to "University account re-verification",
                        "tuition-credit" to "Tuition credit notice",
                    )
                    scenarios.forEach { (id, title) ->
                        val active = selectedScenario == id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) SunSoft else White)
                                .border(2.dp, if (active) Ink else Line, RoundedCornerShape(8.dp))
                                .clickable { selectedScenario = id }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(if (active) Sun else TealSoft),
                                contentAlignment = Alignment.Center,
                            ) {
                                MailIcon(tint = if (active) Ink else Teal, size = 18.dp)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(title, color = Navy, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(
                                    text = if (id == "university-account-reverification") {
                                        "RECOMMENDED FROM YOUR INTERVIEW"
                                    } else {
                                        "CLASSIC CAMPUS BAIT"
                                    },
                                    style = MonoTextStyles.Pill,
                                    color = Muted,
                                    fontSize = 10.sp,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "CHANNEL",
                        style = MonoTextStyles.Pill,
                        color = Muted,
                    )
                    Spacer(Modifier.height(8.dp))

                    // Channel option 1: Email + video call from you
                    ChannelOptionCard(
                        title = "Email + video call from you",
                        subtitle = if (canUseVideoCall) {
                            "Plays your own face clip and your own cloned voice in an in-app video call right before the email."
                        } else {
                            "Requires your voice clone, a face video, and consent to use both in this group."
                        },
                        selected = selectedChannel == "video_call" && canUseVideoCall,
                        enabled = canUseVideoCall,
                        onClick = { if (canUseVideoCall) selectedChannel = "video_call" },
                        icon = { VideoIcon(tint = if (canUseVideoCall) Ink else Muted, size = 18.dp) },
                    )
                    Spacer(Modifier.height(8.dp))
                    // Channel option 2: Email + voice call from you
                    ChannelOptionCard(
                        title = "Email + voice call",
                        subtitle = if (hasVoiceClone) {
                            "Plays an in-app call in your cloned voice right before the email."
                        } else {
                            "Uses a default voice; no voice cloning needed."
                        },
                        selected = selectedChannel == "voice_call" && canUseVoiceCall,
                        enabled = canUseVoiceCall,
                        onClick = { if (canUseVoiceCall) selectedChannel = "voice_call" },
                        icon = { PhoneIcon(tint = if (canUseVoiceCall) Ink else Muted, size = 18.dp) },
                    )
                    Spacer(Modifier.height(8.dp))
                    ChannelOptionCard(
                        title = "Email only",
                        subtitle = "Sends the look-alike university email without an in-app call.",
                        selected = selectedChannel == "email",
                        enabled = true,
                        onClick = { selectedChannel = "email" },
                        icon = { MailIcon(tint = Ink, size = 18.dp) },
                    )
                }

                // Step 2: Choose targets
                OffsetShadowCard(borderColor = Ink, shadowOffset = 3.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StepHeader(num = 2, title = "Choose targets")
                        val allChecked = consentingTargets.isNotEmpty() &&
                            selectedTargetIds.size == consentingTargets.size
                        Text(
                            text = if (allChecked) "EVERYONE" else "${selectedTargetIds.size} SELECTED",
                            style = MonoTextStyles.Pill,
                            color = Teal,
                            modifier = Modifier.clickable {
                                selectedTargetIds.clear()
                                if (!allChecked) {
                                    selectedTargetIds.addAll(consentingTargets.map { it.id })
                                }
                            },
                        )
                    }
                    Spacer(Modifier.height(12.dp))

                    if (consentingTargets.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.5.dp, Line, RoundedCornerShape(8.dp))
                                .padding(14.dp),
                        ) {
                            Text(
                                text = "No other members in this group have opted into practice attacks yet. You can still send a Test run below.",
                                color = Muted,
                                fontSize = 13.sp,
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            consentingTargets.forEach { member ->
                                val checked = selectedTargetIds.contains(member.id)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (checked) CoralSoft else White)
                                        .border(2.dp, if (checked) Ink else Line, RoundedCornerShape(8.dp))
                                        .clickable {
                                            if (checked) selectedTargetIds.remove(member.id)
                                            else selectedTargetIds.add(member.id)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    MemberAvatar(name = member.name, size = 34.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = member.name,
                                            color = Navy,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                        )
                                        Text(
                                            text = if (member.isSimulated) "Simulated friend" else "Consented member",
                                            color = Muted,
                                            fontSize = 12.sp,
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(if (checked) Coral else White)
                                            .border(2.dp, if (checked) Ink else Line, RoundedCornerShape(5.dp)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (checked) CheckIcon(tint = White, size = 14.dp)
                                    }
                                }
                            }
                        }
                    }
                }

                // Step 3: Timing + AI disclosure + Launch now
                OffsetShadowCard(borderColor = Ink, shadowOffset = 3.dp) {
                    StepHeader(num = 3, title = "Timing & launch")
                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .border(2.dp, Ink, RoundedCornerShape(8.dp)),
                    ) {
                        listOf("now" to "Now", "later" to "Later").forEachIndexed { idx, (mode, label) ->
                            val active = deliveryMode == mode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(if (active) Navy else White)
                                    .clickable { deliveryMode = mode }
                                    .padding(vertical = 11.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    color = if (active) White else Muted,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                )
                            }
                        }
                    }

                    if (deliveryMode == "later") {
                        Spacer(Modifier.height(12.dp))
                        SecurityTextField(
                            value = scheduledFor,
                            onValueChange = { scheduledFor = it },
                            label = "Schedule time (ISO / HH:MM)",
                            placeholder = "2026-11-28T16:00:00Z",
                            monospace = true,
                        )
                    }

                    Spacer(Modifier.height(14.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        ShieldIcon(tint = Teal, size = 16.dp, checked = true)
                        Text(
                            text = "AI copy disclosure: email and call wording are tailored for your group's training context and always end with a full red-flag debrief.",
                            color = Muted,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    val channels = when {
                        selectedChannel == "video_call" && canUseVideoCall ->
                            listOf("email", "video_call")
                        selectedChannel == "voice_call" && canUseVoiceCall ->
                            listOf("email", "voice_call")
                        else -> listOf("email")
                    }

                    SecurityButton(
                        text = if (uiState.isLoading) "Launching..." else "Launch now",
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
                        leadingIcon = { TargetIcon(tint = White, size = 18.dp) },
                        trailingIcon = { ArrowRightIcon(tint = White, size = 18.dp) },
                    )
                }

                // Dashed Test run card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(White)
                        .drawBehind {
                            drawRoundRect(
                                color = Ink,
                                style = Stroke(
                                    width = 2.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
                                ),
                                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                            )
                        }
                        .padding(18.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "TEST RUN",
                            style = MonoTextStyles.Kicker,
                            color = Navy,
                        )
                        Text(
                            text = "Send this same phishing email to yourself first (${uiState.user?.email ?: "your inbox"}). Awards no points and stays hidden from the group log.",
                            color = Muted,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                        )
                        SecurityButton(
                            text = "Send test run to me",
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
                            variant = SecurityButtonVariant.Secondary,
                            compact = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StepHeader(num: Int, title: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(Sun)
                .border(2.dp, Ink, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = num.toString(),
                style = MonoTextStyles.Kicker,
                color = Ink,
            )
        }
        Text(
            text = title,
            color = Navy,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 17.sp,
        )
    }
}

@Composable
private fun ChannelOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(
                when {
                    !enabled -> Stone
                    selected -> TealSoft
                    else -> White
                },
            )
            .border(
                2.dp,
                when {
                    !enabled -> Line
                    selected -> Ink
                    else -> Line
                },
                RoundedCornerShape(8.dp),
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        icon()
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (enabled) Navy else Muted,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
            )
            Text(
                text = subtitle,
                color = Muted,
                fontSize = 12.sp,
                lineHeight = 17.sp,
            )
        }
        if (selected && enabled) {
            CheckIcon(tint = Teal, size = 18.dp)
        }
    }
}
