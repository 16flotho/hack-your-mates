package com.hackyourmates.app.ui.screens

import android.net.Uri
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.hackyourmates.app.data.LessonExplainer
import com.hackyourmates.app.data.LessonExplainerStep
import com.hackyourmates.app.data.LessonQuestion
import com.hackyourmates.app.ui.AppUiState
import com.hackyourmates.app.ui.components.AlertTriangleIcon
import com.hackyourmates.app.ui.components.ArrowRightIcon
import com.hackyourmates.app.ui.components.CheckIcon
import com.hackyourmates.app.ui.components.DotGridBackground
import com.hackyourmates.app.ui.components.OffsetShadowCard
import com.hackyourmates.app.ui.components.SecurityButton
import com.hackyourmates.app.ui.components.SecurityButtonVariant
import com.hackyourmates.app.ui.components.SecurityTextField
import com.hackyourmates.app.ui.components.TopSecurityBar
import com.hackyourmates.app.ui.theme.Coral
import com.hackyourmates.app.ui.theme.CoralSoft
import com.hackyourmates.app.ui.theme.ErrorText
import com.hackyourmates.app.ui.theme.Ink
import com.hackyourmates.app.ui.theme.Line
import com.hackyourmates.app.ui.theme.Mint
import com.hackyourmates.app.ui.theme.MonoTextStyles
import com.hackyourmates.app.ui.theme.Muted
import com.hackyourmates.app.ui.theme.Navy
import com.hackyourmates.app.ui.theme.Sun
import com.hackyourmates.app.ui.theme.SunSoft
import com.hackyourmates.app.ui.theme.Teal
import com.hackyourmates.app.ui.theme.TealDark
import com.hackyourmates.app.ui.theme.TealSoft
import com.hackyourmates.app.ui.theme.White

/** Where the learner is inside a lesson. */
private sealed interface LessonStep {
    data object Intro : LessonStep
    data class Question(val index: Int) : LessonStep
    data class Feedback(val index: Int, val correct: Boolean) : LessonStep
    data class Explainer(val index: Int) : LessonStep
}

