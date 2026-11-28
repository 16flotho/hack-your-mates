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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hackyourmates.app.data.DebriefEmailDto
import com.hackyourmates.app.data.EmailRegionDto
import com.hackyourmates.app.ui.AppUiState
import com.hackyourmates.app.ui.components.AlertTriangleIcon
import com.hackyourmates.app.ui.components.ArrowRightIcon
import com.hackyourmates.app.ui.components.CheckIcon
import com.hackyourmates.app.ui.components.DotGridBackground
import com.hackyourmates.app.ui.components.OffsetShadowCard
import com.hackyourmates.app.ui.components.PhishedHookAnimationScreen
import com.hackyourmates.app.ui.components.SecurityBanner
import com.hackyourmates.app.ui.components.SecurityButton
import com.hackyourmates.app.ui.components.SecurityButtonVariant
import com.hackyourmates.app.ui.components.ShieldIcon
import com.hackyourmates.app.ui.components.StatusPill
import com.hackyourmates.app.ui.components.StatusPillKind
import com.hackyourmates.app.ui.components.TopSecurityBar
import com.hackyourmates.app.ui.theme.Coral
import com.hackyourmates.app.ui.theme.CoralSoft
import com.hackyourmates.app.ui.theme.Ink
import com.hackyourmates.app.ui.theme.Line
import com.hackyourmates.app.ui.theme.Mint
import com.hackyourmates.app.ui.theme.MonoTextStyles
import com.hackyourmates.app.ui.theme.Muted
import com.hackyourmates.app.ui.theme.Navy
import com.hackyourmates.app.ui.theme.Sun
import com.hackyourmates.app.ui.theme.SunSoft
import com.hackyourmates.app.ui.theme.Teal
import com.hackyourmates.app.ui.theme.TealSoft
import com.hackyourmates.app.ui.theme.White
import kotlinx.coroutines.launch

