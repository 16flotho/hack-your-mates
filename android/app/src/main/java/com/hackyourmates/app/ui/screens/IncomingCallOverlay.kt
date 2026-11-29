package com.hackyourmates.app.ui.screens

import android.app.Activity
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hackyourmates.app.ui.IncomingCallUiPhase
import com.hackyourmates.app.ui.IncomingCallUiState
import com.hackyourmates.app.ui.components.MicIcon
import com.hackyourmates.app.ui.components.PhoneIcon
import com.hackyourmates.app.ui.components.PhoneOffIcon
import com.hackyourmates.app.ui.components.VolumeIcon
import androidx.core.view.WindowCompat
import kotlinx.coroutines.delay

private val CallBgTop = Color(0xFF1F2933)
private val CallBgBottom = Color(0xFF0B0F14)
private val CallControl = Color(0x33FFFFFF)
private val CallControlActive = Color(0xFFF2F2F2)
private val CallRed = Color(0xFFE53935)
private val CallGreen = Color(0xFF2EB872)
private val CallSubtle = Color(0xB3FFFFFF)
private val AvatarColors = listOf(
    Color(0xFF5C6BC0), Color(0xFF26A69A), Color(0xFFEF6C00), Color(0xFF8D6E63), Color(0xFFAB47BC),
)

/**
 * Full-screen incoming call styled like an ordinary video-call app: no exercise badges,
 * no captions. Ending the call (decline, hang up, or the caller finishing) calls [onCallClosed],
 * which closes the app so the target is left with nothing but their inbox.
 */