/**
 * A lesson runs as a sequence: context first, then one question at a time.
 * A wrong answer offers "Learn why" (clip + plain text) or leaving the lesson; the lesson only
 * counts as completed (and unlocks the next one) once every wrong answer's explainer was finished.
 */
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
    val context = module?.content.orEmpty()
    val questions = module?.questions.orEmpty()

    var step by remember(slug) { mutableStateOf<LessonStep>(LessonStep.Intro) }
    val firstPicks = remember(slug) { mutableMapOf<Int, Int>() }
    var finishing by remember(slug) { mutableStateOf(false) }

    fun finish() {
        if (finishing) return
        finishing = true
        val answers = questions.indices.map { firstPicks[it] ?: -1 }
        // Every question has now been passed: answered correctly or its explainer completed.
        onCompleteLesson(slug, answers, questions.size)
    }

    fun advanceFrom(index: Int) {
        if (index < questions.lastIndex) step = LessonStep.Question(index + 1) else finish()
    }

    BackHandler(enabled = step != LessonStep.Intro) { onBack() }

    DotGridBackground {
        Column(modifier = Modifier.fillMaxSize()) {
            TopSecurityBar(
                accountName = uiState.user?.name,
                onBackClick = onBack,
                onHomeClick = onHome,
            )

            val progressIndex = when (val s = step) {
                LessonStep.Intro -> 0
                is LessonStep.Question -> s.index
                is LessonStep.Feedback -> s.index + if (s.correct) 1 else 0
                is LessonStep.Explainer -> s.index
            }
            LessonProgressBar(done = progressIndex, total = questions.size.coerceAtLeast(1))

            AnimatedContent(
                targetState = step,
                transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
                label = "lessonStep",
                modifier = Modifier.fillMaxSize(),
            ) { current ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    when (current) {
                        LessonStep.Intro -> IntroStep(
                            code = code,
                            title = title,
                            context = context,
                            hasQuestions = questions.isNotEmpty(),
                            onStart = { if (questions.isEmpty()) finish() else step = LessonStep.Question(0) },
                        )

                        is LessonStep.Question -> QuestionStep(
                            key = "$slug-${current.index}",
                            number = current.index + 1,
                            total = questions.size,
                            question = questions[current.index],
                            onSubmit = { firstPick, correct ->
                                firstPicks[current.index] = firstPick
                                step = LessonStep.Feedback(current.index, correct)
                            },
                        )

                        is LessonStep.Feedback -> FeedbackStep(
                            question = questions[current.index],
                            correct = current.correct,
                            isLast = current.index == questions.lastIndex,
                            saving = finishing || uiState.isLoading,
                            onNext = { advanceFrom(current.index) },
                            onLearnWhy = { step = LessonStep.Explainer(current.index) },
                            onLeave = onBack,
                        )

                        is LessonStep.Explainer -> ExplainerStep(
                            key = "$slug-${current.index}",
                            question = questions[current.index],
                            isLast = current.index == questions.lastIndex,
                            saving = finishing || uiState.isLoading,
                            onDone = { advanceFrom(current.index) },
                            onLeave = onBack,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LessonProgressBar(done: Int, total: Int) {
    val fraction by animateFloatAsState(done.toFloat() / total, tween(400), label = "lessonProgress")
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .background(Line),
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .background(Teal),
        )
    }
}

@Composable
private fun IntroStep(
    code: String,
    title: String,
    context: List<String>,
    hasQuestions: Boolean,
    onStart: () -> Unit,
) {
    Text(code, style = MonoTextStyles.Kicker, color = Teal)
    Text(title, color = Navy, fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, lineHeight = 35.sp)
    OffsetShadowCard(borderColor = Line) {
        context.forEachIndexed { idx, line ->
            if (idx > 0) Spacer(Modifier.height(12.dp))
            Text(line, color = Ink, fontSize = 18.sp, lineHeight = 26.sp)
        }
    }
    SecurityButton(
        text = if (hasQuestions) "Start" else "Done",
        onClick = onStart,
        modifier = Modifier.fillMaxWidth(),
        trailingIcon = { ArrowRightIcon(tint = White, size = 18.dp) },
    )
}

@Composable
private fun QuestionStep(
    key: String,
    number: Int,
    total: Int,
    question: LessonQuestion,
    onSubmit: (firstPick: Int, correct: Boolean) -> Unit,
) {
    var picked by remember(key) { mutableStateOf(emptySet<Int>()) }
    var typed by remember(key) { mutableStateOf("") }
    val isText = question.kind == "text"
    val isTap = question.kind == "tap"
    val isMulti = question.kind == "spot"
    var revealed by remember(key) { mutableStateOf(false) }
    var focused by remember(key) { mutableStateOf<Int?>(null) }

    Text("QUESTION $number / $total", style = MonoTextStyles.Kicker, color = Teal)
    Text(question.prompt, color = Navy, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, lineHeight = 28.sp)

    if (!isTap) {
        question.sceneBody?.takeIf { it.isNotBlank() }?.let { body ->
            SceneCard(header = question.sceneHeader, body = body, highlight = null)
        }
    }

    when {
        isTap -> {
            Text(
                if (revealed) "Here are the red flags. Tap any part to see why." else "Tap the parts of the email. Tap again to undo.",
                color = Muted,
                fontSize = 16.sp,
            )
            TapScene(
                header = question.sceneHeader,
                body = question.sceneBody.orEmpty(),
                phrases = question.options,
                selected = picked,
                revealed = revealed,
                answers = question.answers.toSet(),
                focused = focused,
                onToggle = { idx ->
                    if (revealed) focused = idx
                    else picked = if (idx in picked) picked - idx else picked + idx
                },
            )
            if (revealed) {
                val idx = focused
                if (idx == null) {
                    Text("Tap a highlighted or plain part to learn why.", color = Muted, fontSize = 16.sp)
                } else {
                    val isFlag = idx in question.answers
                    val phrase = question.options.getOrNull(idx).orEmpty()
                    val reason = question.explainer?.steps
                        ?.firstOrNull { it.highlight == phrase }?.caption?.takeIf { it.isNotBlank() }
                        ?: if (isFlag) question.explanation else "Nothing suspicious here. Anyone can write this, so it proves nothing either way."
                    val cardShape = RoundedCornerShape(12.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                            .background(if (isFlag) CoralSoft else TealSoft)
                            .border(2.dp, if (isFlag) Coral else Teal, cardShape)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            if (isFlag) "RED FLAG" else "NOT A RED FLAG",
                            style = MonoTextStyles.Kicker,
                            color = if (isFlag) ErrorText else TealDark,
                        )
                        Text("\"$phrase\"", color = Navy, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text(reason, color = Ink, fontSize = 17.sp, lineHeight = 24.sp)
                    }
                }
            } else {
                Text(
                    if (picked.isEmpty()) "Nothing tapped yet" else "${picked.size} tapped",
                    color = if (picked.isEmpty()) Muted else TealDark,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                )
            }
        }

        isText -> SecurityTextField(
            value = typed,
            onValueChange = { typed = it },
            label = "Your answer",
            placeholder = question.placeholder ?: "Type here",
            monospace = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
                if (typed.isNotBlank()) onSubmit(-1, isTextAnswerCorrect(typed, question))
            }),
        )

        else -> {
            if (isMulti) Text("Pick all that apply", color = Muted, fontSize = 16.sp)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                question.options.forEachIndexed { idx, option ->
                    val selected = idx in picked
                    OptionRow(
                        text = option,
                        selected = selected,
                        multi = isMulti,
                        onClick = {
                            picked = if (isMulti) {
                                if (selected) picked - idx else picked + idx
                            } else setOf(idx)
                        },
                    )
                }
            }
        }
    }

    val canSubmit = if (isText) typed.isNotBlank() else picked.isNotEmpty()
    SecurityButton(
        text = if (isTap && revealed) "Continue" else "Check",
        onClick = {
            if (isTap && !revealed) {
                revealed = true
            } else if (isText) {
                onSubmit(-1, isTextAnswerCorrect(typed, question))
            } else {
                onSubmit(picked.minOrNull() ?: -1, picked == question.answers.toSet())
            }
        },
        enabled = canSubmit,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun OptionRow(text: String, selected: Boolean, multi: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) SunSoft else White)
            .border(2.dp, if (selected) Ink else Line, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val markShape = if (multi) RoundedCornerShape(5.dp) else CircleShape
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(markShape)
                .background(if (selected) Teal else White)
                .border(2.dp, Ink, markShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected && multi) CheckIcon(tint = White, size = 14.dp)
        }
        Text(
            text,
            color = Ink,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = 17.sp,
            lineHeight = 23.sp,
        )
    }
}

