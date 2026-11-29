/*
 * Prism: the glass redesign, built as its own app (the `prism` flavor, see
 * app/build.gradle.kts and BuildConfig.PRISM).
 *
 * This file is the floating chrome at the foot of every page: a back and a
 * more circle on the left, the three-tab pill on the right, and the mini
 * player as a full-width capsule under them. Every surface is the app's
 * vendored Kyant0/backdrop liquid glass (see [liquidGlass]) where the phone
 * can draw it, and a translucent fill where it can't.
 */
package com.music.bitchord.ui.prism

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.components.BottomTab
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.components.LocalLiquidGlassEnabled
import com.music.bitchord.ui.components.glassContentColor
import com.music.bitchord.ui.components.isGlassSupported
import com.music.bitchord.ui.components.liquidGlass
import com.music.bitchord.ui.components.liquidGlassRim
import com.music.bitchord.ui.prism.moodArt
import com.music.bitchord.ui.components.lightweightLiquidGlass
import com.music.bitchord.ui.haptics.rememberHaptics

/** Height of the back / more circles and of the tab pill beside them. */
private val CONTROL_HEIGHT = 56.dp

/** One tab's slot in the pill; the selection bubble is the same width. */
private val TAB_WIDTH = 62.dp

private val PILL_PADDING = 4.dp

private val BAR_GUTTER = 16.dp

/**
 * Liquid glass where the phone draws it, and a near-opaque frosted fill
 * where it doesn't: Prism's one material, so every surface agrees.
 */
@Composable
fun Modifier.prismGlass(shape: CornerBasedShape, tint: Color? = null): Modifier =
    if (LocalLiquidGlassEnabled.current && isGlassSupported()) {
        liquidGlass(shape, surfaceTint = tint)
    } else {
        val base = MaterialTheme.colorScheme.surface
        clip(shape)
            .background(base.copy(alpha = 0.88f), shape)
            .border(0.5.dp, Color.White.copy(alpha = 0.12f), shape)
    }

/**
 * Glass for a control that sits *inside* a page. Never samples the backdrop:
 * the page is what the backdrop layer records, so a live glass surface in it
 * would be drawing itself, and the render thread recurses until it crashes.
 * The look — tint, highlight, hairline — without the capture.
 */
@Composable
fun Modifier.prismPageGlass(shape: CornerBasedShape): Modifier =
    lightweightLiquidGlass(shape, fallbackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f))

/** A round glass button: Back, More. */
@Composable
fun PrismGlassCircle(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = CONTROL_HEIGHT,
    tint: Color = glassContentColor(),
) {
    val haptics = rememberHaptics()
    Box(
        modifier = modifier
            .size(size)
            .prismGlass(CircleShape)
            .clip(CircleShape)
            .clickable {
                haptics.play(Haptic.Tap)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(24.dp))
    }
}

/**
 * Home · Library · Search in one capsule, the selected one sitting in a darker
 * glass bubble that slides between them. [selected] of -1 lights none.
 */
