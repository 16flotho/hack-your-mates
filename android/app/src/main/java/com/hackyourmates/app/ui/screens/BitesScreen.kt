package com.hackyourmates.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hackyourmates.app.data.BitesFormatter
import com.hackyourmates.app.ui.AppUiState
import com.hackyourmates.app.ui.components.CastingAnimationScreen
import com.hackyourmates.app.ui.components.DotGridBackground
import com.hackyourmates.app.ui.components.FishIcon
import com.hackyourmates.app.ui.components.MemberAvatar
import com.hackyourmates.app.ui.components.OffsetShadowCard
import com.hackyourmates.app.ui.components.SecurityButton
import com.hackyourmates.app.ui.components.SecurityButtonVariant
import com.hackyourmates.app.ui.components.StatusPill
import com.hackyourmates.app.ui.components.StatusPillKind
import com.hackyourmates.app.ui.components.TopSecurityBar
import com.hackyourmates.app.ui.theme.Coral
import com.hackyourmates.app.ui.theme.Ink
import com.hackyourmates.app.ui.theme.Line
import com.hackyourmates.app.ui.theme.Mint
import com.hackyourmates.app.ui.theme.MonoTextStyles
import com.hackyourmates.app.ui.theme.Muted
import com.hackyourmates.app.ui.theme.Navy
import com.hackyourmates.app.ui.theme.Teal
import com.hackyourmates.app.ui.theme.White

@Composable
fun BitesScreen(
    exerciseId: String,
    showCastAnimation: Boolean,
    uiState: AppUiState,
    onStartPolling: (String) -> Unit,
    onStopPolling: () -> Unit,
    onBackToPractice: () -> Unit,
    onHome: () -> Unit,
) {
    var castingDone by remember(exerciseId, showCastAnimation) {
        mutableStateOf(!showCastAnimation)
    }

    val effectiveExerciseId = uiState.pendingLaunchExerciseId?.takeIf { exerciseId == "launching" }
        ?: exerciseId

    LaunchedEffect(effectiveExerciseId) {
        if (effectiveExerciseId.isNotBlank() && effectiveExerciseId != "launching") {
            onStartPolling(effectiveExerciseId)
        }
    }
    DisposableEffect(effectiveExerciseId) {
        onDispose { onStopPolling() }
    }

    if (!castingDone) {
        Box(modifier = Modifier.fillMaxSize()) {
            CastingAnimationScreen(onFinished = { castingDone = true })
            TopSecurityBar(
                accountName = uiState.user?.name,
                onBackClick = onBackToPractice,
                onHomeClick = onHome,
            )
        }
        return
    }

    val live = uiState.liveResults
    val hookedCount = live?.effectiveHookedCount ?: 0
    val spottedCount = live?.spottedCount ?: 0
    val totalCount = live?.totalCount?.takeIf { it > 0 } ?: 0
    val recipients = live?.recipients.orEmpty()

    DotGridBackground {
        Column(modifier = Modifier.fillMaxSize()) {
            TopSecurityBar(
                accountName = uiState.user?.name,
                onBackClick = onBackToPractice,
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
                if (!uiState.errorMessage.isNullOrBlank()) {
                    com.hackyourmates.app.ui.components.SecurityBanner(
                        text = uiState.errorMessage,
                        isError = true,
                    )
                }

                // Dark Navy Bites Hero Card
                OffsetShadowCard(
                    containerColor = Navy,
                    borderColor = Ink,
                    shadowOffset = 4.dp,
                ) {
                    Text(
                        text = when {
                            uiState.isLaunchingExercise || effectiveExerciseId == "launching" ->
                                "SENDING..."
                            live?.allFinal == true -> "FINAL RESULTS"
                            else -> "LIVE BITES"
                        },
                        style = MonoTextStyles.Kicker,
                        color = Mint,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (totalCount > 0) BitesFormatter.headline(hookedCount, totalCount) else "Casting the line...",
                        color = White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 28.sp,
                        lineHeight = 33.sp,
                    )
                    val spottedSub = BitesFormatter.spottedSubtitle(spottedCount)
                    if (spottedSub != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = spottedSub,
                            color = Mint,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    // Row of fish icons filling as friends get hooked
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        repeat(totalCount.coerceAtMost(8)) { idx ->
                            val isHooked = idx < hookedCount
                            FishIcon(
                                tint = if (isHooked) Coral else White.copy(alpha = 0.35f),
                                filled = isHooked,
                                size = 34.dp,
                            )
                        }
                    }
                }

                // Per-friend status list
                OffsetShadowCard(borderColor = Ink, shadowOffset = 3.dp) {
                    Text(
                        text = "TARGETS",
                        style = MonoTextStyles.Kicker,
                        color = Teal,
                    )
                    Spacer(Modifier.height(12.dp))

                    if (recipients.isEmpty()) {
                        Text(
                            text = "Waiting for bites…",
                            color = Muted,
                            fontSize = 17.sp,
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            recipients.forEach { r ->
                                val barColor = when (r.outcome) {
                                    "clicked" -> Coral
                                    "reported" -> Teal
                                    else -> Color(0xFFB9C1BD)
                                }
                                val (pillLabel, pillKind) = when (r.outcome) {
                                    "clicked" -> "HOOKED" to StatusPillKind.Hooked
                                    "reported" -> "SPOTTED" to StatusPillKind.Spotted
                                    else -> "WAITING" to StatusPillKind.Waiting
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(White)
                                        .border(2.dp, Line, RoundedCornerShape(8.dp))
                                        .drawBehind {
                                            drawRect(
                                                color = barColor,
                                                topLeft = Offset.Zero,
                                                size = Size(6.dp.toPx(), size.height),
                                            )
                                        }
                                        .padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    MemberAvatar(name = r.name, size = 40.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = r.name,
                                            color = Navy,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 17.sp,
                                        )
                                        if (!r.callStatus.isNullOrBlank()) {
                                            Text(
                                                text = "Call ${r.callStatus}",
                                                color = Muted,
                                                fontSize = 15.sp,
                                            )
                                        }
                                    }
                                    StatusPill(label = pillLabel, kind = pillKind)
                                }
                            }
                        }
                    }
                }

                SecurityButton(
                    text = "Back",
                    onClick = onBackToPractice,
                    variant = SecurityButtonVariant.Secondary,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
