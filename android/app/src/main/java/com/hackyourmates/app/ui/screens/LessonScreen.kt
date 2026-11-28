package com.hackyourmates.app.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hackyourmates.app.data.LessonQuestion
import com.hackyourmates.app.ui.AppUiState
import com.hackyourmates.app.ui.components.AlertTriangleIcon
import com.hackyourmates.app.ui.components.CheckIcon
import com.hackyourmates.app.ui.components.DotGridBackground
import com.hackyourmates.app.ui.components.OffsetShadowCard
import com.hackyourmates.app.ui.components.SecurityButton
import com.hackyourmates.app.ui.components.StatusPill
import com.hackyourmates.app.ui.components.StatusPillKind
import com.hackyourmates.app.ui.components.TopSecurityBar
import com.hackyourmates.app.ui.theme.Coral
import com.hackyourmates.app.ui.theme.CoralSoft
import com.hackyourmates.app.ui.theme.ErrorText
import com.hackyourmates.app.ui.theme.Ink
import com.hackyourmates.app.ui.theme.Line
import com.hackyourmates.app.ui.theme.MonoTextStyles
import com.hackyourmates.app.ui.theme.Muted
import com.hackyourmates.app.ui.theme.Navy
import com.hackyourmates.app.ui.theme.SunSoft
import com.hackyourmates.app.ui.theme.Teal
import com.hackyourmates.app.ui.theme.TealDark
import com.hackyourmates.app.ui.theme.TealSoft
import com.hackyourmates.app.ui.theme.White