@Composable
fun PrismTabPill(
    tabs: List<BottomTab>,
    selected: Int,
    onSelect: (Int) -> Unit,
    onActiveTabTap: () -> Unit,
    accent: Color?,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    val content = glassContentColor()
    val bubbleX by animateDpAsState(
        targetValue = TAB_WIDTH * selected.coerceAtLeast(0),
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "prismBubble",
    )
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val bubble = if (dark) Color.Black.copy(alpha = 0.42f) else Color.Black.copy(alpha = 0.12f)
    Box(
        modifier = modifier
            .height(CONTROL_HEIGHT)
            .prismGlass(RoundedCornerShape(percent = 50))
            .padding(PILL_PADDING),
    ) {
        if (selected >= 0) {
            Box(
                Modifier
                    .offset(x = bubbleX)
                    .width(TAB_WIDTH)
                    .height(CONTROL_HEIGHT - PILL_PADDING * 2)
                    .clip(CircleShape)
                    .background(bubble)
                    .liquidGlassRim(CircleShape),
            )
        }
        Row {
            tabs.forEachIndexed { index, tab ->
                val isSelected = index == selected
                Box(
                    modifier = Modifier
                        .width(TAB_WIDTH)
                        .height(CONTROL_HEIGHT - PILL_PADDING * 2)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            haptics.play(Haptic.Select)
                            if (isSelected) onActiveTabTap() else onSelect(index)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = when {
                            isSelected -> accent ?: content
                            else -> content.copy(alpha = 0.55f)
                        },
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        }
    }
}

/**
 * The whole foot of the screen: back and more on the left (each only where it
 * means something), the tab pill on the right, the mini player under them.
 */
@Composable
fun PrismBottomBar(
    tabs: List<BottomTab>,
    selected: Int,
    onSelect: (Int) -> Unit,
    onActiveTabTap: () -> Unit,
    onBack: (() -> Unit)?,
    onMore: (() -> Unit)?,
    accent: Color?,
    backIcon: ImageVector,
    moreIcon: ImageVector,
    backLabel: String,
    moreLabel: String,
    modifier: Modifier = Modifier,
    miniPlayer: (@Composable () -> Unit)? = null,
) {
    Column(modifier.navigationBarsPadding().padding(bottom = 6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = BAR_GUTTER),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AnimatedVisibility(
                visible = onBack != null,
                enter = fadeIn() + scaleIn(initialScale = 0.6f),
                exit = fadeOut() + scaleOut(targetScale = 0.6f),
            ) {
                PrismGlassCircle(backIcon, backLabel, onClick = { onBack?.invoke() })
            }
            AnimatedVisibility(
                visible = onMore != null,
                enter = fadeIn() + scaleIn(initialScale = 0.6f),
                exit = fadeOut() + scaleOut(targetScale = 0.6f),
            ) {
                PrismGlassCircle(moreIcon, moreLabel, onClick = { onMore?.invoke() })
            }
            Spacer(Modifier.weight(1f))
            PrismTabPill(
                tabs = tabs,
                selected = selected,
                onSelect = onSelect,
                onActiveTabTap = onActiveTabTap,
                accent = accent,
            )
        }
        if (miniPlayer != null) {
            Spacer(Modifier.height(10.dp))
            miniPlayer()
        }
    }
}

/**
 * Search before anything is typed: Radio and Explore as two glowing glass
 * tiles, the pages they used to be tabs of now one tap under Search.
 */
@Composable
fun PrismSearchHub(
    radioLabel: String,
    exploreLabel: String,
    radioIcon: ImageVector,
    exploreIcon: ImageVector,
    onRadio: () -> Unit,
    onExplore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PrismHubTile(
                title = radioLabel,
                subtitle = "Stations and mixes made from what you play",
                icon = radioIcon,
                print = com.music.bitchord.ui.prism.MoodPrint(com.music.bitchord.ui.prism.PrintInk, androidx.compose.ui.graphics.Color(0xFFFF6A1A), com.music.bitchord.ui.prism.PrintPaper, com.music.bitchord.ui.prism.MoodShape.RIPPLES),
                onClick = onRadio,
                modifier = Modifier.weight(1f),
            )
            PrismHubTile(
                title = exploreLabel,
                subtitle = "New releases, charts, moods and genres",
                icon = exploreIcon,
                print = com.music.bitchord.ui.prism.MoodPrint(com.music.bitchord.ui.prism.PrintPaper, androidx.compose.ui.graphics.Color(0xFF3A6BFF), com.music.bitchord.ui.prism.PrintInk, com.music.bitchord.ui.prism.MoodShape.SQUARES),
                onClick = onExplore,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun PrismHubTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    print: com.music.bitchord.ui.prism.MoodPrint,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    val shape = RoundedCornerShape(26.dp)
    Box(
        modifier = modifier
            .height(132.dp)
            .clip(shape)
            .moodArt(print)
            .liquidGlassRim(shape)
            .border(0.5.dp, Color.White.copy(alpha = 0.25f), shape)
            .clickable {
                haptics.play(Haptic.Tap)
                onClick()
            }
            .padding(16.dp),
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(print.pop)
                .liquidGlassRim(CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = print.field, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.align(Alignment.BottomStart)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Black,
                color = print.ink,
                maxLines = 1,
                modifier = Modifier.background(print.field).padding(end = 4.dp),
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = print.ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
