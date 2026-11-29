package com.hackyourmates.app.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hackyourmates.app.data.AttackLogRow
import com.hackyourmates.app.data.GroupMemberDto
import com.hackyourmates.app.data.LearningChapter
import com.hackyourmates.app.data.LearningModule
import com.hackyourmates.app.ui.AppUiState
import com.hackyourmates.app.ui.MainTab
import com.hackyourmates.app.ui.components.ArrowRightIcon
import com.hackyourmates.app.ui.components.BookIcon
import com.hackyourmates.app.ui.components.CheckIcon
import com.hackyourmates.app.ui.components.ChevronIcon
import com.hackyourmates.app.ui.components.DotGridBackground
import com.hackyourmates.app.ui.components.HexBadge
import com.hackyourmates.app.ui.components.LockIcon
import com.hackyourmates.app.ui.components.MailIcon
import com.hackyourmates.app.ui.components.OffsetShadowCard
import com.hackyourmates.app.ui.components.PhoneIcon
import com.hackyourmates.app.ui.components.SecurityBanner
import com.hackyourmates.app.ui.components.SecurityButton
import com.hackyourmates.app.ui.components.SecurityButtonVariant
import com.hackyourmates.app.ui.components.SecurityTextField
import com.hackyourmates.app.ui.components.ShareIcon
import com.hackyourmates.app.ui.components.ShieldIcon
import com.hackyourmates.app.ui.components.SparkIcon
import com.hackyourmates.app.ui.components.StatusPill
import com.hackyourmates.app.ui.components.StatusPillKind
import com.hackyourmates.app.ui.components.TargetIcon
import com.hackyourmates.app.ui.components.TopSecurityBar
import com.hackyourmates.app.ui.components.UsersIcon
import com.hackyourmates.app.ui.components.BriefingPanel
import com.hackyourmates.app.ui.components.drawHardOffsetShadow
import com.hackyourmates.app.ui.theme.AttackSubtext
import com.hackyourmates.app.ui.theme.BlueBorder
import com.hackyourmates.app.ui.theme.Coral
import com.hackyourmates.app.ui.theme.CoralSoft
import com.hackyourmates.app.ui.theme.ErrorText
import com.hackyourmates.app.ui.theme.Ink
import com.hackyourmates.app.ui.theme.Line
import com.hackyourmates.app.ui.theme.MonoTextStyles
import com.hackyourmates.app.ui.theme.Muted
import com.hackyourmates.app.ui.theme.Navy
import com.hackyourmates.app.ui.theme.Paper
import com.hackyourmates.app.ui.theme.Stone
import com.hackyourmates.app.ui.theme.Sun
import com.hackyourmates.app.ui.theme.SunDarkText
import com.hackyourmates.app.ui.theme.SunSoft
import com.hackyourmates.app.ui.theme.Teal
import com.hackyourmates.app.ui.theme.TealDark
import com.hackyourmates.app.ui.theme.TealSoft
import com.hackyourmates.app.ui.theme.White
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

