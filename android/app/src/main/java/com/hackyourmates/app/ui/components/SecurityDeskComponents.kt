package com.hackyourmates.app.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hackyourmates.app.ui.theme.BlueSoft
import com.hackyourmates.app.ui.theme.BlueText
import com.hackyourmates.app.ui.theme.BriefingSubtitle
import com.hackyourmates.app.ui.theme.Coral
import com.hackyourmates.app.ui.theme.CoralSoft
import com.hackyourmates.app.ui.theme.DarkShadow
import com.hackyourmates.app.ui.theme.DisabledBorder
import com.hackyourmates.app.ui.theme.DisabledText
import com.hackyourmates.app.ui.theme.ErrorText
import com.hackyourmates.app.ui.theme.Ink
import com.hackyourmates.app.ui.theme.Line
import com.hackyourmates.app.ui.theme.Mint
import com.hackyourmates.app.ui.theme.MonoTextStyles
import com.hackyourmates.app.ui.theme.Muted
import com.hackyourmates.app.ui.theme.Navy
import com.hackyourmates.app.ui.theme.Paper
import com.hackyourmates.app.ui.theme.Stone
import com.hackyourmates.app.ui.theme.Sun
import com.hackyourmates.app.ui.theme.SunSoft
import com.hackyourmates.app.ui.theme.Teal
import com.hackyourmates.app.ui.theme.TealDark
import com.hackyourmates.app.ui.theme.TealSoft
import com.hackyourmates.app.ui.theme.White

@Composable
fun DotGridBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Paper)
            .drawBehind {
                val spacing = 22.dp.toPx()
                val dotRadius = 1.dp.toPx()
                val dotColor = Navy.copy(alpha = 0.09f)
                var y = spacing / 2f
                while (y < size.height) {
                    var x = spacing / 2f
                    while (x < size.width) {
                        drawCircle(color = dotColor, radius = dotRadius, center = Offset(x, y))
                        x += spacing
                    }
                    y += spacing
                }
            },
        content = content,
    )
}

@Composable
fun BrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    withShadow: Boolean = false,
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .then(
                if (withShadow) {
                    Modifier.drawHardOffsetShadow(offset = 3.dp, cornerRadius = 10.dp, shadowColor = Ink)
                } else {
                    Modifier
                }
            )
            .size(size)
            .clip(shape)
            .background(Navy)
            .border(2.dp, Ink, shape),
        contentAlignment = Alignment.Center,
    ) {
        ShieldIcon(tint = Mint, size = size * 0.56f, checked = true)
    }
}

fun Modifier.drawHardOffsetShadow(
    offset: Dp = 3.dp,
    cornerRadius: Dp = 10.dp,
    shadowColor: Color = Ink,
): Modifier = drawBehind {
    if (offset.value > 0f) {
        val px = offset.toPx()
        val r = cornerRadius.toPx()
        drawRoundRect(
            color = shadowColor,
            topLeft = Offset(px, px),
            size = size,
            cornerRadius = CornerRadius(r, r),
        )
    }
}

@Composable
fun OffsetShadowCard(
    modifier: Modifier = Modifier,
    containerColor: Color = White,
    borderColor: Color = Line,
    shadowColor: Color = Ink,
    shadowOffset: Dp = 0.dp,
    cornerRadius: Dp = 10.dp,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val baseModifier = modifier
        .then(
            if (shadowOffset > 0.dp) {
                Modifier.padding(end = shadowOffset, bottom = shadowOffset)
                    .drawHardOffsetShadow(
                        offset = shadowOffset,
                        cornerRadius = cornerRadius,
                        shadowColor = shadowColor,
                    )
            } else {
                Modifier
            }
        )
        .clip(shape)
        .background(containerColor)
        .border(2.dp, borderColor, shape)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .padding(contentPadding)

    Column(modifier = baseModifier, content = content)
}

enum class SecurityButtonVariant {
    Primary,
    Secondary,
    OnDark,
    Attack,
}

