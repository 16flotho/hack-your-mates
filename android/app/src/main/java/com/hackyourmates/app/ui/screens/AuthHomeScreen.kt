package com.hackyourmates.app.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hackyourmates.app.ui.AppUiState
import com.hackyourmates.app.ui.components.ArrowRightIcon
import com.hackyourmates.app.ui.components.BrandMark
import com.hackyourmates.app.ui.components.DotGridBackground
import com.hackyourmates.app.ui.components.OffsetShadowCard
import com.hackyourmates.app.ui.components.SecurityBanner
import com.hackyourmates.app.ui.components.SecurityButton
import com.hackyourmates.app.ui.components.SecurityButtonVariant
import com.hackyourmates.app.ui.components.SecurityTextField
import com.hackyourmates.app.ui.components.SettingsIcon
import com.hackyourmates.app.ui.components.UsersIcon
import com.hackyourmates.app.ui.theme.Ink
import com.hackyourmates.app.ui.theme.Line
import com.hackyourmates.app.ui.theme.MonoTextStyles
import com.hackyourmates.app.ui.theme.Muted
import com.hackyourmates.app.ui.theme.Navy
import com.hackyourmates.app.ui.theme.Teal
import com.hackyourmates.app.ui.theme.White

@Composable
fun AuthHomeScreen(
    uiState: AppUiState,
    onOpenInvite: (String) -> Unit,
    onSignIn: (String) -> Unit,
    onUpdateBaseUrl: (String) -> Unit,
    onCheckHealth: () -> Unit,
    onDemoReset: () -> Unit,
) {
    var inviteCode by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var showServerDialog by remember { mutableStateOf(false) }

    DotGridBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Top bar with Server Tools gear button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "SECURITY DESK",
                    style = MonoTextStyles.Kicker,
                    color = Teal,
                )
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(White)
                        .border(BorderStroke(2.dp, Ink), RoundedCornerShape(8.dp))
                        .clickable { showServerDialog = true },
                    contentAlignment = Alignment.Center,
                ) {
                    SettingsIcon(tint = Ink, size = 20.dp)
                }
            }

            // Friendly security desk hero
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BrandMark(size = 64.dp, withShadow = true)
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "HackYourMates",
                    color = Navy,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 30.sp,
                    letterSpacing = (-0.6).sp,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Practice spotting real-feeling scams with friends you trust, in a safe consented group.",
                    color = Muted,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    textAlign = TextAlign.Center,
                )
            }

            if (!uiState.bannerMessage.isNullOrBlank()) {
                SecurityBanner(text = uiState.bannerMessage)
            }
            if (!uiState.errorMessage.isNullOrBlank()) {
                SecurityBanner(text = uiState.errorMessage, isError = true)
            }

            // Card 1: Join a group
            OffsetShadowCard(
                borderColor = Ink,
                shadowOffset = 3.dp,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    UsersIcon(tint = Teal, size = 20.dp)
                    Text(
                        text = "Join a group",
                        color = Navy,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 19.sp,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Got an invite link or code from a friend? Jump straight in without a password.",
                    color = Muted,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
                Spacer(Modifier.height(14.dp))
                SecurityTextField(
                    value = inviteCode,
                    onValueChange = { inviteCode = it.uppercase() },
                    label = "Invite code",
                    placeholder = "UNICREW",
                    monospace = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                )
                Spacer(Modifier.height(14.dp))
                SecurityButton(
                    text = "Open invite",
                    onClick = { onOpenInvite(inviteCode.trim()) },
                    enabled = inviteCode.trim().isNotEmpty() && !uiState.isLoading,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { ArrowRightIcon(tint = White, size = 18.dp) },
                )
            }

            // Card 2: Sign in
            OffsetShadowCard(
                borderColor = Line,
            ) {
                Text(
                    text = "Sign in",
                    color = Navy,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 19.sp,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Already joined a group? Sign in with your email.",
                    color = Muted,
                    fontSize = 13.sp,
                )
                Spacer(Modifier.height(14.dp))
                SecurityTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = "Email",
                    placeholder = "paul@uni.example",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                )
                Spacer(Modifier.height(14.dp))
                SecurityButton(
                    text = if (uiState.isLoading) "Signing in..." else "Sign in",
                    onClick = { onSignIn(email) },
                    enabled = email.isNotBlank() && !uiState.isLoading,
                    variant = SecurityButtonVariant.Secondary,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                // Saved demo account: Paul owns "Uni crew" and invites friends into it.
                SecurityButton(
                    text = "Continue as Paul (demo inviter)",
                    onClick = { onSignIn("paul@uni.example") },
                    enabled = !uiState.isLoading,
                    variant = SecurityButtonVariant.Secondary,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(Modifier.height(12.dp))
        }
    }

    if (showServerDialog) {
        ServerAndDemoToolsDialog(
            currentUrl = uiState.baseUrl,
            healthStatus = uiState.healthStatus,
            isCheckingHealth = uiState.isCheckingHealth,
            isResettingDemo = uiState.isResettingDemo,
            onSaveUrl = onUpdateBaseUrl,
            onCheckHealth = onCheckHealth,
            onDemoReset = onDemoReset,
            onDismiss = { showServerDialog = false },
        )
    }
}

@Composable
fun ServerAndDemoToolsDialog(
    currentUrl: String,
    healthStatus: String?,
    isCheckingHealth: Boolean,
    isResettingDemo: Boolean,
    onSaveUrl: (String) -> Unit,
    onCheckHealth: () -> Unit,
    onDemoReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    var urlInput by remember(currentUrl) { mutableStateOf(currentUrl) }
    var confirmReset by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = White,
        title = {
            Text(
                text = "Server URL & Demo Tools",
                color = Navy,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 19.sp,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SecurityTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = "Backend base URL",
                    placeholder = "http://10.0.2.2:8787",
                    monospace = true,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SecurityButton(
                        text = "Save URL",
                        onClick = { onSaveUrl(urlInput) },
                        compact = true,
                        variant = SecurityButtonVariant.Secondary,
                        modifier = Modifier.weight(1f),
                    )
                    SecurityButton(
                        text = if (isCheckingHealth) "Checking..." else "Test health",
                        onClick = {
                            onSaveUrl(urlInput)
                            onCheckHealth()
                        },
                        compact = true,
                        enabled = !isCheckingHealth,
                        modifier = Modifier.weight(1f),
                    )
                }

                if (!healthStatus.isNullOrBlank()) {
                    SecurityBanner(
                        text = healthStatus,
                        isError = healthStatus.startsWith("Error") || healthStatus.startsWith("Reset failed"),
                    )
                }

                HorizontalDivider(color = Line)

                Text(
                    text = "DEMO OPERATOR RESET",
                    style = MonoTextStyles.Kicker,
                    color = Muted,
                )
                Text(
                    text = "Restore Paul and the four demo friends. This removes other accounts, groups, exercises and their voice clones for everyone using this server.",
                    color = Navy,
                )
                SecurityButton(
                    text = if (isResettingDemo) "Resetting..." else "Restore default users",
                    onClick = { confirmReset = true },
                    enabled = !isResettingDemo,
                    variant = SecurityButtonVariant.Attack,
                    compact = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = Navy, fontWeight = FontWeight.Bold)
            }
        },
    )
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Restore default users?") },
            text = { Text("This affects everyone on the selected server and deletes the other accounts and their demo data.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    onSaveUrl(urlInput)
                    onDemoReset()
                }) { Text("Restore defaults") }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) { Text("Cancel") }
            },
        )
    }
}
