package com.hackyourmates.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hackyourmates.app.ui.theme.Ink
import com.hackyourmates.app.ui.theme.MonoTextStyles
import com.hackyourmates.app.ui.theme.Muted
import com.hackyourmates.app.ui.theme.Navy
import com.hackyourmates.app.ui.theme.Stone
import com.hackyourmates.app.ui.theme.Sun
import com.hackyourmates.app.ui.theme.Teal
import com.hackyourmates.app.ui.theme.White

private val OnboardingSteps = listOf("Join", "Voice", "Photo")

/**
 * Chunky three-segment "level" bar shown on every onboarding screen.
 * [step] is 1-based; finished segments are teal, the current one is sun.
 */
@Composable
fun OnboardingProgress(
    step: Int,
    modifier: Modifier = Modifier,
    complete: Boolean = false,
) {
    val total = OnboardingSteps.size
    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = "Setup step $step of $total" },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (complete) "SETUP COMPLETE" else "STEP $step / $total",
                style = MonoTextStyles.Kicker,
                color = if (complete) Teal else Muted,
            )
            Text(
                text = OnboardingSteps.getOrElse(step - 1) { "" },
                color = Navy,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            repeat(total) { idx ->
                val n = idx + 1
                val target = when {
                    complete || n < step -> Teal
                    n == step -> Sun
                    else -> White
                }
                val fill by animateColorAsState(target, tween(250), label = "stepFill")
                val shape = RoundedCornerShape(4.dp)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(10.dp)
                        .clip(shape)
                        .background(fill)
                        .border(2.dp, Ink, shape),
                )
            }
        }
    }
}

/** Flat opt-in row: no nested card, switch on the right, short description below. */
@Composable
fun ConsentSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .alpha(if (enabled) 1f else 0.6f)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier.padding(top = 2.dp).size(22.dp),
            contentAlignment = Alignment.Center,
        ) { icon() }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Navy,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                lineHeight = 22.sp,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = description,
                color = Muted,
                fontSize = 15.sp,
                lineHeight = 21.sp,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = White,
                checkedTrackColor = Teal,
                checkedBorderColor = Ink,
                uncheckedThumbColor = Ink,
                uncheckedTrackColor = Stone,
                uncheckedBorderColor = Ink,
            ),
        )
    }
}

/** Small ink-outlined code tag, e.g. an invite code. */
@Composable
fun CodeTag(
    text: String,
    modifier: Modifier = Modifier,
    background: androidx.compose.ui.graphics.Color = White,
) {
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(background)
            .border(1.5.dp, Ink, shape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(text = text, style = MonoTextStyles.Pill, color = Navy)
    }
}