@Composable
fun SecurityButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: SecurityButtonVariant = SecurityButtonVariant.Primary,
    enabled: Boolean = true,
    compact: Boolean = false,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val faceColor = when {
        !enabled -> Stone
        variant == SecurityButtonVariant.Primary -> Teal
        variant == SecurityButtonVariant.Secondary -> White
        variant == SecurityButtonVariant.OnDark -> Sun
        variant == SecurityButtonVariant.Attack -> Coral
        else -> Teal
    }
    val textColor = when {
        !enabled -> DisabledText
        variant == SecurityButtonVariant.Primary -> White
        variant == SecurityButtonVariant.Secondary -> Ink
        variant == SecurityButtonVariant.OnDark -> Ink
        variant == SecurityButtonVariant.Attack -> White
        else -> White
    }
    val borderColor = when {
        !enabled -> DisabledBorder
        variant == SecurityButtonVariant.OnDark -> DarkShadow
        else -> Ink
    }
    val shadowColor = if (variant == SecurityButtonVariant.OnDark) DarkShadow else Ink
    val maxShadow = 3.dp
    val shift by animateDpAsState(
        targetValue = if (!enabled || isPressed) maxShadow else 0.dp,
        animationSpec = tween(durationMillis = 70),
        label = "buttonPressShift",
    )
    val currentShadow = if (enabled) (maxShadow - shift).coerceAtLeast(0.dp) else 0.dp
    val shape = RoundedCornerShape(8.dp)
    val minHeight = if (compact) 40.dp else 46.dp

    Box(
        modifier = modifier
            .padding(end = maxShadow, bottom = maxShadow)
            .defaultMinSize(minHeight = minHeight)
            .offset(x = if (enabled) shift else 0.dp, y = if (enabled) shift else 0.dp)
            .drawHardOffsetShadow(
                offset = currentShadow,
                cornerRadius = 8.dp,
                shadowColor = shadowColor,
            )
            .clip(shape)
            .background(faceColor)
            .border(2.dp, borderColor, shape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(
                horizontal = if (compact) 14.dp else 18.dp,
                vertical = if (compact) 8.dp else 11.dp,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingIcon != null) {
                leadingIcon()
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = text,
                color = textColor,
                fontWeight = FontWeight.ExtraBold,
                fontSize = if (compact) 15.sp else 17.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (trailingIcon != null) {
                Spacer(Modifier.width(8.dp))
                trailingIcon()
            }
        }
    }
}

@Composable
fun BriefingPanel(
    kicker: String,
    title: String,
    description: String,
    ctaLabel: String,
    shieldPercent: Int,
    onCtaClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(end = 4.dp, bottom = 4.dp)
            .drawHardOffsetShadow(offset = 4.dp, cornerRadius = 12.dp, shadowColor = Ink)
            .clip(shape)
            .background(Navy)
            .drawBehind {
                val gridStep = 24.dp.toPx()
                val lineColor = Mint.copy(alpha = 0.07f)
                var x = gridStep
                while (x < size.width) {
                    drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
                    x += gridStep
                }
                var y = gridStep
                while (y < size.height) {
                    drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                    y += gridStep
                }
            }
            .border(2.dp, Ink, shape)
            .padding(20.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = kicker.uppercase(),
                        style = MonoTextStyles.Kicker,
                        color = Mint,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = title,
                        color = White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 24.sp,
                        lineHeight = 28.sp,
                        letterSpacing = (-0.48).sp,
                    )
                }
                ShieldStrengthRing(percent = shieldPercent)
            }
            if (description.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = description,
                    color = BriefingSubtitle,
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                )
            }
            Spacer(Modifier.height(16.dp))
            SecurityButton(
                text = ctaLabel,
                onClick = onCtaClick,
                variant = SecurityButtonVariant.OnDark,
                modifier = Modifier.fillMaxWidth(),
                trailingIcon = { ArrowRightIcon(tint = Ink, size = 18.dp) },
            )
        }
    }
}

@Composable
fun ShieldStrengthRing(
    percent: Int,
    modifier: Modifier = Modifier,
    size: Dp = 88.dp,
) {
    val clamped = percent.coerceIn(0, 100)
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeWidth = 8.dp.toPx()
                val inset = strokeWidth / 2f
                val arcSize = Size(this.size.width - strokeWidth, this.size.height - strokeWidth)
                drawArc(
                    color = White.copy(alpha = 0.14f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokeWidth),
                )
                drawArc(
                    color = Mint,
                    startAngle = -90f,
                    sweepAngle = (clamped / 100f) * 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                ShieldIcon(tint = Mint, size = 18.dp, checked = clamped == 100)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "$clamped%",
                    color = White,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "SHIELD",
            style = MonoTextStyles.Pill,
            color = BriefingSubtitle,
        )
    }
}

enum class StatusPillKind {
    Hooked,
    Spotted,
    Waiting,
    Scheduled,
    Failed,
    Test,
}

