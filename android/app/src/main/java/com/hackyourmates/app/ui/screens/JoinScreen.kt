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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hackyourmates.app.ui.AppUiState
import com.hackyourmates.app.ui.components.ArrowRightIcon
import com.hackyourmates.app.ui.components.DotGridBackground
import com.hackyourmates.app.ui.components.ConsentToggleCard
import com.hackyourmates.app.ui.components.OffsetShadowCard
import com.hackyourmates.app.ui.components.SecurityBanner
import com.hackyourmates.app.ui.components.SecurityButton
import com.hackyourmates.app.ui.components.SecurityButtonVariant
import com.hackyourmates.app.ui.components.SecurityTextField
import com.hackyourmates.app.ui.components.ShieldIcon
import com.hackyourmates.app.ui.components.TopSecurityBar
import com.hackyourmates.app.ui.theme.Ink
import com.hackyourmates.app.ui.theme.MonoTextStyles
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
    onSubmitJoin: (name: String, email: String, phone: String?, attackOptIn: Boolean) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var attackOptIn by remember { mutableStateOf(false) }

    LaunchedEffect(inviteCode) {
        onLoadInvite(inviteCode)
    }

    val info = uiState.inviteInfo
    val ownerName = info?.ownerName?.takeIf { it.isNotBlank() } ?: "Paul"
    val groupName = info?.groupName?.takeIf { it.isNotBlank() } ?: "Uni crew"

    DotGridBackground {
        Column(modifier = Modifier.fillMaxSize()) {
            TopSecurityBar(onBackClick = onBack, onHomeClick = onHome)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                when {
                    uiState.inviteLoading -> {
                        OffsetShadowCard(borderColor = Ink, shadowOffset = 3.dp) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                CircularProgressIndicator(color = Teal, strokeWidth = 3.dp)
                                Text(
                                    text = "Checking invite $inviteCode...",
                                    color = Navy,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }

                    uiState.inviteError != null -> {
                        OffsetShadowCard(borderColor = Ink, shadowOffset = 3.dp) {
                            Text(
                                text = "INVITE CHECK",
                                style = MonoTextStyles.Kicker,
                                color = Teal,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "This invite has expired",
                                color = Navy,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 24.sp,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = uiState.inviteError,
                                color = Muted,
                                fontSize = 14.sp,
                            )
                            Spacer(Modifier.height(16.dp))
                            SecurityButton(
                                text = "Back to sign in",
                                onClick = onBack,
                                variant = SecurityButtonVariant.Secondary,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    else -> {
                        // Invite header card
                        OffsetShadowCard(
                            containerColor = SunSoft,
                            borderColor = Ink,
                            shadowOffset = 3.dp,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "GROUP INVITE",
                                    style = MonoTextStyles.Kicker,
                                    color = Teal,
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(White)
                                        .border(1.5.dp, Ink, RoundedCornerShape(6.dp))
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                ) {
                                    Text(
                                        text = inviteCode.uppercase(),
                                        style = MonoTextStyles.Pill,
                                        color = Navy,
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Join $ownerName's group: $groupName",
                                color = Navy,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 24.sp,
                                lineHeight = 29.sp,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Practice spotting phishing emails and voice scams together. Three quick fields, no password needed.",
                                color = Ink,
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                            )
                        }

                        if (!uiState.errorMessage.isNullOrBlank()) {
                            SecurityBanner(text = uiState.errorMessage, isError = true)
                        }

                        // Passwordless registration card (Name, Email, Phone optional)
                        OffsetShadowCard(
                            borderColor = Ink,
                            shadowOffset = 3.dp,
                        ) {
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
                                label = "Phone number (optional)",
                                placeholder = "+49 170 0000000",
                                hint = "Stored on your profile for group exercises; never shared outside your group.",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            )
                            Spacer(Modifier.height(18.dp))
                            ConsentToggleCard(
                                title = "Receive practice attacks from this group",
                                description = "Friends in $groupName can send you simulated phishing emails to test your scam radar. Optional, off by default, and you can change it anytime.",
                                checked = attackOptIn,
                                onCheckedChange = { attackOptIn = it },
                                icon = { ShieldIcon(tint = if (attackOptIn) Teal else Ink, size = 22.dp, checked = true) },
                            )
                            Spacer(Modifier.height(18.dp))
                            SecurityButton(
                                text = if (uiState.isLoading) "Joining..." else "Let's start",
                                onClick = { onSubmitJoin(name, email, phone.ifBlank { null }, attackOptIn) },
                                enabled = name.isNotBlank() && email.isNotBlank() && !uiState.isLoading,
                                modifier = Modifier.fillMaxWidth(),
                                trailingIcon = { ArrowRightIcon(tint = White, size = 18.dp) },
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                ShieldIcon(tint = Teal, size = 16.dp, checked = true)
                                Text(
                                    text = "Joining a group only opts you into practice attacks if you switch the option above on.",
                                    color = Muted,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
