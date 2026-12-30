package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.i18n.LocalAppStrings
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

@Composable
fun EditorialTabBackdrop(
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.secondary,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0.0f to accentColor.copy(alpha = 0.09f),
                    0.26f to MaterialTheme.colorScheme.primary.copy(alpha = 0.04f),
                    0.50f to Color.Transparent
                )
            ),
        contentAlignment = Alignment.TopCenter,
        content = content
    )
}

@Composable
fun EditorialIconActionButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isActive: Boolean = false,
    isLoading: Boolean = false,
    enabled: Boolean = true
) {
    Surface(
        onClick = onClick,
        enabled = enabled && !isLoading,
        shape = CircleShape,
        color = if (isActive) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            1.dp,
            if (isActive) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            }
        ),
        modifier = modifier.size(48.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = if (isActive) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = if (isActive) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}

@Composable
fun EditorialSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.secondary,
    badgeText: String? = null,
    subtitle: String? = null,
    trailingText: String? = null
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(20.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(accentColor)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.2).sp
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!badgeText.isNullOrBlank()) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = accentColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = badgeText.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                letterSpacing = 0.6.sp
                            ),
                            color = accentColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            if (!trailingText.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = trailingText,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                )
            }
        }
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 14.dp)
            )
        }
    }
}

data class EditorialSegmentItem(
    val key: String,
    val label: String,
    val icon: ImageVector? = null,
    val weight: Float = 1f,
    val testTag: String? = null
)

