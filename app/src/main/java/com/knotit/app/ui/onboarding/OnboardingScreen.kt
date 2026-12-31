package com.knotit.app.ui.onboarding

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.knotit.app.core.theme.KnotPalette
import com.knotit.app.core.theme.KnotTheme
import com.knotit.app.data.local.UserPreferences
import kotlinx.coroutines.launch

/**
 * Serene, Oriental Xuan-paper 3-page first-launch onboarding experience.
 */
@Composable
fun OnboardingScreen(
    initialDisplayName: String = "",
    onComplete: (nickname: String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = KnotTheme.colors
    val typography = KnotTheme.typography
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val imeVisible = WindowInsets.ime.getBottom(density) > 0
    val pagerState = rememberPagerState(pageCount = { 3 })
    var nickname by rememberSaveable {
        mutableStateOf(
            if (initialDisplayName == UserPreferences.DEFAULT_DISPLAY_NAME) "" else initialDisplayName
        )
    }

    LaunchedEffect(pagerState.currentPage) {
        if (pagerState.currentPage != 2) {
            focusManager.clearFocus()
        }
    }

    val finishOnboarding = {
        focusManager.clearFocus()
        onComplete(nickname.trim().takeIf { it.isNotEmpty() })
    }

    val topBarVerticalPadding by animateDpAsState(
        targetValue = if (imeVisible) 4.dp else 14.dp,
        label = "onboarding_top_bar_pad",
    )
    val topBarPlaceholderHeight by animateDpAsState(
        targetValue = if (imeVisible) 8.dp else 30.dp,
        label = "onboarding_top_spacer_h",
    )
    val bottomTopPadding by animateDpAsState(
        targetValue = if (imeVisible) 8.dp else 12.dp,
        label = "onboarding_bottom_top_pad",
    )
    val bottomBottomPadding by animateDpAsState(
        targetValue = if (imeVisible) 14.dp else 28.dp,
        label = "onboarding_bottom_bottom_pad",
    )
    val bottomSectionSpacing by animateDpAsState(
        targetValue = if (imeVisible) 12.dp else 22.dp,
        label = "onboarding_bottom_spacing",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to colors.bgHeroTop,
                        0.42f to colors.bgPrimary,
                        1.0f to colors.bgPrimary,
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top bar with subtle "跳过" action
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = topBarVerticalPadding),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (pagerState.currentPage < 2) {
                    Text(
                        text = "跳过",
                        style = typography.bodySmall.copy(fontSize = 13.sp),
                        color = colors.textMuted,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = finishOnboarding)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                } else {
                    Spacer(Modifier.height(topBarPlaceholderHeight))
                }
            }

            // 3-page swipeable content
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) { page ->
                when (page) {
                    0 -> OnboardingPagePhilosophy()
                    1 -> OnboardingPageFeatures()
                    else -> OnboardingPagePrivacyAndName(
                        nickname = nickname,
                        onNicknameChange = { nickname = it },
                        imeVisible = imeVisible,
                    )
                }
            }

            // Bottom indicator dots + primary CTA
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp)
                    .padding(top = bottomTopPadding, bottom = bottomBottomPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(bottomSectionSpacing),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(3) { index ->
                        val selected = pagerState.currentPage == index
                        val dotWidth by animateDpAsState(
                            targetValue = if (selected) 22.dp else 7.dp,
                            label = "onboarding_dot_width",
                        )
                        Box(
                            modifier = Modifier
                                .height(7.dp)
                                .width(dotWidth)
                                .clip(CircleShape)
                                .background(
                                    if (selected) colors.sealRed
                                    else colors.textPrimary.copy(alpha = 0.16f)
                                )
                        )
                    }
                }

                val isLastPage = pagerState.currentPage == 2
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(RoundedCornerShape(25.dp))
                        .background(if (isLastPage) colors.sealRed else colors.textPrimary)
                        .clickable {
                            if (isLastPage) {
                                finishOnboarding()
                            } else {
                                scope.launch {
                                    pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (isLastPage) "开始结绳" else "下一步",
                        style = typography.sectionTitle.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.8.sp,
                        ),
                        color = if (isLastPage) Color(0xFFFAF8F2) else colors.bgPrimary,
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingPagePhilosophy() {
    val colors = KnotTheme.colors
    val typography = KnotTheme.typography
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 32.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        KnotBrandLogo(size = 96.dp)
        Spacer(Modifier.height(32.dp))
        Text(
            text = "结绳记 · 记岁时流转",
            style = typography.heroGreeting.copy(fontSize = 24.sp),
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = "古人结绳记事，大事大结，小事小结。\n不追赶连续打卡，也不必为中断焦虑，\n只静静留住生活里每一次真实的发生。",
            style = typography.heroNarrative.copy(lineHeight = 27.sp),
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(28.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OnboardingTag("无打卡焦虑")
            OnboardingTag("岁时麻绳")
            OnboardingTag("东方矿彩")
        }
    }
}

@Composable
private fun OnboardingPageFeatures() {
    val colors = KnotTheme.colors
    val typography = KnotTheme.typography
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 32.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        RopeIllustrationCard()
        Spacer(Modifier.height(32.dp))
        Text(
            text = "一触系结 · 多维回望",
            style = typography.heroGreeting.copy(fontSize = 24.sp),
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = "一触即可系结，支持细分子项与四类轻盈节律。\n在周绳、月折绳与年珠阵之间自在切换，\n回望每一段日子的疏密与冷暖。",
            style = typography.heroNarrative.copy(lineHeight = 27.sp),
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OnboardingTag("子项归类")
            OnboardingTag("四种节律")
            OnboardingTag("周 · 月 · 年")
        }
    }
}

@Composable
private fun OnboardingPagePrivacyAndName(
    nickname: String,
    onNicknameChange: (String) -> Unit,
    imeVisible: Boolean,
) {
    val colors = KnotTheme.colors
    val typography = KnotTheme.typography
    val focusManager = LocalFocusManager.current
    val scrollState = rememberScrollState()

    val titleSubtitleGap by animateDpAsState(
        targetValue = if (imeVisible) 8.dp else 12.dp,
        label = "onboarding_p3_title_gap",
    )
    val subtitleInputGap by animateDpAsState(
        targetValue = if (imeVisible) 18.dp else 28.dp,
        label = "onboarding_p3_input_gap",
    )

    LaunchedEffect(imeVisible) {
        if (imeVisible) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 32.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AnimatedVisibility(
            visible = !imeVisible,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                PrivacyIllustrationCard()
                Spacer(Modifier.height(28.dp))
            }
        }
        Text(
            text = "本地优先 · 数据自主",
            style = typography.heroGreeting.copy(fontSize = 24.sp),
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(titleSubtitleGap))
        Text(
            text = "所有记录默认安放于本机，离线亦可用。\n按需开启云端同步与桌面小组件，\n数据始终归你所有。",
            style = typography.heroNarrative.copy(lineHeight = 26.sp),
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(subtitleInputGap))

        // Optional serene nickname input
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "如何称呼你（可选）",
                style = typography.caption.copy(fontSize = 12.sp),
                color = colors.textMuted,
                modifier = Modifier.padding(start = 4.dp),
            )
            BasicTextField(
                value = nickname,
                onValueChange = { if (it.length <= 20) onNicknameChange(it) },
                singleLine = true,
                textStyle = typography.body.copy(color = colors.textPrimary, fontSize = 15.sp),
                cursorBrush = SolidColor(colors.sealRed),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
                decorationBox = { inner ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.surfaceCard)
                            .border(
                                width = 0.8.dp,
                                color = colors.ropeBase.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(16.dp),
                            )
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (nickname.isEmpty()) {
                            Text(
                                text = "例如：旅人、阿青…（留空默认「旅人」）",
                                style = typography.body.copy(fontSize = 14.sp),
                                color = colors.textMuted,
                                maxLines = 1,
                            )
                        }
                        inner()
                    }
                },
            )
        }
    }
}