@Composable
fun IncomingCallOverlay(
    callState: IncomingCallUiState,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onHangUp: () -> Unit,
    onCallClosed: () -> Unit,
) {
    val call = callState.call
    val phase = callState.phase
    val initial = call.callerInitial.ifBlank {
        call.callerName.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    }
    val avatarColor = AvatarColors[(call.callerName.hashCode() and 0x7fffffff) % AvatarColors.size]

    var connectedAt by remember { mutableLongStateOf(0L) }
    var elapsedSec by remember { mutableLongStateOf(0L) }
    var muted by remember { mutableStateOf(false) }
    var speaker by remember { mutableStateOf(true) }

    LaunchedEffect(phase, callState.connected) {
        when (phase) {
            IncomingCallUiPhase.PLAYING -> {
                if (!callState.connected) return@LaunchedEffect
                if (connectedAt == 0L) connectedAt = System.currentTimeMillis()
                while (true) {
                    elapsedSec = (System.currentTimeMillis() - connectedAt) / 1000
                    delay(500)
                }
            }
            IncomingCallUiPhase.ENDED -> {
                // Show "Call ended" briefly, like a normal dialer, then close.
                delay(1400)
                onCallClosed()
            }
            IncomingCallUiPhase.RINGING -> Unit
        }
    }

    // Light status/nav bar icons on the dark call background; restore the app default afterwards.
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val prevStatus = controller?.isAppearanceLightStatusBars
        val prevNav = controller?.isAppearanceLightNavigationBars
        controller?.isAppearanceLightStatusBars = false
        controller?.isAppearanceLightNavigationBars = false
        onDispose {
            prevStatus?.let { controller.isAppearanceLightStatusBars = it }
            prevNav?.let { controller.isAppearanceLightNavigationBars = it }
        }
    }

    BackHandler {
        if (phase == IncomingCallUiPhase.RINGING) onDecline() else onHangUp()
    }

    val pulse = rememberInfiniteTransition(label = "ring")
    val ringScale by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart),
        label = "ringScale",
    )
    val ringAlpha by pulse.animateFloat(
        initialValue = 0.35f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart),
        label = "ringAlpha",
    )

    // Video call being played: show the caller's face clip fullscreen behind the controls.
    val isVideoPlaying = phase == IncomingCallUiPhase.PLAYING &&
        callState.connected &&
        call.callType == "video" &&
        !callState.videoFilePath.isNullOrBlank()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(CallBgTop, CallBgBottom)))
            // Swallow touches so nothing underneath reacts.
            .clickable(enabled = true, onClick = {}, indication = null, interactionSource = remember {
                androidx.compose.foundation.interaction.MutableInteractionSource()
            }),
    ) {
        if (isVideoPlaying) {
            CallVideo(videoPath = callState.videoFilePath!!, speechInVideo = call.videoHasVoice)
            // Dim top and bottom so the name and controls stay readable, face stays clear.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.55f),
                            0.3f to Color.Transparent,
                            0.7f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.75f),
                        ),
                    ),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(if (isVideoPlaying) 8.dp else 56.dp))

            if (!isVideoPlaying) Box(contentAlignment = Alignment.Center, modifier = Modifier.size(170.dp)) {
                if (phase == IncomingCallUiPhase.RINGING) {
                    Box(
                        modifier = Modifier
                            .size(128.dp)
                            .scale(ringScale)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = ringAlpha)),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(128.dp)
                        .clip(CircleShape)
                        .background(avatarColor),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(initial, color = Color.White, fontWeight = FontWeight.Medium, fontSize = 54.sp)
                }
            }

            Spacer(Modifier.height(if (isVideoPlaying) 0.dp else 20.dp))
            Text(
                text = call.callerName,
                color = Color.White,
                fontWeight = FontWeight.Normal,
                fontSize = if (isVideoPlaying) 22.sp else 34.sp,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = when (phase) {
                    IncomingCallUiPhase.RINGING -> "Incoming video call"
                    IncomingCallUiPhase.PLAYING -> if (connectedAt == 0L) "Connecting…" else formatDuration(elapsedSec)
                    IncomingCallUiPhase.ENDED -> "Call ended"
                },
                color = CallSubtle,
                fontSize = 18.sp,
            )

            Spacer(Modifier.weight(1f))

            when (phase) {
                IncomingCallUiPhase.RINGING -> Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    LabeledRoundButton("Decline", CallRed, onDecline) { PhoneOffIcon(tint = Color.White, size = 32.dp) }
                    LabeledRoundButton("Accept", CallGreen, onAccept) { PhoneIcon(tint = Color.White, size = 32.dp) }
                }

                IncomingCallUiPhase.PLAYING, IncomingCallUiPhase.ENDED -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(bottom = 24.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        ToggleControl(active = speaker, onClick = { speaker = !speaker }) { tint ->
                            VolumeIcon(tint = tint, size = 26.dp)
                        }
                        ToggleControl(active = false, onClick = {}) { tint -> VideoOffIcon(tint = tint, size = 26.dp) }
                        ToggleControl(active = muted, onClick = { muted = !muted }) { tint -> MicIcon(tint = tint, size = 26.dp) }
                    }
                    Spacer(Modifier.height(36.dp))
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .background(CallRed)
                            .clickable(enabled = phase == IncomingCallUiPhase.PLAYING, onClick = onHangUp),
                        contentAlignment = Alignment.Center,
                    ) {
                        PhoneOffIcon(tint = Color.White, size = 32.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun LabeledRoundButton(
    label: String,
    color: Color,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(CircleShape)
                .background(color)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { icon() }
        Spacer(Modifier.height(10.dp))
        Text(label, color = Color.White, fontSize = 16.sp)
    }
}

@Composable
private fun ToggleControl(active: Boolean, onClick: () -> Unit, icon: @Composable (Color) -> Unit) {
    Box(
        modifier = Modifier
            .size(62.dp)
            .clip(CircleShape)
            .background(if (active) CallControlActive else CallControl)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        icon(if (active) CallBgBottom else Color.White)
    }
}

@Composable
private fun VideoOffIcon(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.08f, h * 0.28f),
            size = Size(w * 0.58f, h * 0.44f),
            cornerRadius = CornerRadius(w * 0.08f),
            style = stroke,
        )
        val lens = Path().apply {
            moveTo(w * 0.66f, h * 0.44f)
            lineTo(w * 0.92f, h * 0.30f)
            lineTo(w * 0.92f, h * 0.70f)
            lineTo(w * 0.66f, h * 0.56f)
        }
        drawPath(lens, tint, style = stroke)
        drawLine(tint, Offset(w * 0.10f, h * 0.12f), Offset(w * 0.90f, h * 0.88f), strokeWidth = w * 0.09f, cap = StrokeCap.Round)
    }
}

