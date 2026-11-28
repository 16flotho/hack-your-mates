package com.hackyourmates.app.ui.screens

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hackyourmates.app.ui.IncomingCallUiPhase
import com.hackyourmates.app.ui.IncomingCallUiState
import com.hackyourmates.app.ui.components.PhoneIcon
import com.hackyourmates.app.ui.components.PhoneOffIcon
import com.hackyourmates.app.ui.components.SecurityButton
import com.hackyourmates.app.ui.components.SecurityButtonVariant
import com.hackyourmates.app.ui.components.ShieldIcon
import com.hackyourmates.app.ui.components.TopSecurityBar
import com.hackyourmates.app.ui.theme.BriefingSubtitle
import com.hackyourmates.app.ui.theme.CallAcceptGreen
import com.hackyourmates.app.ui.theme.Coral
import com.hackyourmates.app.ui.theme.Ink
import com.hackyourmates.app.ui.theme.Mint
import com.hackyourmates.app.ui.theme.MonoTextStyles
import com.hackyourmates.app.ui.theme.Navy
import com.hackyourmates.app.ui.theme.Sun
import com.hackyourmates.app.ui.theme.White
import kotlin.math.sin

@Composable
fun IncomingCallOverlay(
    callState: IncomingCallUiState,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onDismissEnded: () -> Unit,
    onHome: () -> Unit,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "callRing")
    val ringScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "ringPulse",
    )

    val call = callState.call

    // For video calls in PLAYING phase: fullscreen video with overlaid controls
    val isVideoPlaying = callState.phase == IncomingCallUiPhase.PLAYING &&
        call.callType == "video" &&
        !callState.videoFilePath.isNullOrBlank()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Navy)
            // Swallow touches so they never reach the screen underneath.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                }
            },
    ) {
        // Fullscreen video background (video call mode)
        if (isVideoPlaying) {
            val videoPath = callState.videoFilePath!!
            var aspect by remember(videoPath) { mutableStateOf<Float?>(null) }
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize().clipToBounds(),
                contentAlignment = Alignment.Center,
            ) {
                // Center-crop: cover the screen whatever the clip's orientation.
                val videoSize = aspect?.let { ratio ->
                    if (maxWidth / maxHeight > ratio) {
                        Modifier.requiredSize(maxWidth, maxWidth / ratio)
                    } else {
                        Modifier.requiredSize(maxHeight * ratio, maxHeight)
                    }
                } ?: Modifier.fillMaxSize()
                AndroidView(
                    factory = { ctx ->
                        android.widget.VideoView(ctx).apply {
                            setVideoPath(videoPath)
                            setOnPreparedListener { mp ->
                                if (mp.videoWidth > 0 && mp.videoHeight > 0) {
                                    aspect = mp.videoWidth.toFloat() / mp.videoHeight
                                }
                                mp.isLooping = true
                                // The cloned voice plays separately; the clip stays silent.
                                mp.setVolume(0f, 0f)
                                start()
                            }
                        }
                    },
                    modifier = videoSize,
                )
            }
            // Dark gradient overlay so controls are readable
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            0f to Navy.copy(alpha = 0.55f),
                            0.4f to androidx.compose.ui.graphics.Color.Transparent,
                            0.75f to Navy.copy(alpha = 0.70f),
                            1f to Navy.copy(alpha = 0.95f),
                        ),
                    ),
            )
        }

        TopSecurityBar(
            accountName = call.callerName,
            onBackClick = {
                if (callState.phase == IncomingCallUiPhase.RINGING) onDecline() else onDismissEnded()
            },
            onHomeClick = {
                if (callState.phase == IncomingCallUiPhase.RINGING) onDecline() else onDismissEnded()
                onHome()
            },
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(top = 58.dp)
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Clear exercise badge at the top
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isVideoPlaying) Navy.copy(alpha = 0.85f) else White.copy(alpha = 0.08f))
                    .border(1.5.dp, Mint.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ShieldIcon(tint = Mint, size = 16.dp, checked = true)
                Text(
                    text = "Practice call from ${call.callerName} · HackYourMates exercise",
                    style = MonoTextStyles.Pill,
                    color = Mint,
                )
            }

            // Caller avatar + status (hidden in fullscreen video mode; show only name)
            Column(
                modifier = if (isVideoPlaying) {
                    // Keep the face, and above all the mouth, clear: name on top, captions at the bottom.
                    Modifier.weight(1f).padding(top = 8.dp, bottom = 12.dp)
                } else {
                    Modifier
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = if (isVideoPlaying) {
                    Arrangement.SpaceBetween
                } else {
                    Arrangement.spacedBy(14.dp)
                },
            ) {
                if (!isVideoPlaying) {
                    Box(contentAlignment = Alignment.Center) {
                        if (callState.phase == IncomingCallUiPhase.RINGING) {
                            Box(
                                modifier = Modifier
                                    .size(134.dp)
                                    .scale(ringScale)
                                    .clip(CircleShape)
                                    .background(Mint.copy(alpha = 0.16f))
                                    .border(2.dp, Mint.copy(alpha = 0.45f), CircleShape),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(104.dp)
                                .clip(CircleShape)
                                .background(Sun)
                                .border(3.dp, White, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = call.callerInitial.ifBlank {
                                    call.callerName.firstOrNull()?.uppercaseChar()?.toString() ?: "S"
                                },
                                color = Ink,
                                fontWeight = FontWeight.Black,
                                fontSize = 42.sp,
                            )
                        }
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = call.callerName,
                        color = White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = if (isVideoPlaying) 18.sp else 32.sp,
                    )

                    Text(
                        text = when (callState.phase) {
                            IncomingCallUiPhase.RINGING ->
                                if (call.callType == "video") "Incoming video call..." else "Incoming call..."
                            IncomingCallUiPhase.PLAYING ->
                                if (call.callType == "video") "Connected · Video call" else "Connected · Voice playing"
                            IncomingCallUiPhase.ENDED -> "Call ended · Check your inbox."
                        },
                        color = if (callState.phase == IncomingCallUiPhase.ENDED) Mint else BriefingSubtitle,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                // Voice waveform bars (non-video calls only)
                if (callState.phase == IncomingCallUiPhase.PLAYING && !isVideoPlaying) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.height(42.dp),
                    ) {
                        repeat(9) { idx ->
                            val factor = (0.35f + 0.65f * ((sin(idx * 0.9 + callState.waveformLevel * 6.0) + 1.0) / 2.0)).toFloat()
                            val barHeight = (10f + 30f * factor * callState.waveformLevel.coerceAtLeast(0.25f)).dp
                            Box(
                                modifier = Modifier
                                    .size(width = 6.dp, height = barHeight)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(Mint),
                            )
                        }
                    }
                }

                if (callState.phase != IncomingCallUiPhase.RINGING && call.script.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isVideoPlaying) Navy.copy(alpha = 0.85f) else White.copy(alpha = 0.09f))
                            .border(1.5.dp, White.copy(alpha = 0.2f), RoundedCornerShape(10.dp))
                            .padding(if (isVideoPlaying) 8.dp else 16.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (!isVideoPlaying) {
                                Text(
                                    text = "LIVE CAPTIONS",
                                    style = MonoTextStyles.Pill,
                                    color = Mint,
                                )
                            }
                            Text(
                                text = "\"${call.script}\"",
                                color = White,
                                fontSize = if (isVideoPlaying) 13.sp else 16.sp,
                                lineHeight = if (isVideoPlaying) 17.sp else 23.sp,
                            )
                        }
                    }
                }
            }

            // Bottom action buttons
            when (callState.phase) {
                IncomingCallUiPhase.RINGING -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(Coral)
                                    .border(2.dp, White, CircleShape)
                                    .clickable(onClick = onDecline),
                                contentAlignment = Alignment.Center,
                            ) {
                                PhoneOffIcon(tint = White, size = 30.dp)
                            }
                            Spacer(Modifier.height(8.dp))
                            Text("Decline", color = White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(CallAcceptGreen)
                                    .border(2.dp, White, CircleShape)
                                    .clickable(onClick = onAccept),
                                contentAlignment = Alignment.Center,
                            ) {
                                PhoneIcon(tint = White, size = 30.dp)
                            }
                            Spacer(Modifier.height(8.dp))
                            Text("Accept", color = White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }
                }

                IncomingCallUiPhase.PLAYING -> {
                    SecurityButton(
                        text = "Hang up",
                        onClick = onDismissEnded,
                        variant = SecurityButtonVariant.Attack,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                IncomingCallUiPhase.ENDED -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Open your mail app and look for the message ${call.callerName} mentioned.",
                            color = BriefingSubtitle,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                        )
                        SecurityButton(
                            text = "Done",
                            onClick = onDismissEnded,
                            variant = SecurityButtonVariant.OnDark,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}
