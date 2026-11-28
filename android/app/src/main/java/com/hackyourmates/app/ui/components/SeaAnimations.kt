package com.hackyourmates.app.ui.components

import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hackyourmates.app.ui.theme.BlueSeaMid
import com.hackyourmates.app.ui.theme.BlueSeaTop
import com.hackyourmates.app.ui.theme.BlueSoft
import com.hackyourmates.app.ui.theme.Coral
import com.hackyourmates.app.ui.theme.Ink
import com.hackyourmates.app.ui.theme.Mint
import com.hackyourmates.app.ui.theme.MonoTextStyles
import com.hackyourmates.app.ui.theme.Muted
import com.hackyourmates.app.ui.theme.Navy
import com.hackyourmates.app.ui.theme.Sun
import com.hackyourmates.app.ui.theme.Teal
import com.hackyourmates.app.ui.theme.White
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.delay

@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        } catch (_: Throwable) {
            false
        }
    }
}

@Composable
fun BlueSeaCanvas(
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = rememberReducedMotion(),
    content: @Composable BoxScope.() -> Unit = {},
) {
    val infiniteTransition = rememberInfiniteTransition(label = "seaWaves")
    val phase1 by if (reduceMotion) {
        remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    } else {
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "wave1",
        )
    }
    val phase2 by if (reduceMotion) {
        remember { androidx.compose.runtime.mutableFloatStateOf(1.2f) }
    } else {
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 5800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "wave2",
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(BlueSeaTop, BlueSeaMid, Navy),
                ),
            ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            fun drawWaveLayer(
                baseYFraction: Float,
                amplitudeDp: Float,
                frequency: Float,
                phase: Float,
                color: Color,
            ) {
                val baseY = h * baseYFraction
                val amp = amplitudeDp.dp.toPx()
                val path = Path().apply {
                    moveTo(0f, baseY)
                    var x = 0f
                    val step = (w / 48f).coerceAtLeast(8f)
                    while (x <= w + step) {
                        val t = (x / w) * frequency * (2f * PI).toFloat() + phase
                        val y = baseY + sin(t) * amp
                        lineTo(x, y)
                        x += step
                    }
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(path = path, color = color)
            }

            drawWaveLayer(
                baseYFraction = 0.56f,
                amplitudeDp = 10f,
                frequency = 1.6f,
                phase = phase1,
                color = Color(0xFF287FA9).copy(alpha = 0.55f),
            )
            drawWaveLayer(
                baseYFraction = 0.64f,
                amplitudeDp = 13f,
                frequency = 2.0f,
                phase = -phase2 + 1.1f,
                color = Color(0xFF1F5878).copy(alpha = 0.70f),
            )
            drawWaveLayer(
                baseYFraction = 0.74f,
                amplitudeDp = 9f,
                frequency = 2.4f,
                phase = phase1 + 2.3f,
                color = Navy.copy(alpha = 0.90f),
            )
        }
        content()
    }
}