@Composable
fun LessonScreen(
    slug: String,
    uiState: AppUiState,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onCompleteLesson: (slug: String, answers: List<Int>, correctCount: Int) -> Unit,
) {
    val module = uiState.activeLesson?.takeIf { it.slug == slug }
        ?: uiState.learnData?.demoPath?.firstOrNull { it.slug == slug }
        ?: uiState.learnData?.chapters?.flatMap { it.modules }?.firstOrNull { it.slug == slug }

    val code = module?.code ?: "MOD 01"
    val title = module?.title ?: "Spot the phishing email"
    val takeaways = module?.content?.takeIf { it.isNotEmpty() } ?: listOf(
        "Scammers borrow a university's name and create urgency around an account suspension or data leak.",
        "Always check the sender's actual domain and navigate to the official site yourself instead of tapping an email button.",
    )
    val questions = module?.questions?.takeIf { it.isNotEmpty() } ?: fallbackQuestions()

    val selectedOptions = remember(slug) { mutableStateMapOf<Int, Set<Int>>() }
    var submitted by remember(slug) { mutableStateOf(false) }

    val allAnswered = questions.indices.all { !selectedOptions[it].isNullOrEmpty() }
    val correctCount = questions.indices.count { idx ->
        val picked = selectedOptions[idx]
        !picked.isNullOrEmpty() && picked == questions[idx].answers.toSet()
    }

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
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Module header + progress dots
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "$code · TRAINING MODULE",
                        style = MonoTextStyles.Kicker,
                        color = Teal,
                    )
                    StatusPill(
                        label = if (module?.status == "secured" || submitted) "SECURED" else "IN PROGRESS",
                        kind = if (module?.status == "secured" || submitted) StatusPillKind.Spotted else StatusPillKind.Scheduled,
                    )
                }

                Text(
                    text = title,
                    color = Navy,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 26.sp,
                    lineHeight = 30.sp,
                )

                // Lesson takeaway card
                OffsetShadowCard(borderColor = Line) {
                    Text(
                        text = "KEY TAKEAWAYS",
                        style = MonoTextStyles.Kicker,
                        color = Teal,
                    )
                    Spacer(Modifier.height(8.dp))
                    takeaways.forEachIndexed { idx, line ->
                        if (idx > 0) Spacer(Modifier.height(8.dp))
                        Text(
                            text = line,
                            color = Ink,
                            fontSize = 15.sp,
                            lineHeight = 22.sp,
                        )
                    }
                }

                // Questions card with progress dots
                OffsetShadowCard(borderColor = Ink, shadowOffset = 3.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "QUICK CHECK (${questions.size} QUESTIONS)",
                            style = MonoTextStyles.Kicker,
                            color = Teal,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            questions.indices.forEach { idx ->
                                val picked = selectedOptions[idx]
                                val dotColor = when {
                                    picked.isNullOrEmpty() -> White
                                    picked == questions[idx].answers.toSet() -> Teal
                                    else -> Coral
                                }
                                Box(
                                    modifier = Modifier
                                        .size(11.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                        .border(2.dp, Ink, CircleShape),
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    questions.forEachIndexed { qIdx, q ->
                        val picked = selectedOptions[qIdx]
                        val isCorrect = !picked.isNullOrEmpty() && picked == q.answers.toSet()
                        val boxBg = when {
                            picked.isNullOrEmpty() -> White
                            isCorrect -> TealSoft
                            else -> CoralSoft
                        }
                        val boxBorder = when {
                            picked.isNullOrEmpty() -> Line
                            isCorrect -> Teal
                            else -> Coral
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(boxBg)
                                .border(2.dp, boxBorder, RoundedCornerShape(10.dp))
                                .padding(14.dp),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Ink)
                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = "Q${qIdx + 1}",
                                        style = MonoTextStyles.Pill,
                                        color = White,
                                    )
                                }
                                Text(
                                    text = q.prompt,
                                    color = Navy,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    lineHeight = 21.sp,
                                )
                            }

                            if (!q.sceneBody.isNullOrBlank()) {
                                Spacer(Modifier.height(10.dp))
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(White)
                                        .border(2.dp, Ink, RoundedCornerShape(8.dp)),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Ink)
                                            .padding(horizontal = 10.dp, vertical = 5.dp),
                                    ) {
                                        Text(
                                            text = q.sceneHeader ?: "MESSAGE",
                                            style = MonoTextStyles.Pill,
                                            color = White,
                                        )
                                    }
                                    Text(
                                        text = q.sceneBody,
                                        color = Navy,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        lineHeight = 19.sp,
                                        modifier = Modifier.padding(10.dp),
                                    )
                                }
                            }

                            Spacer(Modifier.height(10.dp))

                            if (q.kind == "spot") {
                                Text(text = "Select all that apply", color = Muted, fontSize = 13.sp)
                            }

                            q.options.forEachIndexed { oIdx, option ->
                                val isSelected = picked?.contains(oIdx) == true
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSelected) SunSoft else White)
                                        .border(
                                            width = 2.dp,
                                            color = if (isSelected) Ink else Line,
                                            shape = RoundedCornerShape(8.dp),
                                        )
                                        .clickable {
                                            selectedOptions[qIdx] = if (q.kind == "spot") {
                                                val current = picked.orEmpty()
                                                if (isSelected) current - oIdx else current + oIdx
                                            } else setOf(oIdx)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(if (isSelected) Teal else White)
                                            .border(2.dp, Ink, CircleShape),
                                    )
                                    Text(
                                        text = option,
                                        color = Ink,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 14.sp,
                                        lineHeight = 19.sp,
                                    )
                                }
                            }

                            if (!picked.isNullOrEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    if (isCorrect) {
                                        CheckIcon(tint = TealDark, size = 18.dp)
                                    } else {
                                        AlertTriangleIcon(tint = ErrorText, size = 18.dp)
                                    }
                                    Text(
                                        text = q.explanation,
                                        color = if (isCorrect) TealDark else ErrorText,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        lineHeight = 18.sp,
                                    )
                                }
                            }
                        }

                        if (qIdx < questions.lastIndex) {
                            Spacer(Modifier.height(12.dp))
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    val allCorrect = allAnswered && correctCount == questions.size
                    if (allAnswered && !allCorrect) {
                        Text(
                            text = "Not quite — fix any highlighted answer above before securing this module.",
                            color = ErrorText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                    val orderedAnswers = questions.indices.map { selectedOptions[it]?.firstOrNull() ?: -1 }
                    SecurityButton(
                        text = if (uiState.isLoading) {
                            "Securing module..."
                        } else {
                            "Module secured. Back to training"
                        },
                        onClick = {
                            submitted = true
                            onCompleteLesson(slug, orderedAnswers, correctCount)
                        },
                        enabled = allCorrect && !uiState.isLoading,
                        modifier = Modifier.fillMaxWidth(),
                        leadingIcon = { CheckIcon(tint = White, size = 18.dp) },
                    )
                }
            }
        }
    }
}

private fun fallbackQuestions(): List<LessonQuestion> = listOf(
    LessonQuestion(
        id = "q1",
        kind = "choice",
        prompt = "An email says your university account will be suspended in 24 hours unless you tap Log in. What is safest?",
        options = listOf(
            "Tap the button right away so you don't lose access.",
            "Open your browser, type the official university address yourself, and check there.",
            "Reply with your password to confirm.",
        ),
        answers = listOf(1),
        explanation = "Go to the official site yourself. Urgency and buttons inside emails are common traps.",
    ),
    LessonQuestion(
        id = "q2",
        kind = "choice",
        prompt = "Which sender address looks like a look-alike domain?",
        options = listOf(
            "it-support@northbridge.edu",
            "it-support@northbridge-univ-verify.com",
        ),
        answers = listOf(1),
        explanation = "Anyone can register northbridge-univ-verify.com. Always check the domain after the @ sign.",
    ),
)
