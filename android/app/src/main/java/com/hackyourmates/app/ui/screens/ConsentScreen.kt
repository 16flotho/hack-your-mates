package com.hackyourmates.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.hackyourmates.app.ui.components.SecurityBanner
import com.hackyourmates.app.ui.components.SecurityButton
import com.hackyourmates.app.ui.components.ShieldIcon
import com.hackyourmates.app.ui.components.TopSecurityBar
import com.hackyourmates.app.ui.theme.Ink
import com.hackyourmates.app.ui.theme.Line
import com.hackyourmates.app.ui.theme.MonoTextStyles
import com.hackyourmates.app.ui.theme.Muted
import com.hackyourmates.app.ui.theme.Navy
import com.hackyourmates.app.ui.theme.Stone
import com.hackyourmates.app.ui.theme.Teal
import com.hackyourmates.app.ui.theme.TealSoft
import com.hackyourmates.app.ui.theme.White

@Composable
fun ConsentScreen(
    groupName: String,
    uiState: AppUiState,
    onContinue: (exerciseConsent: Boolean, voiceConsent: Boolean, videoConsent: Boolean) -> Unit,
) {
    // All toggles start strictly OFF by default (Flow 3 requirement)
    var exerciseConsent by remember { mutableStateOf(false) }
    var voiceConsent by remember { mutableStateOf(false) }
    var videoConsent by remember { mutableStateOf(false) }

    DotGridBackground {
        Column(modifier = Modifier.fillMaxSize()) {
            TopSecurityBar(accountName = uiState.user?.name)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column {
                    Text(
                        text = "STEP 1 OF 2 · CONSENT",
                        style = MonoTextStyles.Kicker,
                        color = Teal,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Your rules for $groupName",
                        color = Navy,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 26.sp,
                        lineHeight = 30.sp,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Everything here is opt-in. Both toggles start off, and you can skip either one or change them anytime.",
                        color = Muted,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                    )
                }

                if (!uiState.errorMessage.isNullOrBlank()) {
                    SecurityBanner(text = uiState.errorMessage, isError = true)
                }

                // Toggle 1: Exercise consent
                ConsentToggleCard(
                    title = "Receive practice attacks from this group",
                    description = "Friends in $groupName can send you simulated phishing emails and in-app practice calls to test your scam radar.",
                    checked = exerciseConsent,
                    onCheckedChange = { exerciseConsent = it },
                    icon = { ShieldIcon(tint = if (exerciseConsent) Teal else Ink, size = 22.dp, checked = true) },
                )

                // Toggle 2: Separate voice consent
                ConsentToggleCard(
                    title = "Use my voice for practice calls to this group",
                    description = "We record your interview answers and create a voice clone with ElevenLabs. Only exercises inside $groupName can use it, never external callers. You can delete your voice anytime in settings.",
                    checked = voiceConsent,
                    onCheckedChange = { voiceConsent = it },
                    icon = { MicIcon(tint = if (voiceConsent) Teal else Ink, size = 22.dp) },
                )

                // Toggle 3: Separate face video consent
                ConsentToggleCard(
                    title = "Use my face for practice video calls to this group",
                    description = "Upload a short front-facing video clip in settings so group exercises can simulate a video call using your face and voice. Only exercises inside $groupName can use it. You can delete it anytime.",
                    checked = videoConsent,
                    onCheckedChange = { videoConsent = it },
                    icon = { ShieldIcon(tint = if (videoConsent) Teal else Ink, size = 22.dp, checked = videoConsent) },
                )

                Spacer(Modifier.height(4.dp))

                SecurityButton(
                    text = if (uiState.isLoading) "Saving choices..." else "Continue",
                    onClick = { onContinue(exerciseConsent, voiceConsent, videoConsent) },
                    enabled = !uiState.isLoading,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { ArrowRightIcon(tint = White, size = 18.dp) },
                )
            }
        }
    }
}

@Composable
private fun ConsentToggleCard(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    OffsetShadowCard(
        containerColor = if (checked) TealSoft else White,
        borderColor = if (checked) Ink else Line,
        shadowOffset = if (checked) 3.dp else 0.dp,
        onClick = { onCheckedChange(!checked) },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier
                    .clip(shape)
                    .background(White)
                    .border(1.5.dp, Ink, shape)
                    .padding(10.dp),
            ) {
                icon()
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = Navy,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp,
                    lineHeight = 21.sp,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = description,
                    color = Ink,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = White,
                    checkedTrackColor = Teal,
                    uncheckedThumbColor = Ink,
                    uncheckedTrackColor = Stone,
                    uncheckedBorderColor = Ink,
                ),
            )
        }
    }
}