@Composable
fun MainTabsScreen(
    uiState: AppUiState,
    onSelectTab: (MainTab) -> Unit,
    onOpenLesson: (String) -> Unit,
    onOpenAttack: (groupId: String) -> Unit,
    onSwitchGroup: (String) -> Unit,
    onCreateGroup: (name: String, desc: String, context: String) -> Unit,
    onJoinGroupByCode: (code: String, context: String) -> Unit,
    onOptInExercises: (groupId: String) -> Unit,
    onOpenBites: (exerciseId: String) -> Unit,
    onSubmitReportCode: (String) -> Unit,
    onRecordVoice: () -> Unit,
    onDeleteVoice: () -> Unit,
    onSetVideoConsent: (groupId: String, enabled: Boolean) -> Unit,
    onUploadAvatarPhoto: (android.net.Uri) -> Unit,
    onDeleteAvatar: () -> Unit,
    onSignOut: () -> Unit,
    onClearUnlockBanner: () -> Unit,
    onUpdateBaseUrl: (String) -> Unit,
    onCheckHealth: () -> Unit,
    onDemoReset: () -> Unit,
) {
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showNewGroupDialog by remember { mutableStateOf(false) }
    var showServerDialog by remember { mutableStateOf(false) }

    DotGridBackground {
        Column(modifier = Modifier.fillMaxSize()) {
            TopSecurityBar(
                accountName = uiState.user?.name ?: "Member",
                onSettingsClick = { showSettingsDialog = true },
            )

            Box(modifier = Modifier.weight(1f)) {
                when (uiState.activeTab) {
                    MainTab.LEARN -> LearnTabContent(
                        uiState = uiState,
                        onOpenLesson = onOpenLesson,
                        onRetryLearn = { onSelectTab(MainTab.LEARN) },
                        onOpenPractice = { onSelectTab(MainTab.PRACTICE) },
                        onClearUnlockBanner = onClearUnlockBanner,
                    )

                    MainTab.PRACTICE -> PracticeTabContent(
                        uiState = uiState,
                        onSwitchGroup = onSwitchGroup,
                        onOpenNewGroupDialog = { showNewGroupDialog = true },
                        onOptInExercises = onOptInExercises,
                        onOpenAttack = onOpenAttack,
                        onOpenBites = onOpenBites,
                        onSubmitReportCode = onSubmitReportCode,
                    )
                }
            }

            // Fixed 2-tab mobile bottom bar matching app.css
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(White)
                    .drawBehind {
                        drawLine(
                            color = Ink,
                            start = Offset(0f, 0f),
                            end = Offset(size.width, 0f),
                            strokeWidth = 2.dp.toPx(),
                        )
                    }
                    .navigationBarsPadding()
                    .imePadding()
                    .height(60.dp),
            ) {
                BottomTabItem(
                    label = "Learn",
                    selected = uiState.activeTab == MainTab.LEARN,
                    onClick = { onSelectTab(MainTab.LEARN) },
                    modifier = Modifier.weight(1f),
                    icon = { tint -> BookIcon(tint = tint, size = 20.dp) },
                )
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(Line),
                )
                BottomTabItem(
                    label = "Practice",
                    selected = uiState.activeTab == MainTab.PRACTICE,
                    onClick = { onSelectTab(MainTab.PRACTICE) },
                    modifier = Modifier.weight(1f),
                    icon = { tint -> TargetIcon(tint = tint, size = 20.dp) },
                )
            }
        }
    }

    if (showSettingsDialog) {
        AccountSettingsDialog(
            uiState = uiState,
            onRecordVoice = {
                showSettingsDialog = false
                onRecordVoice()
            },
            onDeleteVoice = {
                onDeleteVoice()
                showSettingsDialog = false
            },
            onSetVideoConsent = onSetVideoConsent,
            onUploadAvatarPhoto = { uri ->
                onUploadAvatarPhoto(uri)
                showSettingsDialog = false
            },
            onDeleteAvatar = {
                onDeleteAvatar()
                showSettingsDialog = false
            },
            onOpenServerTools = {
                showSettingsDialog = false
                showServerDialog = true
            },
            onSignOut = {
                showSettingsDialog = false
                onSignOut()
            },
            onDismiss = { showSettingsDialog = false },
        )
    }

    if (showNewGroupDialog) {
        NewOrJoinGroupDialog(
            onCreateGroup = { name, desc, context ->
                onCreateGroup(name, desc, context)
                showNewGroupDialog = false
            },
            onJoinGroup = { code, context ->
                onJoinGroupByCode(code, context)
                showNewGroupDialog = false
            },
            onDismiss = { showNewGroupDialog = false },
        )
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
private fun BottomTabItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable (Color) -> Unit,
) {
    val contentColor = if (selected) Ink else Muted
    Box(
        modifier = modifier
            .fillMaxHeight()
            .background(if (selected) SunSoft else White)
            .drawBehind {
                if (selected) {
                    drawRect(
                        color = Coral,
                        topLeft = Offset(0f, 0f),
                        size = androidx.compose.ui.geometry.Size(size.width, 4.dp.toPx()),
                    )
                }
            }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            icon(contentColor)
            Text(
                text = label,
                color = contentColor,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
            )
        }
    }
}