@Composable
fun EditorialSegmentedBar(
    options: List<EditorialSegmentItem>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    activeContainerColor: Color = MaterialTheme.colorScheme.secondary,
    activeContentColor: Color = MaterialTheme.colorScheme.onSecondary
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEach { option ->
                val isSelected = option.key == selectedKey
                val bgColor by animateColorAsState(
                    targetValue = if (isSelected) activeContainerColor else Color.Transparent,
                    animationSpec = spring(),
                    label = "editorial_seg_bg"
                )
                val fgColor by animateColorAsState(
                    targetValue = if (isSelected) activeContentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = spring(),
                    label = "editorial_seg_fg"
                )
                Surface(
                    onClick = { onSelect(option.key) },
                    shape = RoundedCornerShape(12.dp),
                    color = bgColor,
                    modifier = Modifier
                        .weight(option.weight)
                        .defaultMinSize(minHeight = 48.dp)
                        .let { mod -> option.testTag?.let { mod.testTag(it) } ?: mod }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (option.icon != null) {
                            Icon(
                                imageVector = option.icon,
                                contentDescription = null,
                                tint = fgColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                        }
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = fgColor,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Suppress("UNUSED_PARAMETER")
@Composable
fun EditorialCycleTitle(
    modifierText: String,
    mainTitle: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    alignRight: Boolean = true,
    compact: Boolean = false,
    cycleCount: Int = 0,
    activeCycleIndex: Int = 0,
    onClick: (() -> Unit)? = null,
    cycleKey: String = "$modifierText|$mainTitle",
    switchContentDescription: String? = null,
    titleTestTag: String? = null
) {
    val haptic = LocalHapticFeedback.current
    val minRowHeight = if (compact) 48.dp else 58.dp

    val baseColumnModifier = Modifier
        .defaultMinSize(minHeight = minRowHeight)
        .clip(RoundedCornerShape(12.dp))
        .let { m ->
            if (onClick != null) {
                m.clickable(
                    role = Role.Button,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClick()
                    }
                )
            } else {
                m
            }
        }
        .let { m ->
            if (!switchContentDescription.isNullOrBlank()) {
                m.semantics { contentDescription = "$modifierText $mainTitle, $switchContentDescription" }
            } else {
                m
            }
        }
        .let { m -> titleTestTag?.let { m.testTag(it) } ?: m }
        .padding(horizontal = 2.dp, vertical = 2.dp)

    Box(
        modifier = modifier.defaultMinSize(minHeight = minRowHeight),
        contentAlignment = if (alignRight) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Column(
            modifier = baseColumnModifier,
            horizontalAlignment = if (alignRight) Alignment.End else Alignment.Start,
            verticalArrangement = Arrangement.Center
        ) {
            AnimatedContent(
                targetState = Triple(cycleKey, modifierText, mainTitle),
                transitionSpec = {
                    val dir = if (alignRight) -1 else 1
                    (fadeIn(spring()) + slideInHorizontally(spring()) { dir * (it / 3) }) togetherWith
                        (fadeOut(spring()) + slideOutHorizontally(spring()) { -dir * (it / 3) })
                },
                label = "editorial_cycle_title"
            ) { (_, modText, titleText) ->
                Column(
                    horizontalAlignment = if (alignRight) Alignment.End else Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(if (compact) 0.dp else 1.dp)
                ) {
                    if (modText.isNotBlank()) {
                        Text(
                            text = modText,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = if (compact) 12.sp else 14.sp,
                                letterSpacing = 0.1.sp,
                                lineHeight = if (compact) 14.sp else 17.sp
                            ),
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = if (compact) 21.sp else 28.sp,
                            letterSpacing = (-0.6).sp,
                            lineHeight = if (compact) 24.sp else 32.sp
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun EditorialStickyHeaderBar(
    modifierText: String,
    mainTitle: String,
    alignRight: Boolean,
    cycleKey: String,
    onTitleClick: () -> Unit,
    switchContentDescription: String,
    titleTestTag: String? = null,
    modifier: Modifier = Modifier,
    stickyFooter: (@Composable () -> Unit)? = null,
    actions: @Composable () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        shadowElevation = 2.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val titleMod = Modifier.weight(1f)
                if (alignRight) {
                    actions()
                    EditorialCycleTitle(
                        modifierText = modifierText,
                        mainTitle = mainTitle,
                        alignRight = true,
                        compact = true,
                        cycleKey = cycleKey,
                        switchContentDescription = switchContentDescription,
                        onClick = onTitleClick,
                        titleTestTag = titleTestTag,
                        modifier = titleMod.padding(start = 8.dp)
                    )
                } else {
                    EditorialCycleTitle(
                        modifierText = modifierText,
                        mainTitle = mainTitle,
                        alignRight = false,
                        compact = true,
                        cycleKey = cycleKey,
                        switchContentDescription = switchContentDescription,
                        onClick = onTitleClick,
                        titleTestTag = titleTestTag,
                        modifier = titleMod.padding(end = 8.dp)
                    )
                    actions()
                }
            }
            if (stickyFooter != null) {
                stickyFooter()
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            )
        }
    }
}

@Composable
fun CinemaWaveIndicator(
    modifier: Modifier = Modifier,
    isAnimating: Boolean = true,
    pullFraction: Float = 1f,
    compact: Boolean = false,
    barCount: Int = 5,
    primaryColor: Color = MaterialTheme.colorScheme.secondary,
    secondaryColor: Color = MaterialTheme.colorScheme.primary
) {
    val barWidth: Dp = if (compact) 3.dp else 4.dp
    val minHeightDp = if (compact) 5f else 6f
    val maxHeightDp = if (compact) 15f else 22f
    val gap: Dp = if (compact) 3.dp else 4.dp

    val phase = if (isAnimating) {
        val transition = rememberInfiniteTransition(label = "cinema_wave")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 880, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "cinema_wave_phase"
        )
        value
    } else {
        0f
    }

    Row(
        modifier = modifier.height((maxHeightDp + 2f).dp),
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until barCount) {
            val fraction = if (isAnimating) {
                val wave = sin(phase + i * 0.85f)
                ((wave + 1f) * 0.5f).coerceIn(0f, 1f)
            } else {
                val centerBias = 1f - (kotlin.math.abs(i - (barCount - 1) / 2f) / (barCount / 2f + 0.5f))
                (pullFraction.coerceIn(0f, 1.2f) * (0.45f + 0.55f * centerBias)).coerceIn(0f, 1f)
            }
            val height = (minHeightDp + (maxHeightDp - minHeightDp) * fraction).dp
            val color = if (i % 2 == 0) primaryColor else secondaryColor.copy(alpha = 0.88f)
            Box(
                modifier = Modifier
                    .width(barWidth)
                    .height(height)
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

enum class EditorialChipTone {
    SECONDARY, // signature header amber/gold
    PRIMARY,   // periwinkle accent (used for sort / structural filters)
    TERTIARY   // teal accent (used for discovery / toggle filters)
}

/**
 * Unified borderless editorial chip matching our masthead & section header aesthetic:
 * crisp 12.dp rounded corners, animated leading accent bar, subtle tinted fill,
 * enlarged selected typography, haptic feedback, and a full 48.dp minimum touch target.
 */
@Composable
fun EditorialChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    tone: EditorialChipTone = EditorialChipTone.SECONDARY,
    compact: Boolean = false,
    enabled: Boolean = true
) {
    val haptic = LocalHapticFeedback.current
    val accent = when (tone) {
        EditorialChipTone.PRIMARY -> MaterialTheme.colorScheme.primary
        EditorialChipTone.TERTIARY -> MaterialTheme.colorScheme.tertiary
        EditorialChipTone.SECONDARY -> MaterialTheme.colorScheme.secondary
    }
    val selectedTextColor = when (tone) {
        EditorialChipTone.PRIMARY -> MaterialTheme.colorScheme.onPrimaryContainer
        EditorialChipTone.TERTIARY -> MaterialTheme.colorScheme.onBackground
        EditorialChipTone.SECONDARY -> MaterialTheme.colorScheme.onSecondaryContainer
    }
    val labelColor by animateColorAsState(
        targetValue = if (selected) selectedTextColor else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "editorial_chip_label"
    )
    val bgFill by animateColorAsState(
        targetValue = if (selected) {
            when (tone) {
                EditorialChipTone.PRIMARY -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f)
                EditorialChipTone.TERTIARY -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.22f)
                EditorialChipTone.SECONDARY -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.90f)
            }
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.62f)
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "editorial_chip_bg"
    )
    val targetFontSp = when {
        compact && selected -> 13f
        compact -> 12f
        selected -> 14.5f
        else -> 13f
    }
    val animatedFontSp by animateFloatAsState(
        targetValue = targetFontSp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "editorial_chip_font"
    )

    val chipShape = RoundedCornerShape(12.dp)
    val visualHeight = if (compact) 34.dp else 38.dp
    val hPad = if (compact) 11.dp else 13.dp

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(chipShape)
            .clickable(
                enabled = enabled,
                role = Role.Tab,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            )
            .semantics { this.selected = selected },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = chipShape,
            color = bgFill,
            modifier = Modifier.height(visualHeight)
        ) {
            Row(
                modifier = Modifier
                    .background(
                        if (selected) {
                            Brush.horizontalGradient(
                                colors = listOf(
                                    accent.copy(alpha = 0.16f),
                                    Color.Transparent
                                )
                            )
                        } else {
                            Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                        }
                    )
                    .padding(horizontal = hPad),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AnimatedVisibility(
                    visible = selected && leadingIcon == null,
                    enter = fadeIn() + androidx.compose.animation.expandHorizontally(),
                    exit = fadeOut() + androidx.compose.animation.shrinkHorizontally()
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(if (compact) 12.dp else 14.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                }
                if (leadingIcon != null) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(if (compact) 14.dp else 16.dp)
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        fontSize = animatedFontSp.sp,
                        letterSpacing = (-0.1).sp
                    ),
                    color = labelColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CinemaPullToRefreshIndicator(
    state: PullToRefreshState,
    isRefreshing: Boolean,
    modifier: Modifier = Modifier
) {
    // Retained as lightweight fallback status track; primary pull animation shifts the whole screen in EditorialPullToRefreshBox.
    val fraction = if (isRefreshing) 1f else state.distanceFraction
    if (!isRefreshing && fraction <= 0.02f) return
    Box(
        modifier = modifier
            .width(120.dp)
            .height(3.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f))
            .testTag("cinema_refresh_indicator")
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorialPullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val strings = LocalAppStrings.current
    val isTr = strings.navDiscover == "Keşfet"
    val pullState = rememberPullToRefreshState()
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val rawFraction = pullState.distanceFraction.coerceAtLeast(0f)

    var crossedThreshold by remember { mutableStateOf(false) }
    LaunchedEffect(rawFraction, isRefreshing) {
        if (isRefreshing || rawFraction <= 0.05f) {
            crossedThreshold = false
        } else if (rawFraction >= 1f && !crossedThreshold) {
            crossedThreshold = true
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    val targetOffsetDp = when {
        isRefreshing -> 72.dp
        rawFraction > 0.005f -> ((1f - exp(-rawFraction * 1.35f)) * 104f).dp
        else -> 0.dp
    }

    val contentOffsetDp by animateDpAsState(
        targetValue = targetOffsetDp,
        animationSpec = spring(
            dampingRatio = 0.82f,
            stiffness = if (isRefreshing || rawFraction <= 0.005f) {
                Spring.StiffnessMediumLow
            } else {
                Spring.StiffnessHigh
            }
        ),
        label = "whole_screen_pull_offset"
    )

    val offsetPx = with(density) { contentOffsetDp.toPx() }
    val revealProgress = (contentOffsetDp.value / 72f).coerceIn(0f, 1.25f)
    val isVisible = isRefreshing || contentOffsetDp > 1.dp

    val contentScale by animateFloatAsState(
        targetValue = if (isVisible) (1f - revealProgress.coerceIn(0f, 1.1f) * 0.022f) else 1f,
        animationSpec = spring(
            dampingRatio = 0.86f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "whole_screen_pull_scale"
    )

    val topCornerRadius = if (isVisible) (revealProgress.coerceIn(0f, 1f) * 24f).dp else 0.dp

    val infiniteTransition = rememberInfiniteTransition(label = "whole_screen_pull_beam")
    val beamShift by infiniteTransition.animateFloat(
        initialValue = -56f,
        targetValue = 136f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "whole_screen_pull_beam_shift"
    )

    Box(
        modifier = modifier
            .clip(RectangleShape)
            .pullToRefresh(
                state = pullState,
                isRefreshing = isRefreshing,
                onRefresh = onRefresh
            )
    ) {
        if (isVisible) {
            val revealAlpha = if (isRefreshing) 1f else revealProgress.coerceIn(0f, 1f)
            val thresholdReached = isRefreshing || rawFraction >= 1f
            val statusText = when {
                isRefreshing -> if (isTr) "Yenileniyor…" else "Refreshing…"
                rawFraction >= 1f -> if (isTr) "Yenilemek için bırak" else "Release to refresh"
                else -> if (isTr) "Yenilemek için çek" else "Pull to refresh"
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(contentOffsetDp.coerceAtLeast(1.dp))
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f * revealAlpha),
                                Color.Transparent
                            )
                        )
                    )
                    .graphicsLayer { alpha = revealAlpha }
                    .testTag("cinema_refresh_indicator"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.padding(horizontal = 24.dp)
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (thresholdReached) FontWeight.Bold else FontWeight.Medium,
                            letterSpacing = 0.4.sp
                        ),
                        color = if (thresholdReached) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Box(
                        modifier = Modifier
                            .width(136.dp)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    ) {
                        if (isRefreshing) {
                            val beamShiftPx = with(density) { beamShift.dp.toPx() }
                            Box(
                                modifier = Modifier
                                    .width(56.dp)
                                    .height(3.dp)
                                    .graphicsLayer { translationX = beamShiftPx }
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = listOf(
                                                Color.Transparent,
                                                MaterialTheme.colorScheme.secondary,
                                                Color.Transparent
                                            )
                                        )
                                    )
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(rawFraction.coerceIn(0.06f, 1f))
                                    .height(3.dp)
                                    .clip(CircleShape)
                                    .align(Alignment.Center)
                                    .background(
                                        if (rawFraction >= 1f) MaterialTheme.colorScheme.secondary
                                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                                    )
                            )
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = offsetPx
                    scaleX = contentScale
                    scaleY = contentScale
                    if (topCornerRadius > 0.5.dp) {
                        shape = RoundedCornerShape(topStart = topCornerRadius, topEnd = topCornerRadius)
                        clip = true
                    }
                }
                .background(if (isVisible) MaterialTheme.colorScheme.background else Color.Transparent)
        ) {
            content()
            if (isVisible) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .align(Alignment.TopCenter)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                )
            }
        }
    }
}

@Composable
fun EditorialHeaderHintPill(
    visible: Boolean,
    text: String,
    alignRight: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = if (alignRight) Alignment.CenterEnd else Alignment.CenterStart
        ) {
            Surface(
                onClick = onDismiss,
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                modifier = Modifier.testTag("header_cycle_hint_pill")
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f),
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