private fun formatDuration(totalSec: Long): String = "%02d:%02d".format(totalSec / 60, totalSec % 60)

/** Stages of a video stream settling in, like a real call adapting its bitrate. */
private enum class StreamQuality { LOW, STALLED, MEDIUM, HD }

/**
 * The caller's face, starting the way a real video call does: blocky low-bitrate
 * frames, a short stall with a spinner, then a sharpening picture. Media is already
 * on disk, so this is purely presentational.
 */
@Composable
private fun CallVideo(videoPath: String, speechInVideo: Boolean = false) {
    var quality by remember(videoPath) { mutableStateOf(StreamQuality.LOW) }
    LaunchedEffect(videoPath) {
        delay(1300)
        quality = StreamQuality.STALLED
        delay(700)
        quality = StreamQuality.MEDIUM
        delay(900)
        quality = StreamQuality.HD
    }

    // The caller's face sample is a still photo; a lip-synced render is a video.
    val facePhoto = remember(videoPath) {
        runCatching { android.graphics.BitmapFactory.decodeFile(videoPath) }.getOrNull()
    }
    Box(modifier = Modifier.fillMaxSize()) {
        if (facePhoto != null) {
            // Downscaled copies drawn without filtering look like low-bitrate frames.
            val low = remember(facePhoto) { facePhoto.downscaled(28) }
            val medium = remember(facePhoto) { facePhoto.downscaled(9) }
            val frame = when (quality) {
                StreamQuality.LOW, StreamQuality.STALLED -> low
                StreamQuality.MEDIUM -> medium
                StreamQuality.HD -> facePhoto
            }
            androidx.compose.foundation.Image(
                bitmap = frame.asImageBitmap(),
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                filterQuality = if (quality == StreamQuality.HD) FilterQuality.Medium else FilterQuality.None,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            var aspect by remember(videoPath) { mutableStateOf<Float?>(null) }
            var videoView by remember(videoPath) { mutableStateOf<android.widget.VideoView?>(null) }
            // Freeze the picture during the stall, then carry on.
            LaunchedEffect(quality, videoView) {
                val view = videoView ?: return@LaunchedEffect
                // A render's speech plays from the same file in sync; pausing would split them.
                if (quality == StreamQuality.STALLED && !speechInVideo) view.pause()
                else if (!view.isPlaying) view.start()
            }
            val blur = when (quality) {
                StreamQuality.LOW, StreamQuality.STALLED -> 22.dp
                StreamQuality.MEDIUM -> 7.dp
                StreamQuality.HD -> 0.dp
            }
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize().clipToBounds().blur(blur),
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
                                // A plain face clip loops behind the voice; a render plays once.
                                mp.isLooping = !speechInVideo
                                // The voice plays separately (for a render, from the same file).
                                mp.setVolume(0f, 0f)
                                start()
                                videoView = this
                            }
                        }
                    },
                    modifier = videoSize,
                )
            }
        }
        if (quality == StreamQuality.STALLED) {
            CircularProgressIndicator(
                color = Color.White.copy(alpha = 0.85f),
                strokeWidth = 3.dp,
                modifier = Modifier.align(Alignment.Center).size(40.dp),
            )
        }
    }
}

private fun android.graphics.Bitmap.downscaled(factor: Int): android.graphics.Bitmap =
    android.graphics.Bitmap.createScaledBitmap(
        this,
        (width / factor).coerceAtLeast(1),
        (height / factor).coerceAtLeast(1),
        true,
    )