@Composable
fun CastingAnimationScreen(
    onFinished: () -> Unit,
    reduceMotion: Boolean = rememberReducedMotion(),
) {
    val castProgress = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val rippleProgress = remember { Animatable(if (reduceMotion) 1f else 0f) }

    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            delay(1000L)
            onFinished()
            return@LaunchedEffect
        }
        castProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
        )
        rippleProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1400, easing = LinearEasing),
        )
        delay(500L)
        onFinished()
    }

    val splashLanded = castProgress.value >= 0.85f

    BlueSeaCanvas(reduceMotion = reduceMotion) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Rod enters from bottom-left and whips forward
            val rodEnter = (castProgress.value / 0.35f).coerceIn(0f, 1f)
            val whip = if (castProgress.value < 0.5f) {
                (castProgress.value / 0.5f)
            } else {
                1f - ((castProgress.value - 0.5f) / 0.5f) * 0.45f
            }
            val rodBase = Offset(-w * 0.08f + w * 0.16f * rodEnter, h * 0.92f)
            val rodTip = Offset(
                x = w * 0.28f + w * 0.12f * whip,
                y = h * 0.44f - h * 0.08f * (1f - whip),
            )
            val rodCtrl = Offset(
                x = (rodBase.x + rodTip.x) * 0.45f,
                y = rodTip.y + h * 0.14f,
            )
            val rodPath = Path().apply {
                moveTo(rodBase.x, rodBase.y)
                quadraticTo(rodCtrl.x, rodCtrl.y, rodTip.x, rodTip.y)
            }
            drawPath(
                path = rodPath,
                color = Ink,
                style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round),
            )

            // Casting line arc from rod tip into the water
            val targetSpot = Offset(w * 0.72f, h * 0.66f)
            val arcPath = Path().apply {
                moveTo(rodTip.x, rodTip.y)
                quadraticTo(w * 0.56f, h * 0.22f, targetSpot.x, targetSpot.y)
            }
            val lineFraction = ((castProgress.value - 0.25f) / 0.6f).coerceIn(0f, 1f)
            if (lineFraction > 0f) {
                val measure = PathMeasure().apply { setPath(arcPath, false) }
                val partial = Path()
                measure.getSegment(0f, measure.length * lineFraction, partial, true)
                drawPath(
                    path = partial,
                    color = White.copy(alpha = 0.92f),
                    style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round),
                )
                val pos = measure.getPosition(measure.length * lineFraction)
                // Bobber
                drawCircle(color = Coral, radius = 8.dp.toPx(), center = pos)
                drawCircle(
                    color = White,
                    radius = 8.dp.toPx(),
                    center = pos,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }

            // Expanding water ripples after bobber lands
            if (splashLanded) {
                val r = rippleProgress.value
                listOf(0f, 0.35f).forEach { offset ->
                    val localR = ((r - offset).coerceAtLeast(0f) / (1f - offset)).coerceIn(0f, 1f)
                    if (localR > 0f) {
                        val rx = 14.dp.toPx() + localR * 76.dp.toPx()
                        val ry = 5.dp.toPx() + localR * 22.dp.toPx()
                        drawOval(
                            color = White.copy(alpha = (1f - localR) * 0.75f),
                            topLeft = Offset(targetSpot.x - rx, targetSpot.y - ry),
                            size = androidx.compose.ui.geometry.Size(rx * 2f, ry * 2f),
                            style = Stroke(width = 2.2.dp.toPx()),
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .systemBarsPadding()
                .padding(horizontal = 24.dp, vertical = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = if (splashLanded) "Bait is in the water." else "Casting your bait...",
                color = White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 24.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Sending your exercise to consenting group members.",
                color = Mint,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(14.dp))
            TextButton(onClick = onFinished) {
                Text(
                    text = "Continue",
                    style = MonoTextStyles.Kicker,
                    color = White.copy(alpha = 0.8f),
                )
            }
        }
    }
}

enum class FishOutcomeMode {
    REPORTED,
    PHISHED,
}

@Composable
fun ReportedEmailAnimationScreen(
    message: String,
    onContinue: () -> Unit,
    onBack: () -> Unit,
    onHome: () -> Unit,
    reduceMotion: Boolean = rememberReducedMotion(),
) {
    Box(modifier = Modifier.fillMaxSize()) {
        FishOutcomeAnimationScreen(
            mode = FishOutcomeMode.REPORTED,
            kicker = "SPOTTED IT · +1 POINT",
            headline = "You dodged the hook!",
            subtitle = message.ifBlank { "Nice catch! You reported the suspicious email before taking the bait." },
            buttonText = "Continue",
            buttonEnabled = true,
            buttonVariant = SecurityButtonVariant.Primary,
            onActionClick = onContinue,
            reduceMotion = reduceMotion,
        )
        TopSecurityBar(onBackClick = onBack, onHomeClick = onHome)
    }
}

@Composable
fun PhishedHookAnimationScreen(
    launcherName: String,
    channelsDescription: String,
    isRevealedLoading: Boolean,
    onSeeWhyClick: () -> Unit,
    reduceMotion: Boolean = rememberReducedMotion(),
) {
    FishOutcomeAnimationScreen(
        mode = FishOutcomeMode.PHISHED,
        kicker = "HACKYOURMATES EXERCISE",
        headline = "You got phished!",
        subtitle = "$launcherName got you, $channelsDescription",
        buttonText = if (isRevealedLoading) "Opening review..." else "Let's see why",
        buttonEnabled = !isRevealedLoading,
        buttonVariant = SecurityButtonVariant.Attack,
        onActionClick = onSeeWhyClick,
        reduceMotion = reduceMotion,
    )
}

@Composable
fun FishOutcomeAnimationScreen(
    mode: FishOutcomeMode,
    kicker: String,
    headline: String,
    subtitle: String,
    buttonText: String,
    buttonEnabled: Boolean,
    buttonVariant: SecurityButtonVariant,
    onActionClick: () -> Unit,
    reduceMotion: Boolean = rememberReducedMotion(),
) {
    val progress = remember(mode, reduceMotion) { Animatable(if (reduceMotion) 1f else 0f) }

    LaunchedEffect(mode, reduceMotion) {
        if (!reduceMotion) {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = if (mode == FishOutcomeMode.REPORTED) 2800 else 2900,
                    easing = LinearEasing,
                ),
            )
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "fishOutcomeWaves")
    val wavePhase by if (reduceMotion) {
        remember { mutableFloatStateOf(0f) }
    } else {
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "surfaceWave",
        )
    }

    val animationCompleted = reduceMotion || progress.value >= 1f
    val p = progress.value

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0.0f to BlueSoft,
                    0.45f to Color(0xFFD0E9F7),
                    0.67f to Color(0xFFA7D9F2),
                    1.0f to Navy,
                ),
            ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val waterY = h * (2f / 3f)
            val centerX = w * 0.5f

            val hookGap = min((h - waterY) * 0.44f, 92.dp.toPx())
            val hookRestY = waterY + hookGap
            val pulledHookY = (waterY - 122.dp.toPx()).coerceAtLeast(h * 0.40f)

            // Subtle ambient sky & water surface positions
            val surfaceBob = sin(wavePhase + PI.toFloat()).toFloat() * 3.dp.toPx()

            // Determine rig (bobber + hook) and fish state for the active mode
            val bobberX = centerX
            val bobberY: Float
            val hookY: Float
            val fishPos: Offset
            val fishAngleDeg: Float
            val showFish: Boolean
            val splashEvents = mutableListOf<Pair<Offset, Float>>() // center, local 0..1

            if (mode == FishOutcomeMode.REPORTED) {
                bobberY = waterY + surfaceBob
                hookY = hookRestY

                val takeoffX = centerX - min(w * 0.25f, 108.dp.toPx())
                val landX = centerX + min(w * 0.25f, 108.dp.toPx())
                val entryY = waterY + 14.dp.toPx()
                val jumpHeight = min(waterY * 0.42f, 170.dp.toPx())

                fun reportedPosAt(tRaw: Float): Offset {
                    val tClamped = tRaw.coerceIn(0f, 1f)
                    return when {
                        tClamped < 0.28f -> {
                            val t = tClamped / 0.28f
                            val x = lerpFloat(-68.dp.toPx(), takeoffX, t)
                            val rise = smoothStep(((t - 0.45f) / 0.55f).coerceIn(0f, 1f))
                            val y = lerpFloat(hookRestY, entryY, rise) +
                                sin(t * 2.5f * PI.toFloat()) * 4.dp.toPx() * (1f - rise)
                            Offset(x, y)
                        }
                        tClamped < 0.76f -> {
                            val u = (tClamped - 0.28f) / 0.48f
                            val x = lerpFloat(takeoffX, landX, u)
                            val y = entryY - 4f * u * (1f - u) * jumpHeight
                            Offset(x, y)
                        }
                        else -> {
                            val t = (tClamped - 0.76f) / 0.24f
                            val x = lerpFloat(landX, w + 76.dp.toPx(), t)
                            val dive = smoothStep((t / 0.6f).coerceIn(0f, 1f))
                            val y = lerpFloat(entryY, hookRestY, dive)
                            Offset(x, y)
                        }
                    }
                }

                fishPos = reportedPosAt(p)
                val ahead = reportedPosAt((p + 0.015f).coerceAtMost(1f))
                val behind = reportedPosAt((p - 0.015f).coerceAtLeast(0f))
                val dx = ahead.x - behind.x
                val dy = ahead.y - behind.y
                fishAngleDeg = (atan2(dy.toDouble(), dx.toDouble()) * (180.0 / PI)).toFloat()
                showFish = p < 0.995f && !reduceMotion

                if (p in 0.27f..0.47f) {
                    splashEvents += Offset(takeoffX + 10.dp.toPx(), waterY) to ((p - 0.27f) / 0.20f)
                }
                if (p in 0.71f..0.91f) {
                    splashEvents += Offset(landX - 10.dp.toPx(), waterY) to ((p - 0.71f) / 0.20f)
                }
            } else {
                // PHISHED mode: fish swims from left to the hook, bites, and gets pulled straight up
                val pullEased = if (p <= 0.52f) {
                    0f
                } else {
                    FastOutSlowInEasing.transform(((p - 0.52f) / 0.48f).coerceIn(0f, 1f))
                }
                val biteDip = when {
                    p < 0.38f -> 0f
                    p < 0.52f -> {
                        val b = (p - 0.38f) / 0.14f
                        sin(b * PI.toFloat()) * 14.dp.toPx()
                    }
                    else -> 0f
                }

                hookY = lerpFloat(hookRestY, pulledHookY, pullEased) + biteDip
                bobberY = (hookY - hookGap) + if (p < 0.52f) surfaceBob * (1f - biteDip / 16.dp.toPx().coerceAtLeast(1f)) else 0f

                showFish = true
                if (p < 0.38f) {
                    val t = p / 0.38f
                    val targetMouthX = centerX - 28.dp.toPx()
                    val x = lerpFloat(-68.dp.toPx(), targetMouthX, FastOutSlowInEasing.transform(t))
                    val swimWobble = sin(t * 3f * PI.toFloat()) * 6.dp.toPx() * (1f - t)
                    fishPos = Offset(x, hookY + swimWobble)
                    fishAngleDeg = 0f
                } else if (p < 0.52f) {
                    val b = (p - 0.38f) / 0.14f
                    val centerOffsetX = lerpFloat(28.dp.toPx(), 4.dp.toPx(), smoothStep(b))
                    fishPos = Offset(centerX - centerOffsetX, hookY + 6.dp.toPx() * b)
                    fishAngleDeg = lerpFloat(0f, -24f, smoothStep(b))
                } else {
                    val u = ((p - 0.52f) / 0.48f).coerceIn(0f, 1f)
                    val rotateT = smoothStep((u / 0.35f).coerceIn(0f, 1f))
                    val flop = if (u < 1f) sin(u * 6f * PI.toFloat()) * 6f else 0f
                    fishAngleDeg = lerpFloat(-24f, -88f, rotateT) + flop
                    // Keep the mouth lined up with the bottom bend of the hook as it rotates nose-up
                    val hangDrop = lerpFloat(6.dp.toPx(), 34.dp.toPx(), rotateT)
                    fishPos = Offset(centerX - 6.dp.toPx(), hookY + hangDrop)
                }

                if (p in 0.38f..0.58f) {
                    splashEvents += Offset(centerX, waterY) to ((p - 0.38f) / 0.20f)
                }
                if (p in 0.62f..0.86f) {
                    splashEvents += Offset(centerX, waterY) to ((p - 0.62f) / 0.24f)
                }
            }

            // 1. Draw above-water straight vertical fishing line (top down to bobber)
            drawLine(
                color = Navy.copy(alpha = 0.85f),
                start = Offset(centerX, 0f),
                end = Offset(bobberX, bobberY.coerceAtLeast(0f)),
                strokeWidth = 2.4.dp.toPx(),
                cap = StrokeCap.Round,
            )

            // If phished and fish is already above water, draw line + hook + fish in front of sky before translucent water
            val fishAboveWater = fishPos.y < waterY
            if (fishAboveWater && showFish) {
                drawLine(
                    color = Navy.copy(alpha = 0.85f),
                    start = Offset(centerX, bobberY),
                    end = Offset(centerX, hookY),
                    strokeWidth = 2.2.dp.toPx(),
                )
                drawJHook(center = Offset(centerX, hookY))
                drawBobber(center = Offset(bobberX, bobberY), radius = 12.dp.toPx())
                drawFish(
                    center = fishPos,
                    angleDegrees = fishAngleDeg,
                    wagPhase = if (reduceMotion) 0f else p * 18f,
                    bodyColor = if (mode == FishOutcomeMode.REPORTED) Teal else Coral,
                    finColor = if (mode == FishOutcomeMode.REPORTED) Mint else Sun,
                )
            }

            // 2. Draw underwater background gradient & translucent ocean (at exact 2/3 screen height)
            val waterBodyPath = Path().apply {
                moveTo(0f, waterY)
                var x = 0f
                val step = (w / 48f).coerceAtLeast(8f)
                val amp = 4.5.dp.toPx()
                while (x <= w + step) {
                    val wy = waterY + sin((x / w) * 2.2f * (2f * PI).toFloat() + wavePhase) * amp
                    lineTo(x, wy)
                    x += step
                }
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(
                path = waterBodyPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        BlueSeaTop.copy(alpha = 0.72f),
                        BlueSeaMid.copy(alpha = 0.86f),
                        Navy.copy(alpha = 0.96f),
                    ),
                    startY = waterY,
                    endY = h,
                ),
            )

            // Secondary deeper wave band for depth
            val deepWavePath = Path().apply {
                val deepY = waterY + (h - waterY) * 0.36f
                moveTo(0f, deepY)
                var x = 0f
                val step = (w / 40f).coerceAtLeast(8f)
                val amp = 6.dp.toPx()
                while (x <= w + step) {
                    val wy = deepY + sin((x / w) * 1.8f * (2f * PI).toFloat() - wavePhase * 0.8f) * amp
                    lineTo(x, wy)
                    x += step
                }
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(path = deepWavePath, color = Navy.copy(alpha = 0.32f))

            // Crisp water surface foam line at 2/3 screen height
            val surfaceCrestPath = Path().apply {
                var x = 0f
                val step = (w / 48f).coerceAtLeast(8f)
                val amp = 4.5.dp.toPx()
                moveTo(0f, waterY + sin(wavePhase) * amp)
                while (x <= w + step) {
                    val wy = waterY + sin((x / w) * 2.2f * (2f * PI).toFloat() + wavePhase) * amp
                    lineTo(x, wy)
                    x += step
                }
            }
            drawPath(
                path = surfaceCrestPath,
                color = White.copy(alpha = 0.78f),
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
            )

            // 3. Draw underwater hook + rig (if not already drawn above water)
            if (!fishAboveWater || !showFish) {
                // Line from bobber down to hook
                drawLine(
                    color = White.copy(alpha = 0.88f),
                    start = Offset(centerX, bobberY),
                    end = Offset(centerX, hookY),
                    strokeWidth = 2.2.dp.toPx(),
                )
                drawJHook(center = Offset(centerX, hookY))
                if (showFish) {
                    drawFish(
                        center = fishPos,
                        angleDegrees = fishAngleDeg,
                        wagPhase = if (reduceMotion) 0f else p * 18f,
                        bodyColor = if (mode == FishOutcomeMode.REPORTED) Teal else Coral,
                        finColor = if (mode == FishOutcomeMode.REPORTED) Mint else Sun,
                    )
                }
                drawBobber(center = Offset(bobberX, bobberY), radius = 12.dp.toPx())
            }

            // If in REPORTED mode and animation completed (reduceMotion or finish), draw static bobber/hook cleanly
            if (mode == FishOutcomeMode.REPORTED && !showFish) {
                drawLine(
                    color = White.copy(alpha = 0.88f),
                    start = Offset(centerX, bobberY),
                    end = Offset(centerX, hookY),
                    strokeWidth = 2.2.dp.toPx(),
                )
                drawJHook(center = Offset(centerX, hookY))
                drawBobber(center = Offset(bobberX, bobberY), radius = 12.dp.toPx())
            }

            // 4. Water surface splash droplets & ripples
            splashEvents.forEach { (splashCenter, local) ->
                val clamped = local.coerceIn(0f, 1f)
                val alpha = (1f - clamped).coerceIn(0f, 1f)
                val rx = 10.dp.toPx() + clamped * 44.dp.toPx()
                val ry = 3.dp.toPx() + clamped * 12.dp.toPx()
                drawOval(
                    color = White.copy(alpha = alpha * 0.85f),
                    topLeft = Offset(splashCenter.x - rx, splashCenter.y - ry),
                    size = Size(rx * 2f, ry * 2f),
                    style = Stroke(width = 2.dp.toPx()),
                )
                // Droplet arcs
                val dropSpreadX = 28.dp.toPx() * clamped
                val dropArcY = 26.dp.toPx() * (4f * clamped * (1f - clamped))
                listOf(-1f, -0.45f, 0.45f, 1f).forEach { dir ->
                    drawCircle(
                        color = White.copy(alpha = alpha * 0.9f),
                        radius = 3.2.dp.toPx() * (1f - clamped * 0.5f),
                        center = Offset(
                            x = splashCenter.x + dir * dropSpreadX,
                            y = splashCenter.y - dropArcY * (0.7f + kotlin.math.abs(dir) * 0.4f),
                        ),
                    )
                }
            }
        }

        // Top verdict header — strictly revealed only once the animation finishes
        AnimatedVisibility(
            visible = animationCompleted,
            enter = fadeIn(animationSpec = tween(320)) + slideInVertically(
                animationSpec = tween(320),
                initialOffsetY = { -it / 4 },
            ),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 22.dp, vertical = 20.dp),
        ) {
            OffsetShadowCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = White,
                borderColor = Ink,
                shadowColor = Ink,
                shadowOffset = 4.dp,
                cornerRadius = 12.dp,
            ) {
                Text(
                    text = kicker,
                    style = MonoTextStyles.Kicker,
                    color = if (mode == FishOutcomeMode.REPORTED) Teal else Coral,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = headline,
                    color = Navy,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 26.sp,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = subtitle,
                    color = Muted,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )
            }
        }

        // Continue / Action button — strictly revealed only once the animation completes
        AnimatedVisibility(
            visible = animationCompleted,
            enter = fadeIn(animationSpec = tween(340)) + slideInVertically(
                animationSpec = tween(340),
                initialOffsetY = { it / 2 },
            ),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 24.dp),
        ) {
            SecurityButton(
                text = buttonText,
                onClick = onActionClick,
                enabled = buttonEnabled,
                variant = buttonVariant,
                modifier = Modifier.fillMaxWidth(),
                trailingIcon = { ArrowRightIcon(tint = White, size = 18.dp) },
            )
        }
    }
}