@Composable
fun StatusPill(
    label: String,
    kind: StatusPillKind,
    modifier: Modifier = Modifier,
) {
    val bg = when (kind) {
        StatusPillKind.Hooked -> Coral
        StatusPillKind.Spotted -> Teal
        StatusPillKind.Waiting -> Stone
        StatusPillKind.Scheduled -> BlueSoft
        StatusPillKind.Failed -> CoralSoft
        StatusPillKind.Test -> Color.Transparent
    }
    val fg = when (kind) {
        StatusPillKind.Hooked -> White
        StatusPillKind.Spotted -> White
        StatusPillKind.Waiting -> Color(0xFF55636A)
        StatusPillKind.Scheduled -> BlueText
        StatusPillKind.Failed -> ErrorText
        StatusPillKind.Test -> Muted
    }
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .then(
                if (kind == StatusPillKind.Test) {
                    Modifier.drawBehind {
                        drawRoundRect(
                            color = Color(0xFF9AA5A1),
                            style = Stroke(
                                width = 1.5.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
                            ),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                        )
                    }
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MonoTextStyles.Pill,
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
fun HexBadge(
    earned: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.size(width = 44.dp, height = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val hex = Path().apply {
                moveTo(w * 0.5f, 0f)
                lineTo(w, h * 0.25f)
                lineTo(w, h * 0.75f)
                lineTo(w * 0.5f, h)
                lineTo(0f, h * 0.75f)
                lineTo(0f, h * 0.25f)
                close()
            }
            drawPath(
                path = hex,
                color = if (earned) Sun else Stone,
            )
            if (earned) {
                drawPath(
                    path = hex,
                    color = Ink,
                    style = Stroke(width = 1.8.dp.toPx()),
                )
            }
        }
        if (earned) {
            ShieldIcon(tint = Ink, size = 20.dp, checked = true)
        } else {
            LockIcon(tint = Color(0xFF9AA6AA), size = 18.dp)
        }
    }
}

@Composable
fun SecurityTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    hint: String? = null,
    singleLine: Boolean = true,
    monospace: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            color = Ink,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
        )
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp),
            placeholder = if (placeholder.isNotEmpty()) {
                { Text(placeholder, color = Muted) }
            } else {
                null
            },
            singleLine = singleLine,
            textStyle = androidx.compose.ui.text.TextStyle(
                fontFamily = if (monospace) FontFamily.Monospace else FontFamily.SansSerif,
                fontSize = 17.sp,
                color = Ink,
                fontWeight = if (monospace) FontWeight.Bold else FontWeight.Normal,
            ),
            visualTransformation = visualTransformation,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            shape = RoundedCornerShape(8.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = White,
                unfocusedContainerColor = White,
                focusedBorderColor = Ink,
                unfocusedBorderColor = Line,
                cursorColor = Teal,
            ),
        )
        if (!hint.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(text = hint, color = Muted, fontSize = 14.sp, lineHeight = 19.sp)
        }
    }
}

@Composable
fun SecurityBanner(
    text: String,
    isAlert: Boolean = false,
    isError: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val bg = when {
        isError -> CoralSoft
        isAlert -> SunSoft
        else -> TealSoft
    }
    val fg = when {
        isError -> ErrorText
        isAlert -> Ink
        else -> TealDark
    }
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bg)
            .border(2.dp, Ink, shape)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (isError || isAlert) {
            AlertTriangleIcon(tint = fg, size = 18.dp)
        } else {
            CheckIcon(tint = fg, size = 18.dp)
        }
        Text(
            text = text,
            color = fg,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 22.sp,
        )
    }
}

@Composable
fun TopSecurityBar(
    accountName: String? = null,
    onSettingsClick: (() -> Unit)? = null,
    onBackClick: (() -> Unit)? = null,
    onHomeClick: (() -> Unit)? = null,
    rightSlot: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(White)
            .statusBarsPadding()
            .height(58.dp)
            .drawBehind {
                drawLine(
                    color = Ink,
                    start = Offset(0f, size.height),
                    end = Offset(size.width, size.height),
                    strokeWidth = 2.dp.toPx(),
                )
            }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBackClick != null) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onBackClick)
                    .semantics {
                        contentDescription = "Go back"
                        role = Role.Button
                    },
                contentAlignment = Alignment.Center,
            ) {
                BackIcon(tint = Ink, size = 20.dp)
            }
            Spacer(Modifier.width(6.dp))
        }
        BrandMark(size = 32.dp)
        Spacer(Modifier.width(10.dp))
        Text(
            text = "HackYourMates",
            color = Navy,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 17.sp,
            letterSpacing = (-0.34).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (!accountName.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(SunSoft)
                    .border(1.5.dp, Ink, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(
                    text = accountName,
                    color = Ink,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
        }
        if (onHomeClick != null) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onHomeClick)
                    .semantics {
                        contentDescription = "Go to home"
                        role = Role.Button
                    },
                contentAlignment = Alignment.Center,
            ) {
                HomeIcon(tint = Ink, size = 20.dp)
            }
            Spacer(Modifier.width(6.dp))
        }
        if (rightSlot != null) {
            rightSlot()
        } else if (onSettingsClick != null) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .border(BorderStroke(1.5.dp, Line), RoundedCornerShape(8.dp))
                    .clickable(onClick = onSettingsClick),
                contentAlignment = Alignment.Center,
            ) {
                SettingsIcon(tint = Ink, size = 18.dp)
            }
        }
    }
}

@Composable
fun MemberAvatar(
    name: String,
    size: Dp = 36.dp,
    background: Color = SunSoft,
) {
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(background)
            .border(2.dp, Ink, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initial,
            color = Ink,
            fontWeight = FontWeight.ExtraBold,
            fontSize = (size.value * 0.42f).sp,
        )
    }
}
