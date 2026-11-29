package com.hackyourmates.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.hackyourmates.app.ui.AppUiState
import com.hackyourmates.app.ui.components.ArrowRightIcon
import com.hackyourmates.app.ui.components.ConsentToggleCard
import com.hackyourmates.app.ui.components.DotGridBackground
import com.hackyourmates.app.ui.components.OffsetShadowCard
import com.hackyourmates.app.ui.components.OnboardingProgress
import com.hackyourmates.app.ui.components.SecurityBanner
import com.hackyourmates.app.ui.components.SecurityButton
import com.hackyourmates.app.ui.components.SecurityButtonVariant
import com.hackyourmates.app.ui.components.StatusPill
import com.hackyourmates.app.ui.components.StatusPillKind
import com.hackyourmates.app.ui.components.TopSecurityBar
import com.hackyourmates.app.ui.components.VideoIcon
import com.hackyourmates.app.ui.theme.Ink
import com.hackyourmates.app.ui.theme.MonoTextStyles
import com.hackyourmates.app.ui.theme.Muted
import com.hackyourmates.app.ui.theme.Navy
import com.hackyourmates.app.ui.theme.Teal
import com.hackyourmates.app.ui.theme.White
import java.io.File

/**
 * Onboarding step 3: asks for a face photo to build the person's avatar, gated
 * behind an explicit, off-by-default consent to use it in practice attacks
 * (simulated video calls) inside this group only. Skippable.
 */
@Composable
fun AvatarPhotoScreen(
    uiState: AppUiState,
    groupId: String,
    onSetVideoConsent: (groupId: String, enabled: Boolean) -> Unit,
    onUploadAvatarPhoto: (android.net.Uri) -> Unit,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onContinue: () -> Unit,
) {
    val context = LocalContext.current
    val serverConsent = uiState.user?.groups?.firstOrNull { it.id == groupId }?.videoConsent == true ||
        (uiState.practiceData?.activeGroup?.id == groupId && uiState.practiceData.hasVideoConsent)
    // Optimistic local state so the photo controls appear as soon as the box is ticked.
    var consentOn by rememberSaveable { mutableStateOf(serverConsent) }
    var pendingCaptureUri by remember { mutableStateOf<android.net.Uri?>(null) }

    val takePhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { saved ->
        val uri = pendingCaptureUri
        if (saved && uri != null) onUploadAvatarPhoto(uri)
    }
    val pickPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) onUploadAvatarPhoto(uri)
    }
    val hasAvatar = uiState.user?.hasAvatarClone == true ||
        uiState.practiceData?.effectiveHasAvatarClone == true
    val busy = uiState.isLoading || uiState.isUploadingAvatar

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
                OnboardingProgress(step = 3)
                Spacer(Modifier.height(24.dp))

                Text(
                    text = "YOUR AVATAR",
                    style = MonoTextStyles.Kicker,
                    color = Teal,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Add a face photo",
                    color = Navy,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 26.sp,
                    lineHeight = 30.sp,
                    letterSpacing = (-0.5).sp,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "We turn one clear, front-facing photo into an avatar of you. Together with your voice sample, your mates can then train against a fake video call that looks like you.",
                    color = Muted,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                )

                Spacer(Modifier.height(20.dp))

                ConsentToggleCard(
                    title = "I agree that my face photo and avatar may be used in practice attacks in this group",
                    description = "Optional and off by default. Only simulated exercises inside this group can use your avatar, e.g. a fake video call from you. You can turn this off or delete the photo anytime in Profile.",
                    checked = consentOn,
                    onCheckedChange = {
                        consentOn = it
                        onSetVideoConsent(groupId, it)
                    },
                    icon = { VideoIcon(tint = if (consentOn) Teal else Ink, size = 22.dp) },
                    enabled = !busy,
                )

                if (!uiState.errorMessage.isNullOrBlank()) {
                    Spacer(Modifier.height(12.dp))
                    SecurityBanner(text = uiState.errorMessage, isError = true)
                }

                if (consentOn) {
                    Spacer(Modifier.height(16.dp))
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
                                text = "FACE PHOTO",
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
                                "Your photo is saved. Your avatar is used only for practice attacks in this group."
                            } else {
                                "Good light, face the camera, no sunglasses. No video needed."
                            },
                            color = Muted,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                        )
                        Spacer(Modifier.height(12.dp))
                        SecurityButton(
                            text = if (hasAvatar) "Retake face photo" else "Take face photo",
                            onClick = {
                                val file = File(context.cacheDir, "face_capture_${System.currentTimeMillis()}.jpg")
                                val uri = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    file,
                                )
                                pendingCaptureUri = uri
                                takePhotoLauncher.launch(uri)
                            },
                            enabled = !busy,
                            variant = SecurityButtonVariant.Primary,
                            compact = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        SecurityButton(
                            text = "Choose a photo",
                            onClick = { pickPhotoLauncher.launch("image/*") },
                            enabled = !busy,
                            variant = SecurityButtonVariant.Secondary,
                            compact = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                Spacer(Modifier.height(24.dp))

                val ready = consentOn && hasAvatar
                SecurityButton(
                    text = if (ready) "Start training" else "Skip for now",
                    onClick = onContinue,
                    enabled = !uiState.isUploadingAvatar,
                    variant = if (ready) SecurityButtonVariant.Primary else SecurityButtonVariant.Secondary,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = if (ready) {
                        { ArrowRightIcon(tint = White, size = 18.dp) }
                    } else {
                        null
                    },
                )
            }
        }
    }
}