private fun DrawScope.drawBobber(center: Offset, radius: Float) {
    // Top Coral hemisphere
    drawArc(
        color = Coral,
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = true,
        topLeft = Offset(center.x - radius, center.y - radius),
        size = Size(radius * 2f, radius * 2f),
    )
    // Bottom White hemisphere
    drawArc(
        color = White,
        startAngle = 0f,
        sweepAngle = 180f,
        useCenter = true,
        topLeft = Offset(center.x - radius, center.y - radius),
        size = Size(radius * 2f, radius * 2f),
    )
    // Seam + Ink outline
    drawLine(
        color = Ink,
        start = Offset(center.x - radius, center.y),
        end = Offset(center.x + radius, center.y),
        strokeWidth = 2.dp.toPx(),
    )
    drawCircle(
        color = Ink,
        radius = radius,
        center = center,
        style = Stroke(width = 2.2.dp.toPx()),
    )
    // Tiny top cap pin
    drawLine(
        color = Ink,
        start = Offset(center.x, center.y - radius - 4.dp.toPx()),
        end = Offset(center.x, center.y - radius),
        strokeWidth = 2.5.dp.toPx(),
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawJHook(center: Offset) {
    val hookPath = Path().apply {
        moveTo(center.x, center.y - 12.dp.toPx())
        lineTo(center.x, center.y + 8.dp.toPx())
        cubicTo(
            center.x,
            center.y + 22.dp.toPx(),
            center.x - 16.dp.toPx(),
            center.y + 22.dp.toPx(),
            center.x - 16.dp.toPx(),
            center.y + 7.dp.toPx(),
        )
        lineTo(center.x - 10.dp.toPx(), center.y + 11.dp.toPx())
    }
    drawPath(
        path = hookPath,
        color = Sun,
        style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}

private fun DrawScope.drawFish(
    center: Offset,
    angleDegrees: Float,
    wagPhase: Float,
    bodyColor: Color,
    finColor: Color,
) {
    val bodyLen = 28.dp.toPx()
    val bodyHalfH = 14.dp.toPx()
    val tailWag = sin(wagPhase) * 3.5.dp.toPx()

    withTransform({
        translate(left = center.x, top = center.y)
        rotate(degrees = angleDegrees, pivot = Offset.Zero)
    }) {
        // Forked tail fin on the left (-x)
        val tailPath = Path().apply {
            moveTo(-bodyLen * 0.72f, 0f)
            lineTo(-bodyLen * 1.28f, -bodyHalfH * 0.92f + tailWag)
            lineTo(-bodyLen * 1.05f, 0f)
            lineTo(-bodyLen * 1.28f, bodyHalfH * 0.92f + tailWag)
            close()
        }
        drawPath(path = tailPath, color = finColor)
        drawPath(
            path = tailPath,
            color = Ink,
            style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round),
        )

        // Dorsal fin
        val dorsalPath = Path().apply {
            moveTo(-bodyLen * 0.25f, -bodyHalfH * 0.75f)
            quadraticTo(0f, -bodyHalfH * 1.55f, bodyLen * 0.28f, -bodyHalfH * 0.65f)
            close()
        }
        drawPath(path = dorsalPath, color = finColor)
        drawPath(
            path = dorsalPath,
            color = Ink,
            style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round),
        )

        // Main oval body facing right (+x)
        val bodyRect = Rect(
            left = -bodyLen * 0.85f,
            top = -bodyHalfH,
            right = bodyLen * 0.85f,
            bottom = bodyHalfH,
        )
        drawOval(
            color = bodyColor,
            topLeft = bodyRect.topLeft,
            size = bodyRect.size,
        )
        drawOval(
            color = Ink,
            topLeft = bodyRect.topLeft,
            size = bodyRect.size,
            style = Stroke(width = 2.2.dp.toPx()),
        )

        // Gill arc + Eye
        drawArc(
            color = Ink.copy(alpha = 0.65f),
            startAngle = -55f,
            sweepAngle = 110f,
            useCenter = false,
            topLeft = Offset(bodyLen * 0.08f, -bodyHalfH * 0.65f),
            size = Size(bodyLen * 0.35f, bodyHalfH * 1.3f),
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
        )
        drawCircle(
            color = White,
            radius = 4.dp.toPx(),
            center = Offset(bodyLen * 0.45f, -bodyHalfH * 0.22f),
        )
        drawCircle(
            color = Ink,
            radius = 2.1.dp.toPx(),
            center = Offset(bodyLen * 0.48f, -bodyHalfH * 0.22f),
        )
    }
}

private fun lerpFloat(start: Float, end: Float, fraction: Float): Float =
    start + (end - start) * fraction

private fun smoothStep(t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}