@Composable
private fun FeedbackStep(
    question: LessonQuestion,
    correct: Boolean,
    isLast: Boolean,
    saving: Boolean,
    onNext: () -> Unit,
    onLearnWhy: () -> Unit,
    onLeave: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (correct) TealSoft else CoralSoft)
            .border(2.dp, if (correct) Teal else Coral, shape)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (correct) CheckIcon(tint = TealDark, size = 26.dp) else AlertTriangleIcon(tint = ErrorText, size = 26.dp)
            Text(
                if (correct) "Correct!" else "Not quite.",
                color = if (correct) TealDark else ErrorText,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 24.sp,
            )
        }
        Text(
            if (correct) question.explanation else "Let's look at why. It only takes a moment.",
            color = Ink,
            fontSize = 17.sp,
            lineHeight = 24.sp,
        )
    }

    if (correct) {
        SecurityButton(
            text = when {
                saving -> "Saving..."
                isLast -> "Finish lesson"
                else -> "Next question"
            },
            onClick = onNext,
            enabled = !saving,
            modifier = Modifier.fillMaxWidth(),
            trailingIcon = { ArrowRightIcon(tint = White, size = 18.dp) },
        )
    } else {
        SecurityButton(
            text = "Learn why",
            onClick = onLearnWhy,
            modifier = Modifier.fillMaxWidth(),
            trailingIcon = { ArrowRightIcon(tint = White, size = 18.dp) },
        )
        SecurityButton(
            text = "Leave lesson",
            onClick = onLeave,
            variant = SecurityButtonVariant.Secondary,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            "Finish \"Learn why\" to unlock the next lesson.",
            color = Muted,
            fontSize = 15.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ExplainerStep(
    key: String,
    question: LessonQuestion,
    isLast: Boolean,
    saving: Boolean,
    onDone: () -> Unit,
    onLeave: () -> Unit,
) {
    val explainer = remember(key) { question.explainer ?: defaultExplainer(question) }
    var watched by remember(key) { mutableStateOf(false) }

    Text("LEARN WHY", style = MonoTextStyles.Kicker, color = Teal)
    Text(explainer.title, color = Navy, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, lineHeight = 30.sp)

    val videoUrl = explainer.videoUrl
    if (!videoUrl.isNullOrBlank()) {
        ExplainerVideo(url = videoUrl, onFinished = { watched = true })
    } else {
        ExplainerClip(
            key = key,
            steps = explainer.steps,
            sceneHeader = question.sceneHeader,
            sceneBody = question.sceneBody,
            summary = explainer.text,
            onFinished = { watched = true },
        )
    }

    SecurityButton(
        text = when {
            saving -> "Saving..."
            !watched -> "Tap through the story first"
            isLast -> "Got it, finish lesson"
            else -> "Got it, next question"
        },
        onClick = onDone,
        enabled = watched && !saving,
        modifier = Modifier.fillMaxWidth(),
        trailingIcon = { ArrowRightIcon(tint = if (watched) White else Muted, size = 18.dp) },
    )
    SecurityButton(
        text = "Leave lesson",
        onClick = onLeave,
        variant = SecurityButtonVariant.Secondary,
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * A short story-style clip: the question's message is shown and each slide highlights the
 * relevant phrase while a caption explains it. The learner moves through it by tapping
 * (right side / Next = forward, left side / Back = back); there is no timer.
 */
@Composable
private fun ExplainerClip(
    key: String,
    steps: List<LessonExplainerStep>,
    sceneHeader: String?,
    sceneBody: String?,
    summary: List<String>,
    onFinished: () -> Unit,
) {
    val storyFrames = steps.ifEmpty { listOf(LessonExplainerStep(caption = "Slow down and check before you act.")) }
    // The key points close the story as their own last slide.
    val hasSummary = summary.isNotEmpty()
    val frames = if (hasSummary) storyFrames + LessonExplainerStep(caption = "Remember this") else storyFrames
    val summaryIndex = if (hasSummary) frames.lastIndex else -1
    var frame by remember(key) { mutableIntStateOf(0) }
    val lastIndex = frames.lastIndex

    LaunchedEffect(key, frame) {
        if (frame == lastIndex) onFinished()
    }

    // Entrance animation for the first slide (AnimatedContent only animates later changes).
    val intro = remember(key) { Animatable(0f) }
    LaunchedEffect(key) { intro.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }

    // Pulsing marker on the highlighted phrase.
    val pulse = rememberInfiniteTransition(label = "highlightPulse")
    val pulseAlpha by pulse.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "pulseAlpha",
    )

    fun next() { if (frame < lastIndex) frame++ }
    fun back() { if (frame > 0) frame-- }

    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Navy)
            .border(2.dp, Ink, shape),
    ) {
        // Segmented progress like a story player; filled up to the current slide.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            frames.indices.forEach { i ->
                val fill by animateFloatAsState(
                    targetValue = if (i <= frame) 1f else 0f,
                    animationSpec = tween(300),
                    label = "seg$i",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(White.copy(alpha = 0.25f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(fill)
                            .background(Mint),
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 200.dp)
                .padding(horizontal = 14.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = frame,
                transitionSpec = {
                    val forward = targetState > initialState
                    (slideInHorizontally(tween(320)) { w -> if (forward) w / 3 else -w / 3 } + fadeIn(tween(320))) togetherWith
                        (slideOutHorizontally(tween(220)) { w -> if (forward) -w / 3 else w / 3 } + fadeOut(tween(220)))
                },
                label = "slide",
                modifier = Modifier.graphicsLayer {
                    alpha = intro.value
                    val scale = 0.85f + 0.15f * intro.value
                    scaleX = scale
                    scaleY = scale
                    translationY = (1f - intro.value) * 40f
                },
            ) { shown ->
                val highlight = frames.getOrNull(shown)?.highlight
                if (shown == summaryIndex) {
                    SummaryCard(points = summary)
                } else if (!sceneBody.isNullOrBlank()) {
                    SceneCard(
                        header = sceneHeader,
                        body = sceneBody,
                        highlight = highlight,
                        compact = true,
                        highlightAlpha = pulseAlpha,
                    )
                } else {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(96.dp)
                                .clip(CircleShape)
                                .background(Mint.copy(alpha = 0.18f))
                                .border(2.dp, Mint, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("${shown + 1}", color = Mint, fontWeight = FontWeight.Black, fontSize = 40.sp)
                        }
                    }
                }
            }

            // Invisible tap zones: left third goes back, the rest goes forward.
            Row(Modifier.matchParentSize()) {
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = ::back,
                        ),
                )
                Box(
                    Modifier
                        .weight(2f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = ::next,
                        ),
                )
            }
        }

        AnimatedContent(
            targetState = frames.getOrNull(frame)?.caption.orEmpty(),
            transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(150)) },
            label = "caption",
        ) { caption ->
            Text(
                caption,
                color = White,
                fontWeight = FontWeight.Bold,
                fontSize = 19.sp,
                lineHeight = 25.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 8.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ClipNavButton(label = "‹ Back", enabled = frame > 0, onClick = ::back)
            Text(
                "${frame + 1} / ${frames.size}",
                color = White.copy(alpha = 0.7f),
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            ClipNavButton(label = "Next ›", enabled = frame < lastIndex, onClick = ::next)
        }
    }
}

