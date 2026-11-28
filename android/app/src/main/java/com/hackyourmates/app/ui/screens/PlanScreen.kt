package com.hackyourmates.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hackyourmates.app.ui.AppUiState
import com.hackyourmates.app.ui.components.ArrowRightIcon
import com.hackyourmates.app.ui.components.DotGridBackground
import com.hackyourmates.app.ui.components.MicIcon
import com.hackyourmates.app.ui.components.OffsetShadowCard
import com.hackyourmates.app.ui.components.SecurityButton
import com.hackyourmates.app.ui.components.ShieldIcon
import com.hackyourmates.app.ui.components.StatusPill
import com.hackyourmates.app.ui.components.StatusPillKind
import com.hackyourmates.app.ui.components.TopSecurityBar
import com.hackyourmates.app.ui.theme.Ink
import com.hackyourmates.app.ui.theme.Mint
import com.hackyourmates.app.ui.theme.MonoTextStyles
import com.hackyourmates.app.ui.theme.Muted
import com.hackyourmates.app.ui.theme.Navy
import com.hackyourmates.app.ui.theme.SunSoft
import com.hackyourmates.app.ui.theme.Teal
import com.hackyourmates.app.ui.theme.TealSoft
import com.hackyourmates.app.ui.theme.White

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlanScreen(
    uiState: AppUiState,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onLetsGo: () -> Unit,
) {
    val finish = uiState.interviewFinish
    val ctx = finish?.context
    val threatContext = ctx?.threatContext?.ifBlank { "University data leak" } ?: "University data leak"
    val trustedSenders = ctx?.trustedSenders?.takeIf { it.isNotEmpty() }
        ?: listOf("university", "student office", "friends")
    val summary = ctx?.summary?.ifBlank {
        "Focus on fake university account notices and calls in a friend's voice."
    } ?: "Focus on fake university account notices and calls in a friend's voice."
    val recommendedChannels = ctx?.recommendedChannels ?: listOf("email")
    val channelLabel = if (recommendedChannels.contains("voice_call") || uiState.voiceConsent) {
        "Email + voice call from you"
    } else {
        "Email exercise"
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
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                OffsetShadowCard(
                    containerColor = Navy,
                    borderColor = Ink,
                    shadowOffset = 4.dp,
                ) {
                    Text(
                        text = "TAILORED FROM YOUR INTERVIEW",
                        style = MonoTextStyles.Kicker,
                        color = Mint,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Your plan",
                        color = White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 28.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = summary,
                        color = White.copy(alpha = 0.88f),
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                    )
                }

                OffsetShadowCard(
                    borderColor = Ink,
                    shadowOffset = 3.dp,
                ) {
                    Text(
                        text = "THREAT CONTEXT",
                        style = MonoTextStyles.Kicker,
                        color = Teal,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = threatContext,
                        color = Navy,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 18.sp,
                    )

                    Spacer(Modifier.height(16.dp))

                    Text(
                        text = "SENDERS YOU TRUST, MOST LIKELY TO BE IMPERSONATED",
                        style = MonoTextStyles.Kicker,
                        color = Teal,
                    )
                    Spacer(Modifier.height(8.dp))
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

                    Spacer(Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ShieldIcon(tint = Teal, size = 18.dp, checked = true)
                            Column {
                                Text(
                                    text = "RECOMMENDED CHANNEL",
                                    style = MonoTextStyles.Pill,
                                    color = Muted,
                                )
                                Text(
                                    text = channelLabel,
                                    color = Navy,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(TealSoft)
                            .border(1.5.dp, Ink, RoundedCornerShape(8.dp))
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            MicIcon(tint = Navy, size = 18.dp)
                            Text(
                                text = "Voice sample status",
                                color = Navy,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                            )
                        }
                        val (label, kind) = when (voiceStatus.lowercase()) {
                            "ready" -> "READY" to StatusPillKind.Spotted
                            "cloning", "pending", "processing" -> "CLONING IN BACKGROUND" to StatusPillKind.Scheduled
                            "failed" -> "UNAVAILABLE" to StatusPillKind.Failed
                            else -> "OPTED OUT" to StatusPillKind.Waiting
                        }
                        StatusPill(label = label, kind = kind)
                    }
                }

                SecurityButton(
                    text = "Let's go",
                    onClick = onLetsGo,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { ArrowRightIcon(tint = White, size = 18.dp) },
                )
            }
        }
    }
}