@Composable
private fun LearnTabContent(
    uiState: AppUiState,
    onOpenLesson: (String) -> Unit,
    onRetryLearn: () -> Unit,
    onOpenPractice: () -> Unit,
    onClearUnlockBanner: () -> Unit,
) {
    val learn = uiState.learnData
    if (learn == null) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            Text(
                text = if (uiState.isLoadingLearn) "Loading lessons…" else "Couldn't load lessons.",
                color = Ink,
                fontSize = 17.sp,
            )
            if (!uiState.isLoadingLearn) {
                SecurityButton(text = "Try again", onClick = onRetryLearn)
            }
        }
        return
    }
    val demoModules = learn.demoPath
    val xp = learn?.xp ?: 0
    val securedCount = learn?.securedCount ?: 0
    val totalCount = learn?.totalCount?.takeIf { it > 0 } ?: demoModules.size
    val badgesCount = learn?.badgesCount ?: learn?.badges?.count { it.earned } ?: 0
    val shieldPercent = learn?.shieldPercent ?: if (totalCount > 0) (securedCount * 100) / totalCount else 0

    LaunchedEffect(uiState.justUnlockedMission) {
        if (uiState.justUnlockedMission) {
            delay(4000L)
            onClearUnlockBanner()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        if (!uiState.bannerMessage.isNullOrBlank()) {
            SecurityBanner(text = uiState.bannerMessage)
        }
        if (uiState.learnLoadError) {
            SecurityBanner(text = "Couldn't refresh lessons.")
            SecurityButton(text = "Try again", onClick = onRetryLearn)
        }

        // Stat strip: XP | SECURED | BADGES with dashed vertical dividers and 3dp Ink shadow
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .padding(end = 3.dp, bottom = 3.dp)
                .drawHardOffsetShadow(offset = 3.dp, cornerRadius = 10.dp, shadowColor = Ink)
                .clip(RoundedCornerShape(10.dp))
                .background(White)
                .border(2.dp, Ink, RoundedCornerShape(10.dp)),
        ) {
            StatStripCell(
                label = "XP",
                value = xp.toString(),
                showSpark = true,
                modifier = Modifier.weight(1f),
            )
            DashedVerticalDivider()
            StatStripCell(
                label = "SECURED",
                value = "$securedCount / $totalCount",
                showSpark = false,
                modifier = Modifier.weight(1f),
            )
            DashedVerticalDivider()
            StatStripCell(
                label = "BADGES",
                value = badgesCount.toString(),
                showSpark = false,
                modifier = Modifier.weight(1f),
            )
        }

        // Navy BriefingPanel
        val nextModule = demoModules.firstOrNull { !it.locked && it.status != "secured" }
        val ctaText = when {
            nextModule?.kind == "mission" -> "Open practice"
            nextModule != null -> "Continue: ${nextModule.code}"
            else -> "Review training"
        }
        BriefingPanel(
            kicker = "SECURITY BRIEFING",
            title = "Train your scam radar",
            description = "",
            ctaLabel = ctaText,
            shieldPercent = shieldPercent,
            onCtaClick = {
                if (nextModule?.kind == "mission") {
                    onOpenPractice()
                } else {
                    val slug = nextModule?.slug ?: demoModules.firstOrNull()?.slug
                    if (slug != null) onOpenLesson(slug)
                }
            },
        )

        AnimatedVisibility(visible = uiState.justUnlockedMission) {
            SecurityBanner(text = "MSN 02 unlocked: Hack your mates is ready!")
        }

        // Place the demo modules alongside the other lessons in Chapter 1.
        // Sequential unlock: only the first unfinished lesson is available; every lesson after it
        // stays locked until the previous lesson (not mission) is secured.
        var previousSecured = true
        learn.chapters.forEach { chapter ->
            val displayedChapter = if (chapter.number == 1) {
                val demoLessons = demoModules.filter { it.kind != "mission" }
                chapter.copy(
                    securedCount = chapter.securedCount + demoLessons.count { it.status == "secured" },
                    totalCount = chapter.totalCount + demoLessons.size,
                    modules = demoModules + chapter.modules,
                )
            } else chapter
            val gatedChapter = displayedChapter.copy(
                modules = displayedChapter.modules.map { module ->
                    val secured = module.status == "secured"
                    val gated = if (secured || previousSecured) module
                    else module.copy(
                        locked = true,
                        lockReason = module.lockReason ?: "Finish the previous lesson to unlock",
                    )
                    // The first unfinished lesson is the available one; later lessons wait for it.
                    // Missions never block the next lesson, so lesson 2 opens right after lesson 1.
                    if (module.kind != "mission") previousSecured = secured
                    gated
                },
            )
            CollapsibleChapterSection(
                chapter = gatedChapter,
                onOpenLesson = onOpenLesson,
                onOpenPractice = onOpenPractice,
                animateUnlock = uiState.justUnlockedMission,
            )
        }

        // Badges card with HexBadges
        val badges = learn?.badges.orEmpty()
        if (badges.isNotEmpty()) {
            OffsetShadowCard(borderColor = Line) {
                Text(
                    text = "BADGES",
                    style = MonoTextStyles.Kicker,
                    color = Teal,
                )
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    badges.forEach { badge ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            HexBadge(earned = badge.earned)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = badge.title,
                                    color = if (badge.earned) Navy else Muted,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                )
                                Text(
                                    text = badge.description,
                                    color = if (badge.earned) Teal else Muted,
                                    fontWeight = if (badge.earned) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 14.sp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatStripCell(
    label: String,
    value: String,
    showSpark: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 12.dp, vertical = 12.dp),
    ) {
        Text(
            text = label,
            style = MonoTextStyles.Pill,
            color = Muted,
        )
        Spacer(Modifier.height(4.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (showSpark) {
                SparkIcon(tint = Sun, size = 16.dp)
            }
            Text(
                text = value,
                color = Navy,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 22.sp,
            )
        }
    }
}

@Composable
private fun DashedVerticalDivider() {
    Box(
        modifier = Modifier
            .width(2.dp)
            .fillMaxHeight()
            .drawBehind {
                drawLine(
                    color = Line,
                    start = Offset(size.width / 2f, 8.dp.toPx()),
                    end = Offset(size.width / 2f, size.height - 8.dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
                )
            },
    )
}

@Composable
private fun ModuleGridCard(
    module: LearningModule,
    animateUnlock: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isSecured = module.status == "secured"
    val isNext = !module.locked && !isSecured
    val isMission = module.kind == "mission"

    val scale by animateFloatAsState(
        targetValue = if (animateUnlock) 1.04f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "missionUnlockScale",
    )

    val borderColor = when {
        isNext -> Ink
        isSecured -> Color(0xFFA9D6C9)
        else -> Line
    }
    val shadowColor = if (isNext) Coral else Ink
    val shadowOffset = if (isNext) 4.dp else 0.dp
    val iconBg = when {
        isSecured -> Teal
        isNext -> Sun
        else -> Paper
    }
    val iconTint = if (isSecured) White else Ink

    OffsetShadowCard(
        modifier = modifier.scale(scale),
        containerColor = if (isSecured) White else if (module.locked) Color(0xFFF8FAFA) else White,
        borderColor = borderColor,
        shadowColor = shadowColor,
        shadowOffset = shadowOffset,
        contentPadding = PaddingValues(14.dp),
        onClick = if (module.locked) null else onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = module.code,
                style = MonoTextStyles.Pill,
                color = Muted,
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (isMission) Navy else Stone)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = if (isMission) "MISSION" else "LESSON",
                    style = MonoTextStyles.Pill,
                    color = if (isMission) White else Muted,
                    fontSize = 11.sp,
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconBg)
                .border(2.dp, if (isSecured) Teal else Ink, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            when {
                module.locked -> LockIcon(tint = Muted, size = 20.dp)
                module.icon == "target" || isMission -> TargetIcon(tint = iconTint, size = 20.dp)
                module.icon == "phone" -> PhoneIcon(tint = iconTint, size = 20.dp)
                else -> MailIcon(tint = iconTint, size = 20.dp)
            }
        }

        Spacer(Modifier.height(10.dp))

        Text(
            text = module.title,
            color = if (module.locked) Muted else Navy,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 16.sp,
            lineHeight = 20.sp,
            minLines = 2,
        )

        Spacer(Modifier.height(10.dp))

        val (statusText, statusColor) = when {
            module.locked -> "LOCKED" to Muted
            isSecured -> (if (isMission) "DONE" else "SECURED") to Teal
            isMission -> "OPEN PRACTICE" to Coral
            else -> "START" to Coral
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (isSecured) CheckIcon(tint = Teal, size = 14.dp)
            Text(
                text = statusText,
                style = MonoTextStyles.Pill,
                color = statusColor,
            )
        }
    }
}

@Composable
private fun CollapsibleChapterSection(
    chapter: LearningChapter,
    onOpenLesson: (String) -> Unit,
    onOpenPractice: () -> Unit,
    animateUnlock: Boolean = false,
) {
    var expanded by remember { mutableStateOf(chapter.number == 1) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .drawBehind {
                    drawLine(
                        color = Ink,
                        start = Offset(0f, size.height),
                        end = Offset(size.width, size.height),
                        strokeWidth = 2.dp.toPx(),
                    )
                }
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(Navy)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(
                    text = "CH ${chapter.number.toString().padStart(2, '0')}",
                    style = MonoTextStyles.Pill,
                    color = White,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = chapter.title,
                    color = Navy,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp,
                )
                Text(
                    text = "${chapter.securedCount} / ${chapter.totalCount} secured",
                    style = MonoTextStyles.Pill,
                    color = Muted,
                )
            }
            ChevronIcon(tint = Ink, rotated = expanded, size = 18.dp)
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier.padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                chapter.modules.chunked(2).forEach { modules ->
                    Row(
                        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        modules.forEach { module ->
                            ModuleGridCard(
                                module = module,
                                animateUnlock = animateUnlock && module.kind == "mission" && !module.locked,
                                onClick = {
                                    if (!module.locked) {
                                        if (module.kind == "mission") onOpenPractice() else onOpenLesson(module.slug)
                                    }
                                },
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                        if (modules.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun PracticeTabContent(
    uiState: AppUiState,
    onSwitchGroup: (String) -> Unit,
    onOpenNewGroupDialog: () -> Unit,
    onOptInExercises: (String) -> Unit,
    onOpenAttack: (String) -> Unit,
    onOpenBites: (String) -> Unit,
    onSubmitReportCode: (String) -> Unit,
) {
    val context = LocalContext.current
    val practice = uiState.practiceData
    val groups = practice?.groups.orEmpty()
    val activeGroup = practice?.activeGroup ?: groups.firstOrNull()
    val members = practice?.members.orEmpty()
    val memberCount = activeGroup?.memberCount?.takeIf { it > 0 } ?: members.size
    val receivingCount = activeGroup?.receivingCount?.takeIf { it > 0 }
        ?: members.count { it.isReceivingExercises }
    var reportCode by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (!uiState.bannerMessage.isNullOrBlank()) {
            SecurityBanner(text = uiState.bannerMessage)
        }
        if (!uiState.errorMessage.isNullOrBlank()) {
            SecurityBanner(text = uiState.errorMessage, isError = true)
        }

        // Group switcher chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            groups.forEach { group ->
                val selected = group.id == activeGroup?.id
                Box(
                    modifier = Modifier
                        .then(
                            if (selected) {
                                Modifier.padding(end = 2.dp, bottom = 2.dp)
                                    .drawHardOffsetShadow(offset = 2.dp, cornerRadius = 8.dp, shadowColor = Ink)
                            } else {
                                Modifier
                            },
                        )
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) Navy else White)
                        .border(2.dp, if (selected) Ink else Line, RoundedCornerShape(8.dp))
                        .clickable { onSwitchGroup(group.id) }
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                ) {
                    Text(
                        text = group.name,
                        color = if (selected) White else Ink,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(White)
                    .drawBehind {
                        drawRoundRect(
                            color = Ink,
                            style = StrokeCompat.dashed(),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                        )
                    }
                    .clickable(onClick = onOpenNewGroupDialog)
                    .padding(horizontal = 14.dp, vertical = 9.dp),
            ) {
                Text(
                    text = "+ New group",
                    color = Muted,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                )
            }
        }

        if (activeGroup == null) {
            OffsetShadowCard(borderColor = Ink, shadowOffset = 3.dp) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(Sun)
                            .border(2.dp, Ink, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        UsersIcon(tint = Ink, size = 28.dp)
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("No group selected", color = Navy, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Create one or join with a code.",
                        color = Muted,
                        fontSize = 16.sp,
                    )
                    Spacer(Modifier.height(14.dp))
                    SecurityButton(
                        text = "Create or join group",
                        onClick = onOpenNewGroupDialog,
                    )
                }
            }
        } else {
            // Group Hero
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Navy)
                        .border(2.dp, Ink, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = activeGroup.name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "G",
                        color = Sun,
                        fontWeight = FontWeight.Black,
                        fontSize = 24.sp,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeGroup.name,
                        color = Navy,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 24.sp,
                    )
                    Text(
                        text = "$memberCount members · $receivingCount receiving",
                        color = Muted,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            if (activeGroup.description.isNotBlank()) {
                Text(
                    text = activeGroup.description,
                    color = Ink,
                    fontSize = 15.sp,
                    lineHeight = 21.sp,
                )
            }

            // Invite code box + Invite friends share sheet
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(White)
                    .drawBehind {
                        drawRoundRect(
                            color = Ink,
                            style = StrokeCompat.dashed(),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                        )
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "INVITE CODE",
                        style = MonoTextStyles.Pill,
                        color = Muted,
                    )
                    Text(
                        text = activeGroup.inviteCode,
                        style = MonoTextStyles.Code,
                        color = Navy,
                    )
                }
                SecurityButton(
                    text = "Invite friends",
                    onClick = {
                        val shareLink = "${uiState.baseUrl}/join/${activeGroup.inviteCode}"
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(
                                Intent.EXTRA_TEXT,
                                "Join my group ${activeGroup.name} on HackYourMates: $shareLink",
                            )
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Invite friends"))
                    },
                    compact = true,
                    variant = SecurityButtonVariant.Secondary,
                    leadingIcon = { ShareIcon(tint = Ink, size = 16.dp) },
                )
            }

            // Consent callout if not yet opted into exercises
            if (practice != null && !practice.effectiveCanReceiveExercises) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(SunSoft)
                        .border(2.dp, Ink, RoundedCornerShape(10.dp))
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "You're not receiving attacks",
                            color = Navy,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                        )
                    }
                    SecurityButton(
                        text = "Opt in",
                        onClick = { onOptInExercises(activeGroup.id) },
                        compact = true,
                    )
                }
            }

            // Coral Launch an attack CTA card (4dp Ink shadow)
            OffsetShadowCard(
                containerColor = Coral,
                borderColor = Ink,
                shadowColor = Ink,
                shadowOffset = 4.dp,
                onClick = { onOpenAttack(activeGroup.id) },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(White)
                            .border(2.dp, Ink, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        TargetIcon(tint = Coral, size = 24.dp)
                    }
                    Text(
                        text = "Launch an attack",
                        color = White,
                        fontWeight = FontWeight.Black,
                        fontSize = 22.sp,
                        modifier = Modifier.weight(1f),
                    )
                    ArrowRightIcon(tint = White, size = 20.dp)
                }
            }

            // The API filters results according to each member's visibility.
            val latestRows = latestVisibleAttack(practice?.attackLog.orEmpty())
            OffsetShadowCard(borderColor = Line) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TargetIcon(tint = Coral, size = 18.dp)
                    Text(
                        text = "Latest attack",
                        color = Navy,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 20.sp,
                    )
                    if (latestRows.firstOrNull()?.isTestRun == true) {
                        Text("· Test run", color = Muted, fontSize = 15.sp)
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (latestRows.isEmpty()) {
                    Text(
                        text = "No attacks yet.",
                        color = Muted,
                        fontSize = 16.sp,
                    )
                }
                if (members.isNotEmpty()) LatestAttackGraph(members, latestRows)
                val latest = latestRows.firstOrNull()
                if (latest != null && (latest.isLauncher || latest.launcherId == uiState.user?.id) && !latest.isTestRun) {
                    TextButton(onClick = { onOpenBites(latest.exerciseId) }) {
                        Text("View live bites", color = Teal, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                }
            }

            // Ranking card
            val ranking = practice?.ranking.orEmpty()
            OffsetShadowCard(borderColor = Line) {
                Text(
                    text = "Ranking",
                    color = Navy,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 20.sp,
                )
                Spacer(Modifier.height(10.dp))
                if (ranking.isEmpty()) {
                    Text("No points yet.", color = Muted, fontSize = 16.sp)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ranking.forEachIndexed { index, row ->
                            val isMe = row.isMe || (row.accountId == uiState.user?.id)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isMe) SunSoft else Color.Transparent)
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = "${index + 1}",
                                    style = MonoTextStyles.Kicker,
                                    color = if (index == 0) Coral else Muted,
                                    modifier = Modifier.width(22.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = row.name,
                                            color = Navy,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 17.sp,
                                        )
                                        if (isMe) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(Navy)
                                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                                            ) {
                                                Text(
                                                    text = "YOU",
                                                    style = MonoTextStyles.Pill,
                                                    color = White,
                                                    fontSize = 10.sp,
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = "${row.displaySpotted} spotted · ${row.launcherPoints} landed",
                                        color = Muted,
                                        fontSize = 14.sp,
                                    )
                                }
                                Text(
                                    text = "${row.displayPoints} pts",
                                    color = Navy,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 18.sp,
                                )
                            }
                        }
                    }
                }
            }

            // Got a suspicious email? Report code card
            OffsetShadowCard(
                containerColor = CoralSoft.copy(alpha = 0.45f),
                borderColor = Ink,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ShieldIcon(tint = Coral, size = 18.dp, checked = false)
                    Text(
                        text = "Got a suspicious email?",
                        color = Navy,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 20.sp,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Paste its report code for +1 point.",
                    color = Muted,
                    fontSize = 16.sp,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    SecurityTextField(
                        value = reportCode,
                        onValueChange = { reportCode = it.uppercase() },
                        label = "Report code",
                        placeholder = "RPT-1234",
                        monospace = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        modifier = Modifier.weight(1f),
                    )
                    SecurityButton(
                        text = "Report",
                        onClick = {
                            onSubmitReportCode(reportCode)
                            reportCode = ""
                        },
                        enabled = reportCode.isNotBlank() && !uiState.isLoading,
                        variant = SecurityButtonVariant.Attack,
                    )
                }
            }
        }
    }
}