@Composable
private fun SummaryCard(points: List<String>) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(White)
            .border(2.dp, Ink, shape)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        points.forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Teal),
                    contentAlignment = Alignment.Center,
                ) {
                    CheckIcon(tint = White, size = 14.dp)
                }
                Text(line, color = Ink, fontSize = 18.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun ClipNavButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (enabled) Mint else White.copy(alpha = 0.1f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(
            label,
            color = if (enabled) Ink else White.copy(alpha = 0.35f),
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
        )
    }
}

@Composable
private fun ExplainerVideo(url: String, onFinished: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    AndroidView(
        factory = { ctx ->
            VideoView(ctx).apply {
                setVideoURI(Uri.parse(url))
                setOnPreparedListener { start() }
                setOnCompletionListener { onFinished() }
                setOnErrorListener { _, _, _ -> onFinished(); true }
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(shape)
            .background(Color.Black),
    )
}

/** The question's email with its candidate phrases tappable in place, like marking up the real message. */
@Composable
private fun TapScene(
    header: String?,
    body: String,
    phrases: List<String>,
    selected: Set<Int>,
    revealed: Boolean = false,
    answers: Set<Int> = emptySet(),
    focused: Int? = null,
    onToggle: (Int) -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    val text = buildAnnotatedString {
        // Find each phrase once, in reading order, and make it a tap target.
        val hits = phrases.mapIndexedNotNull { idx, phrase ->
            val at = body.indexOf(phrase)
            if (at >= 0) Triple(at, at + phrase.length, idx) else null
        }.sortedBy { it.first }
        var cursor = 0
        hits.forEach { (start, end, idx) ->
            if (start < cursor) return@forEach
            append(body.substring(cursor, start))
            val isOn = if (revealed) idx in answers else idx in selected
            val isFocused = revealed && focused == idx
            withLink(
                LinkAnnotation.Clickable(
                    tag = "phrase-$idx",
                    styles = TextLinkStyles(
                        style = SpanStyle(
                            background = when {
                                revealed && isOn -> if (isFocused) Coral.copy(alpha = 0.55f) else CoralSoft
                                revealed -> if (isFocused) TealSoft else Color.Transparent
                                isOn -> Sun
                                else -> SunSoft
                            },
                            color = Ink,
                            fontWeight = if (isOn || isFocused) FontWeight.Bold else FontWeight.Normal,
                            textDecoration = if (isOn && !revealed) null else TextDecoration.Underline,
                        ),
                    ),
                    linkInteractionListener = { onToggle(idx) },
                ),
            ) { append(body.substring(start, end)) }
            cursor = end
        }
        append(body.substring(cursor))
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(White)
            .border(2.dp, Ink, shape),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Ink)
                .padding(horizontal = 12.dp, vertical = 7.dp),
        ) {
            Text(header ?: "MESSAGE", style = MonoTextStyles.Pill, color = White)
        }
        Text(
            text,
            color = Navy,
            fontFamily = FontFamily.Monospace,
            fontSize = 17.sp,
            lineHeight = 30.sp,
            modifier = Modifier.padding(14.dp),
        )
    }
}