@Composable
fun PhishedDebriefScreen(
    token: String,
    uiState: AppUiState,
    onLoadExercise: (String) -> Unit,
    onRevealAndStartDebrief: (String) -> Unit,
    onTapRegion: (regionId: String, localIsFlag: Boolean, localReason: String) -> Unit,
    onSetStep: (Int) -> Unit,
    onSetWhyCard: (Int) -> Unit,
    onAnswerNextTime: (Int) -> Unit,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onGoToPlan: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current

    LaunchedEffect(token) {
        onLoadExercise(token)
    }

    val detail = uiState.exerciseDetail
    val debrief = uiState.debriefState

    if (uiState.isLoadingExercise && detail == null) {
        DotGridBackground {
            Column(modifier = Modifier.fillMaxSize()) {
                TopSecurityBar(
                    accountName = uiState.user?.name,
                    onBackClick = onBack,
                    onHomeClick = onHome,
                )
                Box(
                    modifier = Modifier.fillMaxSize().weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = Teal)
                }
            }
        }
        return
    }

    if (detail == null && !uiState.errorMessage.isNullOrBlank()) {
        DotGridBackground {
            Column(
                modifier = Modifier
                    .fillMaxSize(),
            ) {
                TopSecurityBar(
                    accountName = uiState.user?.name,
                    onBackClick = onBack,
                    onHomeClick = onHome,
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f)
                        .navigationBarsPadding()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    OffsetShadowCard(borderColor = Ink, shadowOffset = 4.dp) {
                        Text(
                            text = "EXERCISE LINK UNAVAILABLE",
                            style = MonoTextStyles.Kicker,
                            color = Coral,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Couldn't load this exercise",
                            color = Navy,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 22.sp,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = uiState.errorMessage,
                            color = Muted,
                            fontSize = 14.sp,
                        )
                        Spacer(Modifier.height(16.dp))
                        SecurityButton(
                            text = "Try again",
                            onClick = { onLoadExercise(token) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
        return
    }

    val launcherName = detail?.launcherName?.ifBlank { "Sam" } ?: "Sam"
    val hasVoiceCall = detail?.hasVoiceChannel() ?: true
    val channelDesc = if (hasVoiceCall) {
        "with an email and a call in $launcherName's voice."
    } else {
        "with a realistic practice email."
    }

    // Step 0: Hook drop reveal animation
    if (debrief.step == 0) {
        Box(modifier = Modifier.fillMaxSize()) {
            PhishedHookAnimationScreen(
                launcherName = launcherName,
                channelsDescription = channelDesc,
                isRevealedLoading = uiState.isRevealingExercise,
                onSeeWhyClick = { onRevealAndStartDebrief(token) },
            )
            TopSecurityBar(
                accountName = detail?.recipientName,
                onBackClick = onBack,
                onHomeClick = onHome,
            )
        }
        return
    }

    DotGridBackground {
        Column(modifier = Modifier.fillMaxSize()) {
            TopSecurityBar(
                accountName = detail?.recipientName,
                onBackClick = onBack,
                onHomeClick = onHome,
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Step progress header (Steps 1, 2, 3)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = when (debrief.step) {
                            1 -> "DEBRIEF 1 / 3 · SPOT THE RED FLAGS"
                            2 -> "DEBRIEF 2 / 3 · WHY IT WORKED"
                            else -> "DEBRIEF 3 / 3 · WHAT TO DO NEXT TIME"
                        },
                        style = MonoTextStyles.Kicker,
                        color = Teal,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1, 2, 3).forEach { s ->
                            Box(
                                modifier = Modifier
                                    .size(11.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            debrief.step > s -> Teal
                                            debrief.step == s -> Sun
                                            else -> White
                                        },
                                    )
                                    .border(2.dp, Ink, CircleShape),
                            )
                        }
                    }
                }

                when (debrief.step) {
                    1 -> {
                        val email = detail?.email ?: DebriefEmailDto()
                        val redFlags = detail?.redFlags.orEmpty()
                        val regions = email.regions.takeIf { it.isNotEmpty() } ?: defaultEmailRegions(email)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Tap what gives it away",
                                color = Navy,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 23.sp,
                            )
                            StatusPill(
                                label = "${debrief.foundFlagIds.size} / ${debrief.totalFlags}",
                                kind = if (debrief.canAdvanceFromFlags) StatusPillKind.Spotted else StatusPillKind.Hooked,
                            )
                        }

                        if (!debrief.lastFeedback.isNullOrBlank()) {
                            SecurityBanner(
                                text = debrief.lastFeedback,
                                isAlert = !debrief.lastFeedbackIsFlag,
                            )
                        }

                        // In-app rendered Northbridge University email
                        OffsetShadowCard(borderColor = Ink, shadowOffset = 4.dp) {
                            Text(
                                text = "INBOX MESSAGE",
                                style = MonoTextStyles.Pill,
                                color = Muted,
                            )
                            Spacer(Modifier.height(10.dp))

                            regions.forEach { region ->
                                val isFound = debrief.foundFlagIds.contains(region.id)
                                val matchingReason = redFlags.firstOrNull { it.region == region.id }?.reason
                                    ?: defaultRegionReason(region)

                                TappableEmailRegion(
                                    region = region,
                                    isFound = isFound,
                                    onClick = {
                                        if (region.isRedFlag) {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        }
                                        onTapRegion(region.id, region.isRedFlag, matchingReason)
                                    },
                                )
                                Spacer(Modifier.height(8.dp))
                            }
                        }

                        SecurityButton(
                            text = if (debrief.canAdvanceFromFlags) {
                                "Next: Why it worked"
                            } else {
                                "Find at least 2 red flags (${debrief.foundFlagIds.size}/2)"
                            },
                            onClick = { onSetStep(2) },
                            enabled = debrief.canAdvanceFromFlags,
                            modifier = Modifier.fillMaxWidth(),
                            trailingIcon = { ArrowRightIcon(tint = White, size = 18.dp) },
                        )
                    }

                    2 -> {
                        val cards = detail?.resolvedWhyItWorked
                            ?: com.hackyourmates.app.data.defaultWhyItWorkedCards(launcherName)
                        val pagerState = rememberPagerState(
                            initialPage = debrief.activeWhyCardIndex.coerceIn(0, cards.lastIndex),
                            pageCount = { cards.size },
                        )
                        val scope = rememberCoroutineScope()

                        LaunchedEffect(pagerState.currentPage) {
                            onSetWhyCard(pagerState.currentPage)
                        }

                        Text(
                            text = "Why it worked on you",
                            color = Navy,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 24.sp,
                        )
                        Text(
                            text = "Swipe or tap through the three tricks used in this drill.",
                            color = Muted,
                            fontSize = 14.sp,
                        )

                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxWidth(),
                            pageSpacing = 12.dp,
                        ) { page ->
                            val card = cards[page]
                            OffsetShadowCard(
                                containerColor = Navy,
                                borderColor = Ink,
                                shadowOffset = 4.dp,
                            ) {
                                Text(
                                    text = "TRICK ${page + 1} OF ${cards.size} · ${card.trick.uppercase()}",
                                    style = MonoTextStyles.Kicker,
                                    color = Mint,
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = card.title,
                                    color = White,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 21.sp,
                                    lineHeight = 27.sp,
                                )
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = card.description,
                                    color = White.copy(alpha = 0.88f),
                                    fontSize = 15.sp,
                                    lineHeight = 22.sp,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            cards.indices.forEach { idx ->
                                Box(
                                    modifier = Modifier
                                        .padding(horizontal = 4.dp)
                                        .size(if (idx == pagerState.currentPage) 12.dp else 9.dp)
                                        .clip(CircleShape)
                                        .background(if (idx == pagerState.currentPage) Coral else Line)
                                        .clickable {
                                            scope.launch { pagerState.animateScrollToPage(idx) }
                                        },
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (pagerState.currentPage < cards.lastIndex) {
                                SecurityButton(
                                    text = "Next card",
                                    onClick = {
                                        scope.launch {
                                            pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                        }
                                    },
                                    variant = SecurityButtonVariant.Secondary,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            SecurityButton(
                                text = "Next step",
                                onClick = { onSetStep(3) },
                                modifier = Modifier.weight(1f),
                                trailingIcon = { ArrowRightIcon(tint = White, size = 18.dp) },
                            )
                        }
                    }

                    else -> {
                        val question = detail?.resolvedNextTimeQuestion
                            ?: com.hackyourmates.app.data.defaultNextTimeQuestion()

                        Text(
                            text = "What to do next time",
                            color = Navy,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 24.sp,
                        )

                        OffsetShadowCard(borderColor = Ink, shadowOffset = 3.dp) {
                            Text(
                                text = question.prompt,
                                color = Navy,
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                                lineHeight = 23.sp,
                            )
                            Spacer(Modifier.height(14.dp))

                            question.options.forEachIndexed { idx, opt ->
                                val selected = debrief.selectedNextTimeOption == idx
                                val isCorrectOpt = idx == question.correctIndex
                                val bg = when {
                                    !selected -> White
                                    isCorrectOpt -> TealSoft
                                    else -> CoralSoft
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 10.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(bg)
                                        .border(2.dp, if (selected) Ink else Line, RoundedCornerShape(8.dp))
                                        .clickable { onAnswerNextTime(idx) }
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(if (selected) Teal else White)
                                            .border(2.dp, Ink, CircleShape),
                                    )
                                    Text(
                                        text = opt,
                                        color = Ink,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp,
                                    )
                                }
                            }

                            if (!debrief.nextTimeFeedback.isNullOrBlank()) {
                                SecurityBanner(
                                    text = debrief.nextTimeFeedback,
                                    isError = !debrief.nextTimeSolved,
                                )
                            }
                        }

                        if (debrief.nextTimeSolved) {
                            OffsetShadowCard(
                                containerColor = SunSoft,
                                borderColor = Ink,
                                shadowOffset = 4.dp,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    ShieldIcon(tint = Teal, size = 24.dp, checked = true)
                                    Text(
                                        text = "DEBRIEF COMPLETE",
                                        style = MonoTextStyles.Kicker,
                                        color = Teal,
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = detail?.wrapUpMessage ?: "+1 point for $launcherName. Next lesson unlocked: Calls from friends.",
                                    color = Navy,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 18.sp,
                                    lineHeight = 24.sp,
                                )
                                Spacer(Modifier.height(14.dp))
                                SecurityButton(
                                    text = "Go to my plan",
                                    onClick = onGoToPlan,
                                    modifier = Modifier.fillMaxWidth(),
                                    trailingIcon = { ArrowRightIcon(tint = White, size = 18.dp) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TappableEmailRegion(
    region: EmailRegionDto,
    isFound: Boolean,
    onClick: () -> Unit,
) {
    val isLinkButton = region.kind == "link"
    if (isLinkButton) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(if (isFound) CoralSoft else Teal)
                .border(2.dp, Ink, RoundedCornerShape(8.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = region.text,
                color = if (isFound) Ink else White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp,
            )
            if (isFound && !region.targetUrl.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Real link: ${region.targetUrl}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    color = Coral,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        return
    }

    val bg = when {
        isFound -> CoralSoft
        else -> Color(0xFFF8FAFA)
    }
    val borderColor = when {
        isFound -> Coral
        else -> Line
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(if (isFound) 2.dp else 1.5.dp, borderColor, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = region.label.uppercase(),
                style = MonoTextStyles.Pill,
                color = if (isFound) Coral else Muted,
                fontSize = 10.sp,
            )
            if (isFound) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AlertTriangleIcon(tint = Coral, size = 14.dp)
                    Text("RED FLAG", style = MonoTextStyles.Pill, color = Coral, fontSize = 10.sp)
                }
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = region.text,
            color = Navy,
            fontFamily = if (region.kind == "sender") FontFamily.Monospace else FontFamily.SansSerif,
            fontWeight = if (region.kind == "subject" || region.kind == "urgency") FontWeight.Bold else FontWeight.Normal,
            fontSize = if (region.kind == "sender") 13.sp else 14.sp,
            lineHeight = 20.sp,
        )
        if (region.kind == "subject") {
            Spacer(Modifier.height(4.dp))
            HorizontalDivider(color = Line)
        }
    }
}

private fun defaultEmailRegions(email: DebriefEmailDto): List<EmailRegionDto> = listOf(
    EmailRegionDto(
        id = "sender",
        label = "From",
        text = "${email.fromName} <${email.fromAddress}>",
        kind = "sender",
        isRedFlag = true,
    ),
    EmailRegionDto(
        id = "subject",
        label = "Subject",
        text = email.subject,
        kind = "subject",
        isRedFlag = false,
    ),
    EmailRegionDto(
        id = "greeting",
        label = "Greeting",
        text = email.greeting,
        kind = "greeting",
        isRedFlag = false,
    ),
    EmailRegionDto(
        id = "body",
        label = "Message",
        text = email.paragraphs.joinToString("\n\n"),
        kind = "body",
        isRedFlag = false,
    ),
    EmailRegionDto(
        id = "urgency",
        label = "Deadline",
        text = email.urgencyText,
        kind = "urgency",
        isRedFlag = true,
    ),
    EmailRegionDto(
        id = "link",
        label = "Button",
        text = email.ctaLabel,
        kind = "link",
        isRedFlag = true,
        targetUrl = email.ctaTargetUrl,
    ),
)

private fun defaultRegionReason(region: EmailRegionDto): String = when (region.id) {
    "sender" -> "The domain isn't the university's. Anyone can register a look-alike."
    "urgency" -> "Urgency stops you from checking."
    "link" -> "The button doesn't go to the university site."
    else -> "That one is normal. Keep looking."
}