internal fun latestVisibleAttack(rows: List<AttackLogRow>): List<AttackLogRow> {
    val latest = rows.maxByOrNull { it.createdAt } ?: return emptyList()
    return rows.filter { it.exerciseId == latest.exerciseId }
}

private fun attackOutcome(row: AttackLogRow): Pair<Color, String> = when {
    row.outcome == "clicked" -> Coral to "Phished"
    row.outcome == "reported" -> Teal to "Reported"
    row.deliveryStatus == "failed" -> ErrorText to "Failed"
    row.deliveryStatus == "scheduled" -> BlueBorder to "Scheduled"
    else -> Muted to "Waiting"
}

@Composable
private fun LatestAttackGraph(members: List<GroupMemberDto>, rows: List<AttackLogRow>) {
    // Keep former members in the graph if they appear in the visible attack.
    val participants = (members.map { it.id to it.name } + rows.flatMap {
        listOf(it.launcherId to it.launcherName, it.recipientId to it.recipientName)
    }).distinctBy { it.first }
    if (participants.isEmpty()) return
    val attack = rows.firstOrNull()

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Everything is derived from the available width so the graph never clips.
        val graphWidth = maxWidth
        val avatar = when {
            participants.size > 8 -> 34.dp
            participants.size > 5 -> 40.dp
            else -> 46.dp
        }
        val labelWidth = minOf(96.dp, graphWidth / 3.6f)
        val radius = ((graphWidth - labelWidth) / 2).coerceAtLeast(40.dp)
        val labelStack = 44.dp
        val centerX = graphWidth / 2
        val centerY = radius + avatar / 2 + 4.dp
        val graphHeight = centerY + radius + avatar / 2 + labelStack
        val positions = participants.indices.map { index ->
            val angle = -Math.PI / 2 + 2 * Math.PI * index / participants.size
            Pair(centerX + radius * cos(angle).toFloat(), centerY + radius * sin(angle).toFloat())
        }
        Box(Modifier.width(graphWidth).height(graphHeight)) {
            Canvas(Modifier.matchParentSize()) {
                val center = Offset(centerX.toPx(), centerY.toPx())
                drawCircle(Line, radius = radius.toPx(), center = center, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx()))
                val fromIndex = participants.indexOfFirst { it.first == attack?.launcherId }
                if (fromIndex >= 0) {
                    val from = Offset(positions[fromIndex].first.toPx(), positions[fromIndex].second.toPx())
                    val trim = avatar.toPx() / 2 + 2.dp.toPx()
                    rows.forEach { row ->
                        val toIndex = participants.indexOfFirst { it.first == row.recipientId }
                        if (toIndex >= 0 && toIndex != fromIndex) {
                            val to = Offset(positions[toIndex].first.toPx(), positions[toIndex].second.toPx())
                            val dx = to.x - from.x
                            val dy = to.y - from.y
                            val length = sqrt(dx * dx + dy * dy)
                            // Every arrow bows outward, away from the circle's centre.
                            val mid = Offset((from.x + to.x) / 2, (from.y + to.y) / 2)
                            var nx = -dy / length
                            var ny = dx / length
                            if ((mid.x - center.x) * nx + (mid.y - center.y) * ny < 0f) {
                                nx = -nx
                                ny = -ny
                            }
                            val bend = length * 0.22f
                            val control = Offset(mid.x + nx * bend, mid.y + ny * bend)
                            // Trim both ends along the curve's tangents so the arrow stops at the avatar edge.
                            fun unit(a: Offset, b: Offset): Offset {
                                val l = sqrt((b.x - a.x) * (b.x - a.x) + (b.y - a.y) * (b.y - a.y))
                                return Offset((b.x - a.x) / l, (b.y - a.y) / l)
                            }
                            val startDir = unit(from, control)
                            val endDir = unit(control, to)
                            val start = Offset(from.x + startDir.x * trim, from.y + startDir.y * trim)
                            val end = Offset(to.x - endDir.x * trim, to.y - endDir.y * trim)
                            val ux = endDir.x
                            val uy = endDir.y
                            val color = attackOutcome(row).first
                            val arrowLength = 10.dp.toPx()
                            val arrowWidth = 6.dp.toPx()
                            // Stop the stroke at the arrowhead's base so it doesn't poke through the tip.
                            val lineEnd = Offset(end.x - ux * arrowLength * 0.6f, end.y - uy * arrowLength * 0.6f)
                            drawPath(
                                Path().apply {
                                    moveTo(start.x, start.y)
                                    quadraticTo(control.x, control.y, lineEnd.x, lineEnd.y)
                                },
                                color,
                                style = androidx.compose.ui.graphics.drawscope.Stroke(
                                    width = 3.dp.toPx(),
                                    cap = StrokeCap.Round,
                                ),
                            )
                            val arrow = Path().apply {
                                moveTo(end.x, end.y)
                                lineTo(end.x - ux * arrowLength - uy * arrowWidth, end.y - uy * arrowLength + ux * arrowWidth)
                                lineTo(end.x - ux * arrowLength + uy * arrowWidth, end.y - uy * arrowLength - ux * arrowWidth)
                                close()
                            }
                            drawPath(arrow, color)
                        }
                    }
                }
            }
            participants.forEachIndexed { index, (id, name) ->
                val outcome = rows.firstOrNull { it.recipientId == id }
                val isAttacker = id == attack?.launcherId
                val color = if (isAttacker) Navy else outcome?.let { attackOutcome(it).first } ?: Line
                Column(
                    modifier = Modifier
                        .width(labelWidth)
                        .offset(x = positions[index].first - labelWidth / 2, y = positions[index].second - avatar / 2),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier.size(avatar).background(if (isAttacker || outcome != null) color else White, CircleShape).border(2.dp, color, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            name.trim().firstOrNull()?.uppercase() ?: "?",
                            color = if (isAttacker || outcome != null) White else Navy,
                            fontWeight = FontWeight.Bold,
                            fontSize = if (avatar < 40.dp) 15.sp else 18.sp,
                        )
                    }
                    Text(name, color = Navy, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    // The attacker is obvious from the outgoing arrows, so only targets get a status line.
                    val label = if (isAttacker) null else outcome?.let { attackOutcome(it).second }
                    if (label != null) Text(label, color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun AccountSettingsDialog(
    uiState: AppUiState,
    onRecordVoice: () -> Unit,
    onDeleteVoice: () -> Unit,
    onSetVideoConsent: (groupId: String, enabled: Boolean) -> Unit,
    onUploadAvatarPhoto: (android.net.Uri) -> Unit,
    onDeleteAvatar: () -> Unit,
    onOpenServerTools: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit,
) {
    val hasVoice = uiState.practiceData?.effectiveHasVoiceClone == true ||
        uiState.user?.hasVoiceClone == true
    val hasAvatar = uiState.practiceData?.effectiveHasAvatarClone == true ||
        uiState.user?.hasAvatarClone == true

    val videoGroup = uiState.practiceData?.activeGroup
    val videoOn = uiState.practiceData?.hasVideoConsent == true

    val context = androidx.compose.ui.platform.LocalContext.current
    var pendingCaptureUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val takePhotoLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.TakePicture(),
    ) { saved ->
        val uri = pendingCaptureUri
        if (saved && uri != null) {
            onUploadAvatarPhoto(uri)
        }
    }
    val pickPhotoLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            onUploadAvatarPhoto(uri)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = White,
        title = {
            Text("Security Desk Settings", color = Navy, fontWeight = FontWeight.ExtraBold)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Signed in as ${uiState.user?.name ?: "Member"} (${uiState.user?.email ?: ""})",
                    color = Ink,
                    fontSize = 14.sp,
                )
                HorizontalDivider(color = Line)
                Text(
                    text = "VOICE DATA & CLONE",
                    style = MonoTextStyles.Kicker,
                    color = Teal,
                )
                Text(
                    text = if (hasVoice) {
                        "Your voice clone is active for group-only practice calls."
                    } else {
                        "No active voice clone is stored on your account."
                    },
                    color = Muted,
                    fontSize = 13.sp,
                )
                SecurityButton(
                    text = if (hasVoice) "Re-record my voice" else "Record my voice",
                    onClick = onRecordVoice,
                    variant = SecurityButtonVariant.Primary,
                    compact = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                SecurityButton(
                    text = "Delete my voice",
                    onClick = onDeleteVoice,
                    variant = SecurityButtonVariant.Attack,
                    compact = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                HorizontalDivider(color = Line)
                Text(
                    text = "FACE PHOTO & AVATAR",
                    style = MonoTextStyles.Kicker,
                    color = Teal,
                )
                if (videoGroup != null) {
                    com.hackyourmates.app.ui.components.ConsentToggleCard(
                        title = "Use my face in ${videoGroup.name}",
                        description = "Allow practice video calls in this group to use your face and voice. Turn off anytime.",
                        checked = videoOn,
                        onCheckedChange = { onSetVideoConsent(videoGroup.id, it) },
                        icon = {
                            com.hackyourmates.app.ui.components.VideoIcon(
                                tint = if (videoOn) Teal else Ink,
                                size = 22.dp,
                            )
                        },
                        enabled = !uiState.isLoading,
                    )
                }
                Text(
                    text = when {
                        hasAvatar && videoOn -> "Your face photo is active for group-only video calls."
                        hasAvatar -> "A face photo is stored, but this group may not use it."
                        videoOn -> "No face photo stored yet. Take or upload one photo."
                        else -> "Turn on the choice above to add a face photo."
                    },
                    color = Muted,
                    fontSize = 13.sp,
                )
                SecurityButton(
                    text = if (hasAvatar) "Retake face photo" else "Take face photo",
                    onClick = {
                        val file = java.io.File(context.cacheDir, "face_capture_${System.currentTimeMillis()}.jpg")
                        val uri = androidx.core.content.FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            file,
                        )
                        pendingCaptureUri = uri
                        takePhotoLauncher.launch(uri)
                    },
                    enabled = videoOn && !uiState.isUploadingAvatar,
                    variant = SecurityButtonVariant.Primary,
                    compact = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                SecurityButton(
                    text = "Choose a photo",
                    onClick = { pickPhotoLauncher.launch("image/*") },
                    enabled = videoOn && !uiState.isUploadingAvatar,
                    variant = SecurityButtonVariant.Secondary,
                    compact = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (hasAvatar) {
                    SecurityButton(
                        text = "Delete face photo",
                        onClick = onDeleteAvatar,
                        variant = SecurityButtonVariant.Attack,
                        compact = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                HorizontalDivider(color = Line)
                SecurityButton(
                    text = "Server URL & Demo Tools",
                    onClick = onOpenServerTools,
                    variant = SecurityButtonVariant.Secondary,
                    compact = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                SecurityButton(
                    text = "Sign out",
                    onClick = onSignOut,
                    variant = SecurityButtonVariant.Secondary,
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
}

@Composable
private fun NewOrJoinGroupDialog(
    onCreateGroup: (String, String, String) -> Unit,
    onJoinGroup: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var groupName by remember { mutableStateOf("") }
    var groupDesc by remember { mutableStateOf("") }
    var joinCode by remember { mutableStateOf("") }
    var personalContext by remember { mutableStateOf("") }
    var contextStep by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = White,
        title = {
            Text(if (contextStep.isEmpty()) "Create or join a group" else "Your place in the group", color = Navy, fontWeight = FontWeight.ExtraBold)
        },
        text = {
            if (contextStep.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Tell us your role or why you are joining. This helps tailor practice messages for you.", color = Muted)
                    SecurityTextField(value = personalContext, onValueChange = { personalContext = it.take(500) }, label = "Your role or connection", placeholder = "e.g. grandma, student, colleague or friend", singleLine = false)
                    SecurityButton(text = if (contextStep == "create") "Create group" else "Join group", onClick = { if (contextStep == "create") onCreateGroup(groupName, groupDesc, personalContext) else onJoinGroup(joinCode, personalContext) }, enabled = personalContext.isNotBlank(), modifier = Modifier.fillMaxWidth())
                }
            } else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SecurityTextField(
                    value = groupName,
                    onValueChange = { groupName = it },
                    label = "New group name",
                    placeholder = "Study buddies",
                )
                Surface(
                    color = Navy.copy(alpha = 0.06f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.5.dp, Navy.copy(alpha = 0.25f)),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "What is your group about?",
                            color = Navy,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                        )
                        Text(
                            text = "This description shapes every practice email: it is used to write a tailored phishing message that fits your group's world (like your uni, club, or team).",
                            color = Muted,
                            fontSize = 14.sp,
                            lineHeight = 19.sp,
                        )
                        Spacer(Modifier.height(4.dp))
                        SecurityTextField(
                            value = groupDesc,
                            onValueChange = { groupDesc = it },
                            label = "Group description",
                            placeholder = "e.g. Uni crew from TUM: exams, Moodle, tutor groups, campus jobs",
                            hint = "The more specific, the more realistic the email. Optional.",
                            singleLine = false,
                        )
                    }
                }
                SecurityButton(
                    text = "Create group",
                    onClick = { contextStep = "create" },
                    enabled = groupName.isNotBlank(),
                    compact = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                HorizontalDivider(color = Line)
                SecurityTextField(
                    value = joinCode,
                    onValueChange = { joinCode = it.uppercase() },
                    label = "Or join with invite code",
                    placeholder = "UNICREW",
                    monospace = true,
                )
                SecurityButton(
                    text = "Join group",
                    onClick = { if (joinCode.trim().equals("UNICREW", ignoreCase = true)) onJoinGroup(joinCode, "") else contextStep = "join" },
                    enabled = joinCode.isNotBlank(),
                    variant = SecurityButtonVariant.Secondary,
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
}

private object StrokeCompat {
    fun dashed() = androidx.compose.ui.graphics.drawscope.Stroke(
        width = 4f,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
    )
}