@Composable
private fun SceneCard(
    header: String?,
    body: String,
    highlight: String?,
    compact: Boolean = false,
    highlightAlpha: Float = 1f,
) {
    val shape = RoundedCornerShape(10.dp)
    val headerText = header ?: "MESSAGE"
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(White)
            .border(2.dp, Ink, shape),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Ink)
                .padding(horizontal = 12.dp, vertical = 7.dp),
        ) {
            Text(
                highlighted(headerText, highlight, highlightAlpha),
                style = MonoTextStyles.Pill,
                color = White,
            )
        }
        Text(
            highlighted(body, highlight, highlightAlpha),
            color = Navy,
            fontFamily = FontFamily.Monospace,
            fontSize = if (compact) 14.sp else 16.sp,
            lineHeight = if (compact) 20.sp else 23.sp,
            modifier = Modifier.padding(12.dp),
        )
    }
}

private fun highlighted(text: String, phrase: String?, alpha: Float) = buildAnnotatedString {
    val target = phrase?.takeIf { it.isNotBlank() }
    val start = target?.let { text.indexOf(it, ignoreCase = true) } ?: -1
    if (target == null || start < 0) {
        append(text)
        return@buildAnnotatedString
    }
    val end = start + target.length
    append(text.substring(0, start))
    withStyle(
        SpanStyle(
            background = Sun.copy(alpha = alpha),
            color = Ink,
            fontWeight = FontWeight.Bold,
        ),
    ) { append(text.substring(start, end)) }
    append(text.substring(end))
}

private fun isTextAnswerCorrect(input: String, question: LessonQuestion): Boolean {
    val normalized = input.trim().lowercase()
        .removePrefix("https://").removePrefix("http://").removePrefix("www.")
        .replace(" ", "")
    if (normalized.isEmpty()) return false
    return question.acceptedAnswers.any { normalized.contains(it.lowercase().replace(" ", "")) }
}

/** Lessons without a hand-written explainer still get a clip built from their explanation. */
private fun defaultExplainer(question: LessonQuestion): LessonExplainer {
    val sentences = question.explanation
        .split(Regex("(?<=[.!?])\\s+"))
        .map { it.trim() }
        .filter { it.isNotEmpty() }
    val correct = question.answers.mapNotNull { question.options.getOrNull(it) }
    val steps = buildList {
        if (correct.isNotEmpty()) add(LessonExplainerStep(caption = "The right answer: ${correct.joinToString(" · ")}"))
        sentences.forEach { add(LessonExplainerStep(caption = it)) }
    }
    return LessonExplainer(
        title = "Here's the trick",
        steps = steps,
        text = sentences.ifEmpty { listOf("Slow down and check before you act.") },
    )
}

