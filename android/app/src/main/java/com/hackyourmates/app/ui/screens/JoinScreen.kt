package com.hackyourmates.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hackyourmates.app.ui.AppUiState
import com.hackyourmates.app.ui.components.ArrowRightIcon
import com.hackyourmates.app.ui.components.CodeTag
import com.hackyourmates.app.ui.components.ConsentSwitchRow
import com.hackyourmates.app.ui.components.DotGridBackground
import com.hackyourmates.app.ui.components.OffsetShadowCard
import com.hackyourmates.app.ui.components.OnboardingProgress
import com.hackyourmates.app.ui.components.SecurityBanner
import com.hackyourmates.app.ui.components.SecurityButton
import com.hackyourmates.app.ui.components.SecurityButtonVariant
import com.hackyourmates.app.ui.components.SecurityTextField
import com.hackyourmates.app.ui.components.ShieldIcon
import com.hackyourmates.app.ui.components.TopSecurityBar
import com.hackyourmates.app.ui.theme.DisabledText
import com.hackyourmates.app.ui.theme.Ink
import com.hackyourmates.app.ui.theme.Line
import com.hackyourmates.app.ui.theme.Muted
import com.hackyourmates.app.ui.theme.Navy
import com.hackyourmates.app.ui.theme.SunSoft
import com.hackyourmates.app.ui.theme.Teal
import com.hackyourmates.app.ui.theme.White

@Composable
fun JoinScreen(
    inviteCode: String,
    uiState: AppUiState,
    onLoadInvite: (String) -> Unit,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onSubmitJoin: (name: String, email: String, phone: String?, attackOptIn: Boolean, context: String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var personalContext by remember { mutableStateOf("") }
    var attackOptIn by remember { mutableStateOf(false) }

    LaunchedEffect(inviteCode) {
        onLoadInvite(inviteCode)
    }

    val info = uiState.inviteInfo
    val ownerName = info?.ownerName?.takeIf { it.isNotBlank() } ?: "Jonas"
    val groupName = info?.groupName?.takeIf { it.isNotBlank() } ?: "Uni crew"
    val memberCount = info?.memberCount ?: 0

    DotGridBackground {
        Column(modifier = Modifier.fillMaxSize()) {
            TopSecurityBar(onBackClick = onBack, onHomeClick = onHome)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 18.dp),
            ) {
                OnboardingProgress(step = 1)
                Spacer(Modifier.height(24.dp))

                when {
                    uiState.inviteLoading -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(
                                color = Teal,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(Modifier.size(12.dp))
                            Text(
                                text = "Checking invite ${inviteCode.uppercase()}",
                                color = Navy,
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                            )
                        }
                    }

                    uiState.inviteError != null -> {
                        OffsetShadowCard(
                            modifier = Modifier.fillMaxWidth(),
                            borderColor = Ink,
                            shadowOffset = 4.dp,
                            cornerRadius = 12.dp,
                        ) {
                            CodeTag(text = inviteCode.uppercase())
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "This invite doesn't work",
                                color = Navy,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 22.sp,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = uiState.inviteError,
                                color = Muted,
                                fontSize = 16.sp,
                                lineHeight = 22.sp,
                            )
                            Spacer(Modifier.height(16.dp))
                            SecurityButton(
                                text = "Try another code",
                                onClick = onBack,
                                variant = SecurityButtonVariant.Secondary,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    else -> {
                        // Invite header: plain text on the grid, no box
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CodeTag(text = inviteCode.uppercase(), background = SunSoft)
                            Text(
                                text = buildString {
                                    append("from $ownerName")
                                    if (memberCount > 0) append(" · $memberCount members")
                                },
                                color = Muted,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Join $groupName",
                            color = Navy,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 30.sp,
                            lineHeight = 34.sp,
                            letterSpacing = (-0.6).sp,
                        )

                        Spacer(Modifier.height(20.dp))

                        if (!uiState.errorMessage.isNullOrBlank()) {
                            SecurityBanner(text = uiState.errorMessage, isError = true)
                            Spacer(Modifier.height(14.dp))
                        }

                        OffsetShadowCard(
                            modifier = Modifier.fillMaxWidth(),
                            borderColor = Ink,
                            shadowOffset = 4.dp,
                            cornerRadius = 12.dp,
                        ) {
                            if (!uiState.isSignedIn) {
                            SecurityTextField(
                                value = name,
                                onValueChange = { name = it },
                                label = "Name",
                                placeholder = "Sam",
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                            )
                            Spacer(Modifier.height(14.dp))
                            SecurityTextField(
                                value = email,
                                onValueChange = { email = it },
                                label = "Email",
                                placeholder = "sam@uni.example",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            )
                            Spacer(Modifier.height(14.dp))
                            SecurityTextField(
                                value = phone,
                                onValueChange = { phone = it },
                                label = "Phone (optional)",
                                placeholder = "+49 170 0000000",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            )

                            }
                            if (!inviteCode.equals("UNICREW", ignoreCase = true)) {
                                SecurityTextField(value = personalContext, onValueChange = { personalContext = it.take(500) }, label = "Your role or connection", placeholder = "e.g. grandma, student, colleague or friend", hint = "How do you fit into this group, or why are you joining? Used to tailor your practice.", singleLine = false)
                            }
                            Spacer(Modifier.height(16.dp))
                            HorizontalDivider(color = Line, thickness = 1.5.dp)
                            Spacer(Modifier.height(10.dp))

                            ConsentSwitchRow(
                                title = "Let my mates test me",
                                description = "Get practice phishing from $groupName.",
                                checked = attackOptIn,
                                onCheckedChange = { attackOptIn = it },
                                icon = {
                                    ShieldIcon(
                                        tint = if (attackOptIn) Teal else Muted,
                                        size = 22.dp,
                                        checked = attackOptIn,
                                    )
                                },
                            )

                            Spacer(Modifier.height(16.dp))
                            val canSubmit = (uiState.isSignedIn || (name.isNotBlank() && email.isNotBlank())) && (inviteCode.equals("UNICREW", ignoreCase = true) || personalContext.isNotBlank()) && !uiState.isLoading
                            SecurityButton(
                                text = if (uiState.isLoading) "Joining..." else "Join $groupName",
                                onClick = { onSubmitJoin(name, email, phone.ifBlank { null }, attackOptIn, personalContext) },
                                enabled = canSubmit,
                                modifier = Modifier.fillMaxWidth(),
                                trailingIcon = {
                                    ArrowRightIcon(tint = if (canSubmit) White else DisabledText, size = 18.dp)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
