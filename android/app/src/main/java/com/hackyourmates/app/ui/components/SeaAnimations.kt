package com.hackyourmates.app.ui.components

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hackyourmates.app.ui.theme.BlueSeaMid
import com.hackyourmates.app.ui.theme.BlueSeaTop
import com.hackyourmates.app.ui.theme.Coral
import com.hackyourmates.app.ui.theme.Ink
import com.hackyourmates.app.ui.theme.Mint
import com.hackyourmates.app.ui.theme.MonoTextStyles
import com.hackyourmates.app.ui.theme.Muted
import com.hackyourmates.app.ui.theme.Navy
import com.hackyourmates.app.ui.theme.Sun
import com.hackyourmates.app.ui.theme.White
import kotlin.math.PI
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

@Composable
fun PhishedHookAnimationScreen(
    launcherName: String,
    channelsDescription: String,
    isRevealedLoading: Boolean,
    onSeeWhyClick: () -> Unit,
    reduceMotion: Boolean = rememberReducedMotion(),
) {
    val dropProgress = remember { Animatable(if (reduceMotion) 1f else 0f) }

    LaunchedEffect(reduceMotion) {
        if (!reduceMotion) {
            dropProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            )
        }
    }

    val panelScaleY = dropProgress.value

    BlueSeaCanvas(reduceMotion = reduceMotion) {
        // Fishing line dropping from the top to the reveal card
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val hookY = (h * 0.24f) * dropProgress.value
            drawLine(
                color = White.copy(alpha = 0.9f),
                start = Offset(w * 0.5f, 0f),
                end = Offset(w * 0.5f, hookY),
                strokeWidth = 2.5.dp.toPx(),
            )
            if (dropProgress.value > 0.1f) {
                val hookPath = Path().apply {
                    moveTo(w * 0.5f, hookY)
                    lineTo(w * 0.5f, hookY + 22.dp.toPx())
                    cubicTo(
                        w * 0.5f,
                        hookY + 34.dp.toPx(),
                        w * 0.5f - 18.dp.toPx(),
                        hookY + 34.dp.toPx(),
                        w * 0.5f - 18.dp.toPx(),
                        hookY + 18.dp.toPx(),
                    )
                    lineTo(w * 0.5f - 12.dp.toPx(), hookY + 22.dp.toPx())
                }
                drawPath(
                    path = hookPath,
                    color = Sun,
                    style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 22.dp),
            contentAlignment = Alignment.Center,
        ) {
            OffsetShadowCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(panelScaleY.coerceIn(0f, 1f)),
                containerColor = White,
                borderColor = Ink,
                shadowColor = Ink,
                shadowOffset = 4.dp,
                cornerRadius = 12.dp,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(Sun)
                            .border(2.dp, Ink, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        HookIcon(tint = Ink, size = 32.dp)
                    }

                    Text(
                        text = "HACKYOURMATES EXERCISE",
                        style = MonoTextStyles.Kicker,
                        color = Coral,
                    )
                    Text(
                        text = "You got phished!",
                        color = Navy,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 28.sp,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "$launcherName got you, $channelsDescription",
                        color = Muted,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(4.dp))
                    SecurityButton(
                        text = if (isRevealedLoading) "Opening review..." else "Let's see why",
                        onClick = onSeeWhyClick,
                        enabled = !isRevealedLoading,
                        variant = SecurityButtonVariant.Attack,
                        modifier = Modifier.fillMaxWidth(),
                        trailingIcon = { ArrowRightIcon(tint = White, size = 18.dp) },
                    )
                }
            }
        }
    }
}