@Composable
private fun OnboardingTag(text: String) {
    val colors = KnotTheme.colors
    Box(
        modifier = Modifier
            .height(30.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(colors.textPrimary.copy(alpha = 0.05f))
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = KnotTheme.typography.bodySmall,
            color = colors.textSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun RopeIllustrationCard() {
    val colors = KnotTheme.colors
    val c1 = KnotPalette.colorFor("01", colors.isDark)
    val c2 = KnotPalette.colorFor("02", colors.isDark)
    val c3 = KnotPalette.colorFor("03", colors.isDark)
    val c4 = KnotPalette.colorFor("05", colors.isDark)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(128.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(colors.surfaceCard)
            .border(0.6.dp, colors.cardHairline, RoundedCornerShape(22.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(88.dp)
                .padding(horizontal = 24.dp),
        ) {
            val w = size.width
            val h = size.height
            val y1 = h * 0.30f
            val y2 = h * 0.72f

            // Gentle meandering hemp rope across two rows
            val ropePath = Path().apply {
                moveTo(8.dp.toPx(), y1)
                lineTo(w - 18.dp.toPx(), y1)
                cubicTo(w, y1, w, y2, w - 18.dp.toPx(), y2)
                lineTo(14.dp.toPx(), y2)
            }
            drawPath(
                path = ropePath,
                color = colors.ropeBase,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )

            // Mineral-dyed knots along the rope
            val knots = listOf(
                Triple(w * 0.16f, y1, c1),
                Triple(w * 0.44f, y1, c2),
                Triple(w * 0.76f, y1, c3),
                Triple(w * 0.62f, y2, c4),
                Triple(w * 0.28f, y2, c1),
            )
            knots.forEach { (kx, ky, kColor) ->
                drawCircle(color = colors.surfaceCard, radius = 9.5.dp.toPx(), center = Offset(kx, ky))
                drawCircle(color = kColor, radius = 7.dp.toPx(), center = Offset(kx, ky))
                drawCircle(
                    color = colors.surfaceCard.copy(alpha = 0.75f),
                    radius = 2.2.dp.toPx(),
                    center = Offset(kx, ky),
                )
            }
        }
    }
}

@Composable
private fun PrivacyIllustrationCard() {
    val colors = KnotTheme.colors
    val ochre = colors.sealRed
    val bamboo = KnotPalette.colorFor("02", colors.isDark)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(118.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(colors.surfaceCard)
            .border(0.6.dp, colors.cardHairline, RoundedCornerShape(22.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .size(width = 210.dp, height = 76.dp),
        ) {
            val w = size.width
            val h = size.height
            val cy = h * 0.5f

            // Connecting hemp thread
            drawLine(
                color = colors.ropeBase,
                start = Offset(w * 0.22f, cy),
                end = Offset(w * 0.78f, cy),
                strokeWidth = 2.2.dp.toPx(),
                cap = StrokeCap.Round,
            )

            // Left: Local device / scroll card
            drawRoundRect(
                color = colors.surfaceSheet,
                topLeft = Offset(w * 0.06f, cy - 22.dp.toPx()),
                size = Size(44.dp.toPx(), 44.dp.toPx()),
                cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
            )
            drawRoundRect(
                color = ochre.copy(alpha = 0.55f),
                topLeft = Offset(w * 0.06f, cy - 22.dp.toPx()),
                size = Size(44.dp.toPx(), 44.dp.toPx()),
                cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                style = Stroke(width = 1.4.dp.toPx()),
            )
            drawCircle(
                color = ochre,
                radius = 5.5.dp.toPx(),
                center = Offset(w * 0.06f + 22.dp.toPx(), cy),
            )

            // Center: Seal node
            drawCircle(color = colors.surfaceCard, radius = 12.dp.toPx(), center = Offset(w * 0.5f, cy))
            drawCircle(color = bamboo, radius = 8.dp.toPx(), center = Offset(w * 0.5f, cy))
            drawCircle(color = colors.surfaceSheet, radius = 2.5.dp.toPx(), center = Offset(w * 0.5f, cy))

            // Right: Desktop widget grid motif
            val rx = w * 0.94f - 44.dp.toPx()
            drawRoundRect(
                color = colors.surfaceSheet,
                topLeft = Offset(rx, cy - 22.dp.toPx()),
                size = Size(44.dp.toPx(), 44.dp.toPx()),
                cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
            )
            drawRoundRect(
                color = colors.ropeBase.copy(alpha = 0.7f),
                topLeft = Offset(rx, cy - 22.dp.toPx()),
                size = Size(44.dp.toPx(), 44.dp.toPx()),
                cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                style = Stroke(width = 1.2.dp.toPx()),
            )
            val dotOffsets = listOf(
                Offset(rx + 14.dp.toPx(), cy - 6.dp.toPx()),
                Offset(rx + 22.dp.toPx(), cy - 6.dp.toPx()),
                Offset(rx + 30.dp.toPx(), cy - 6.dp.toPx()),
                Offset(rx + 14.dp.toPx(), cy + 6.dp.toPx()),
                Offset(rx + 22.dp.toPx(), cy + 6.dp.toPx()),
                Offset(rx + 30.dp.toPx(), cy + 6.dp.toPx()),
            )
            dotOffsets.forEachIndexed { idx, pt ->
                drawCircle(
                    color = if (idx % 2 == 0) ochre.copy(alpha = 0.85f) else colors.ropeBase,
                    radius = 2.6.dp.toPx(),
                    center = pt,
                )
            }
        }
    }
}
