package com.hackyourmates.app.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hackyourmates.app.data.AttackLogRow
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

@Composable
fun MainTabsScreen(
    uiState: AppUiState,
    onSelectTab: (MainTab) -> Unit,
    onOpenLesson: (String) -> Unit,
    onOpenAttack: (groupId: String) -> Unit,
    onSwitchGroup: (String) -> Unit,
    onCreateGroup: (name: String, desc: String) -> Unit,
    onJoinGroupByCode: (code: String) -> Unit,
    onOptInExercises: (groupId: String) -> Unit,
    onOpenBites: (exerciseId: String) -> Unit,
    onSubmitReportCode: (String) -> Unit,
    onRecordVoice: () -> Unit,
    onDeleteVoice: () -> Unit,
    onUploadAvatarVideo: (android.net.Uri) -> Unit,
    onDeleteAvatar: () -> Unit,
    onSignOut: () -> Unit,
    onClearUnlockBanner: () -> Unit,
    onUpdateBaseUrl: (String) -> Unit,
    onCheckHealth: () -> Unit,
    onDemoReset: (String) -> Unit,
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
                        onOpenAttack = {
                            val gid = uiState.activeGroupId ?: uiState.practiceData?.activeGroup?.id ?: ""
                            onOpenAttack(gid)
                        },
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
            onUploadAvatarVideo = { uri ->
                onUploadAvatarVideo(uri)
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
            onCreateGroup = { name, desc ->
                onCreateGroup(name, desc)
                showNewGroupDialog = false
            },
            onJoinGroup = { code ->
                onJoinGroupByCode(code)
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
    onOpenAttack: () -> Unit,
    onClearUnlockBanner: () -> Unit,
) {
    val learn = uiState.learnData
    val demoModules = learn?.demoPath?.takeIf { it.isNotEmpty() } ?: defaultFallbackDemoModules()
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
            nextModule?.kind == "mission" -> "Launch hack"
            nextModule != null -> "Continue: ${nextModule.code}"
            else -> "Review training"
        }
        BriefingPanel(
            kicker = "SECURITY BRIEFING",
            title = "Train your scam radar",
            description = "Complete short training modules to unlock group simulations and build your shield strength.",
            ctaLabel = ctaText,
            shieldPercent = shieldPercent,
            onCtaClick = {
                if (nextModule?.kind == "mission") {
                    onOpenAttack()
                } else {
                    val slug = nextModule?.slug ?: demoModules.first().slug
                    onOpenLesson(slug)
                }
            },
        )

        AnimatedVisibility(visible = uiState.justUnlockedMission) {
            SecurityBanner(text = "MSN 02 unlocked: Hack your mates is ready!")
        }

        // Demo Path 2-column grid
        Text(
            text = "DEMO TRAINING PATH",
            style = MonoTextStyles.Kicker,
            color = Teal,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            demoModules.take(2).forEach { module ->
                ModuleGridCard(
                    module = module,
                    animateUnlock = uiState.justUnlockedMission && module.kind == "mission" && !module.locked,
                    onClick = {
                        if (!module.locked) {
                            if (module.kind == "mission") onOpenAttack() else onOpenLesson(module.slug)
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (demoModules.size > 2) {
            demoModules.drop(2).chunked(2).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    rowItems.forEach { module ->
                        ModuleGridCard(
                            module = module,
                            animateUnlock = false,
                            onClick = {
                                if (!module.locked) {
                                    if (module.kind == "mission") onOpenAttack() else onOpenLesson(module.slug)
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        // Collapsible Chapters
        val chapters = learn?.chapters.orEmpty()
        chapters.forEach { chapter ->
            CollapsibleChapterSection(
                chapter = chapter,
                onOpenLesson = onOpenLesson,
                onOpenAttack = onOpenAttack,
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
                                    fontSize = 14.sp,
                                )
                                Text(
                                    text = badge.description,
                                    color = if (badge.earned) Teal else Muted,
                                    fontWeight = if (badge.earned) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 12.sp,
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
                fontSize = 20.sp,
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
                    fontSize = 10.sp,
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
            fontSize = 14.sp,
            lineHeight = 18.sp,
            minLines = 2,
        )

        Spacer(Modifier.height(10.dp))

        val (statusText, statusColor) = when {
            module.locked -> "LOCKED" to Muted
            isSecured -> "SECURED" to Teal
            isMission -> "LAUNCH HACK" to Coral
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
    onOpenAttack: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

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
                    fontSize = 16.sp,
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
                chapter.modules.forEach { mod ->
                    OffsetShadowCard(
                        borderColor = if (mod.status == "secured") Teal else Line,
                        contentPadding = PaddingValues(14.dp),
                        onClick = if (mod.locked) null else {
                            { if (mod.kind == "mission") onOpenAttack() else onOpenLesson(mod.slug) }
                        },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(mod.code, style = MonoTextStyles.Pill, color = Muted)
                                Text(mod.title, color = Navy, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            }
                            StatusPill(
                                label = when {
                                    mod.locked -> "LOCKED"
                                    mod.status == "secured" -> "SECURED"
                                    else -> "OPEN"
                                },
                                kind = when {
                                    mod.locked -> StatusPillKind.Waiting
                                    mod.status == "secured" -> StatusPillKind.Spotted
                                    else -> StatusPillKind.Scheduled
                                },
                            )
                        }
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
    var showAllLogRows by remember { mutableStateOf(false) }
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
                        fontSize = 14.sp,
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
                    fontSize = 14.sp,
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
                        text = "Create a group or join with an invite code to practice with friends.",
                        color = Muted,
                        fontSize = 14.sp,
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
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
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
                            text = "You are not receiving practice attacks",
                            color = Navy,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                        )
                        Text(
                            text = "Opt in so friends in ${activeGroup.name} can include you in drills.",
                            color = SunDarkText,
                            fontSize = 12.sp,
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Launch an attack",
                            color = White,
                            fontWeight = FontWeight.Black,
                            fontSize = 20.sp,
                        )
                        Text(
                            text = "Pick a bait, choose consenting friends, and watch the bites.",
                            color = AttackSubtext,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                        )
                    }
                    ArrowRightIcon(tint = White, size = 20.dp)
                }
            }

            // Attack Log card
            val logRows = practice?.attackLog.orEmpty()
            OffsetShadowCard(borderColor = Line) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TargetIcon(tint = Coral, size = 18.dp)
                    Text(
                        text = "Attack log",
                        color = Navy,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 18.sp,
                    )
                }
                Spacer(Modifier.height(6.dp))
                val hooked = logRows.count { it.outcome == "clicked" }
                val spotted = logRows.count { it.outcome == "reported" }
                Text(
                    text = "$hooked took the bait · $spotted spotted it",
                    color = Muted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(12.dp))

                if (logRows.isEmpty()) {
                    Text(
                        text = "No attacks logged yet in ${activeGroup.name}. Launch one above to test your group.",
                        color = Muted,
                        fontSize = 14.sp,
                    )
                } else {
                    val visibleRows = if (showAllLogRows) logRows else logRows.take(6)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        visibleRows.forEach { row ->
                            val isLauncher = row.isLauncher || (row.launcherId == uiState.user?.id)
                            AttackLogItem(
                                row = row,
                                isLauncher = isLauncher,
                                onClick = if (isLauncher && !row.isTestRun) {
                                    { onOpenBites(row.exerciseId) }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                    if (logRows.size > 6) {
                        Spacer(Modifier.height(8.dp))
                        TextButton(onClick = { showAllLogRows = !showAllLogRows }) {
                            Text(
                                text = if (showAllLogRows) "Show fewer" else "Show more (${logRows.size - 6} older)",
                                color = Teal,
                                fontWeight = FontWeight.Bold,
                            )
                        }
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
                    fontSize = 18.sp,
                )
                Spacer(Modifier.height(10.dp))
                if (ranking.isEmpty()) {
                    Text("No points recorded yet.", color = Muted, fontSize = 14.sp)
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
                                            fontSize = 15.sp,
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
                                        fontSize = 12.sp,
                                    )
                                }
                                Text(
                                    text = "${row.displayXp} XP",
                                    color = Navy,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 16.sp,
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
                        fontSize = 17.sp,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Paste the exercise report code from the footer before opening any link to score +1 spotting point.",
                    color = Muted,
                    fontSize = 13.sp,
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

@Composable
private fun AttackLogItem(
    row: AttackLogRow,
    isLauncher: Boolean,
    onClick: (() -> Unit)?,
) {
    val stateBarColor = when (row.outcome) {
        "clicked" -> Coral
        "reported" -> Teal
        "scheduled" -> BlueBorder
        "failed" -> Color(0xFFE5A397)
        else -> Color(0xFFB9C1BD)
    }
    val (pillLabel, pillKind) = when {
        row.isTestRun -> "TEST RUN" to StatusPillKind.Test
        row.outcome == "clicked" -> "TOOK THE BAIT" to StatusPillKind.Hooked
        row.outcome == "reported" -> "SPOTTED IT" to StatusPillKind.Spotted
        row.deliveryStatus == "failed" -> "FAILED" to StatusPillKind.Failed
        row.deliveryStatus == "scheduled" -> "SCHEDULED" to StatusPillKind.Scheduled
        else -> "WAITING" to StatusPillKind.Waiting
    }
    val timeLabel = row.timeAgo.ifBlank {
        if (row.createdAt > 0L) {
            val mins = ((System.currentTimeMillis() - row.createdAt) / 60_000L).coerceAtLeast(0L)
            when {
                mins < 1L -> "just now"
                mins < 60L -> "${mins}m ago"
                else -> "${mins / 60L}h ago"
            }
        } else {
            "just now"
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(White)
            .border(2.dp, Line, RoundedCornerShape(8.dp))
            .drawBehind {
                drawRect(
                    color = stateBarColor,
                    topLeft = Offset.Zero,
                    size = androidx.compose.ui.geometry.Size(6.dp.toPx(), size.height),
                )
            }
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = row.launcherName,
                    color = Navy,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                ArrowRightIcon(tint = Muted, size = 14.dp)
                Text(
                    text = row.recipientName,
                    color = Navy,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isLauncher && !row.isTestRun) {
                Text(
                    text = "Tap for live bites",
                    style = MonoTextStyles.Pill,
                    color = Teal,
                    fontSize = 10.sp,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            StatusPill(label = pillLabel, kind = pillKind)
            Spacer(Modifier.height(2.dp))
            Text(
                text = timeLabel,
                style = MonoTextStyles.Timestamp,
                color = Muted,
                fontSize = 11.sp,
            )
        }
    }
}

@Composable
private fun AccountSettingsDialog(
    uiState: AppUiState,
    onRecordVoice: () -> Unit,
    onDeleteVoice: () -> Unit,
    onUploadAvatarVideo: (android.net.Uri) -> Unit,
    onDeleteAvatar: () -> Unit,
    onOpenServerTools: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit,
) {
    val hasVoice = uiState.practiceData?.effectiveHasVoiceClone == true ||
        uiState.user?.hasVoiceClone == true
    val hasAvatar = uiState.practiceData?.effectiveHasAvatarClone == true ||
        uiState.user?.hasAvatarClone == true

    val context = androidx.compose.ui.platform.LocalContext.current
    var pendingCaptureUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val captureVideoLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.CaptureVideo(),
    ) { saved ->
        val uri = pendingCaptureUri
        if (saved && uri != null) {
            onUploadAvatarVideo(uri)
        }
    }
    val pickVideoLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            onUploadAvatarVideo(uri)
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
                    text = "FACE VIDEO & AVATAR",
                    style = MonoTextStyles.Kicker,
                    color = Teal,
                )
                Text(
                    text = if (hasAvatar) {
                        "Your face video sample is active for group-only video calls."
                    } else {
                        "No face video sample stored yet. Record or upload a 10s clip."
                    },
                    color = Muted,
                    fontSize = 13.sp,
                )
                SecurityButton(
                    text = if (hasAvatar) "Re-record face video" else "Record face video",
                    onClick = {
                        val file = java.io.File(context.cacheDir, "face_capture_${System.currentTimeMillis()}.mp4")
                        val uri = androidx.core.content.FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            file,
                        )
                        pendingCaptureUri = uri
                        captureVideoLauncher.launch(uri)
                    },
                    variant = SecurityButtonVariant.Primary,
                    compact = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                SecurityButton(
                    text = "Choose video file",
                    onClick = { pickVideoLauncher.launch("video/*") },
                    variant = SecurityButtonVariant.Secondary,
                    compact = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (hasAvatar) {
                    SecurityButton(
                        text = "Delete face video",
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
    onCreateGroup: (String, String) -> Unit,
    onJoinGroup: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var groupName by remember { mutableStateOf("") }
    var groupDesc by remember { mutableStateOf("") }
    var joinCode by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = White,
        title = {
            Text("Create or join a group", color = Navy, fontWeight = FontWeight.ExtraBold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SecurityTextField(
                    value = groupName,
                    onValueChange = { groupName = it },
                    label = "New group name",
                    placeholder = "Study buddies",
                )
                SecurityTextField(
                    value = groupDesc,
                    onValueChange = { groupDesc = it },
                    label = "Description (optional)",
                    placeholder = "Spotting uni scams together",
                )
                SecurityButton(
                    text = "Create group",
                    onClick = { onCreateGroup(groupName, groupDesc) },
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
                    onClick = { onJoinGroup(joinCode) },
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

private fun defaultFallbackDemoModules(): List<LearningModule> = listOf(
    LearningModule(
        slug = "mod-01-spot-phishing",
        code = "MOD 01",
        title = "Spot the phishing email",
        kind = "lesson",
        icon = "mail",
        status = "not_started",
        locked = false,
        content = listOf(
            "Scammers borrow a familiar university name and create urgency so you tap before checking.",
            "Always inspect the sender domain and hover or hold the link before logging in.",
        ),
    ),
    LearningModule(
        slug = "msn-02-hack-mates",
        code = "MSN 02",
        title = "Hack your mates",
        kind = "mission",
        icon = "target",
        status = "not_started",
        locked = true,
        lockReason = "Secure MOD 01 first",
    ),
)
